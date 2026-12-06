package cn.lifeos.app

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine

data class LifeState(
    val categories: List<Category> = emptyList(), val todos: List<Todo> = emptyList(),
    val entries: List<Entry> = emptyList(), val timer: ActiveTimer? = null,
    val prefs: Preferences = Preferences(), val loaded: Boolean = false
)
class LifeViewModel(app: Application) : AndroidViewModel(app) {
    val repo = (app as LifeApp).repository
    val options = AppOptions(app)
    var previewStyle by mutableIntStateOf(options.previewStyle); private set
    fun choosePreviewStyle(value: Int) {options.previewStyle=value;previewStyle=options.previewStyle}
    val updates = UpdateController(app,options,repo,viewModelScope)
    var motionEnabled by mutableStateOf(options.motionEnabled); private set
    fun setMotion(enabled: Boolean) { options.motionEnabled=enabled; motionEnabled=enabled }
    var state by mutableStateOf(LifeState()); private set
    var now by mutableLongStateOf(System.currentTimeMillis()); private set
    var error by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false); private set
    init {
        viewModelScope.launch {
            combine(repo.dao.categories(),repo.dao.todos(),repo.dao.entries(),repo.dao.timer(),repo.dao.preferences()) { c,t,e,a,p ->
                LifeState(c,t,e,a,p ?: Preferences(),p != null && c.isNotEmpty())
            }.collect { state = it }
        }
        viewModelScope.launch {
            var count = 0
            while (isActive) {
                now = System.currentTimeMillis()
                val timer = state.timer
                if (timer != null && !repo.needsRecovery(timer)) {
                    if (timer.targetMillis > 0 && timer.runningWall != null && repo.liveSpans(timer).sumOf { it.duration } >= timer.targetMillis) {
                        perform("专注已按目标时长保存") { repo.finish() }
                    } else if (++count % 30 == 0) repo.checkpoint()
                }
                delay(1000)
            }
        }
    }
    fun perform(success: String? = null, onSuccess: () -> Unit = {}, block: suspend () -> Unit) {
        if (busy) return
        busy = true; error = null
        viewModelScope.launch {
            try { block(); message = success; onSuccess() }
            catch (e: Exception) { error = e.message ?: "操作未完成，请重试" }
            finally { busy = false }
        }
    }
    fun export(uri: Uri) = perform("备份已导出") {
        withContext(Dispatchers.IO) {
            val json = Backup.export(repo)
            getApplication<Application>().contentResolver.openOutputStream(uri,"wt")!!.bufferedWriter().use { it.write(json) }
        }
    }
    fun readBackup(uri: Uri, ready: (BackupData) -> Unit) = perform {
        val data = withContext(Dispatchers.IO) {
            getApplication<Application>().contentResolver.openInputStream(uri)!!.use {
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var count = it.read(buffer)
                while (count != -1) {
                    require(output.size() + count <= 20 * 1024 * 1024) { "备份文件超过 20 MB，请检查所选文件" }
                    output.write(buffer,0,count)
                    count = it.read(buffer)
                }
                val bytes = output.toByteArray()
                require(bytes.size <= 20 * 1024 * 1024) { "备份文件超过 20 MB，请检查所选文件" }
                Backup.parse(bytes.toString(Charsets.UTF_8))
            }
        }
        ready(data)
    }
}
