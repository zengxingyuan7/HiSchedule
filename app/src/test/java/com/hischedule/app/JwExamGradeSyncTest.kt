package com.hischedule.app

import com.hischedule.app.scraper.JwExamGradeSync
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JwExamGradeSyncTest {

    /**
     * 课程号为空时去重键必须回退课名。
     *
     * 旧键是 `courseCode|termKey|examNature|scoreText`；多门没有课程号的课
     * 如果同一学期、同为「正常考试」、同为「优秀」，会被去重成一条。
     */
    @Test
    fun `blank course code falls back to course name in dedup`() {
        val json = """
            {"items":[
              {"kcmc":"高等数学","xf":"4","cj":"优秀","xnmmc":"2024-2025","xqmmc":"1"},
              {"kcmc":"大学物理","xf":"3","cj":"优秀","xnmmc":"2024-2025","xqmmc":"1"}
            ]}
        """.trimIndent()

        val grades = JwExamGradeSync.parseGrades(json)

        assertEquals(2, grades.size)
        assertEquals(setOf("高等数学", "大学物理"), grades.map { it.courseName }.toSet())
    }

    @Test
    fun `valid empty items is not an error`() {
        assertTrue(JwExamGradeSync.parseGrades("""{"items":[]}""").isEmpty())
    }

    /** 非 JSON 必须抛错；空列表是「教务说没有」，非 JSON 是「这次抓失败」。 */
    @Test(expected = IOException::class)
    fun `non-json payload throws instead of returning empty`() {
        JwExamGradeSync.parseGrades("<html>统一身份认证</html>")
    }

    /** 结构里没有 items/rows 也按解析失败处理，不能清空本地缓存。 */
    @Test(expected = IOException::class)
    fun `json without items or rows throws`() {
        JwExamGradeSync.parseGrades("""{"code":"1","msg":"系统繁忙"}""")
    }
}
