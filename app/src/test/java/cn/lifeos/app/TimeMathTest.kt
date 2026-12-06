package cn.lifeos.app
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class TimeMathTest {
    @Test fun touchingIsNotOverlap() {
        assertFalse(TimeMath.overlap(Span(0,10),Span(10,20)))
        assertTrue(TimeMath.overlap(Span(0,11),Span(10,20)))
    }
    @Test fun gapsMergeAndClip() {
        assertEquals(listOf(Span(20,30),Span(70,100)), TimeMath.gaps(Span(0,100),
            listOf(Span(-20,20),Span(30,60),Span(50,70))))
    }
    @Test fun crossMidnight() {
        val day=TimeMath.day(LocalDate.of(2026,12,2),ZoneOffset.UTC)
        assertEquals(600000L, TimeMath.clip(Span(day.start-600000,day.start+600000),day)!!.duration)
    }
    @Test fun monotonicClockAndReboot() {
        assertEquals(1500L, TimeMath.elapsed(1000,400,900,2,2))
        assertNull(TimeMath.elapsed(1000,400,900,2,3))
    }
    @Test fun sundayToMondayAndYear() {
        val now=ZonedDateTime.parse("2026-12-06T22:00:00+08:00")
        assertEquals("2026-12-07T10:00+08:00",TimeMath.nextReview(now,8,22).toString())
        assertEquals(2027,TimeMath.nextReview(ZonedDateTime.parse("2026-12-31T23:00:00+08:00"),8,22).year)
    }
    @Test fun pausesExcluded() {
        assertEquals(18*60000L,listOf(Span(0,600000),Span(900000,1380000)).sumOf { it.duration })
    }
}
