package com.hischedule.app

import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseOrigin
import com.hischedule.app.domain.planCourseMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 导课对账：手动课永不删、教务撤课才删、同课就地更新。 */
class CourseMergeTest {

    private fun course(
        id: Long,
        name: String = "计算机网络",
        day: Int = 1,
        start: Int = 1,
        end: Int = 2,
        weeks: String = "1-16周",
        location: String = "明德楼A101",
        teacher: String = "郑老师",
        origin: CourseOrigin = CourseOrigin.JW,
        note: String = "",
        color: Int = 0xFFBBDEFB.toInt(),
    ) = Course(
        id = id,
        semesterId = "s",
        name = name,
        teacher = teacher,
        location = location,
        weeksExpr = weeks,
        dayOfWeek = day,
        startPeriod = start,
        endPeriod = end,
        note = note,
        colorArgb = color,
        origin = origin,
    )

    @Test
    fun `手动课不在教务返回里也保留`() {
        val manual = course(id = 1, name = "重修：高数", origin = CourseOrigin.MANUAL)
        val jw = course(id = 2, name = "数据结构")
        val plan = planCourseMerge(
            existing = listOf(manual, jw),
            incoming = listOf(course(id = 2, name = "数据结构")),
        )
        assertTrue("手动课不能被删", plan.deletes.isEmpty())
        assertTrue(plan.unchanged)
    }

    @Test
    fun `教务撤掉的课会被移除`() {
        val gone = course(id = 3, name = "已停开的选修")
        val plan = planCourseMerge(
            existing = listOf(gone),
            incoming = listOf(course(id = 0, name = "数据结构")),
        )
        assertEquals(listOf(3L), plan.deletes.map { it.id })
        assertEquals(1, plan.added)
    }

    @Test
    fun `同一门课就地更新，保留 id 颜色与备注`() {
        val local = course(
            id = 7,
            location = "旧教室",
            note = "带计算器",
            color = 0xFF123456.toInt(),
            origin = CourseOrigin.MANUAL,
        )
        val plan = planCourseMerge(
            existing = listOf(local),
            incoming = listOf(course(id = 0, location = "明德楼B203")),
        )
        assertEquals(1, plan.updated)
        assertEquals(0, plan.added)
        assertEquals(0, plan.removed)
        val updated = plan.updates.single()
        assertEquals(7L, updated.id)
        assertEquals("明德楼B203", updated.location)
        assertEquals("带计算器", updated.note)
        assertEquals(0xFF123456.toInt(), updated.colorArgb)
        // 手动加过、又被教务返回的同门课，仍然算手动，永远不会被自动删。
        assertEquals(CourseOrigin.MANUAL, updated.origin)
    }

    @Test
    fun `教务字段为空时不覆盖已有值`() {
        val local = course(id = 9, location = "明德楼A101", teacher = "郑老师")
        val plan = planCourseMerge(
            existing = listOf(local),
            incoming = listOf(course(id = 0, location = "", teacher = "")),
        )
        assertTrue("没有变化就不该产生更新", plan.unchanged)
    }

    @Test
    fun `教务重复返回同一格时只插一条`() {
        val plan = planCourseMerge(
            existing = emptyList(),
            incoming = listOf(course(id = 0), course(id = 0)),
        )
        assertEquals(1, plan.added)
        assertFalse(plan.deletes.isNotEmpty())
    }

    @Test
    fun `单周双周是同一门课的两段，多出一段算更新`() {
        val plan = planCourseMerge(
            existing = listOf(course(id = 1, weeks = "1-15周(单)")),
            incoming = listOf(
                course(id = 0, weeks = "1-15周(单)"),
                course(id = 0, weeks = "2-16周(双)"),
            ),
        )
        assertEquals("同一门课多排了一段，不算新增课程", 0, plan.added)
        assertEquals(1, plan.updated)
        assertEquals(0, plan.removed)
        assertEquals(1, plan.inserts.size)
    }

    @Test
    fun `本地改过周次后重新导入，按教务最新值写回`() {
        val plan = planCourseMerge(
            existing = listOf(course(id = 11, weeks = "1-8周")),
            incoming = listOf(course(id = 0, weeks = "1-16周")),
        )
        assertEquals(0, plan.added)
        assertEquals(0, plan.removed)
        assertEquals(1, plan.updated)
        val updated = plan.updates.single()
        assertEquals(11L, updated.id)
        assertEquals("1-16周", updated.weeksExpr)
    }

    @Test
    fun `课程换时间只算更新，不算删旧加新`() {
        val plan = planCourseMerge(
            existing = listOf(course(id = 12, day = 3, start = 1, end = 2)),
            incoming = listOf(course(id = 0, day = 5, start = 3, end = 4)),
        )
        assertEquals(0, plan.added)
        assertEquals(0, plan.removed)
        assertEquals(1, plan.updated)
        val updated = plan.updates.single()
        assertEquals(12L, updated.id)
        assertEquals(5, updated.dayOfWeek)
        assertEquals(3, updated.startPeriod)
    }

    @Test
    fun `本地改周次后教务仍能刷新老师与地点`() {
        val edited = course(id = 11, weeks = "1-8周", teacher = "旧老师", location = "旧教室")
        val plan = planCourseMerge(
            existing = listOf(edited),
            incoming = listOf(course(id = 0, weeks = "1-16周", teacher = "新老师", location = "新教室")),
        )
        val updated = plan.updates.single()
        assertEquals(11L, updated.id)
        assertEquals("新老师", updated.teacher)
        assertEquals("新教室", updated.location)
        assertEquals("1-16周", updated.weeksExpr)
    }
}
