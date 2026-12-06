package cn.lifeos.app

data class CategoryShare(val category: Category, val duration: Long, val fraction: Double)

fun dayEntries(entries: List<Entry>, window: Span): List<Entry> = entries.filter { entry ->
    entry.spans.any { TimeMath.clip(it, window) != null }
}

fun amount(entry: Entry, window: Span): Long = entry.spans.sumOf { TimeMath.clip(it, window)?.duration ?: 0 }

private val focusCategoryNames = setOf("学习", "学习提升", "科研", "创业项目")

fun isFocusEntry(entry: Entry, categories: List<Category>): Boolean =
    entry.mode != "manual" || categories.any { it.id == entry.categoryId && it.name.trim() in focusCategoryNames }

fun focusEntries(categories: List<Category>, entries: List<Entry>): List<Entry> =
    entries.filter { isFocusEntry(it, categories) }

fun focusDuration(categories: List<Category>, entries: List<Entry>, window: Span): Long =
    focusEntries(categories, entries).sumOf { amount(it, window) }

fun categoryShares(categories: List<Category>, entries: List<Entry>, window: Span): List<CategoryShare> {
    val durations = entries.groupBy { it.categoryId }.mapValues { (_, records) -> records.sumOf { amount(it, window) } }
    val total = durations.values.sum()
    if (total == 0L) return emptyList()
    return categories.mapNotNull { category ->
        val duration = durations[category.id] ?: 0
        if (duration > 0) CategoryShare(category, duration, duration.toDouble() / total) else null
    }
}
