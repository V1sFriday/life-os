package cn.lifeos.app

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

data class BackupData(val categories: List<Category>, val todos: List<Todo>, val entries: List<Entry>, val prefs: Preferences)
object Backup {
    private fun JSONObject.nullString(key: String) = if (isNull(key)) null else getString(key)
    private fun JSONObject.nullLong(key: String) = if (isNull(key)) null else getLong(key)
    private fun <T> JSONArray.mapObjects(block: (JSONObject) -> T): List<T> = (0 until length()).map { block(getJSONObject(it)) }
    private fun array(values: List<JSONObject>) = JSONArray().apply { values.forEach { put(it) } }
    suspend fun export(repo: Repository): String = repo.db.withTransaction {
        check(repo.dao.active() == null) { "请先结束当前计时，再导出完整备份" }
        val p = repo.dao.prefs() ?: Preferences()
        JSONObject().put("format", "life-os").put("version",1).put("exportedAt",System.currentTimeMillis())
            .put("preferences",JSONObject().put("start",p.startHour).put("end",p.endHour).put("reminders",p.reminders))
            .put("categories",array(repo.dao.allCategories().map {
                JSONObject().put("id",it.id).put("name",it.name).put("color",it.color).put("archived",it.archived)
            }))
            .put("todos",array(repo.dao.allTodos().map {
                JSONObject().put("id",it.id).put("title",it.title).put("category",it.categoryId).put("quadrant",it.quadrant)
                    .put("plannedAt",it.plannedAt ?: JSONObject.NULL).put("minutes",it.plannedMinutes)
                    .put("note",it.note).put("done",it.done).put("remind",it.remind)
            }))
            .put("entries",array(repo.dao.allEntries().map {
                JSONObject().put("id",it.id).put("title",it.title).put("category",it.categoryId)
                    .put("todo",it.todoId ?: JSONObject.NULL).put("quadrant",it.quadrant ?: JSONObject.NULL)
                    .put("mode",it.mode).put("target",it.targetMillis).put("note",it.note)
                    .put("spans",JSONArray(SpanConverter().encode(it.spans)))
            })).toString(2)
    }
    fun parse(json: String): BackupData {
        val root = JSONObject(json)
        require(root.getString("format") == "life-os" && root.getInt("version") == 1) { "备份格式或版本不支持" }
        val cats = root.getJSONArray("categories").mapObjects { Category(it.getString("id"),it.getString("name"),it.getLong("color"),it.getBoolean("archived")) }
        val todos = root.getJSONArray("todos").mapObjects { Todo(it.getString("id"),it.getString("title"),it.getString("category"),it.getInt("quadrant"),it.nullLong("plannedAt"),it.getInt("minutes"),it.getString("note"),it.getBoolean("done"),it.getBoolean("remind")) }
        val entries = root.getJSONArray("entries").mapObjects { Entry(it.getString("id"),it.getString("title"),it.getString("category"),it.nullString("todo"),it.nullLong("quadrant")?.toInt(),it.getString("mode"),it.getLong("target"),SpanConverter().decode(it.getJSONArray("spans").toString()),it.getString("note")) }
        val p = root.getJSONObject("preferences").let { Preferences(startHour=it.getInt("start"),endHour=it.getInt("end"),reminders=it.getBoolean("reminders")) }
        require(cats.isNotEmpty() && cats.any { !it.archived } && cats.all { it.id.isNotBlank() && it.name.isNotBlank() }) { "分类数据不完整" }
        require(cats.map { it.id }.distinct().size == cats.size && todos.map { it.id }.distinct().size == todos.size && entries.map { it.id }.distinct().size == entries.size) { "备份含重复编号" }
        val ids = cats.map { it.id }.toSet()
        require(todos.all { it.id.isNotBlank() && it.title.isNotBlank() && it.categoryId in ids && it.quadrant in 0..3 && it.plannedMinutes in 0..1440 }) { "待办数据无效" }
        require(entries.all { it.id.isNotBlank() && it.title.isNotBlank() && it.categoryId in ids && it.mode in listOf("manual","free","countdown") && it.targetMillis >= 0 && (it.quadrant == null || it.quadrant in 0..3) && it.spans.isNotEmpty() }) { "时间记录无效" }
        val spans = entries.flatMap { it.spans }.sortedBy { it.start }
        require(spans.all { it.start >= 0 && it.end > it.start && it.end <= System.currentTimeMillis()+1000 }) { "备份包含无效时间" }
        require(spans.zipWithNext().none { TimeMath.overlap(it.first,it.second) }) { "备份内的时间记录重叠" }
        require(p.startHour in 0..21 && p.endHour in (p.startHour+2)..24 && (p.endHour-p.startHour)%2==0) { "回顾时间窗口无效" }
        return BackupData(cats,todos,entries,p)
    }
}
