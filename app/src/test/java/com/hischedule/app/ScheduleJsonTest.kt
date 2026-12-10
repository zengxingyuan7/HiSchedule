package com.hischedule.app

import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.parseScheduleJson
import com.hischedule.app.domain.scheduleToJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleJsonTest {

    private val semester = Semester(
        id = "2026-09-01-2026-2027 第1学期",
        name = "2026-2027 第1学期",
        startDate = LocalDate.of(2026, 9, 1),
        totalWeeks = 20,
    )

    private fun course(name: String) = Course(
        semesterId = semester.id,
        name = name,
        dayOfWeek = 1,
        startPeriod = 1,
        endPeriod = 2,
    )

    @Test
    fun `导出再导入，学期与课程字段完整往返`() {
        val courses = listOf(
            Course(
                id = 1,
                semesterId = semester.id,
                name = "计算机网络",
                teacher = "郑苑丹",
                location = "湖光校区钟海楼05030",
                nature = "必修",
                colorArgb = 0xFFBBDEFB.toInt(),
                weeksExpr = "1-2周,4周,8-10周(双),11-12周",
                dayOfWeek = 2,
                startPeriod = 3,
                endPeriod = 4,
                note = "单周上机",
            ),
            Course(
                id = 2,
                semesterId = semester.id,
                name = "编译原理",
                weeksExpr = "3-5周,7-9周",
                dayOfWeek = 7,
                startPeriod = 1,
                endPeriod = 2,
            ),
        )

        val json = scheduleToJson(semester, courses)
        val imported = parseScheduleJson(json)

        assertEquals(semester.name, imported.semester.name)
        assertEquals(semester.startDate, imported.semester.startDate)
        assertEquals(semester.totalWeeks, imported.semester.totalWeeks)
        assertEquals(courses.size, imported.courses.size)

        val restored = imported.courses[0]
        assertEquals("计算机网络", restored.name)
        assertEquals("郑苑丹", restored.teacher)
        assertEquals("湖光校区钟海楼05030", restored.location)
        assertEquals("必修", restored.nature)
        assertEquals(0xFFBBDEFB.toInt(), restored.colorArgb)
        assertEquals("1-2周,4周,8-10周(双),11-12周", restored.weeksExpr)
        assertEquals(2, restored.dayOfWeek)
        assertEquals(3, restored.startPeriod)
        assertEquals(4, restored.endPeriod)
        assertEquals("单周上机", restored.note)
    }

    @Test
    fun `教务学期标识随文件往返，身份不丢`() {
        val withKey = semester.copy(jwTermKey = "2026-3")
        val json = scheduleToJson(withKey, listOf(course(name = "高数")))
        val imported = parseScheduleJson(json)
        assertEquals("2026-3", imported.semester.jwTermKey)
    }

    @Test
    fun `手建学期没有标识时不写空值`() {
        val json = scheduleToJson(semester, listOf(course(name = "高数")))
        assertNull(parseScheduleJson(json).semester.jwTermKey)
    }

    @Test
    fun `缺字段与坏数据有兜底，不抛异常`() {
        val json = """
            {
              "app": "Hi课表",
              "version": 1,
              "semester": { "name": " ", "totalWeeks": 999 },
              "courses": [
                { "name": "高数", "dayOfWeek": 9, "startPeriod": 5, "endPeriod": 2 },
                { "teacher": "没有课名，应被跳过" }
              ]
            }
        """.trimIndent()

        val imported = parseScheduleJson(json)
        // 空白学期名兜底、周数夹回上限、dayOfWeek 夹回 1-7、endPeriod 不小于 startPeriod。
        assertEquals("导入的课表", imported.semester.name)
        assertEquals(25, imported.semester.totalWeeks)
        assertEquals(1, imported.courses.size)
        val course = imported.courses[0]
        assertEquals(7, course.dayOfWeek)
        assertEquals(5, course.startPeriod)
        assertEquals(5, course.endPeriod)
    }

    @Test
    fun `选错文件时给出人话而不是 JSON 库的英文`() {
        // 用户从文件选择器里挑了网页 / 文本 / 图片：org.json 会抛
        // 「Value <!DOCTYPE html> … cannot be converted to JSONObject」，
        // 这串东西以前会原样进 snackbar。解析层必须把它换成一句能读的话。
        val cases = listOf(
            "<!DOCTYPE html><html><body>hi</body></html>",
            "[1, 2, 3]",
            "name = 高数",
            "   ",
        )
        for (text in cases) {
            try {
                parseScheduleJson(text)
                assertTrue("应当抛出 IllegalArgumentException", false)
            } catch (expected: IllegalArgumentException) {
                assertEquals(
                    "这不是课表文件".takeIf { text.isNotBlank() } ?: "文件是空的",
                    expected.message,
                )
            }
        }
    }

    @Test
    fun `一门课都没有时抛出异常`() {
        val json = """{"app":"Hi课表","version":1,"semester":{},"courses":[]}"""
        try {
            parseScheduleJson(json)
            assertTrue("应当抛出 IllegalArgumentException", false)
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("没有课程"))
        }
    }
}
