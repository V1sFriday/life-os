package cn.lifeos.app

import android.app.Application
import android.os.SystemClock
import android.provider.Settings
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class LifeApp : Application() {
    val startupGate = StartupGate()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val repository by lazy { Repository(this, LifeDatabase.open(this)) }
    override fun onCreate() {
        super.onCreate()
        scope.launch { repository.initialize(); Alarms.rebuild(this@LifeApp) }
    }
}
class Repository(val app: Application, val db: LifeDatabase, private val alarms: Boolean = true) {
    val dao = db.dao()
    val processId = UUID.randomUUID().toString()
    private val mutex = Mutex()
    fun boot(): Int = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, 0)
    suspend fun initialize() = mutex.withLock {
        db.withTransaction {
            if (dao.allCategories().isEmpty()) {
                // Seed an empty database only: existing category IDs and names belong to the user.
                listOf("学习提升", "工作事务", "通勤出行", "运动健康", "日常生活", "休息娱乐", "其他").forEachIndexed { i, name ->
                    dao.save(Category("category-$i", name, listOf(0xff8bad86,0xff86aaa0,0xffb7adc5,0xffa3b77b,0xffa6b6bc,0xffceae8b,0xffb8b6a8)[i]))
                }
            }
            if (dao.prefs() == null) dao.save(Preferences())
        }
    }
    fun needsRecovery(timer: ActiveTimer): Boolean {
        val normalized = endNow(timer)
        val clockChanged = timer.runningWall != null && kotlin.math.abs(normalized-System.currentTimeMillis()) > 120000
        return timer.owner != processId || timer.boot != boot() || clockChanged
    }
    fun endNow(timer: ActiveTimer): Long = timer.runningElapsed?.let {
        TimeMath.elapsed(timer.runningWall!!, it, SystemClock.elapsedRealtime(), timer.boot, boot())
    } ?: timer.checkpoint
    fun liveSpans(timer: ActiveTimer, checkpointOnly: Boolean = false): List<Span> {
        val end = if (checkpointOnly || needsRecovery(timer)) timer.checkpoint else endNow(timer)
        val open = timer.runningWall?.let { Span(it, end.coerceAtLeast(it)) }
        val spans = timer.spans + listOfNotNull(open?.takeIf { it.duration > 0 })
        if (timer.targetMillis == 0L) return spans
        var remaining = timer.targetMillis
        return spans.mapNotNull {
            val length = minOf(it.duration, remaining).coerceAtLeast(0)
            remaining -= length
            if (length > 0) Span(it.start, it.start + length) else null
        }
    }
    private suspend fun validateSpans(spans: List<Span>, exclude: String? = null, includeTimer: Boolean = true) {
        require(spans.isNotEmpty() && spans.all { it.start >= 0 && it.end > it.start && it.end <= System.currentTimeMillis() + 1000 }) { "请检查起止时间，结束时间需晚于开始时间且不在未来" }
        require(spans.sortedBy { it.start }.zipWithNext().none { TimeMath.overlap(it.first,it.second) }) { "本条记录内的时间段重叠" }
        val occupied = dao.allEntries().filter { it.id != exclude }.flatMap { it.spans } +
            if (includeTimer) dao.active()?.let { liveSpans(it) }.orEmpty() else emptyList()
        require(spans.none { a -> occupied.any { TimeMath.overlap(a,it) } }) { "这段时间已有记录或正在计时，请先调整时间" }
    }
    suspend fun saveEntry(entry: Entry) = mutex.withLock {
        db.withTransaction {
            require(entry.title.isNotBlank()) { "请填写活动名称" }
            require(dao.allCategories().any { it.id == entry.categoryId })
            validateSpans(entry.spans, entry.id)
            dao.save(entry.copy(title = entry.title.trim(),spans = entry.spans.sortedBy { it.start }))
        }
    }
    suspend fun start(title: String, category: String, todo: Todo?, minutes: Int) = mutex.withLock {
        db.withTransaction {
            check(dao.active() == null) { "已有未结束计时，请先保存或放弃" }
            require(title.isNotBlank() && minutes in 0..1440) { "请填写任务与有效时长" }
            require(dao.allCategories().any { it.id == category && !it.archived }) { "请选择可用的活动分类" }
            val now = System.currentTimeMillis()
            require(dao.allEntries().none { e -> e.spans.any { it.end > now } }) { "已有记录延伸到当前时间之后" }
            dao.save(ActiveTimer(title = title.trim(), categoryId = category, todoId = todo?.id, quadrant = todo?.quadrant,
                targetMillis = minutes * 60000L, runningWall = now, runningElapsed = SystemClock.elapsedRealtime(), checkpoint = now, boot = boot(), owner = processId))
        }
        if (alarms) Alarms.scheduleTimer(app)
    }
    suspend fun pause() = mutex.withLock {
        db.withTransaction {
            val timer = dao.active() ?: return@withTransaction
            check(!needsRecovery(timer)) { "请先确认上一次计时" }
            val spans = liveSpans(timer)
            dao.save(timer.copy(spans = spans, runningWall = null, runningElapsed = null, checkpoint = spans.lastOrNull()?.end ?: timer.checkpoint))
        }
        if (alarms) Alarms.scheduleTimer(app)
    }
    suspend fun resume(recovery: Boolean = false) = mutex.withLock {
        db.withTransaction {
            val timer = dao.active() ?: return@withTransaction
            check(recovery || !needsRecovery(timer)) { "请先确认上一次计时" }
            val now = System.currentTimeMillis()
            val spans = liveSpans(timer, checkpointOnly = recovery)
            require(spans.all { it.end <= now }) { "系统时间早于已有记录，请校准手机时间后继续" }
            require(timer.targetMillis == 0L || spans.sumOf { it.duration } < timer.targetMillis) { "已达到目标，请保存本次计时" }
            require(dao.allEntries().none { e -> e.spans.any { it.end > now } }) { "时间与已有记录冲突" }
            // Recovery excludes the unconfirmed interval and resumes from the current instant.
            dao.save(timer.copy(spans = spans, runningWall = now, runningElapsed = SystemClock.elapsedRealtime(), checkpoint = now, boot = boot(), owner = processId))
        }
        if (alarms) Alarms.scheduleTimer(app)
    }
    suspend fun checkpoint() = mutex.withLock {
        val t = dao.active() ?: return@withLock
        if (!needsRecovery(t) && t.runningWall != null) dao.save(t.copy(checkpoint = endNow(t)))
    }
    suspend fun finish(confirmedEnd: Long? = null, automatic: Boolean = false): Boolean = mutex.withLock {
        var saved = false
        db.withTransaction {
            val timer = dao.active() ?: return@withTransaction
            check(automatic || confirmedEnd != null || !needsRecovery(timer)) { "请先确认上一次计时" }
            require(confirmedEnd == null || timer.runningWall == null || confirmedEnd >= timer.runningWall) { "结束时间早于本段开始时间" }
            val updated = if (confirmedEnd != null) timer.copy(checkpoint = confirmedEnd) else timer
            val spans = if (automatic && timer.boot == boot()) liveSpans(updated.copy(owner = processId)) else liveSpans(updated, confirmedEnd != null)
            if (spans.isNotEmpty()) {
                validateSpans(spans, includeTimer = false)
                dao.save(Entry(UUID.randomUUID().toString(), timer.title, timer.categoryId, timer.todoId, timer.quadrant,
                    if (timer.targetMillis == 0L) "free" else "countdown", timer.targetMillis, spans))
                saved = true
            }
            dao.clearTimer()
        }
        if (alarms) Alarms.scheduleTimer(app)
        saved
    }
    suspend fun discard() = mutex.withLock { dao.clearTimer(); if (alarms) Alarms.scheduleTimer(app) }
    suspend fun saveTodo(todo: Todo) = mutex.withLock {
        require(todo.title.isNotBlank() && todo.quadrant in 0..3 && todo.plannedMinutes in 0..1440) { "请检查标题、象限与预计时长" }
        dao.save(todo.copy(title = todo.title.trim()))
        if (alarms) Alarms.scheduleTodos(app)
    }
    suspend fun deleteTodo(id: String) = mutex.withLock { dao.deleteTodo(id); if (alarms) Alarms.scheduleTodos(app) }
    suspend fun saveCategory(category: Category) = mutex.withLock {
        require(category.name.isNotBlank()) { "请填写分类名称" }
        require(!category.archived || dao.allCategories().count { !it.archived && it.id != category.id } > 0) { "请至少保留一个可用分类" }
        dao.save(category.copy(name = category.name.trim()))
    }
    suspend fun settings(prefs: Preferences) = mutex.withLock {
        require(prefs.startHour in 0..21 && prefs.endHour in (prefs.startHour + 2)..24 && (prefs.endHour-prefs.startHour)%2==0) { "请选择至少两小时、间隔为偶数小时的白天窗口" }
        dao.save(prefs); if (alarms) Alarms.scheduleReview(app)
    }
    suspend fun deleteEntry(id: String) = mutex.withLock { dao.deleteEntry(id) }
    suspend fun restore(data: BackupData) = mutex.withLock {
        db.withTransaction {
            check(dao.active() == null) { "请先结束当前计时，再恢复备份" }
            dao.clearEntries(); dao.clearTodos(); dao.clearCategories()
            data.categories.forEach { dao.save(it) }
            data.todos.forEach { dao.save(it) }
            data.entries.forEach { dao.save(it) }
            dao.save(data.prefs)
        }
        if (alarms) Alarms.rebuild(app)
    }
}
