package com.hischedule.app

import com.hischedule.app.domain.Course
import com.hischedule.app.ui.week.expandSameSlotRows
import com.hischedule.app.ui.week.mergeSameNameBlocks
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 课表「同名课合并」与「点开详情卡取哪几行」的规则。
 *
 * 2026-12-19 用户报：手动建了两条同名课（周六 5-6 节 第 7 周、周六 6-8 节 第 8 周），
 * 点 5-6 节的块，详情卡把 6-8 节那条（别的周）也列了出来。
 *
 * 原因：两处都按「节次相交」合并同名课。相交 ≠ 同一段：单周 / 双周两条的起止节次完全一样，
 * 才该并成一段；只是压到同一格的两段课必须分开。
 */
class WeekSlotMergeTest {

    private fun course(
        id: Long,
        name: String,
        weeks: String,
        day: Int = 6,
        start: Int,
        end: Int,
    ) = Course(
        id = id,
        semesterId = "s1",
        name = name,
        weeksExpr = weeks,
        dayOfWeek = day,
        startPeriod = start,
        endPeriod = end,
    )

    @Test
    fun `单双周两条同节次并成一块`() {
        val odd = course(1, "高等数学", "7周", start = 5, end = 6)
        val even = course(2, "高等数学", "8周", start = 5, end = 6)

        val groups = mergeSameNameBlocks(listOf(odd, even))

        assertEquals(1, groups.size)
        assertEquals(listOf(1L, 2L), groups.single().map { it.id })
    }

    @Test
    fun `同名但只相交一节的时段不合并`() {
        val first = course(136, "2", "7周", start = 5, end = 6)
        val second = course(139, "2", "8周", start = 6, end = 8)

        val groups = mergeSameNameBlocks(listOf(first, second))

        assertEquals(2, groups.size)
        assertEquals(listOf(136L), groups[0].map { it.id })
        assertEquals(listOf(139L), groups[1].map { it.id })
    }

    @Test
    fun `点 5-6 节的块只带同一时段的行`() {
        val first = course(136, "2", "7周", start = 5, end = 6)
        val second = course(139, "2", "8周", start = 6, end = 8)

        val expanded = expandSameSlotRows(
            stack = listOf(first),
            semesterCourses = listOf(first, second),
            totalWeeks = 20,
        )

        assertEquals(listOf(136L), expanded.map { it.id })
    }

    @Test
    fun `点开的块仍会并入同节次的单双周另一条`() {
        val odd = course(1, "高等数学", "7周", start = 5, end = 6)
        val even = course(2, "高等数学", "8周", start = 5, end = 6)
        val other = course(3, "数据结构", "7周", start = 5, end = 6)

        val expanded = expandSameSlotRows(
            stack = listOf(odd, other),
            semesterCourses = listOf(odd, even, other),
            totalWeeks = 20,
        )

        assertEquals(listOf(1L, 2L, 3L), expanded.map { it.id })
    }

    @Test
    fun `别的星期同一时段不会被带进来`() {
        val sat = course(1, "高等数学", "7周", day = 6, start = 5, end = 6)
        val mon = course(2, "高等数学", "7周", day = 1, start = 5, end = 6)

        val expanded = expandSameSlotRows(
            stack = listOf(sat),
            semesterCourses = listOf(sat, mon),
            totalWeeks = 20,
        )

        assertEquals(listOf(1L), expanded.map { it.id })
    }
}
