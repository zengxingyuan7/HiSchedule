package com.hischedule.app

import com.hischedule.app.domain.Course
import com.hischedule.app.domain.findCourseConflicts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseConflictTest {

    private fun course(
        id: Long,
        day: Int,
        start: Int,
        end: Int,
        weeks: String = "1-20周",
    ) = Course(
        id = id,
        semesterId = "s1",
        name = "课程$id",
        weeksExpr = weeks,
        dayOfWeek = day,
        startPeriod = start,
        endPeriod = end,
    )

    @Test
    fun `同日同节同周次判定为冲突`() {
        val existing = listOf(course(1, day = 1, start = 1, end = 2, weeks = "1-16周"))
        val hits = findCourseConflicts(existing, 1, 2, 3, setOf(1, 2, 3), 20)
        assertEquals(1, hits.size)
        assertEquals(setOf(1, 2, 3), hits.first().weeks)
    }

    @Test
    fun `不同星期不算冲突`() {
        val existing = listOf(course(1, day = 2, start = 1, end = 2))
        assertTrue(findCourseConflicts(existing, 1, 1, 2, setOf(1), 20).isEmpty())
    }

    @Test
    fun `节次完全错开不算冲突`() {
        val existing = listOf(course(1, day = 1, start = 5, end = 6))
        assertTrue(findCourseConflicts(existing, 1, 1, 4, setOf(1), 20).isEmpty())
        // 边界相接（第 4 节结束、第 5 节开始）也不算重叠。
        assertTrue(findCourseConflicts(existing, 1, 1, 4, setOf(1), 20).isEmpty())
    }

    @Test
    fun `周次没有交集不算冲突`() {
        val existing = listOf(course(1, day = 1, start = 1, end = 2, weeks = "1-8周"))
        assertTrue(findCourseConflicts(existing, 1, 1, 2, setOf(9, 10), 20).isEmpty())
        // 有交集时把交集原样带回来，界面上才能说「第 5-8 周撞了」。
        val hits = findCourseConflicts(existing, 1, 1, 2, setOf(5, 6, 7, 8, 9), 20)
        assertEquals(setOf(5, 6, 7, 8), hits.first().weeks)
    }

    @Test
    fun `修改自己时不和自己冲突`() {
        val existing = listOf(course(7, day = 1, start = 1, end = 2))
        assertTrue(findCourseConflicts(existing, 1, 1, 2, setOf(1), 20, excludeId = 7).isEmpty())
        assertEquals(1, findCourseConflicts(existing, 1, 1, 2, setOf(1), 20, excludeId = 8).size)
    }

    @Test
    fun `节次反着选也能正确判定`() {
        val existing = listOf(course(1, day = 3, start = 3, end = 4))
        // 第 4 节到第 2 节，收敛后是 2-4，与 3-4 相交。
        assertEquals(1, findCourseConflicts(existing, 3, 4, 2, setOf(1), 20).size)
    }
}
