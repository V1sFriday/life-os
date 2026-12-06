package cn.lifeos.app

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

@Entity data class Category(@PrimaryKey val id: String, val name: String, val color: Long, val archived: Boolean = false)
@Entity data class Todo(
    @PrimaryKey val id: String, val title: String, val categoryId: String,
    val quadrant: Int, val plannedAt: Long? = null, val plannedMinutes: Int = 0,
    val note: String = "", val done: Boolean = false, val remind: Boolean = false
)
@Entity data class Entry(
    @PrimaryKey val id: String, val title: String, val categoryId: String,
    val todoId: String? = null, val quadrant: Int? = null,
    val mode: String, val targetMillis: Long = 0, val spans: List<Span>, val note: String = ""
) {
    val duration: Long get() = spans.sumOf { it.duration }
}
@Entity data class ActiveTimer(
    @PrimaryKey val id: Int = 1, val title: String, val categoryId: String,
    val todoId: String? = null, val quadrant: Int? = null, val targetMillis: Long,
    val spans: List<Span> = emptyList(), val runningWall: Long?, val runningElapsed: Long?,
    val checkpoint: Long, val boot: Int, val owner: String
)
@Entity data class Preferences(
    @PrimaryKey val id: Int = 1, val startHour: Int = 8, val endHour: Int = 22,
    val reminders: Boolean = true
)
class SpanConverter {
    @TypeConverter fun encode(spans: List<Span>): String = JSONArray().apply {
        spans.forEach { put(JSONObject().put("start", it.start).put("end", it.end)) }
    }.toString()
    @TypeConverter fun decode(json: String): List<Span> = JSONArray(json).let { a ->
        (0 until a.length()).map { a.getJSONObject(it).let { Span(it.getLong("start"), it.getLong("end")) } }
    }
}
@Dao interface LifeDao {
    @Query("SELECT * FROM Category ORDER BY rowid") fun categories(): Flow<List<Category>>
    @Query("SELECT * FROM Todo ORDER BY plannedAt, rowid") fun todos(): Flow<List<Todo>>
    @Query("SELECT * FROM Entry ORDER BY rowid DESC") fun entries(): Flow<List<Entry>>
    @Query("SELECT * FROM ActiveTimer WHERE id=1") fun timer(): Flow<ActiveTimer?>
    @Query("SELECT * FROM Preferences WHERE id=1") fun preferences(): Flow<Preferences?>
    @Query("SELECT * FROM Category") suspend fun allCategories(): List<Category>
    @Query("SELECT * FROM Todo") suspend fun allTodos(): List<Todo>
    @Query("SELECT * FROM Entry") suspend fun allEntries(): List<Entry>
    @Query("SELECT * FROM ActiveTimer WHERE id=1") suspend fun active(): ActiveTimer?
    @Query("SELECT * FROM Preferences WHERE id=1") suspend fun prefs(): Preferences?
    @Upsert suspend fun save(value: Category)
    @Upsert suspend fun save(value: Todo)
    @Upsert suspend fun save(value: Entry)
    @Upsert suspend fun save(value: ActiveTimer)
    @Upsert suspend fun save(value: Preferences)
    @Query("DELETE FROM Entry WHERE id=:id") suspend fun deleteEntry(id: String)
    @Query("DELETE FROM Todo WHERE id=:id") suspend fun deleteTodo(id: String)
    @Query("DELETE FROM ActiveTimer") suspend fun clearTimer()
    @Query("DELETE FROM Entry") suspend fun clearEntries()
    @Query("DELETE FROM Todo") suspend fun clearTodos()
    @Query("DELETE FROM Category") suspend fun clearCategories()
}
@Database(entities = [Category::class, Todo::class, Entry::class, ActiveTimer::class, Preferences::class], version = 1, exportSchema = true)
@TypeConverters(SpanConverter::class)
abstract class LifeDatabase : RoomDatabase() {
    abstract fun dao(): LifeDao
    companion object {
        fun open(context: Context) = Room.databaseBuilder(context, LifeDatabase::class.java, "life-os.db").build()
    }
}
