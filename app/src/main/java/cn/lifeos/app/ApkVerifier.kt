package cn.lifeos.app

import android.content.Context
import android.content.Intent
import android.app.Activity
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest
import androidx.core.content.FileProvider

class UpdateFileProvider: FileProvider()

object UpdateInstaller {
    fun intent(context: Context,file: File): Intent {
        require(file.isFile && file.parentFile?.canonicalFile==File(context.cacheDir,"updates").canonicalFile && file.extension=="apk") { "请重新下载更新" }
        val uri=FileProvider.getUriForFile(context,"${context.packageName}.updates",file)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .also { if(context !is Activity) it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    }
}

object ApkVerifier {
    @Suppress("DEPRECATION")
    fun verify(context: Context,file: File,release: UpdateRelease) {
        UpdatePolicy.verifyFile(file,release)
        val flags=if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val manager=context.packageManager
        val archive=manager.getPackageArchiveInfo(file.absolutePath,flags)
            ?: throw IllegalArgumentException("无法识别安装包，请重新下载")
        val installed=manager.getPackageInfo(context.packageName,flags)
        require(archive.packageName==context.packageName && archive.packageName==release.packageName) { "安装包包名与 LIFE OS 不一致" }
        require(code(archive)==release.versionCode && archive.versionName==release.versionName) { "安装包版本与更新说明不一致" }
        require(code(archive)>code(installed)) { "这个版本已安装，无需重复更新" }
        require(archive.applicationInfo?.minSdkVersion==release.minSdk && release.minSdk<=Build.VERSION.SDK_INT) { "此更新不支持当前系统版本" }
        val current=certificates(installed); val candidate=certificates(archive)
        require(current.isNotEmpty() && current==candidate) { "安装包签名与当前应用不一致，已阻止安装" }
    }
    @Suppress("DEPRECATION")
    private fun code(info: PackageInfo)=if(Build.VERSION.SDK_INT>=28) info.longVersionCode else info.versionCode.toLong()
    @Suppress("DEPRECATION")
    private fun certificates(info: PackageInfo): Set<String> {
        val signatures=if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures.orEmpty().map { UpdatePolicy.hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }.toSet()
    }
}
