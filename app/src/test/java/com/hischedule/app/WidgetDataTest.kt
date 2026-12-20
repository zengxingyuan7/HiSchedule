package com.hischedule.app

import com.hischedule.app.domain.Course
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.widget.WidgetTermState
import com.hischedule.app.ui.widget.buildState
import com.hischedule.app.ui.widget.termStateOn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 挂件的学期窗口判断。
 *
 * 重点防两个回归：
 * 1. startDate == null（导课没拿到校历）不能被当成「学期外」——今日页照常列课，挂件也要列；
 * 2. startDate 已知、但今天在开学前 / 学期后时，不能因为 currentTeachingWeek 为 null
 *    就绕过周过滤，继续列出当天所有课。
 */
class WidgetDataTest {

    private fun semester(start: String?, weeks: Int = 20) = Semester(
        id = "s",
        name = "2026-2027 第1学期",
        startDate = start?.let(LocalDate::parse),
        totalWeeks = weeks,
    )

    private val periodTimes = listOf(
        PeriodTime(period = 1, start = LocalTime.of(8, 0), end = LocalTime.of(8, 45)),
        PeriodTime(period = 2, start = LocalTime.of(8, 55), end = LocalTime.of(9, 40)),
    )

    private fun course(day: Int = 3, start: Int = 1, end: Int = 2) = Course(
        semesterId = "s",
        name = "高等数学",
        weeksExpr = "1-20周",
        dayOfWeek = day,
        startPeriod = start,
        endPeriod = end,
    )

    @Test
    fun `unknown start date is not treated as outside term`() {
        assertEquals(
            WidgetTermState.UNKNOWN,
            semester(null).termStateOn(LocalDate.of(2026, 9, 2)),
        )
    }

    @Test
    fun `term window follows the first monday and total weeks`() {
        val sem = semester("2026-09-01") // 周二；第 1 周从 09-07 周一算
        assertEquals(WidgetTermState.BEFORE, sem.termStateOn(LocalDate.of(2026, 9, 2)))
        assertEquals(WidgetTermState.DURING, sem.termStateOn(LocalDate.of(2026, 9, 7)))
        // 第 20 周的周日仍在学期内
        assertEquals(WidgetTermState.DURING, sem.termStateOn(LocalDate.of(2027, 1, 24)))
        assertEquals(WidgetTermState.AFTER, sem.termStateOn(LocalDate.of(2027, 1, 25)))
    }

    @Test
    fun `no start date keeps listing today's courses like the today page`() {
        val state = buildState(
            semester = semester(null),
            courses = listOf(course()),
            periodTimes = periodTimes,
            now = LocalDateTime.of(2026, 9, 2, 7, 30),
        )
        assertEquals(1, state.slots.size)
        assertNull(state.emptyText)
        assertTrue(state.header.contains("9.2"))
    }

    @Test
    fun `before term shows no courses and says not started`() {
        val state = buildState(
            semester = semester("2026-09-01"),
            courses = listOf(course()),
            periodTimes = periodTimes,
            now = LocalDateTime.of(2026, 9, 2, 7, 30),
        )
        assertTrue(state.slots.isEmpty())
        assertEquals("学期还没开始", state.emptyText)
    }

    @Test
    fun `after term shows no courses and says ended`() {
        val state = buildState(
            semester = semester("2026-09-01"),
            courses = listOf(course(day = 1)),
            periodTimes = periodTimes,
            now = LocalDateTime.of(2027, 2, 1, 7, 30),
        )
        assertTrue(state.slots.isEmpty())
        assertEquals("学期已结束", state.emptyText)
    }

    @Test
    fun `during term keeps the usual empty states`() {
        val allDone = buildState(
            semester = semester("2026-09-01"),
            courses = listOf(course()),
            periodTimes = periodTimes,
            now = LocalDateTime.of(2026, 9, 9, 10, 0),
        )
        assertEquals("今天的课都上完啦", allDone.emptyText)

        val noCourseTable = buildState(
            semester = semester("2026-09-01"),
            courses = emptyList(),
            periodTimes = periodTimes,
            now = LocalDateTime.of(2026, 9, 9, 7, 30),
        )
        assertEquals("这张课表还没有课程", noCourseTable.emptyText)
    }
}
