package cn.lifeos.app

import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object UpdateManifest {
    fun parse(text: String): UpdateRelease {
        try {
            val json=JSONObject(text.removePrefix("\uFEFF"))
            require(json.getString("format")=="life-os-update" && integer(json,"schemaVersion")==1L) { "更新文件格式或版本不支持" }
            return UpdateRelease(
                json.getString("packageName"),integer(json,"versionCode"),json.getString("versionName"),
                integer(json,"minSdk").also { require(it in 26..1000) { "系统版本要求无效" } }.toInt(),
                json.getString("apkUrl"),integer(json,"sizeBytes"),json.getString("sha256"),json.getString("releaseNotes")
            ).validated()
        } catch(e: IllegalArgumentException) { throw e }
        catch(e: Exception) { throw IllegalArgumentException("无法读取版本文件，请检查更新来源",e) }
    }
    private fun integer(json: JSONObject,name: String): Long {
        val value=json.get(name)
        require(value is Int || value is Long) { "版本文件中的 $name 必须为整数" }
        return (value as Number).toLong()
    }
}

/** HTTPS only, platform certificate verification, bounded redirects and response sizes. */
class UpdateHttp(private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }) {
    private fun connection(address: String,accept: String): HttpURLConnection {
        var url=UpdatePolicy.httpsUrl(address).toURL()
        for(redirect in 0..5) {
            val conn=open(url)
            try {
                conn.instanceFollowRedirects=false
                conn.requestMethod="GET"
                conn.connectTimeout=12_000; conn.readTimeout=20_000
                conn.useCaches=false
                conn.setRequestProperty("Accept",accept)
                conn.setRequestProperty("User-Agent","LIFE-OS/${BuildConfig.VERSION_NAME}")
                conn.setRequestProperty("Cache-Control","no-cache")
                when(val code=conn.responseCode) {
                    200 -> return conn
                    301,302,303,307,308 -> {
                        require(redirect<5) { "更新来源跳转次数过多" }
                        val location=conn.getHeaderField("Location") ?: throw IOException("更新来源的跳转地址缺失")
                        url=UpdatePolicy.httpsUrl(url.toURI().resolve(location).toString()).toURL()
                    }
                    else -> throw IOException("更新来源暂不可用（HTTP $code），请稍后重试")
                }
            } catch(e: Exception) { conn.disconnect(); throw e }
            conn.disconnect()
        }
        throw IOException("无法连接更新来源")
    }
    fun manifest(url: String): UpdateRelease {
        val conn=connection(url,"application/json")
        try {
            require(conn.contentLengthLong<=UpdatePolicy.MAX_MANIFEST_BYTES) { "版本文件过大，请检查更新来源" }
            val result=ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buffer=ByteArray(4096)
                while(true) {
                    val n=input.read(buffer); if(n<0) break
                    require(result.size()+n<=UpdatePolicy.MAX_MANIFEST_BYTES) { "版本文件过大，请检查更新来源" }
                    result.write(buffer,0,n)
                }
            }
            return UpdateManifest.parse(result.toString(Charsets.UTF_8.name()))
        } finally { conn.disconnect() }
    }
    fun download(release: UpdateRelease,directory: File,cancelled: () -> Boolean = {false},progress: (Long) -> Unit = {}): File {
        val valid=release.validated()
        check(directory.isDirectory || directory.mkdirs()) { "无法创建更新缓存，请检查剩余空间" }
        val part=File.createTempFile("life-os-",".part",directory)
        var conn: HttpURLConnection?=null
        try {
            if(cancelled()) throw CancellationException()
            conn=connection(valid.apkUrl,"application/vnd.android.package-archive, application/octet-stream")
            require(conn.contentLengthLong<0 || conn.contentLengthLong==valid.sizeBytes) { "安装包大小与版本文件不一致" }
            val digest=MessageDigest.getInstance("SHA-256")
            var total=0L; var lastProgress=0L
            conn.inputStream.use { input -> part.outputStream().buffered().use { output ->
                val buffer=ByteArray(64*1024)
                while(true) {
                    if(cancelled()) throw CancellationException()
                    val n=input.read(buffer); if(n<0) break
                    total+=n
                    require(total<=valid.sizeBytes) { "下载内容超过安装包声明大小" }
                    output.write(buffer,0,n); digest.update(buffer,0,n)
                    val now=System.nanoTime()
                    if(now-lastProgress>=150_000_000L) { progress(total); lastProgress=now }
                }
            } }
            if(cancelled()) throw CancellationException()
            UpdatePolicy.verifyFile(part,valid,UpdatePolicy.hex(digest.digest()))
            val ready=File(directory,"LIFE-OS-${valid.versionCode}-${valid.sha256.take(12)}.apk")
            if(ready.exists()) check(ready.delete()) { "无法替换旧的更新缓存" }
            check(part.renameTo(ready)) { "无法保存已下载的更新" }
            progress(total)
            return ready
        } finally { conn?.disconnect(); part.delete() }
    }
}
