package com.hischedule.app.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** 教务没给考场时的统一占位；解析与界面共用同一个字面量，免得两处各写一份。 */
const val EXAM_LOCATION_TBD = "考场待公布"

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
     * 这场考试属于教务的哪个学期：「2026-2027 第1学期」，和成绩的 `termKey` 同一套写法。
     *
     * 以前存的是 App 里那张课表的 id（`Semester.id`），一次刷新只覆盖当前学期；
     * 改成教务的学期之后，一次刷新能把历年的考试一起拿回来，页面再按学期切换——
     * 和成绩页同一套「学年 / 学期」入口。手建的课表也因此不再影响考试归属。
     */
    val termKey: String,
    /** 排序值：学年 × 10 + 第几学期（越大越新），与成绩的 `termOrder` 同一口径。 */
    val termOrder: Int,
    val courseName: String,
    val courseCode: String,
    /** 考核方式原文（接口 `khfs`：考试 / 补考 / 重修…），界面原样显示，不改写。 */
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
    /** 考试方式原文（接口 `ksfs`：闭卷 / 开卷…），原样显示。 */
    val examMode: String = "",
    /** 考试名称原文（接口 `ksmc`，可能是整串学院安排考试名称），原样显示。 */
    val examName: String = "",
)

/** 考试相对「现在」的状态。 */
enum class ExamPhase { UPCOMING, TODAY, PAST, TBD }

/** 倒计时文案：状态 + 一句人话（「还有 3 天」「2 小时后」「进行中」「已结束」「时间待定」）。 */
data class ExamCountdown(val phase: ExamPhase, val label: String)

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
 * [score] 只放教务原文给出的数值分（`bfzcj` / `cj` 能解析成数字时）；等级制（优秀 / 及格）、
 * 缓考等没有数值分时一律为 null，不拿对照表折算成数字——那会把「优秀」算进平均分和分数档。
 * [scoreText] 永远保留教务原文。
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
    /**
     * 历史字段：旧版把等级制按对照表折成数值分时用来标记「分数是估算的」。
     * 现在 [score] 只取教务原文数值，恒为 false，保留只为旧备份 / 旧库兼容。
     */
    val scoreEstimated: Boolean = false,
    /**
     * 教务还没出分（缓考 / 待定 / 空文案）：既不算通过也不算挂科，
     * 不计入学分、加权绩点、平均分和分数分布，界面上只看原文。
     */
    val pending: Boolean = false,
    /** 教务的教学班 id：查分项明细时要原样回传；老缓存没有，默认空。 */
    val jxbId: String = "",
    /** 教务的学生 hash id（`xh_id`）：查分项明细时与 `jxb_id` 一起原样回传，老缓存为空。 */
    val xhId: String = "",
    /** 教务原始学年码（`xnm`）：查明细时按原值回传，不用展示名推。 */
    val rawXnm: String = "",
    /** 教务原始学期码（`xqm`）：同上。 */
    val rawXqm: String = "",
    /** 平时 / 期末等分项明细缓存；点开课程行才抓，抓到后落库，刷新成绩整表覆盖时重来。 */
    val subScores: List<GradeSubScore> = emptyList(),
)

/**
 * 一条成绩分项（平时成绩 / 期末成绩 / 实验 …）。
 *
 * 权重和分数都保留教务原文：有的版本给「30% + 92」，有的只在名称里写「平时(30%)」，
 * 还有的只给分数没有权重。缺的那一项写 `-`，**不替教务猜权重**——猜出来的占比
 * 会让汇总时对不上教务处那个数。
 */
data class GradeSubScore(
    val itemName: String,
    val weightText: String,
    val scoreText: String,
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
 * 累计成绩的五档分布。
 *
 * 只统计有数值分的有效成绩；等级制成绩没有数值分时不计入这里，
 * 但仍照常计入 [GradeSummary.totalCourses]。
 */
data class ScoreDistribution(
    val excellent: Int,
    val good: Int,
    val medium: Int,
    val pass: Int,
    val fail: Int,
    val highestScore: Double?,
    val lowestScore: Double?,
    val scoredCourses: Int,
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
            // 还没出分（缓考）的记录排在所有已出分记录后面，不能被当成「通过」压过挂科/重修。
            grade.pending != previous.pending -> !grade.pending
            grade.passed != previous.passed -> grade.passed
            grade.gpa != previous.gpa -> grade.gpa > previous.gpa
            else -> (grade.score ?: -1.0) > (previous.score ?: -1.0)
        }
        if (better) best[key] = grade
    }
    return best.values.toList()
}

/**
 * 统计累计成绩分布。只统计有数值分的有效成绩，等级制成绩没有数值分时跳过，
 * 因此 [ScoreDistribution.scoredCourses] 可能小于 [GradeSummary.totalCourses]。
 * 去重口径和 [summarizeGrades] 共用 [bestAttempts]，别在页面里另算。
 */
fun scoreDistribution(grades: List<Grade>): ScoreDistribution {
    var excellent = 0
    var good = 0
    var medium = 0
    var pass = 0
    var fail = 0
    var highest: Double? = null
    var lowest: Double? = null
    var scoredCourses = 0

    bestAttempts(grades).forEach { grade ->
        val score = grade.score ?: return@forEach
        scoredCourses++
        highest = highest?.let { maxOf(it, score) } ?: score
        lowest = lowest?.let { minOf(it, score) } ?: score
        when {
            score >= 90 -> excellent++
            score >= 80 -> good++
            score >= 70 -> medium++
            score >= 60 -> pass++
            else -> fail++
        }
    }

    return ScoreDistribution(
        excellent = excellent,
        good = good,
        medium = medium,
        pass = pass,
        fail = fail,
        highestScore = highest,
        lowestScore = lowest,
        scoredCourses = scoredCourses,
    )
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
    // 总汇总跨学期去重：重修通过后，只按通过的那次计算累计学分 / GPA。
    val effective = bestAttempts(grades)
    val terms = grades.groupBy { it.termKey }.map { (termKey, items) ->
        // 学期汇总必须在**学期内部**去重。不能直接拿全局 effective 分组：
        // 一门课在 A 学期挂科、B 学期重修通过时，全局去重会把 A 学期那条记录
        // 整个吃掉，A 学期的 GPA、尝试学分和挂科数都会算错。
        val termGrades = bestAttempts(items)
        var creditsEarned = 0.0
        var creditsAttempted = 0.0
        var gpaSum = 0.0
        var gpaDenom = 0.0
        var scoreSum = 0.0
        var scoreDenom = 0.0
        var passed = 0
        var failed = 0
        termGrades.forEach { grade ->
            // 缓考 / 未出分：只留在课程列表里展示，不参与任何统计口径。
            if (grade.pending) return@forEach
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
            courses = termGrades.sortedByDescending { it.credit },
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
        if (grade.pending) return@forEach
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
        totalCourses = effective.count { !it.pending },
        passedCourses = passed,
        failedCourses = failed,
        terms = terms,
    )
}
