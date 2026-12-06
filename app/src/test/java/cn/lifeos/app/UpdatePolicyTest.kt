package cn.lifeos.app

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdatePolicyTest {
    @get:Rule val files=TemporaryFolder()
    private val good=UpdateRelease("cn.lifeos.app",4,"0.1.3",26,"https://downloads.example.org/app.apk",3,"a".repeat(64),"更新说明")
    @Test fun validSourceAndRelativeDownloadMetadata() {
        assertEquals("downloads.example.org",UpdatePolicy.httpsUrl(good.apkUrl).host)
        assertEquals("a".repeat(64),good.copy(sha256="A".repeat(64)).validated().sha256)
    }
    @Test fun blocksInsecureAndCredentialedSources() {
        listOf("http://example.org/v.json","file:///v.json","https://a:b@example.org/v.json","https://example.org/v.json#x","https://example.org/\nx","https:///v.json").forEach {
            assertThrows(IllegalArgumentException::class.java) {UpdatePolicy.httpsUrl(it)}
        }
    }
    @Test fun blocksForeignPackagesAndInvalidSizes() {
        listOf(good.copy(packageName="example.other"),good.copy(sizeBytes=0),good.copy(sizeBytes=UpdatePolicy.MAX_APK_BYTES+1)).forEach {
            assertThrows(IllegalArgumentException::class.java) {it.validated()}
        }
    }
    @Test fun blocksMalformedVersionAndDigest() {
        listOf(good.copy(versionCode=0),good.copy(versionCode=Long.MAX_VALUE),good.copy(minSdk=0),good.copy(sha256="bad")).forEach {
            assertThrows(IllegalArgumentException::class.java) {it.validated()}
        }
    }
    @Test fun autoChecksAreOptInAndRateLimited() {
        val t=1_800_000_000_000L
        assertFalse(UpdatePolicy.canAutoCheck(false,good.apkUrl,0,t))
        assertFalse(UpdatePolicy.canAutoCheck(true,"",0,t))
        assertTrue(UpdatePolicy.canAutoCheck(true,good.apkUrl,0,t))
        assertFalse(UpdatePolicy.canAutoCheck(true,good.apkUrl,t,t+UpdatePolicy.CHECK_INTERVAL-1))
        assertTrue(UpdatePolicy.canAutoCheck(true,good.apkUrl,t,t+UpdatePolicy.CHECK_INTERVAL))
    }
    @Test fun validatesDownloadedFileAndDetectsTampering() {
        val file=files.newFile().apply {writeText("abc")}
        val release=good.copy(sha256="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        UpdatePolicy.verifyFile(file,release)
        file.writeText("abd")
        assertThrows(IllegalArgumentException::class.java) {UpdatePolicy.verifyFile(file,release)}
        file.writeText("ab")
        assertThrows(IllegalArgumentException::class.java) {UpdatePolicy.verifyFile(file,release)}
    }
}
