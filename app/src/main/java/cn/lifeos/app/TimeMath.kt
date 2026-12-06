package cn.lifeos.app

import java.time.*

data class Span(val start: Long, val end: Long) {
    val duration: Long get() = (end - start).coerceAtLeast(0)
}
object TimeMath {
    fun overlap(a: Span, b: Span) = a.start < b.end && b.start < a.end
    fun clip(span: Span, window: Span): Span? {
        val start = maxOf(span.start, window.start)
        val end = minOf(span.end, window.end)
        return if (end > start) Span(start, end) else null
    }
    fun gaps(window: Span, records: List<Span>): List<Span> {
        var cursor = window.start
        val result = mutableListOf<Span>()
        records.mapNotNull { clip(it, window) }.sortedBy { it.start }.forEach {
            if (it.start > cursor) result.add(Span(cursor, it.start))
            cursor = maxOf(cursor, it.end)
        }
        if (cursor < window.end) result.add(Span(cursor, window.end))
        return result
    }
    fun day(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()) = Span(
        date.atStartOfDay(zone).toInstant().toEpochMilli(),
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    )
    fun elapsed(anchorWall: Long, anchorElapsed: Long, nowElapsed: Long, boot: Int, currentBoot: Int): Long? =
        if (boot == currentBoot && nowElapsed >= anchorElapsed) anchorWall + nowElapsed - anchorElapsed else null

    fun nextReview(now: ZonedDateTime, start: Int, end: Int): ZonedDateTime {
        require(start in 0..21 && end in (start + 2)..24)
        val candidates = (0..1).flatMap { offset ->
            generateSequence(start + 2) { it + 2 }.takeWhile { it <= end }.map { hour ->
                now.toLocalDate().plusDays(offset.toLong()).atStartOfDay(now.zone).plusHours(hour.toLong())
            }.toList()
        }
        return candidates.first { it.isAfter(now) }
    }
}
