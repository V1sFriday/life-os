package cn.lifeos.app

import org.junit.Assert.*
import org.junit.Test

class StatisticsDataTest {
    private val categories = listOf(Category("a","学习",0xff8bad86),Category("b","生活",0xffceae8b))
    private fun entry(id: String,category: String,vararg spans: Span) = Entry(id,id,category,mode="manual",spans=spans.toList())

    @Test fun emptyWindowHasNoPieSlices() {
        assertTrue(categoryShares(categories,emptyList(),Span(0,100)).isEmpty())
        assertTrue(categoryShares(categories,listOf(entry("past","a",Span(0,100))),Span(100,200)).isEmpty())
    }
    @Test fun oneCategoryFillsWholePie() {
        val shares=categoryShares(categories,listOf(entry("one","a",Span(0,100))),Span(0,200))
        assertEquals(1,shares.size)
        assertEquals(1.0,shares.single().fraction,0.000001)
        assertEquals(100L,shares.single().duration)
    }
    @Test fun percentagesUseEffectiveClippedTimeAndExcludePause() {
        val entries=listOf(entry("one","a",Span(-20,20),Span(40,60)),entry("two","b",Span(60,100)))
        val shares=categoryShares(categories,entries,Span(0,80))
        assertEquals(40L,shares[0].duration)
        assertEquals(20L,shares[1].duration)
        assertEquals(1.0,shares.sumOf { it.fraction },0.000001)
        assertEquals(2.0/3,shares[0].fraction,0.000001)
    }
    @Test fun archivedCategoriesRemainInHistory() {
        val shares=categoryShares(categories.map {it.copy(archived=true)},listOf(entry("one","a",Span(10,50))),Span(0,100))
        assertEquals("学习",shares.single().category.name)
        assertEquals(40L,shares.single().duration)
    }
    @Test fun manualLearningResearchAndVentureTimeCountsAsFocus() {
        val categories=listOf(Category("study","学习",0),Category("research","科研",0),Category("venture","创业项目",0),Category("life","生活事务",0))
        val entries=listOf(entry("one","study",Span(0,10)),entry("two","research",Span(10,30)),
            entry("three","venture",Span(30,60)),entry("科研活动但分类为生活","life",Span(60,100)))
        assertEquals(60L,focusDuration(categories,entries,Span(0,100)))
    }
    @Test fun timersAndFocusCategoriesFormAUnionWithoutDoubleCounting() {
        val entries=listOf(entry("study-timer","a",Span(0,30)).copy(mode="free"),
            entry("study-manual","a",Span(30,50)),entry("life-timer","b",Span(50,70)).copy(mode="countdown"),
            entry("life-manual","b",Span(70,100)))
        assertEquals(70L,focusDuration(categories,entries,Span(0,100)))
        assertEquals(listOf("study-timer","study-manual","life-timer"),focusEntries(categories,entries).map {it.id})
        assertTrue(isFocusEntry(entries[0],categories))
        assertFalse(isFocusEntry(entries[3],categories))
    }
    @Test fun generalStudyAliasAndArchivedCategoriesCountButPresetIdsDoNot() {
        val categories=listOf(Category("custom-study"," 学习提升 ",0,archived=true),
            Category("category-1","科研",0,archived=true),Category("category-2","通勤出行",0))
        val entries=listOf(entry("new-study","custom-study",Span(0,20)),entry("old-research","category-1",Span(20,50)),
            entry("commute","category-2",Span(50,100)))
        assertEquals(50L,focusDuration(categories,entries,Span(0,100)))
        assertFalse(isFocusEntry(entry("missing-category","unknown",Span(0,10)),categories))
    }
    @Test fun focusUsesOnlyEffectiveTimeInsideEachDayOrWeekWindow() {
        val entries=listOf(entry("paused-study","a",Span(-20,20),Span(40,60)),
            entry("overnight-timer","b",Span(70,130)).copy(mode="free"))
        assertEquals(50L,focusDuration(categories,entries,Span(0,80)))
        assertEquals(50L,focusDuration(categories,entries,Span(80,160)))
        assertEquals(100L,focusDuration(categories,entries,Span(0,160)))
        assertEquals(0L,focusDuration(categories,entries,Span(160,240)))
        assertEquals(0L,focusDuration(categories,emptyList(),Span(0,160)))
    }
}
