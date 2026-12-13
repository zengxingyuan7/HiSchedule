package com.hischedule.app.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * 一场考试（教务「考试安排」接口的一条）。
 *
 * 日期时间可能缺：教务的考试时间是自由文本，有的只写日期、有的写「时间待定」。
 * 所以拆成 [date] / [start] / [end] 三个可空值给排序和倒计时用，原文留一份 [rawTime]，
 * 缺值时界面直接显示原文，不能凭日期自己编一段时间。
 */
data class Exam(
    val id: String,
    /**
     * 这场考试属于 App 里的哪张课表（[Semester.id]）。
     *
     * 考试是**按学期缓存**的：刷新一次只覆盖当前学期的行，切学期看到的就是那张课表对应的一批。
     * 从教务拿到的只有 `xnm/xqm` 两个参数，落库时换成 App 自己的学期 id，
     * 这样手建学期（没有 `jwTermKey`）也能挂上考试。
     */
    val semesterId: String,
    val courseName: String,
    val courseCode: String,
    val examType: String,
    val date: LocalDate?,
    val start: LocalTime?,
    val end: LocalTime?,
    /** 教务给的原始时间文本（「2026-06-18(09:00-11:00)」这种），时间解析失败时兜底显示。 */
    val rawTime: String,
    val location: String,
    val seat: String,
    val campus: String,
    val invigilator: String,
)

/** 考试相对「现在」的状态。 */
enum class ExamPhase { UPCOMING, TODAY, PAST, TBD }

/** 倒计时文案：状态 + 一句人话（「还有 3 天」「2 小时后」「进行中」「已结束」「时间待定」）。 */
data class ExamCountdown(val phase: ExamPhase, val label: String)

private val WEEKDAY_SHORT = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 「周四」：考试日期后面那一小截，比「星期四」短，也不会把一行撑断。 */
fun LocalDate.shortWeekday(): String = WEEKDAY_SHORT[dayOfWeek.value - 1]

/**
 * 考试类型标签的短版：教务的 `examType` 偶尔不是「闭卷 / 补考」，而是一整串
 * 「2026-2027-1学院安排考试（阳江校区）…」元信息。原串直接当徽章会撑满整行，
 * 把课程名挤到 0 宽——那门课在列表里就「没有名字」了。
 *
 * 口径照参考实现 `GDOU-haida-schedule` 的 `getShortExamBadgeLabel()`：
 * 先按关键词判考试性质，认不出来且超过 4 个字就退回笼统的「考试」。
 * 不认识的原串仍在 [Exam.examType] 里，只是不拿它占列表宽度。
 */
fun shortExamType(examType: String): String {
    val text = examType.trim()
    if (text.isEmpty()) return "考试"
    return when {
        text.contains("期末") -> "期末考"
        text.contains("期中") -> "期中考"
        text.contains("补考") -> "补考"
        text.contains("缓考") -> "缓考"
        text.contains("重修") -> "重修考"
        text.contains("测验") || text.contains("小测") -> "测验"
        text.contains("机考") || text.contains("上机") -> "机考"
        text.contains("答辩") -> "答辩"
        text.length <= 4 -> text
        else -> "考试"
    }
}

/**
 * 算考试倒计时。
 *
 * 已结束的判断：结束时间缺失时按开考后两小时算——多数考试也就两小时，
 * 比拿开考时刻当结束更稳（否则开考那一刻起就会被标成「已结束」）。
 *
 * 当天开考走分钟级（「40 分钟后」「2 小时后」）：这一页真正被打开看的时候
 * 多半是考前那几个小时，「还有 0 天」这种话等于没说。
 */
fun Exam.countdown(now: LocalDateTime = LocalDateTime.now()): ExamCountdown {
    val day = date ?: return ExamCountdown(ExamPhase.TBD, "时间待定")
    val startAt = start?.let { LocalDateTime.of(day, it) }
    val endAt = end?.let { LocalDateTime.of(day, it) }
        ?: startAt?.plusHours(2)
        ?: day.atTime(23, 59)
    if (now.isAfter(endAt)) return ExamCountdown(ExamPhase.PAST, "已结束")
    if (startAt != null && !now.isBefore(startAt)) return ExamCountdown(ExamPhase.TODAY, "进行中")

    val days = ChronoUnit.DAYS.between(now.toLocalDate(), day).toInt()
    if (days <= 0) {
        // 当天、还没开考：`start` 都没有就只剩「今天」这一个说法。
        val minutes = startAt?.let { ChronoUnit.MINUTES.between(now, it) }
            ?: return ExamCountdown(ExamPhase.TODAY, "今日考试")
        return ExamCountdown(
            ExamPhase.TODAY,
            if (minutes < 60) "$minutes 分钟后" else "${(minutes + 59) / 60} 小时后",
        )
    }
    return ExamCountdown(
        ExamPhase.UPCOMING,
        if (days == 1) "明天" else "还有 $days 天",
    )
}

/**
 * 一门课的一次成绩。
 *
 * [termKey] 是教务的「2024-2025 第1学期」这种展示名，[termOrder] 是它的排序值
 * （学年起始年 × 10 + 第几学期），学期分组和「从新到旧」都按后者排。
 * [score] 是可整理的数值分；等级制（优秀 / 及格）没有数值时为 null，但 [scoreText] 永远有原文。
 */
data class Grade(
    val id: String,
    val courseName: String,
    val courseCode: String,
    val termKey: String,
    val termOrder: Int,
    val credit: Double,
    val scoreText: String,
    val score: Double?,
    val gpa: Double,
    val category: String,
    val examNature: String,
    val teacher: String,
    val passed: Boolean,
    /**
     * 绩点是本机折算的（教务没给官方 `jd`）。等级制成绩、部分百分制记录都会走到折算，
     * 汇总卡上的加权绩点因此可能不是教务处那个数——界面必须标出来。
     */
    val gpaEstimated: Boolean = false,
    /** 数值分是本机按等级制对照表补的（教务没给 `bfzcj`）。 */
    val scoreEstimated: Boolean = false,
)

/** 一个学期的成绩汇总（同课多次修读只取最好的一次，见 [bestAttempts]）。 */
data class TermGrades(
    val termKey: String,
    val termOrder: Int,
    val courses: List<Grade>,
    val creditsEarned: Double,
    val creditsAttempted: Double,
    val weightedGpa: Double,
    val weightedAvgScore: Double,
    val passedCount: Int,
    val failedCount: Int,
)

/** 全口径汇总：整页顶部那张卡片读它。 */
data class GradeSummary(
    val totalCreditsEarned: Double,
    val totalCreditsAttempted: Double,
    val weightedGpa: Double,
    val weightedAvgScore: Double,
    val totalCourses: Int,
    val passedCourses: Int,
    val failedCourses: Int,
    /** 按 [TermGrades.termOrder] 从新到旧。 */
    val terms: List<TermGrades>,
)

/**
 * 同一门课修读多次（重修 / 补考）只算一次，取「最好的一次」：先看是否通过，
 * 再看绩点，最后看分数。学分和 GPA 都按这次算，否则重修会把自己的学分重复累加。
 */
private fun bestAttempts(grades: List<Grade>): List<Grade> {
    val best = LinkedHashMap<String, Grade>()
    grades.forEach { grade ->
        val key = grade.courseCode.ifBlank { grade.courseName }
        val previous = best[key]
        if (previous == null) {
            best[key] = grade
            return@forEach
        }
        val better = when {
            grade.passed != previous.passed -> grade.passed
            grade.gpa != previous.gpa -> grade.gpa > previous.gpa
            else -> (grade.score ?: -1.0) > (previous.score ?: -1.0)
        }
        if (better) best[key] = grade
    }
    return best.values.toList()
}

private fun round2(value: Double): Double = Math.round(value * 100.0) / 100.0

/**
 * 成绩汇总：GPA 与平均分都按**学分加权**。
 *
 * 和参考实现（GDOU-haida-schedule 的 `computeTermBreakdowns` / `computeGpaSummary`，
 * GPL-3.0）同一套口径：只统计学分 > 0 的课，等级制没有数值分的课不计入平均分，
 * 但照常计入 GPA 与学分。
 */
fun summarizeGrades(grades: List<Grade>): GradeSummary {
    val effective = bestAttempts(grades)
    val terms = effective.groupBy { it.termKey }.map { (termKey, items) ->
        var creditsEarned = 0.0
        var creditsAttempted = 0.0
        var gpaSum = 0.0
        var gpaDenom = 0.0
        var scoreSum = 0.0
        var scoreDenom = 0.0
        var passed = 0
        var failed = 0
        items.forEach { grade ->
            creditsAttempted += grade.credit
            if (grade.passed) {
                creditsEarned += grade.credit
                passed++
            } else {
                failed++
            }
            if (grade.credit > 0) {
                gpaSum += grade.gpa * grade.credit
                gpaDenom += grade.credit
                grade.score?.let {
                    scoreSum += it * grade.credit
                    scoreDenom += grade.credit
                }
            }
        }
        TermGrades(
            termKey = termKey,
            termOrder = items.maxOf { it.termOrder },
            courses = items.sortedByDescending { it.credit },
            creditsEarned = round2(creditsEarned),
            creditsAttempted = round2(creditsAttempted),
            weightedGpa = if (gpaDenom > 0) round2(gpaSum / gpaDenom) else 0.0,
            weightedAvgScore = if (scoreDenom > 0) round2(scoreSum / scoreDenom) else 0.0,
            passedCount = passed,
            failedCount = failed,
        )
    }.sortedByDescending { it.termOrder }

    var creditsEarned = 0.0
    var creditsAttempted = 0.0
    var gpaSum = 0.0
    var gpaDenom = 0.0
    var scoreSum = 0.0
    var scoreDenom = 0.0
    var passed = 0
    var failed = 0
    effective.forEach { grade ->
        creditsAttempted += grade.credit
        if (grade.passed) {
            creditsEarned += grade.credit
            passed++
        } else {
            failed++
        }
        if (grade.credit > 0) {
            gpaSum += grade.gpa * grade.credit
            gpaDenom += grade.credit
            grade.score?.let {
                scoreSum += it * grade.credit
                scoreDenom += grade.credit
            }
        }
    }
    return GradeSummary(
        totalCreditsEarned = round2(creditsEarned),
        totalCreditsAttempted = round2(creditsAttempted),
        weightedGpa = if (gpaDenom > 0) round2(gpaSum / gpaDenom) else 0.0,
        weightedAvgScore = if (scoreDenom > 0) round2(scoreSum / scoreDenom) else 0.0,
        totalCourses = effective.size,
        passedCourses = passed,
        failedCourses = failed,
        terms = terms,
    )
}
