package com.hischedule.app

import com.hischedule.app.PropertyTestSupport.forAll
import com.hischedule.app.domain.Course
import com.hischedule.app.ui.theme.assignCourseColorIndexes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [assignCourseColorIndexes] 的配色分配测试。
 *
 * 核心契约：**同一周里会同时出现在屏幕上的两门课，色号必须不同**。
 * 判别单位是「周」不是「格子」——周表七天一屏铺开，不同天的课也并排站着，
 * 只按同格子换色会让整张表变成一种颜色（2026-12-18 真机踩过）。
 *
 * 周次不相交的课（单周 / 双周 / 前八周 / 后八周）允许同色，所以反向断言只断「允许相同」。
 */
class CourseToneAssignTest {

    private val totalWeeks = 16
    private val palette = 12

    private fun course(
        id: Long,
        name: String,
        day: Int = 1,
        from: Int = 1,
        to: Int = from,
        weeks: String = "1-16周",
    ) = Course(
        id = id,
        semesterId = "s1",
        name = name,
        weeksExpr = weeks,
        dayOfWeek = day,
        startPeriod = from,
        endPeriod = to,
    )

    @Test
    fun `同一周里的不同天的课也必须不同色`() {
        // 七天一屏：周一的高数和周四的物理并排站着，同色就分不清。这条是「整页全蓝」的回归。
        val map = assignCourseColorIndexes(
            listOf(
                course(1, "高数", day = 1, from = 1, to = 2),
                course(2, "大学物理", day = 4, from = 5, to = 6),
                course(3, "英语", day = 6, from = 9, to = 10),
            ),
            totalWeeks,
            palette,
        )
        assertEquals(3, map.values.toSet().size)
    }

    @Test
    fun `周次不相交的两门课允许同色`() {
        // 单周 / 双周轮流上同一格：任何一周只出现一门，永远不会同屏。
        val map = assignCourseColorIndexes(
            listOf(
                course(1, "单周课", day = 3, from = 5, to = 6, weeks = "1-16周(单)"),
                course(2, "双周课", day = 3, from = 5, to = 6, weeks = "1-16周(双)"),
            ),
            totalWeeks,
            palette,
        )
        assertEquals(map.getValue("单周课"), map.getValue("双周课"))
    }

    @Test
    fun `前后半学期的两门课允许同色`() {
        // 1-8 周与 9-16 周从不共屏，可以省下色号给真正并排的课。
        val map = assignCourseColorIndexes(
            listOf(
                course(1, "上半学期课", weeks = "1-8周"),
                course(2, "下半学期课", day = 5, weeks = "9-16周"),
            ),
            totalWeeks,
            palette,
        )
        assertEquals(map.getValue("上半学期课"), map.getValue("下半学期课"))
    }

    @Test
    fun `同名课的多行合并成一条不分到两个色`() {
        // 单周一条、双周一条是同一门课，颜色必须一样——否则课表上像两门课。
        val map = assignCourseColorIndexes(
            listOf(
                course(1, "高数", day = 1, from = 1, to = 2, weeks = "1-8周"),
                course(2, "高数", day = 2, from = 3, to = 4, weeks = "9-16周"),
            ),
            totalWeeks,
            palette,
        )
        assertEquals(1, map.size)
        assertEquals(0, map.getValue("高数"))
    }

    @Test
    fun `多行周次取并集后仍与别的课避让`() {
        // 拆成 1-8 周与 9-16 周两条的课，合起来覆盖全学期，就不能和全学期课同色。
        val map = assignCourseColorIndexes(
            listOf(
                course(1, "拆开上的课", day = 1, weeks = "1-8周"),
                course(2, "拆开上的课", day = 3, weeks = "9-16周"),
                course(3, "全学期课", day = 5, weeks = "1-16周"),
            ),
            totalWeeks,
            palette,
        )
        assertNotEquals(map.getValue("拆开上的课"), map.getValue("全学期课"))
    }

    @Test
    fun `色号总在色板容量内且有颜色可用`() {
        forAll("色号范围", trials = 200, seed = 0x7A3E_2026L) { rng, _ ->
            val courses = (1..rng.nextInt(1, 25)).map { i ->
                course(
                    id = i.toLong(),
                    name = "课$i",
                    day = rng.nextInt(1, 8),
                    from = rng.nextInt(1, 12),
                    weeks = "1-16周${if (rng.nextBoolean()) "(单)" else ""}",
                )
            }
            val map = assignCourseColorIndexes(courses, totalWeeks, palette)
            assertEquals("每门课都要有颜色", courses.map { it.name }.toSet(), map.keys)
            assertTrue("色号越界：$map", map.values.all { it in 0 until palette })
        }
    }

    @Test
    fun `同周八门课互不同色`() {
        // 12 色板下 8 门同周课必然能全分开；这是「不糊」的主场景（一学期十来门课）。
        forAll("同周 8 门互不同色", trials = 150, seed = 0x7A3E_2026L xor 1L) { rng, _ ->
            val courses = (1..8).map { i ->
                course(id = i.toLong(), name = "课$i", day = rng.nextInt(1, 8), from = rng.nextInt(1, 10))
            }
            val map = assignCourseColorIndexes(courses, totalWeeks, palette)
            assertEquals("同周 8 门课出现了同色：$map", 8, map.values.toSet().size)
        }
    }

    @Test
    fun `周次未知时按重叠处理`() {
        // totalWeeks = 0：周次解析不出，全部当「可能同屏」，逐门递增而不至于糊成一片。
        val map = assignCourseColorIndexes(
            listOf(
                course(1, "高数"),
                course(2, "大学物理", day = 2),
            ),
            totalWeeks = 0,
            paletteSize = palette,
        )
        assertNotEquals(map.getValue("高数"), map.getValue("大学物理"))
    }

    @Test
    fun `色板容量为零时返回空表`() {
        val map = assignCourseColorIndexes(
            listOf(course(1, "高数")),
            totalWeeks,
            paletteSize = 0,
        )
        assertTrue(map.isEmpty())
    }
}
