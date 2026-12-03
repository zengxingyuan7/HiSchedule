package com.hischedule.app

import com.hischedule.app.domain.Course
import com.hischedule.app.ui.components.sortCoursesForDetail
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseDetailSortTest {

    private fun course(
        id: Long,
        weeks: String,
        start: Int,
        end: Int = start,
    ) = Course(
        id = id,
        semesterId = "s1",
        name = "课程$id",
        weeksExpr = weeks,
        dayOfWeek = 3,
        startPeriod = start,
        endPeriod = end,
    )

    @Test
    fun `周次早的卡片排前面`() {
        val list = listOf(
            course(1, "13-14,16周", 1),
            course(2, "2-4周", 5),
            course(3, "1-16周", 9),
        )
        val sorted = sortCoursesForDetail(list, 20)
        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
    }

    @Test
    fun `周次相同按起始节次先后`() {
        val list = listOf(
            course(1, "2-4周", 5),
            course(2, "2-4,10周", 1),
            course(3, "2-4周", 3),
        )
        val sorted = sortCoursesForDetail(list, 20)
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.id })
    }

    @Test
    fun `周次和节次都相同按结束节次先后`() {
        val list = listOf(
            course(1, "3周", 5, 6),
            course(2, "3周", 5, 8),
        )
        val sorted = sortCoursesForDetail(list, 20)
        assertEquals(listOf(1L, 2L), sorted.map { it.id })
    }

    @Test
    fun `没写周次的按兜底全周算排最前`() {
        val list = listOf(
            course(1, "2-4周", 1),
            course(2, "", 9),
        )
        val sorted = sortCoursesForDetail(list, 20)
        assertEquals(listOf(2L, 1L), sorted.map { it.id })
    }
}
