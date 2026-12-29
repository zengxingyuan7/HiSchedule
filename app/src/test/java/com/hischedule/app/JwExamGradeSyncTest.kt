package com.hischedule.app

import com.hischedule.app.domain.scoreDistribution
import com.hischedule.app.domain.summarizeGrades
import com.hischedule.app.scraper.JwExamGradeSync
import com.hischedule.app.scraper.JwTerm
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JwExamGradeSyncTest {

    /**
     * 用广海考试接口实测字段结构（脱敏）验证解析口径：
     * 考场取 `cdmc`、校区取 `cdxqmc`、时间从 `kssj` 拆日期与起止、
     * 徽章认 `khfs` 的补考性质；响应里没有座位与监考人字段，绝不能把考生 `xm` 当监考人。
     */
    @Test
    fun `exam parser reads real response fields without inventing seat or invigilator`() {
        val json = """
            {"totalCount":2,"items":[
              {"kcmc":"软件项目管理","kch":"32121606x0","ksfs":"闭卷","khfs":"考试",
               "ksmc":"2026-2027-1学院安排考试（湖光、海滨校区）","kssj":"2026-12-10(10:10-12:10)",
               "cdmc":"钟海楼03028(多)","cdxqmc":"湖光校区","xm":"测试学生"},
              {"kcmc":"补考课程","ksfs":"闭卷","khfs":"补考","kssj":"2026-11-18(16:40-18:40)",
               "cdmc":"","cdxqmc":"海滨校区","xm":"测试学生"}
            ]}
        """.trimIndent()

        val exams = JwExamGradeSync.parseExams(json, JwTerm("2026", "3"))

        assertEquals(2, exams.size)
        val first = exams[0]
        assertEquals("软件项目管理", first.courseName)
        assertEquals("闭卷", first.examType)
        assertEquals(LocalDate.of(2026, 12, 10), first.date)
        assertEquals(LocalTime.of(10, 10), first.start)
        assertEquals(LocalTime.of(12, 10), first.end)
        assertEquals("2026-12-10(10:10-12:10)", first.rawTime)
        assertEquals("钟海楼03028(多)", first.location)
        assertEquals("湖光校区", first.campus)
        assertEquals("", first.seat)
        assertEquals("", first.invigilator)
        assertEquals("2026-2027 第1学期", first.termKey)

        val second = exams[1]
        assertEquals("补考", second.examType)
        assertEquals("考场待公布", second.location)
        assertEquals("海滨校区", second.campus)
        assertEquals("", second.invigilator)
    }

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

    /**
     * 等级制（优秀 / 及格）没有数值分：`score` 保持 null，只用对照表补估算绩点与通过，
     * 不能折成 95 / 65 混进平均分和分数分布。`xh_id` 要留作查分项明细。
     */
    @Test
    fun `level grade keeps null score and only estimates gpa`() {
        val json = """
            {"items":[
              {"kcmc":"体育","kch":"PE01","xf":"1","cj":"优秀","jd":"",
               "xnmmc":"2024-2025","xqmmc":"1","jxb_id":"J1","xh_id":"H1","ksxz":"正常考试"}
            ]}
        """.trimIndent()

        val grade = JwExamGradeSync.parseGrades(json).single()

        assertNull(grade.score)
        assertEquals("优秀", grade.scoreText)
        assertTrue(grade.gpaEstimated)
        assertFalse(grade.scoreEstimated)
        assertFalse(grade.pending)
        assertTrue(grade.passed)
        assertEquals(4.5, grade.gpa, 0.001)
        assertEquals("H1", grade.xhId)

        assertEquals(0, scoreDistribution(listOf(grade)).scoredCourses)
        val summary = summarizeGrades(listOf(grade))
        assertEquals(0.0, summary.weightedAvgScore, 0.001)
        assertEquals(4.5, summary.weightedGpa, 0.001)
        assertEquals(1, summary.passedCourses)
    }

    /** 缓考是「还没出分」（pending）：不算挂科、不进分布，也不能拉低平均分 / 绩点。 */
    @Test
    fun `deferred exam is pending instead of failed`() {
        val json = """
            {"items":[
              {"kcmc":"高等数学","kch":"M1","xf":"4","cj":"缓考",
               "xnmmc":"2025-2026","xqmmc":"1","jxb_id":"J2","ksxz":"正常考试"},
              {"kcmc":"大学物理","kch":"P1","xf":"3","cj":"88","jd":"3.8",
               "xnmmc":"2025-2026","xqmmc":"1","jxb_id":"J3","ksxz":"正常考试"}
            ]}
        """.trimIndent()

        val grades = JwExamGradeSync.parseGrades(json)
        val deferred = grades.first { it.courseName == "高等数学" }
        assertTrue(deferred.pending)
        assertFalse(deferred.passed)
        assertNull(deferred.score)
        assertFalse(deferred.gpaEstimated)

        val summary = summarizeGrades(grades)
        assertEquals(1, summary.totalCourses)
        assertEquals(1, summary.passedCourses)
        assertEquals(0, summary.failedCourses)
        assertEquals(3.0, summary.totalCreditsAttempted, 0.001)
        assertEquals(3.0, summary.totalCreditsEarned, 0.001)
        assertEquals(3.8, summary.weightedGpa, 0.001)
        assertEquals(88.0, summary.weightedAvgScore, 0.001)

        val distribution = scoreDistribution(grades)
        assertEquals(1, distribution.scoredCourses)
        assertEquals(0, distribution.fail)
    }

    /** 课程 id 由 jxb_id 决定，不随列表行序变化：刷新后已缓存的分项明细还能按 id 对上。 */
    @Test
    fun `grade id is stable across row order`() {
        val a = """{"kcmc":"高等数学","kch":"M1","xf":"4","cj":"90","jd":"4.0","xnmmc":"2025-2026","xqmmc":"1","jxb_id":"JX-A","ksxz":"正常考试"}"""
        val b = """{"kcmc":"大学物理","kch":"P1","xf":"3","cj":"82","jd":"3.2","xnmmc":"2025-2026","xqmmc":"1","jxb_id":"JX-B","ksxz":"正常考试"}"""
        val forward = JwExamGradeSync.parseGrades("""{"items":[$a,$b]}""").associate { it.courseName to it.id }
        val reversed = JwExamGradeSync.parseGrades("""{"items":[$b,$a]}""").associate { it.courseName to it.id }
        assertEquals(forward, reversed)
    }
}
