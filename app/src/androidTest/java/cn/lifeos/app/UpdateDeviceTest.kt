package cn.lifeos.app

import android.content.Context
import android.graphics.RuntimeShader
import androidx.test.filters.SdkSuppress
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

internal fun updateFixture(context: Context,name: String): File {
    val external=File(context.getExternalFilesDir(null),"update-fixtures/$name.apk")
    if(external.isFile) return external
    val input=runCatching {InstrumentationRegistry.getInstrumentation().context.assets.open("$name.apk")}.getOrNull()
    assumeTrue("Build Android tests with -Plifeos.updateFixtures pointing to signed test APKs",input!=null)
    return File(context.cacheDir,"fixture-$name.apk").also {file -> input!!.use {source -> file.outputStream().use {source.copyTo(it)}}}
}

@RunWith(AndroidJUnit4::class)
class UpdateDeviceTest {
    @Test @SdkSuppress(minSdkVersion=33)
    fun contourShaderCompilesOnDevice() {RuntimeShader(CONTOUR_SHADER)}
    private val context: Context get()=ApplicationProvider.getApplicationContext()
    private fun json()=JSONObject().put("format","life-os-update").put("schemaVersion",1).put("packageName","cn.lifeos.app")
        .put("versionCode",4).put("versionName","0.1.3").put("minSdk",26).put("apkUrl","https://example.org/app.apk")
        .put("sizeBytes",1234).put("sha256","a".repeat(64)).put("releaseNotes","更新说明")
    @Test fun parseReleaseAndRejectForeignOrMalformedManifests() {
        assertEquals(4L,UpdateManifest.parse(json().toString()).versionCode)
        listOf(json().put("versionCode",4.5),json().put("versionCode","4"),json().put("packageName","other.app"),
            json().put("schemaVersion",2),json().put("apkUrl","http://example.org/a.apk"),json().put("minSdk",Long.MAX_VALUE)).forEach {
            assertThrows(IllegalArgumentException::class.java) {UpdateManifest.parse(it.toString())}
        }
        assertThrows(IllegalArgumentException::class.java) {UpdateManifest.parse("<html>404</html>")}
    }
    @Test fun settingsPersistWithoutChangingLifeDatabase() {
        val name="update-options-test"
        val test=context.createDeviceProtectedStorageContext()
        // Use a separate preferences file through an isolated ContextWrapper.
        val isolated=object: android.content.ContextWrapper(test) {
            override fun getSharedPreferences(ignored: String,mode: Int)=super.getSharedPreferences(name,mode)
        }
        try {
            val first=AppOptions(isolated)
            assertFalse(first.autoCheck)
            first.motionEnabled=false;first.updateUrl="https://example.org/stable.json";first.autoCheck=true
            val second=AppOptions(isolated)
            assertFalse(second.motionEnabled);assertTrue(second.autoCheck);assertEquals(first.updateUrl,second.updateUrl)
            first.updateUrl=""
            assertEquals(BuildConfig.DEFAULT_UPDATE_URL,AppOptions(isolated).updateUrl)
        } finally {isolated.getSharedPreferences(name,0).edit().clear().commit()}
    }
    private fun fixture(name: String): File {
        return updateFixture(context,name)
    }
    private fun release(file: File)=UpdateRelease("cn.lifeos.app",BuildConfig.VERSION_CODE+1L,"${BuildConfig.VERSION_NAME}-test",26,"https://example.org/app.apk",file.length(),UpdatePolicy.sha256(file),"安装校验测试")
    @Test fun acceptsNewerApkSignedByOriginalKey() {
        val apk=fixture("same-key")
        ApkVerifier.verify(context,apk,release(apk))
    }
    @Test fun rejectsDifferentSigningKeyEvenWithCorrectDownloadHash() {
        val apk=fixture("different-key")
        val error=assertThrows(IllegalArgumentException::class.java) {ApkVerifier.verify(context,apk,release(apk))}
        assertTrue(error.message.orEmpty().contains("签名"))
    }
    @Test fun rejectsVersionMismatchAndTamperedApk() {
        val apk=fixture("same-key")
        val version=assertThrows(IllegalArgumentException::class.java) {ApkVerifier.verify(context,apk,release(apk).copy(versionCode=BuildConfig.VERSION_CODE+2L))}
        assertTrue(version.message.orEmpty().contains("版本"))
        val copy=File(context.cacheDir,"tamper-test.apk")
        try {
            apk.copyTo(copy,true)
            copy.appendBytes(byteArrayOf(0))
            assertThrows(IllegalArgumentException::class.java) {ApkVerifier.verify(context,copy,release(apk))}
        } finally {copy.delete()}
    }
    @Test fun rejectsAnotherPackageEvenWithCorrectHash() {
        val testApk=File(InstrumentationRegistry.getInstrumentation().context.applicationInfo.sourceDir)
        val error=assertThrows(IllegalArgumentException::class.java) {ApkVerifier.verify(context,testApk,release(testApk))}
        assertTrue(error.message.orEmpty().contains("包名"))
    }
}
