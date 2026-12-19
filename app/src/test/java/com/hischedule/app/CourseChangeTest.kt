package com.hischedule.app

import com.hischedule.app.PropertyTestSupport.forAll
import com.hischedule.app.domain.ChangeType
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseChange
import com.hischedule.app.domain.CourseChangeReport
import com.hischedule.app.domain.CourseOrigin
import com.hischedule.app.domain.diffCourses
import com.hischedule.app.domain.parseCourseChangeReport
import com.hischedule.app.domain.toJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 课表异动比对 [diffCourses] 的测试。
 *
 * 这块的输入是「同一个学期的两份课表」，形状很自由（多门课、多段、改时间 / 改教室 /
 * 增删），拿例子测试只能覆盖手写的那几种。所以除了几条具体的回归，还用属性把
 * **必须恒成立的关系**钉住：没变就没有条目、条目的课名集合等于两份课表的差集。
 */
class CourseChangeTest {

    private fun course(
        name: String,
        day: Int = 1,
        start: Int = 1,
        end: Int = 2,
        location: String = "明德楼A101",
        teacher: String = "张老师",
        origin: CourseOrigin = CourseOrigin.JW,
    ) = Course(
        id = 1L,
        semesterId = "s1",
        name = name,
        teacher = teacher,
        location = location,
        dayOfWeek = day,
        startPeriod = start,
        endPeriod = end,
        origin = origin,
    )

    /** 用户手动添的课：不来自教务，异动比对里不该出现。 */
    private fun manualCourse(name: String, day: Int = 1) = course(
        name = name,
        day = day,
        location = "教学楼",
        origin = CourseOrigin.MANUAL,
    )

    @Test
    fun `完全一致没有异动`() {
        val a = listOf(course("高数"), course("英语"))
        assertTrue(diffCourses(a, a).isEmpty())
    }

    @Test
    fun `手动添加的课不会被报成取消`() {
        val before = listOf(course("高数"), manualCourse("社团活动", day = 5))
        val after = listOf(course("高数"))
        assertTrue(diffCourses(before, after).isEmpty())
    }

    @Test
    fun `手动课与教务课同名时只看教务那行`() {
        // 用户给教务课手动补了一段别的时段：教务那门课没变，不能因为手动那段「教务里没有」就报调课。
        val before = listOf(course("高数", day = 1), manualCourse("高数", day = 5))
        val after = listOf(course("高数", day = 1))
        assertTrue(diffCourses(before, after).isEmpty())
    }

    @Test
    fun `库里只有手动课时首次导入教务课不算异动`() {
        val before = listOf(manualCourse("社团活动"))
        val after = listOf(course("高数"), course("英语"))
        assertTrue(diffCourses(before, after).isEmpty())
    }

    @Test
    fun `教务解析出的课不带来源标记也能正常比对`() {
        // JwParser 产出的 Course 不填 origin（默认 MANUAL），入库合并时才由 planCourseMerge 标成 JW。
        // 比对若按 origin 过滤 incoming，刷新时旧教务课会被全报成「取消」。
        val before = listOf(course("高数"), course("英语"))
        val after = listOf(
            course("高数", origin = CourseOrigin.MANUAL),
            course("物理", origin = CourseOrigin.MANUAL),
        )
        val changes = diffCourses(before, after)
        assertEquals(2, changes.size)
        assertTrue(changes.any { it.type == ChangeType.REMOVED && it.courseName == "英语" })
        assertTrue(changes.any { it.type == ChangeType.ADDED && it.courseName == "物理" })
    }

    @Test
    fun `首次导入不算异动`() {
        // 库里没有课：30 门全是「新增」，报出来只是噪声，用户本来就知道自己刚导了一张课表。
        assertTrue(diffCourses(emptyList(), listOf(course("高数"), course("英语"))).isEmpty())
    }

    @Test
    fun `新增与取消各一条`() {
        val before = listOf(course("高数"), course("英语"))
        val after = listOf(course("高数"), course("物理"))
        val changes = diffCourses(before, after)

        assertEquals(2, changes.size)
        val added = changes.single { it.type == ChangeType.ADDED }
        assertEquals("物理", added.courseName)
        assertTrue("新增要说出它在哪一节：${added.detail}", added.detail.contains("第1-2节"))

        val removed = changes.single { it.type == ChangeType.REMOVED }
        assertEquals("英语", removed.courseName)
    }

    @Test
    fun `换时间算调课并写出前后`() {
        val before = listOf(course("高数", day = 1, start = 1, end = 2))
        val after = listOf(course("高数", day = 3, start = 3, end = 4))
        val change = diffCourses(before, after).single()

        assertEquals(ChangeType.MOVED, change.type)
        assertTrue("要能看出从哪挪到哪：${change.detail}", change.detail.contains("→"))
        assertTrue(change.detail.contains("周一"))
        assertTrue(change.detail.contains("周三"))
    }

    @Test
    fun `只换教室也算调课`() {
        val before = listOf(course("高数", location = "明德楼A101"))
        val after = listOf(course("高数", location = "明德楼B203"))
        val change = diffCourses(before, after).single()
        assertEquals(ChangeType.MOVED, change.type)
        assertTrue(change.detail.contains("A101"))
        assertTrue(change.detail.contains("B203"))
    }

    @Test
    fun `只换老师不报`() {
        // 「在哪上」没变，只是换了老师：不属于让人意外的课表异动，报了只会让提示变吵。
        val before = listOf(course("高数", teacher = "张老师"))
        val after = listOf(course("高数", teacher = "李老师"))
        assertTrue(diffCourses(before, after).isEmpty())
    }

    @Test
    fun `调课排在新增与取消之前`() {
        val before = listOf(course("A课", day = 1), course("B课"))
        val after = listOf(course("A课", day = 2), course("C课"))
        val changes = diffCourses(before, after)
        assertEquals(ChangeType.MOVED, changes.first().type)
        assertEquals(ChangeType.ADDED, changes[1].type)
        assertEquals(ChangeType.REMOVED, changes[2].type)
    }

    @Test
    fun `报告 JSON 往返`() {
        val report = CourseChangeReport(
            semesterId = "sem-1",
            semesterName = "2026-2027 第1学期",
            atMillis = 1_766_000_000_000L,
            changes = listOf(
                CourseChange(ChangeType.MOVED, "高数", "周一 第1-2节 → 周三 第3-4节"),
                CourseChange(ChangeType.REMOVED, "英语", "周二 第5节"),
            ),
        )
        val back = parseCourseChangeReport(report.toJson())
        assertNotNull(back)
        assertEquals(report, back)
    }

    @Test
    fun `坏数据解析成 null`() {
        assertNull(parseCourseChangeReport(null))
        assertNull(parseCourseChangeReport(""))
        assertNull(parseCourseChangeReport("{ 不是 json"))
        // 没有 changes 等于没有可提示的东西：不是一条空报告。
        assertNull(parseCourseChangeReport("""{"semesterId":"s","changes":[]}"""))
    }

    @Test
    fun `条目只来自这两份课表 且新增取消一个不漏`() {
        forAll("diffCourses 完备性", trials = 300, seed = 0xD1FF_0001L) { rng, _ ->
            // 课名从小集合里取，故意制造大量重名与多段（真实课表就是这样）。
            fun randomCourses(count: Int): List<Course> = List(count) {
                val start = rng.nextInt(1, 9)
                course(
                    name = "课程${rng.nextInt(1, 6)}",
                    day = rng.nextInt(1, 8),
                    start = start,
                    end = rng.nextInt(start, 11),
                    location = "楼${rng.nextInt(1, 4)}",
                )
            }

            val before = randomCourses(rng.nextInt(0, 8))
            val after = randomCourses(rng.nextInt(0, 8))
            val changes = diffCourses(before, after)

            if (before.isEmpty()) {
                // 首次导入不报异动：30 门全算「新增」只是噪声。
                assertTrue("首次导入不该产生异动", changes.isEmpty())
                return@forAll
            }

            val beforeNames = before.map { it.name }.toSet()
            val afterNames = after.map { it.name }.toSet()
            val allNames = beforeNames + afterNames

            assertTrue(
                "条目里不能出现两份课表都没有的课名",
                changes.all { it.courseName in allNames },
            )
            assertTrue(
                "教务取消的课必须报出来",
                (beforeNames - afterNames).all { name ->
                    changes.any { it.courseName == name && it.type == ChangeType.REMOVED }
                },
            )
            assertTrue(
                "教务新加的课必须报出来",
                (afterNames - beforeNames).all { name ->
                    changes.any { it.courseName == name && it.type == ChangeType.ADDED }
                },
            )
            assertTrue("每条都要有可读的说明", changes.all { it.detail.isNotBlank() })
        }
    }
}
