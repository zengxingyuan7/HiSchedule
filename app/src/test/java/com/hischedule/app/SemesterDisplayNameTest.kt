package com.hischedule.app

import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.displayName
import com.hischedule.app.domain.normalizeSemesterName
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** 课表页展示的学期名统一成「2026-2027 第1学期」。 */
class SemesterDisplayNameTest {
    private fun sem(name: String, start: LocalDate? = null) =
        Semester(id = "s", name = name, startDate = start)

    @Test
    fun `教务原文的常见变体统一成规范格式`() {
        val expected = "2026-2027 第1学期"
        assertEquals(expected, sem("2026-2027 第1学期").displayName)
        assertEquals(expected, sem("2026-2027学年第一学期").displayName)
        assertEquals(expected, sem("2026-2027学年 第1学期").displayName)
        assertEquals(expected, sem("2026-2027 学年第 1 学期").displayName)
        assertEquals("2026-2027 第2学期", sem("2026-2027学年第二学期").displayName)
        assertEquals("2026-2027 第2学期", sem("2026—2027 第 2 学期").displayName)
    }

    @Test
    fun `认不出学年学期的自定义名字原样返回`() {
        assertEquals("测试学期", sem("测试学期").displayName)
        assertEquals("2026-2027 小学期", sem("2026-2027 小学期").displayName)
    }

    @Test
    fun `写入前归一学期名，入库不再保留原始写法`() {
        assertEquals("2026-2027 第1学期", normalizeSemesterName("2026-2027学年第一学期"))
        assertEquals("2026-2027 第2学期", normalizeSemesterName(" 2026至2027 学年 第 2 学期 "))
        assertEquals("2026-2027 第1学期", normalizeSemesterName("2026-2027 第1学期"))
        assertEquals("自定义课表", normalizeSemesterName("  自定义课表  "))
    }
}
