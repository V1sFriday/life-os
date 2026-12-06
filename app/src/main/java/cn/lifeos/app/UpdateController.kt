package cn.lifeos.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

enum class UpdateStage { IDLE, CHECKING, CURRENT, AVAILABLE, DOWNLOADING, VERIFYING, READY, ERROR }
data class UpdateState(
    val stage: UpdateStage=UpdateStage.IDLE,val release: UpdateRelease?=null,
    val received: Long=0,val file: File?=null,val error: String?=null,val checkedAt: Long=0
)

class UpdateController(
    private val app: Application, private val options: AppOptions,
    private val repo: Repository,private val scope: CoroutineScope,private val http: UpdateHttp=UpdateHttp()
) {
    var url by mutableStateOf(options.updateUrl); private set
    var autoCheck by mutableStateOf(options.autoCheck); private set
    var state by mutableStateOf(UpdateState()); private set
    private var job: Job?=null
    private var operation=0
    val working get()=state.stage in listOf(UpdateStage.CHECKING,UpdateStage.DOWNLOADING,UpdateStage.VERIFYING)
    val hasUpdate get()=state.release?.versionCode?.let { it>BuildConfig.VERSION_CODE }==true

    fun source(value: String) {
        val address=value.trim().ifBlank { BuildConfig.DEFAULT_UPDATE_URL }
        if(address.isNotEmpty()) UpdatePolicy.httpsUrl(address)
        if(address==url) return
        cancel(); options.updateUrl=address; url=address
        if(address.isBlank()) changeAutoCheck(false)
        state=UpdateState()
    }
    fun changeAutoCheck(value: Boolean) { autoCheck=value && url.isNotBlank(); options.autoCheck=autoCheck }
    fun foreground() {
        if(BuildConfig.IS_PREVIEW) return
        if(UpdatePolicy.canAutoCheck(autoCheck,url,options.lastUpdateAttempt,System.currentTimeMillis())) check(automatic=true)
    }
    fun check(automatic: Boolean=false) {
        if(BuildConfig.IS_PREVIEW) return
        if(working) return
        if(url.isBlank()) { if(!automatic) state=UpdateState(error="请先设置更新来源",stage=UpdateStage.ERROR); return }
        val id=++operation
        job=scope.launch {
            val previous=state
            state=UpdateState(stage=UpdateStage.CHECKING)
            try {
                if(automatic && repo.dao.active()!=null) { state=previous; return@launch }
                options.lastUpdateAttempt=System.currentTimeMillis()
                val release=withContext(Dispatchers.IO) { http.manifest(url) }
                ensureActive()
                if(id==operation) state=UpdateState(
                    if(release.versionCode>BuildConfig.VERSION_CODE) UpdateStage.AVAILABLE else UpdateStage.CURRENT,
                    release=release,checkedAt=System.currentTimeMillis()
                )
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { if(id==operation) state=UpdateState(stage=UpdateStage.ERROR,error=explain(e)) }
        }
    }
    fun download() {
        if(working) return
        val release=state.release ?: return
        if(release.versionCode<=BuildConfig.VERSION_CODE || release.minSdk>Build.VERSION.SDK_INT) return
        val id=++operation
        job=scope.launch {
            state=state.copy(stage=UpdateStage.DOWNLOADING,error=null,file=null,received=0)
            var candidate: File?=null
            try {
                val task=currentCoroutineContext()
                val file=withContext(Dispatchers.IO) {
                    http.download(release,File(app.cacheDir,"updates"),cancelled={ !task.isActive }) { received ->
                        scope.launch { if(id==operation && state.stage==UpdateStage.DOWNLOADING) state=state.copy(received=received) }
                    }
                }
                candidate=file
                ensureActive()
                state=state.copy(stage=UpdateStage.VERIFYING,received=release.sizeBytes)
                withContext(Dispatchers.IO) { ApkVerifier.verify(app,file,release) }
                ensureActive()
                if(id==operation) state=state.copy(stage=UpdateStage.READY,file=file)
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) {
                withContext(Dispatchers.IO) { candidate?.delete() }
                if(id==operation) state=state.copy(stage=UpdateStage.ERROR,error=explain(e),file=null)
            }
        }
    }
    fun cancel() {
        ++operation; job?.cancel(); job=null
        if(working) state=state.copy(stage=if(state.release==null) UpdateStage.IDLE else UpdateStage.AVAILABLE,received=0,file=null,error=null)
    }
    fun install(context: Context) {
        if(working) return
        val release=state.release ?: return
        val file=state.file ?: return
        val id=++operation
        job=scope.launch {
            state=state.copy(stage=UpdateStage.VERIFYING,error=null)
            try {
                require(repo.dao.active()==null) { "请先结束并保存当前专注，再安装更新" }
                require(app.packageManager.canRequestPackageInstalls()) { "请先允许 LIFE OS 安装应用更新" }
                withContext(Dispatchers.IO) { ApkVerifier.verify(app,file,release) }
                ensureActive()
                require(repo.dao.active()==null) { "请先结束并保存当前专注，再安装更新" }
                context.startActivity(UpdateInstaller.intent(context,file))
                if(id==operation) state=state.copy(stage=UpdateStage.READY)
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { if(id==operation) state=state.copy(stage=UpdateStage.ERROR,error=explain(e)) }
        }
    }
    private fun explain(e: Exception): String = when(e) {
        is SSLException -> "更新来源的安全证书未通过验证，请联系发布者"
        is UnknownHostException -> "无法连接更新来源，请检查网络后重试"
        is SocketTimeoutException -> "连接超时，请检查网络后重试"
        is IOException -> e.message?.takeIf { it.startsWith("更新来源") } ?: "下载未完成，请检查网络和剩余空间后重试"
        is IllegalArgumentException, is IllegalStateException -> e.message ?: "更新校验未通过，请重试"
        else -> "更新未完成，请稍后重试"
    }
}
