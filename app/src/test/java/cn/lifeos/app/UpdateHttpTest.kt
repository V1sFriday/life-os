package cn.lifeos.app

import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest

class UpdateHttpTest {
    @get:Rule val files=TemporaryFolder()
    private val content="signed APK transport fixture".toByteArray()
    private fun release()=UpdateRelease("cn.lifeos.app",4,"0.1.3",26,"https://example.org/app.apk",content.size.toLong(),UpdatePolicy.hex(MessageDigest.getInstance("SHA-256").digest(content)),"测试")
    private class Connection(val bytes: ByteArray,private val status: Int=200,private val location: String?=null,private val length: Long=bytes.size.toLong()): HttpURLConnection(URL("https://example.org")) {
        var closed=false
        override fun getResponseCode()=status
        override fun getContentLengthLong()=length
        override fun getHeaderField(name: String?)=if(name=="Location") location else null
        override fun getInputStream()=ByteArrayInputStream(bytes)
        override fun connect() {}
        override fun disconnect() {closed=true}
        override fun usingProxy()=false
    }
    @Test fun downloadChecksBytesAndCompletesOnlyWithMatchingHash() {
        val conn=Connection(content)
        val progress=mutableListOf<Long>()
        val file=UpdateHttp {conn}.download(release(),files.newFolder(),progress={progress.add(it)})
        assertArrayEquals(content,file.readBytes());assertTrue(file.name.endsWith(".apk"));assertTrue(conn.closed)
        assertEquals(content.size.toLong(),progress.last())
    }
    @Test fun truncatedResponseLeavesNoInstallableOrPartialFile() {
        val directory=files.newFolder()
        val conn=Connection(content.copyOf(content.size-2),length=-1)
        assertThrows(IllegalArgumentException::class.java) {UpdateHttp {conn}.download(release(),directory)}
        assertEquals(0,directory.listFiles()!!.size);assertTrue(conn.closed)
    }
    @Test fun excessResponseIsBoundedEvenWithoutContentLength() {
        val directory=files.newFolder()
        assertThrows(IllegalArgumentException::class.java) {UpdateHttp {Connection(content+byteArrayOf(1),length=-1)}.download(release(),directory)}
        assertEquals(0,directory.listFiles()!!.size)
    }
    @Test fun rejectsTamperedBytesAndMismatchedContentLength() {
        val directory=files.newFolder()
        val tampered=content.clone().apply {this[0]=(this[0]+1).toByte()}
        assertThrows(IllegalArgumentException::class.java) {UpdateHttp {Connection(tampered)}.download(release(),directory)}
        assertThrows(IllegalArgumentException::class.java) {UpdateHttp {Connection(content,length=99)}.download(release(),directory)}
        assertEquals(0,directory.listFiles()!!.size)
    }
    @Test fun blocksHttpsDowngradeAndRedirectLoops() {
        val directory=files.newFolder()
        val redirect=Connection(byteArrayOf(),302,"http://example.org/app.apk")
        assertThrows(IllegalArgumentException::class.java) {UpdateHttp {redirect}.download(release(),directory)}
        assertTrue(redirect.closed)
        var calls=0
        assertThrows(IllegalArgumentException::class.java) {
            UpdateHttp {calls++;Connection(byteArrayOf(),302,"https://example.org/again")}.download(release(),directory)
        }
        assertEquals(6,calls);assertEquals(0,directory.listFiles()!!.size)
    }
    @Test fun followsHttpsRedirectsAndClosesBothConnections() {
        val redirect=Connection(byteArrayOf(),302,"/new.apk");val actual=Connection(content)
        val seen=mutableListOf<String>()
        val result=UpdateHttp {url -> seen.add(url.toString());if(seen.size==1) redirect else actual}.download(release(),files.newFolder())
        assertTrue(redirect.closed && actual.closed);assertEquals("https://example.org/new.apk",seen.last())
        assertArrayEquals(content,result.readBytes())
    }
    @Test fun cancellationAndHttpFailureRemovePartialDownloads() {
        val directory=files.newFolder()
        assertThrows(CancellationException::class.java) {UpdateHttp {Connection(content)}.download(release(),directory,cancelled={true})}
        var stopped=false
        assertThrows(CancellationException::class.java) {UpdateHttp {Connection(content)}.download(release(),directory,cancelled={stopped},progress={stopped=true})}
        assertThrows(IOException::class.java) {UpdateHttp {Connection(byteArrayOf(),404)}.download(release(),directory)}
        assertEquals(0,directory.listFiles()!!.size)
    }
    @Test fun manifestSizeLimitAppliesToKnownAndStreamingLengths() {
        val huge=ByteArray(UpdatePolicy.MAX_MANIFEST_BYTES+1)
        assertThrows(IllegalArgumentException::class.java) {UpdateHttp {Connection(huge)}.manifest("https://example.org/v.json")}
        assertThrows(IllegalArgumentException::class.java) {UpdateHttp {Connection(huge,length=-1)}.manifest("https://example.org/v.json")}
    }
}
