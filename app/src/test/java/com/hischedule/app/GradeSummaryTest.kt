package com.hischedule.app

import com.hischedule.app.domain.Grade
import com.hischedule.app.domain.scoreDistribution
import com.hischedule.app.domain.summarizeGrades
import org.junit.Assert.assertEquals
import org.junit.Test

class GradeSummaryTest {

    private fun grade(
        name: String,
        termKey: String,
        termOrder: Int,
        credit: Double,
        score: Double,
        gpa: Double,
        passed: Boolean,
    ) = Grade(
        id = "$name-$termKey",
        courseName = name,
        courseCode = name,
        termKey = termKey,
        termOrder = termOrder,
        credit = credit,
        scoreText = score.toString(),
        score = score,
        gpa = gpa,
        category = "必修",
        examNature = "正常考试",
        teacher = "",
        passed = passed,
    )

    /**
     * A 学期挂科、B 学期重修通过：A 学期仍要保留那次挂科记录。
     *
     * 之前的实现先对全部成绩做 bestAttempts 再按学期分组，A 学期整条记录会消失，
     * 导致该学期 GPA、尝试学分、挂科数都错。
     */
    @Test
    fun `per-term summary keeps failed attempt when a later retake passed`() {
        val firstTerm = "2024-2025 第1学期"
        val secondTerm = "2024-2025 第2学期"
        val grades = listOf(
            grade("高等数学", firstTerm, 20241, 4.0, 55.0, 0.0, passed = false),
            grade("大学物理", firstTerm, 20241, 3.0, 80.0, 3.0, passed = true),
            grade("高等数学", secondTerm, 20242, 4.0, 75.0, 2.5, passed = true),
        )

        val summary = summarizeGrades(grades)
        val first = summary.terms.first { it.termKey == firstTerm }

        assertEquals(2, first.courses.size)
        assertEquals(1, first.failedCount)
        assertEquals(1, first.passedCount)
        assertEquals(7.0, first.creditsAttempted, 0.001)
        assertEquals(3.0, first.creditsEarned, 0.001)
        // 大学物理 3.0 × 3 学分 / 7 学分 = 1.2857…
        assertEquals(1.29, first.weightedGpa, 0.001)

        // 总汇总仍然跨学期取最好一次：高数只按第二学期通过的那次算。
        assertEquals(2, summary.totalCourses)
        assertEquals(0, summary.failedCourses)
        assertEquals(7.0, summary.totalCreditsEarned, 0.001)
    }

    /** 分布跟汇总同口径：重修取最好一次，等级制没有数值分时不塞进某一档。 */
    @Test
    fun `score distribution uses best attempt and skips level-only grades`() {
        val firstTerm = "2024-2025 第1学期"
        val secondTerm = "2024-2025 第2学期"
        val grades = listOf(
            grade("高等数学", firstTerm, 20241, 4.0, 55.0, 0.0, passed = false),
            grade("高等数学", secondTerm, 20242, 4.0, 65.0, 1.5, passed = true),
            grade("体育", secondTerm, 20242, 1.0, 80.0, 3.0, passed = true)
                .copy(score = null, scoreText = "优秀"),
        )

        val distribution = scoreDistribution(grades)

        assertEquals(1, distribution.pass)
        assertEquals(0, distribution.fail)
        assertEquals(1, distribution.scoredCourses)
        assertEquals(65.0, distribution.highestScore!!, 0.001)
        assertEquals(65.0, distribution.lowestScore!!, 0.001)
    }

    /** 缓考 / 未出分（pending）不计入获得学分、挂科数、绩点与平均分，也不能顶掉一次已出分的挂科。 */
    @Test
    fun `pending attempt is excluded from stats and never beats a graded attempt`() {
        val term = "2025-2026 第1学期"
        val grades = listOf(
            grade("高等数学", term, 20251, 4.0, 55.0, 0.0, passed = false),
            grade("高等数学", "2025-2026 第2学期", 20252, 4.0, 0.0, 0.0, passed = false)
                .copy(pending = true, score = null, scoreText = "缓考"),
            grade("大学物理", term, 20251, 3.0, 82.0, 3.2, passed = true),
        )

        val summary = summarizeGrades(grades)
        assertEquals(2, summary.totalCourses)
        assertEquals(1, summary.passedCourses)
        assertEquals(1, summary.failedCourses)
        assertEquals(7.0, summary.totalCreditsAttempted, 0.001)
        assertEquals(3.0, summary.totalCreditsEarned, 0.001)
        // (0 × 4 + 3.2 × 3) / 7 = 1.3714
        assertEquals(1.37, summary.weightedGpa, 0.001)
        // (55 × 4 + 82 × 3) / 7 = 66.5714；缓考不进平均分。
        assertEquals(66.57, summary.weightedAvgScore, 0.001)

        val firstTerm = summary.terms.first { it.termKey == term }
        assertEquals(2, firstTerm.courses.size)
        assertEquals(1, firstTerm.failedCount)
        assertEquals(1, firstTerm.passedCount)
        assertEquals(7.0, firstTerm.creditsAttempted, 0.001)
        assertEquals(3.0, firstTerm.creditsEarned, 0.001)
        // 缓考所在的第 2 学期只剩一条 pending：统计全为 0，但课程行仍留在 terms 里能展示。
        val secondTerm = summary.terms.first { it.termKey == "2025-2026 第2学期" }
        assertEquals(1, secondTerm.courses.size)
        assertEquals(0, secondTerm.failedCount)
        assertEquals(0, secondTerm.passedCount)
        assertEquals(0.0, secondTerm.creditsAttempted, 0.001)
        assertEquals(0.0, secondTerm.weightedGpa, 0.001)
    }
}
