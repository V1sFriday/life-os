package cn.lifeos.app

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import java.time.*
import kotlinx.coroutines.launch

object Alarms {
    private fun pending(context: Context, action: String, code: Int, extra: String? = null): PendingIntent =
        PendingIntent.getBroadcast(context, code, Intent(context, ReminderReceiver::class.java).setAction(action).putExtra("todo", extra),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun exact(context: Context): Boolean = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    private fun set(context: Context, time: Long, action: String, code: Int, extra: String? = null) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context, action, code, extra)
        if (exact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
    }
    suspend fun rebuild(context: Context) {
        scheduleReview(context); scheduleTodos(context); scheduleTimer(context)
    }
    suspend fun scheduleReview(context: Context) {
        val repo = (context.applicationContext as LifeApp).repository
        val prefs = repo.dao.prefs() ?: Preferences()
        context.getSystemService(AlarmManager::class.java).cancel(pending(context,"review",10))
        if (prefs.reminders) set(context,TimeMath.nextReview(ZonedDateTime.now(),prefs.startHour,prefs.endHour).toInstant().toEpochMilli(),"review",10)
    }
    suspend fun scheduleTimer(context: Context) {
        val repo = (context.applicationContext as LifeApp).repository
        context.getSystemService(AlarmManager::class.java).cancel(pending(context,"timer",11))
        val timer = repo.dao.active() ?: return
        if (timer.targetMillis > 0 && timer.runningWall != null && timer.boot == repo.boot()) {
            val remaining = (timer.targetMillis-repo.liveSpans(timer.copy(owner=repo.processId)).sumOf { it.duration }).coerceAtLeast(1)
            set(context,System.currentTimeMillis()+remaining,"timer",11)
        }
    }
    suspend fun scheduleTodos(context: Context) {
        val dao = (context.applicationContext as LifeApp).repository.dao
        context.getSystemService(AlarmManager::class.java).cancel(pending(context,"todo",12))
        val next = dao.allTodos().filter { it.remind && !it.done && (it.plannedAt ?: 0) > System.currentTimeMillis() }.minByOrNull { it.plannedAt!! }
        if (next != null) set(context,next.plannedAt!!,"todo",12,next.id)
    }
    fun notify(context: Context, id: Int, title: String, content: String, page: Int = 0, todoId: String? = null) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("life", "日程与时间回顾", NotificationManager.IMPORTANCE_DEFAULT))
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(context,id,Intent(context,MainActivity::class.java).putExtra("page",page).putExtra("todo",todoId),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(context,"life").setSmallIcon(R.drawable.ic_life).setContentTitle(title).setContentText(content)
            .setStyle(Notification.BigTextStyle().bigText(content)).setAutoCancel(true).setContentIntent(open)
            .addAction(Notification.Action.Builder(null,if (todoId != null) "查看并开始" else "打开记录",open).build())
        if (id == 100) builder.addAction(Notification.Action.Builder(null,"稍后 15 分钟",pending(context,"snooze",13)).build())
        manager.notify(id,builder.build())
    }
}
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        val app = context.applicationContext as LifeApp
        app.scope.launch {
            try {
                val repo = app.repository
                when (intent.action) {
                    "timer" -> {
                        val t = repo.dao.active()
                        if (t != null && t.targetMillis > 0 && t.runningWall != null && t.boot == repo.boot()) {
                            if (repo.liveSpans(t.copy(owner=repo.processId)).sumOf { it.duration } >= t.targetMillis) {
                                repo.finish(automatic=true)
                                Alarms.notify(context,101,"专注时间已到", "「${t.title}」已按目标时长保存。",2)
                            } else Alarms.scheduleTimer(context)
                        }
                    }
                    "todo" -> {
                        val t = repo.dao.allTodos().find { it.id == intent.getStringExtra("todo") }
                        if (t != null && !t.done && t.remind) Alarms.notify(context,102,"日程提醒", t.title,1,t.id)
                        Alarms.scheduleTodos(context)
                    }
                    "snooze" -> {
                        context.getSystemService(NotificationManager::class.java).cancel(100)
                        val pi = PendingIntent.getBroadcast(context,14,Intent(context,ReminderReceiver::class.java).setAction("review-later"),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,System.currentTimeMillis()+900000,pi)
                    }
                    else -> {
                        val prefs = repo.dao.prefs() ?: Preferences()
                        val now = ZonedDateTime.now()
                        val start = now.toLocalDate().atStartOfDay(now.zone).plusHours(prefs.startHour.toLong()).toInstant().toEpochMilli()
                        val end = minOf(System.currentTimeMillis(),now.toLocalDate().atStartOfDay(now.zone).plusHours(prefs.endHour.toLong()).toInstant().toEpochMilli())
                        val gaps = TimeMath.gaps(Span(start,end),repo.dao.allEntries().flatMap { it.spans })
                        val running = repo.dao.active()?.runningWall != null
                        if (prefs.reminders && end > start && gaps.sumOf { it.duration } >= 60000 && !running) {
                            Alarms.notify(context,100,"回顾一下时间", "今天还有 ${gaps.sumOf { it.duration }/60000} 分钟待补记。已保存的专注会自动合并。")
                        }
                        Alarms.scheduleReview(context)
                    }
                }
            } catch (_: Exception) {
                Alarms.notify(context,103,"计时需要确认","打开 LIFE OS 检查上一次计时。",2)
            } finally { result.finish() }
        }
    }
}
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_MY_PACKAGE_REPLACED,AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)) return
        val result = goAsync()
        val app = context.applicationContext as LifeApp
        app.scope.launch { try { Alarms.rebuild(context) } finally { result.finish() } }
    }
}
