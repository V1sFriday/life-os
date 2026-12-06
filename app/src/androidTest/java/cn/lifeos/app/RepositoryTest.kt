package cn.lifeos.app

import android.app.Application
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.room.Room
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private lateinit var db: LifeDatabase
    private lateinit var repo: Repository
    private lateinit var app: Application
    private val name="test-${UUID.randomUUID()}.db"
    @Before fun setup() = runBlocking {
        app=ApplicationProvider.getApplicationContext()
        db=LifeDatabase.openTest(app,name)
        repo=Repository(app,db,false)
        repo.initialize()
    }
    @After fun cleanup() { db.close();app.deleteDatabase(name) }
    private fun entry(id: String="one",start: Long=System.currentTimeMillis()-7200000,end: Long=start+600000) = Entry(id,"阅读","category-0",mode="manual",spans=listOf(Span(start,end)))
    private suspend fun fails(block: suspend () -> Unit) {
        var failed=false
        try {block()} catch(_: IllegalArgumentException){failed=true} catch(_: IllegalStateException){failed=true}
        assertTrue("operation must reject invalid state",failed)
    }
    @Test fun freshInstallUsesGeneralCategoriesWithoutSampleRecords() = runBlocking {
        assertEquals(listOf("学习提升","工作事务","通勤出行","运动健康","日常生活","休息娱乐","其他"),repo.dao.allCategories().map {it.name})
        assertTrue(repo.dao.allCategories().all {!it.archived})
        assertTrue(repo.dao.allEntries().isEmpty())
        assertTrue(repo.dao.allTodos().isEmpty())
        assertNull(repo.dao.active())
    }
    @Test fun reopeningPreservesLegacyCustomAndArchivedCategoriesAndTheirData() = runBlocking {
        val categories=listOf(Category("category-1","科研",0xff86aaa0),
            Category("category-2","创业项目",0xffb7adc5,true),Category("my-category","手作",0xff778899))
        val todo=Todo("legacy-todo","阅读计划","category-1",1,plannedMinutes=30,note="保留备注")
        val record=entry().copy(categoryId="category-1",todoId=todo.id,note="保留历史")
        val prefs=Preferences(startHour=10,endHour=20,reminders=false)
        repo.restore(BackupData(categories,listOf(todo),listOf(record),prefs))
        repo.start("未结束的专注","my-category",null,0)
        val timer=repo.dao.active()
        db.close()
        db=LifeDatabase.openTest(app,name)
        repo=Repository(app,db,false)
        repeat(2) {repo.initialize()}
        assertEquals(categories.sortedBy {it.id},repo.dao.allCategories().sortedBy {it.id})
        assertEquals(listOf(todo),repo.dao.allTodos())
        assertEquals(listOf(record),repo.dao.allEntries())
        assertEquals(prefs,repo.dao.prefs())
        assertEquals(timer,repo.dao.active())
        assertTrue(repo.needsRecovery(repo.dao.active()!!))
    }
    @Test fun manualOverlapAndAdjacency() = runBlocking {
        val a=entry()
        repo.saveEntry(a)
        fails {repo.saveEntry(a.copy(id="two"))}
        repo.saveEntry(entry("adjacent",a.spans.last().end,a.spans.last().end+60000))
        assertEquals(2,repo.dao.allEntries().size)
    }
    @Test fun recordsSurviveDatabaseReopen() = runBlocking {
        repo.saveEntry(entry())
        db.close()
        db=LifeDatabase.openTest(app,name)
        repo=Repository(app,db,false)
        assertEquals("阅读",repo.dao.allEntries().single().title)
        assertEquals(7,repo.dao.allCategories().size)
    }
    @Test fun concurrentStartAllowsExactlyOneTimer() = runBlocking {
        val results=(0..1).map {async(Dispatchers.IO){runCatching {repo.start("专注","category-0",null,0)}.isSuccess}}.awaitAll()
        assertEquals(1,results.count {it})
        assertNotNull(repo.dao.active())
    }
    @Test fun pauseResumeExcludesBreak() = runBlocking {
        repo.start("学习","category-0",null,0)
        val wall=System.currentTimeMillis()
        val elapsed=SystemClock.elapsedRealtime()
        repo.dao.save(repo.dao.active()!!.copy(runningWall=wall-600000,runningElapsed=elapsed-600000,checkpoint=wall-600000))
        repo.pause()
        val duration=repo.dao.active()!!.spans.sumOf {it.duration}
        assertTrue(duration in 600000..605000)
        repo.resume()
        val timer=repo.dao.active()!!
        assertTrue(timer.runningWall!!>=wall)
        repo.finish()
        assertTrue(repo.dao.allEntries().single().duration in 600000..610000)
    }
    @Test fun recoveryExcludesUnconfirmedHour() = runBlocking {
        repo.start("科研","category-1",null,0)
        val now=System.currentTimeMillis()
        repo.dao.save(repo.dao.active()!!.copy(runningWall=now-3600000,checkpoint=now-3000000,owner="dead-process"))
        assertTrue(repo.needsRecovery(repo.dao.active()!!))
        fails {repo.finish()}
        repo.finish(confirmedEnd=now-3000000)
        assertEquals(600000L,repo.dao.allEntries().single().duration)
    }
    @Test fun countdownCapsDelayedAlarm() = runBlocking {
        repo.start("倒计时","category-0",null,1)
        val t=repo.dao.active()!!
        repo.dao.save(t.copy(runningWall=System.currentTimeMillis()-600000,runningElapsed=SystemClock.elapsedRealtime()-600000))
        repo.finish(automatic=true)
        assertEquals(60000L,repo.dao.allEntries().single().duration)
    }
    @Test fun duplicateFinishDoesNotDuplicateEntry() = runBlocking {
        repo.start("一次","category-0",null,0)
        delay(50)
        (0..1).map {async {repo.finish()}}.awaitAll()
        assertEquals(1,repo.dao.allEntries().size)
        assertNull(repo.dao.active())
    }
    @Test fun backupRoundTripAndMalformedData() = runBlocking {
        repo.saveEntry(entry())
        repo.saveTodo(Todo("todo","报告","category-1",0,plannedMinutes=45))
        repo.settings(Preferences(startHour=10,endHour=20,reminders=false))
        val json=Backup.export(repo)
        val backup=Backup.parse(json)
        repo.deleteEntry("one")
        repo.restore(backup)
        assertEquals(1,repo.dao.allEntries().size)
        assertEquals(45,repo.dao.allTodos().single().plannedMinutes)
        assertEquals(10,repo.dao.prefs()!!.startHour)
        fails {Backup.parse(json.replace("life-os","wrong"))}
        assertEquals(1,repo.dao.allEntries().size)
    }
    @Test fun importWithOverlapRejectedBeforeWriting() = runBlocking {
        repo.saveEntry(entry())
        val root=org.json.JSONObject(Backup.export(repo))
        val rows=root.getJSONArray("entries")
        rows.put(org.json.JSONObject(rows.getJSONObject(0).toString()).put("id","duplicate-time"))
        fails {Backup.parse(root.toString())}
        assertEquals(1,repo.dao.allEntries().size)
    }
    @Test fun completingTodoNeverInventsTime() = runBlocking {
        repo.saveTodo(Todo("one","早餐","category-4",2,done=true))
        assertTrue(repo.dao.allTodos().single().done)
        assertTrue(repo.dao.allEntries().isEmpty())
    }
}
private fun LifeDatabase.Companion.openTest(app: Application,name: String): LifeDatabase = Room.databaseBuilder(app,LifeDatabase::class.java,name).build()
