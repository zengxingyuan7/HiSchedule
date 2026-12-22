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
    /**
     * 开学日（第 1 周所在周的起点）。
     *
     * **null 表示还不知道**：从教务导课但没取到校历，也没人手动设过。
     * 这种学期照样有课、照样能翻周，但「今天是第几周」和表头日期都无从算起——
     * 界面因此不显示「第 X 周」，也不再拿 9 月 1 日 / 2 月 1 日的假日期占位，
     * 免得整学期的周次被算错几周还没人知道（用户在课表设置里填一次就有了）。
     */
    val startDate: LocalDate?,
    val totalWeeks: Int = DEFAULT_SEMESTER_WEEKS,
    /**
     * 教务侧的学期标识（`"xnm-xqm"`，如 `"2025-12"`）：从教务同步来的学期才有，
     * 手建的学期是 null。
     *
     * 只用来判断「是不是同一个学期」，不参与显示。见 `ScheduleViewModel.sameTerm`：
     * 两边都有这个键时直接比键，不受教务改文案影响；缺键时退回比规范化的学期名。
     */
    val jwTermKey: String? = null,
)

/**
 * 学期序号：优先认名字里的「第1/第2（一/二）学期」，认不出来再按开学月份推。
 *
 * 「课表管理」的分组排序、开学年份的推算都用它，口径必须一致。
 */
val Semester.termIndex: Int
    get() {
        Regex("""第\s*([一二两12])\s*学期""").find(name)?.let { match ->
            return if (match.groupValues[1] == "二" || match.groupValues[1] == "两" || match.groupValues[1] == "2") {
                2
            } else {
                1
            }
        }
        // 名字里认不出来时退回开学月份；开学日未知就按「第 1 学期」（8 月后开学的惯例）。
        return if ((startDate?.monthValue ?: 9) >= 8) 1 else 2
    }

/** 学年区间「2026-2027」：优先取名字里的，认不出按开学日推（8 月后开学算当年）。 */
val Semester.academicYearRange: String
    get() {
        Regex("""(\d{4})\s*[-–—]\s*(\d{4})""").find(name)?.let {
            return "${it.groupValues[1]}-${it.groupValues[2]}"
        }
        val year = startDate?.year ?: LocalDate.now().year
        val start = if ((startDate?.monthValue ?: 9) >= 8) year else year - 1
        return "$start-${start + 1}"
    }

/**
 * 把各种写法的学期名收口成统一格式「2026-2027 第1学期」。
 *
 * 数据库写入（新建、教务导入、备份恢复）和界面展示都走这一处：
 * 「2026-2027学年第一学期」「2026-2027 学年 第 2 学期」「2026至2027第二学期」等
 * 变体统一成「学年区间 + 空格 + 第N学期」；认不出学年或第几学期的自定义名字
 * 原样返回（只去掉首尾空白），不硬套。
 */
fun normalizeSemesterName(raw: String): String {
    val name = raw.trim()
    val year = Regex("""(20\d{2})\s*[-–—至]\s*(20\d{2})""").find(name) ?: return name
    val term = Regex("""第\s*([一二两12])\s*学期""").find(name) ?: return name
    val index = if (term.groupValues[1] == "二" || term.groupValues[1] == "两" || term.groupValues[1] == "2") 2 else 1
    return "${year.groupValues[1]}-${year.groupValues[2]} 第${index}学期"
}

/**
 * 界面展示用的学期名，统一成「2026-2027 第1学期」。
 *
 * 库里可能存着教务原文的变体或旧数据，展示时按 [normalizeSemesterName] 重新拼，
 * 不照抄原文；认不出学年和第几学期的自定义名字原样返回，不硬套。
 */
val Semester.displayName: String
    get() = normalizeSemesterName(name)

/**
 * 开学年份：由「学年 + 第几学期」唯一确定，不给用户选。
 *
 * 国内学年就是 9 月到次年 8 月：第 1 学期（秋季）在前一年 9 月，第 2 学期（春季）在后一年 3 月，
 * 没有第三种可能。留一格年份滚轮只会让人滑出一张不存在的课表（周次、当前课表全跟着算飞）。
 */
val Semester.startYear: Int
    get() {
        val first = Regex("""(\d{4})""").find(academicYearRange)?.value?.toIntOrNull()
        return when {
            first != null -> if (termIndex == 2) first + 1 else first
            else -> startDate?.year ?: LocalDate.now().year
        }
    }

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
    /** 这条课程从哪来。导入对账靠它区分「能删的教务课程」和「永远不删的手动课程」。 */
    val origin: CourseOrigin = CourseOrigin.MANUAL,
)

/**
 * 课程来源。
 *
 * 只影响同步时的删除策略：教务这次没返回的 [JW] 课程会被移除，[MANUAL] 的一律留着。
 * 历史数据升级后统一算 [MANUAL]——宁可多留一门让用户自己删，也不让第一次同步误删。
 */
enum class CourseOrigin(val code: String) {
    MANUAL("manual"),
    JW("jw");

    companion object {
        fun fromCode(raw: String?): CourseOrigin =
            entries.firstOrNull { it.code == raw } ?: MANUAL
    }
}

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
    /**
     * 「当前课表」：用户在课表管理里点中的那张，全 App 只有这一个口径。
     *
     * 不再按日期自动推断——用户点哪张就是哪张，退出软件也记住。null 表示还没选
     * （新装、或者把选中的那张删掉了），这时课表页是空态，等用户自己选一张。
     *
     * 今日页与桌面挂件不直接跟它走：只有它今天确实在学期范围内才用它，否则落回
     * 「今天正在上的那张」（见 [activeSemesterFor]），换成一张旧课表不会影响今天看什么课。
     */
    val selectedSemesterId: String? = null,
    /**
     * 默认学期是否已经创建过（首次打开自动建的那次，或之后任何途径出现过学期）。
     * 只用来控制「自动建默认学期」只发生一次：之后用户把学期删光，不再自作主张重建。
     */
    val defaultSemesterCreated: Boolean = false,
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

/** 当前教学周，完全按开学日推算；开学日未知、超出范围都返回 null（不显示高亮、不标假期）。 */
fun currentTeachingWeek(semester: Semester?, today: LocalDate = LocalDate.now()): Int? {
    if (semester == null || semester.startDate == null) return null
    val week = teachingWeekOf(semester, today) ?: return null
    return week.takeIf { it in 1..semester.totalWeeks }
}

/** 今天是否落在这张课表的日期范围内：开学日 ~ 第 totalWeeks 周的最后一天。开学日未知时为 false。 */
fun Semester.covers(date: LocalDate): Boolean {
    val start = startDate ?: return false
    return !date.isBefore(start) && !date.isAfter(start.plusWeeks(totalWeeks.toLong()).minusDays(1))
}

/** 今天正在上的那张课表：多张重叠时取开学最晚的（越晚开学越是「当下这张」）。 */
fun List<Semester>.semesterCoveringToday(today: LocalDate = LocalDate.now()): Semester? =
    filter { it.covers(today) }.maxByOrNull { it.startDate ?: LocalDate.MIN }

/**
 * 今天该按哪张课表看课（今日页、桌面挂件同一口径）：用户选中的那张只要今天还在
 * 它的范围内就用它，否则落到「今天正在上的那张」；都没有就返回 null（没有今天的课表）。
 *
 * 这样「当前」只剩用户自己点的意思，而换一张旧课表也不会改变今天看到的内容——
 * 旧学期今天早就不在范围内，展示仍然跟着今天真正在上课的那张。
 */
fun List<Semester>.activeSemesterFor(
    selectedId: String?,
    today: LocalDate = LocalDate.now(),
): Semester? = firstOrNull { it.id == selectedId && it.covers(today) } ?: semesterCoveringToday(today)

/** 相对第一周周一的周次，早于第一周返回 null；不裁剪到 totalWeeks，便于区分「刚过完」和「刚要开始」。 */
private fun teachingWeekOf(semester: Semester, today: LocalDate): Int? {
    val start = semester.startDate ?: return null
    val days = java.time.temporal.ChronoUnit.DAYS
        .between(semesterWeekOneMonday(start), today)
    if (days < 0) return null
    return (days / 7).toInt() + 1
}
