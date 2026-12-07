package com.hischedule.app.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 新建学期的默认教学周数。
 *
 * 20 周是广海课表的常态；确实排到 21-25 周（集中实践、重修、考试）的学期，
 * 在「课表管理 → 管理」里单独往上调，不用所有学期都背着多余的周次。
 */
const val DEFAULT_SEMESTER_WEEKS = 20

/** 教学周数上限：周次选择器、学期设置滚轮都按这个封顶，数据库写入也照此收口。 */
const val MAX_SEMESTER_WEEKS = 25

/** 学期：顶层容器，课程按学期隔离。 */
data class Semester(
    val id: String,
    val name: String,
    val startDate: LocalDate,
    val totalWeeks: Int = DEFAULT_SEMESTER_WEEKS,
)

/** 课程：属于某一学期，周次用表达式保存，支持同一门课不同周次不同教室。 */
data class Course(
    val id: Long = 0,
    val semesterId: String,
    val name: String,
    val teacher: String = "",
    /**
     * 上课地点。校区与地点合并成这一个字段：教务系统里写的是什么就原样存什么
     * （例如「湖光校区明德楼A1201」），不再拆成「校区 + 地点」两个词条。
     */
    val location: String = "",
    val nature: String = "",
    val colorArgb: Int = 0xFFBBDEFB.toInt(),
    val weeksExpr: String = "",
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val note: String = "",
)

data class PeriodTime(val period: Int, val start: LocalTime, val end: LocalTime)

/** 全 App 唯一那套作息的固定 id：库里只存这一行，不再有多套并存。 */
const val DEFAULT_TEMPLATE_ID = "builtin-hi"

/** 旧库那一行的名字，仅用于写库兼容；界面上已经没有「时间表名称」这个概念。 */
const val DEFAULT_TEMPLATE_NAME = "广海时间表"

/**
 * 作息时间表——整个 App 只有这一套。
 *
 * 只保留课表需要的东西：节次时长、分组、每节的起止时间。
 * 原来还有 `name`，因为以前允许多套并存、要靠名字区分；现在只有一套，
 * 名字既没有地方显示、也没有区分意义，已经去掉。
 */
data class ScheduleTemplate(
    val id: String,
    val classMinutes: Int = 45,
    val breakMinutes: Int = 5,
    /** 上午 / 下午 / 晚上各自的节数，决定课表里的分组边界。 */
    val groupSizes: List<Int> = listOf(4, 4, 2),
    val periodTimes: List<PeriodTime> = DEFAULT_PERIOD_TIMES,
)

/**
 * 更新通道：决定「检查更新」时把哪一类 Release 当作候选。
 *
 * - [STABLE] 只认正式版（tag 不带 alpha/beta/rc 后缀），更稳，但新功能来得晚；
 * - [PRE_RELEASE] 连 Beta / RC 一起收，更新快，代价是可能有半成品改动。
 *
 * 预发布通道也接受正式版：正式版比同基号的 beta 更新，Beta 用户应当能升过去。
 */
enum class UpdateChannel {
    STABLE,
    PRE_RELEASE;

    companion object {
        /** DataStore 里存的字面值；读到不认识的就退回正式版（默认通道）。 */
        fun fromKey(raw: String?): UpdateChannel =
            entries.firstOrNull { it.name == raw } ?: STABLE
    }
}

data class UserSettings(
    val currentSemesterId: String? = null,
    /**
     * 默认学期是否已经创建过（首次打开自动建的那次，或之后任何途径出现过学期）。
     * 只用来控制「自动建默认学期」只发生一次：之后用户把学期删光，不再自作主张重建。
     */
    val defaultSemesterCreated: Boolean = false,
    /** 课前提醒总开关（DataStore 仍用旧 key notifications_enabled，避免迁移）。默认关闭。 */
    val notificationsEnabled: Boolean = false,
    /** 课前多少分钟提醒，默认 10 分钟。 */
    val classReminderMinutes: Int = 10,
    /** 每日课程汇总提醒开关。 */
    val dailyReminderEnabled: Boolean = false,
    /**
     * 每日提醒的推送时刻，默认 20:30。
     *
     * 汇总的永远是「第二天」的课，提前天数不可调：这门课表以周为单位排，
     * 提前两三天看课最容易和临时调课/请假撞车，只提醒明天最实用。
     */
    val dailyReminderTime: LocalTime = LocalTime.of(20, 30),
    /** 正在使用的时间表；为空表示用内置默认作息。 */
    val activeTemplateId: String? = null,
    val periodTimes: List<PeriodTime> = DEFAULT_PERIOD_TIMES,
    val lastViewedWeek: Int = 1,
    /**
     * 周课表里是否显示「不在这一周」的课。
     *
     * 打开后，某个格子上如果排着一门本学期有、但这一周不上的课，就用灰色块占位，
     * 一眼能看出「这格不是空的，只是这周不上」。默认关闭：只看本周的课，
     * 想要完整形状的用户在设置里自己打开。
     */
    val showOtherWeekCourses: Boolean = false,
    /** 关于页的「自动检测更新」开关：打开后进设置页时自动检查新版本。默认开启。 */
    val autoCheckUpdate: Boolean = true,
    /** 更新通道。默认正式版；想提前收到 Beta 的用户可以在关于页切到预览版。 */
    val releaseChannel: UpdateChannel = UpdateChannel.STABLE,
    /** 应用内震动反馈总开关（玻璃/按钮/开关/回弹的所有触感）。默认关闭。 */
    val hapticsEnabled: Boolean = false,
)

val DEFAULT_PERIOD_TIMES = listOf(
    PeriodTime(1, LocalTime.of(8, 10), LocalTime.of(8, 55)),
    PeriodTime(2, LocalTime.of(9, 0), LocalTime.of(9, 45)),
    PeriodTime(3, LocalTime.of(10, 15), LocalTime.of(11, 0)),
    PeriodTime(4, LocalTime.of(11, 5), LocalTime.of(11, 50)),
    PeriodTime(5, LocalTime.of(14, 30), LocalTime.of(15, 15)),
    PeriodTime(6, LocalTime.of(15, 20), LocalTime.of(16, 5)),
    PeriodTime(7, LocalTime.of(16, 30), LocalTime.of(17, 15)),
    PeriodTime(8, LocalTime.of(17, 20), LocalTime.of(18, 5)),
    PeriodTime(9, LocalTime.of(19, 30), LocalTime.of(20, 15)),
    PeriodTime(10, LocalTime.of(20, 25), LocalTime.of(21, 10)),
)

/** 体育分项课、外语/通识分班等需选课确认的课程，给出温和提示。 */
fun Course.confirmationHint(): String? {
    val n = name
    return when {
        n.contains("体育") -> "体育分项以实际选课结果为准"
        listOf("大学英语读写", "大学英语听说", "大学日语", "大学俄语", "通识选修").any { n.contains(it) } ->
            "课表已预排，需选课确认"
        else -> null
    }
}

/** 「湖光校区明德楼B2502」这种前缀里的校区名。 */
private val CAMPUS_PREFIX_RE = Regex("""^\s*[\u4e00-\u9fa5A-Za-z]{1,8}校区\s*""")

/**
 * 课表格子里用的短地点：去掉校区，只留楼名与房间号。
 *
 * 「湖光校区 明德楼B2502」→「明德楼B2502」。格子只有一列宽，校区名（四五个字）
 * 往往就占掉了整行，真正有用的教室号反被挤到第二行甚至省略号后面。
 * 全部都存校区的话，去掉了会变成空串时原样返回，不会把地点整没了。
 */
fun shortLocation(raw: String): String {
    val text = raw.trim()
    if (text.isEmpty()) return text
    return CAMPUS_PREFIX_RE.replace(text, "").trim().ifBlank { text }
}

/**
 * 课表格子里用的短课程名：放不下时掐掉中段，保留开头和结尾。
 *
 * 一列只有三十来个 dp，长课名（「毛泽东思想和中国特色社会主义理论体系概论」18 个字）
 * 会把整个格子撑满，教室反而被挤到省略号后面 —— 而教室才是要抬头看的那个信息。
 * 所以超长时按「开头 + … + 结尾两字」压到固定字数：开头能认出是哪门课，
 * 结尾两个字保住「实验」，理论课和实验课不会认混。
 */
fun compactCourseName(name: String, maxChars: Int): String {
    val text = name.trim()
    if (text.length <= maxChars || maxChars < 5) return text
    // 省略号占一位，尾部固定留两个字（「实验」「概论」这类区分度最高的词都在最后）。
    return text.take(maxChars - 3) + "…" + text.takeLast(2)
}

/**
 * 第 1 周的周一。
 *
 * 开学日经常不是周一（教务给的是报到日，比如 2026-09-01 是周二）。原来直接拿
 * 「开学日 + 7 天」切周，表头的「星期一…星期日」就会整体错开一天：
 * 11 月 30 日明明是周一，却被排在「日」这一列。
 * 这里把锚点顺延到开学日之后的第一个周一；开学日本身就是周一时原样返回。
 */
fun semesterWeekOneMonday(startDate: LocalDate): LocalDate =
    startDate.plusDays(((8 - startDate.dayOfWeek.value) % 7).toLong())

/** 当前教学周，完全按开学日推算；超出范围返回 null（不显示高亮、不标假期）。 */
fun currentTeachingWeek(semester: Semester?, today: LocalDate = LocalDate.now()): Int? {
    if (semester == null) return null
    val week = teachingWeekOf(semester, today) ?: return null
    return week.takeIf { it in 1..semester.totalWeeks }
}

/**
 * 学期相对某一天的状态。
 *
 * [currentTeachingWeek] 只回答「本周第几周」，没开学和已结束都返回 null，
 * 首页空状态却需要把这两种情况分开说清楚。判断口径与 [currentTeachingWeek] 完全一致：
 * 同一个第一周周一锚点、同一个 1..totalWeeks 区间，不会出现「周次为 null 但状态是在读周」。
 */
enum class SemesterPhase { NOT_STARTED, ONGOING, ENDED }

fun semesterPhase(semester: Semester, today: LocalDate = LocalDate.now()): SemesterPhase {
    val week = teachingWeekOf(semester, today)
    return when {
        week == null -> SemesterPhase.NOT_STARTED
        week > semester.totalWeeks -> SemesterPhase.ENDED
        else -> SemesterPhase.ONGOING
    }
}

/** 相对第一周周一的周次，早于第一周返回 null；不裁剪到 totalWeeks，便于区分「刚过完」和「刚要开始」。 */
private fun teachingWeekOf(semester: Semester, today: LocalDate): Int? {
    val days = java.time.temporal.ChronoUnit.DAYS
        .between(semesterWeekOneMonday(semester.startDate), today)
    if (days < 0) return null
    return (days / 7).toInt() + 1
}
