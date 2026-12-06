package cn.lifeos.app

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class UpdateFlowTest {
    private class Connection(private val bytes: ByteArray): HttpURLConnection(URL("https://example.org")) {
        override fun getResponseCode()=200
        override fun getContentLengthLong()=bytes.size.toLong()
        override fun getInputStream()=ByteArrayInputStream(bytes)
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy()=false
    }
    private suspend fun await(controller: UpdateController) = withTimeout(15_000) {
        while(withContext(Dispatchers.Main) {controller.working}) delay(30)
    }
    private fun metadata(file: File,current: Boolean=false)=JSONObject().put("format","life-os-update").put("schemaVersion",1)
        .put("packageName","cn.lifeos.app").put("versionCode",if(current) BuildConfig.VERSION_CODE else BuildConfig.VERSION_CODE+1)
        .put("versionName",if(current) BuildConfig.VERSION_NAME else "${BuildConfig.VERSION_NAME}-test").put("minSdk",26)
        .put("apkUrl","https://example.org/app.apk").put("sizeBytes",file.length()).put("sha256",UpdatePolicy.sha256(file)).put("releaseNotes","测试更新")

    private fun exercise(current: Boolean=false,focus: Boolean=false) = runBlocking {
        val app: Application=ApplicationProvider.getApplicationContext()
        val fixture=updateFixture(app,"same-key")
        val name="update-flow-${UUID.randomUUID()}"
        val isolated=object: android.content.ContextWrapper(app) {
            override fun getSharedPreferences(ignored: String,mode: Int)=super.getSharedPreferences(name,mode)
        }
        val options=AppOptions(isolated).apply {updateUrl="https://example.org/stable.json"}
        val db=Room.databaseBuilder(app,LifeDatabase::class.java,name).build()
        val repo=Repository(app,db,false)
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
        var saved: File?=null
        try {
            repo.initialize()
            if(focus) repo.start("测试专注","category-0",null,0)
            val manifest=metadata(fixture,current).toString().toByteArray(Charsets.UTF_8)
            val bytes=fixture.readBytes()
            val requests=mutableListOf<String>()
            val http=UpdateHttp {url -> requests.add(url.path);Connection(if(url.path.endsWith(".json")) manifest else bytes)}
            val controller=withContext(Dispatchers.Main) {UpdateController(app,options,repo,scope,http).also {it.check(automatic=focus)}}
            await(controller)
            if(focus) {
                assertEquals(UpdateStage.IDLE,controller.state.stage);assertTrue(requests.isEmpty());assertNotNull(repo.dao.active())
            } else if(current) {
                assertEquals(UpdateStage.CURRENT,controller.state.stage);assertEquals(1,requests.size)
            } else {
                assertEquals(UpdateStage.AVAILABLE,controller.state.stage)
                withContext(Dispatchers.Main) {controller.download()}
                await(controller)
                assertEquals(controller.state.error,UpdateStage.READY,controller.state.stage)
                saved=controller.state.file!!
                assertEquals(UpdatePolicy.sha256(fixture),UpdatePolicy.sha256(saved))
                assertEquals(listOf("/stable.json","/app.apk"),requests)
                val intent=UpdateInstaller.intent(app,saved)
                assertEquals("content",intent.data!!.scheme)
                assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION!=0)
                app.contentResolver.openInputStream(intent.data!!)!!.use {assertTrue(it.read()>=0)}
                val outside=File(app.cacheDir,"outside.apk").apply {writeText("no")}
                try {assertThrows(IllegalArgumentException::class.java) {UpdateInstaller.intent(app,outside)}} finally {outside.delete()}
                assertTrue(repo.dao.allEntries().isEmpty());assertEquals(7,repo.dao.allCategories().size)
            }
        } finally {
            scope.cancel();saved?.delete();db.close();app.deleteDatabase(name)
            isolated.getSharedPreferences(name,Context.MODE_PRIVATE).edit().clear().commit()
        }
    }
    @Test fun fetchDownloadVerifyAndPrepareSystemInstaller() {exercise()}
    @Test fun currentVersionDoesNotDownload() {exercise(current=true)}
    @Test fun autoCheckDuringFocusMakesNoRequest() {exercise(focus=true)}
}
