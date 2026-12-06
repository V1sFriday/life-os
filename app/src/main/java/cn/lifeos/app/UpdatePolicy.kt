package cn.lifeos.app

import java.io.File
import java.net.URI
import java.security.MessageDigest

data class UpdateRelease(
    val packageName: String, val versionCode: Long, val versionName: String,
    val minSdk: Int, val apkUrl: String, val sizeBytes: Long, val sha256: String,
    val releaseNotes: String
) {
    fun validated(): UpdateRelease {
        require(packageName == "cn.lifeos.app") { "版本文件不属于 LIFE OS" }
        require(versionCode in 1..2_100_000_000L) { "版本号无效" }
        require(versionName.isNotBlank() && versionName.length <= 80) { "版本名称无效" }
        require(minSdk in 26..1000) { "系统版本要求无效" }
        require(sizeBytes in 1..UpdatePolicy.MAX_APK_BYTES) { "安装包大小无效或超过 250 MiB" }
        require(Regex("[0-9a-fA-F]{64}").matches(sha256)) { "版本文件缺少有效的 SHA-256 摘要" }
        require(releaseNotes.length <= 8000) { "更新说明过长" }
        UpdatePolicy.httpsUrl(apkUrl)
        return copy(sha256=sha256.lowercase())
    }
}

object UpdatePolicy {
    const val MAX_APK_BYTES = 250L * 1024 * 1024
    const val MAX_MANIFEST_BYTES = 64 * 1024
    const val CHECK_INTERVAL = 24L * 60 * 60 * 1000

    fun httpsUrl(value: String): URI {
        require(value.length in 1..2048 && value.none { it.isWhitespace() || it.isISOControl() }) { "请输入完整的 HTTPS 更新地址" }
        val uri=runCatching { URI(value) }.getOrNull()
        require(uri != null && uri.scheme.equals("https",true) && !uri.host.isNullOrBlank()
            && uri.rawUserInfo == null && uri.rawFragment == null && (uri.port == -1 || uri.port in 1..65535)) {
            "更新地址必须使用 HTTPS，且不能包含账号或片段"
        }
        return uri
    }
    fun canAutoCheck(enabled: Boolean, url: String, last: Long, now: Long): Boolean =
        enabled && url.isNotBlank() && (last == 0L || now < last || now-last >= CHECK_INTERVAL)

    fun sha256(file: File): String {
        val digest=MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val bytes=ByteArray(64*1024)
            while(true) { val n=input.read(bytes); if(n<0) break; digest.update(bytes,0,n) }
        }
        return hex(digest.digest())
    }
    fun hex(bytes: ByteArray)=bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
    fun verifyFile(file: File, release: UpdateRelease, digest: String = sha256(file)) {
        require(file.isFile && file.length()==release.sizeBytes) { "安装包不完整，请重新下载" }
        require(MessageDigest.isEqual(digest.lowercase().toByteArray(Charsets.US_ASCII),release.sha256.lowercase().toByteArray(Charsets.US_ASCII))) {
            "安装包校验失败，请重新下载"
        }
    }
}
