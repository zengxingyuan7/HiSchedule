package com.hischedule.app.ui.widget

import android.content.Context
import com.hischedule.app.data.ScheduleRepository
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.activeSemesterFor
import com.hischedule.app.domain.semesterWeekOneMonday
import com.hischedule.app.domain.shortLocation
import com.hischedule.app.ui.theme.assignCourseColorIndexes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 挂件要显示的内容：**只装已经算好的字符串**，不含任何业务判断。
 *
 * 分成「读库」和「画（Glance）」两层：Glance 那层跑在桌面进程里，拿不到 ViewModel、
 * 也没法单测；而「今天还剩哪几节、每节写什么」是纯计算，可以（也应该）单独测——
 * 挂件最容易错的地方就是「课上完了还挂在桌面上」。
 */
internal data class WidgetState(
    /** 顶栏左侧：`12.14 周一 · 第16周`；开学日未知时没有「第16周」那半截。 */
    val header: String,
    /**
     * 顶栏右侧：`还有 4 节` = 今天还没上完的**全部**节数（含正在上的那节）。
     * 没有剩余课程时为空串。
     *
     * 口径（2026-12-15 定稿）：挂件放不下的课收不进网格，只剩顶栏这一个数字，
     * 所以它必须等于「今天剩余总数」——用户看到 2 块、顶栏写「还有 3 节」就知道还有 1 块没画出来。
     * 曾经只数「还没开始的」，结果网格里进行中那块 + 顶栏数字两处对不上。
     */
    val countLabel: String,
    /** 正在上的那一节（`start <= now < end`）；没有则 null。多节重叠时取开始最晚的。 */
    val ongoing: WidgetSlot? = null,
    /** 还没开始的课，按开始时间从早到晚。 */
    val slots: List<WidgetSlot>,
    /** 一块课都没有时的说明（「今天的课都上完了」/「还没有选择课表」）。 */
    val emptyText: String? = null,
) {
    val isEmpty: Boolean get() = ongoing == null && slots.isEmpty()
}

/**
 * 一块课：课名 + 一行「时间 地点」。
 *
 * 时间与地点并排同一行（照 Wakeup 那版）：课名 + 这一行刚好塞进 58dp；
 * 拆成三行会让一块课占掉两倍面积，而地点本来扫一眼就够。
 */
internal data class WidgetSlot(
    val name: String,
    val timeLabel: String,
    /** 下课时刻（`HH:mm`）：正在上的主块显示「进行中 · 至 11:00」。 */
    val endsAt: String = "",
    val location: String,
    /** 取色下标（0..11），由课名在学期里的先后顺序决定：同一门课永远同一个色。 */
    val toneIndex: Int,
)

private val WidgetTime: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private val WeekdayNames = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** `12.14 周一`：挂件顶栏最左边那半截。 */
internal fun dateLabel(today: LocalDate): String =
    "${today.monthValue}.${today.dayOfMonth} ${WeekdayNames[today.dayOfWeek.value - 1]}"

/**
 * 读库并算出挂件内容。库还没建、查询异常时返回一句「还没有选择课表」的空态。
 *
 * 不把异常抛给桌面：挂件崩了桌面只会显示一块空白，比一句提示糟得多。
 */
internal suspend fun loadWidgetState(
    context: Context,
    now: LocalDateTime = LocalDateTime.now(),
    toneCount: Int = 12,
): WidgetState = withContext(Dispatchers.IO) {
    val today = now.toLocalDate()
    runCatching {
        val repo = ScheduleRepository.get(context)
        val settings = repo.userSettings.first()
        val semesters = repo.semesters.first()
        // 和今日页同一口径：先取「今天正在上的那张」，取不到再退回用户选中的那张。
        //
        // 不能只认 activeSemesterFor：`covers()` 在 startDate == null 时恒 false，
        // 而导课没拿到校历、或手动建的表没设开学日时 startDate 正是 null。今日页靠
        // `activeSemester ?: selectedSemester` 照常显示课程，挂件若只认 active，
        // 会一直显示「还没有选择课表」。假期时退回选中那张后由 buildState 给出
        // 「学期已结束 / 还没开始」，而不是误报成没选课表。
        val selected = semesters.firstOrNull { it.id == settings.selectedSemesterId }
        val semester = semesters.activeSemesterFor(settings.selectedSemesterId, today) ?: selected
            ?: return@runCatching WidgetState(
                header = dateLabel(today),
                countLabel = "",
                ongoing = null,
                slots = emptyList(),
                emptyText = if (semesters.isEmpty()) "还没有课表" else "还没有选择课表",
            )
        val courses = repo.courses(semester.id).first()
        buildState(semester, courses, settings.periodTimes, now, toneCount)
    }.getOrElse {
        WidgetState(
            header = dateLabel(today),
            countLabel = "",
            ongoing = null,
            slots = emptyList(),
            emptyText = "还没有选择课表",
        )
    }
}

/** 挂件对「这一天在学期里的位置」的判断；开学日未知时无法判断。 */
internal enum class WidgetTermState { UNKNOWN, BEFORE, DURING, AFTER }

/**
 * 与今日页 `todayCourses` 同一口径：
 * - `startDate == null` → [WidgetTermState.UNKNOWN]，不按周过滤（宁可多显示，不让课消失）；
 * - 已知开学日 → 用 `currentTeachingWeek` 判在学期内 / 开学前 / 学期后。
 *
 * 不能只看 `currentTeachingWeek == null`：它对「开学前」和「学期结束后」都返回 null，
 * 挂件会把这两种情况误当成「没有开学日」，继续列出当天所有课。
 */
internal fun Semester?.termStateOn(date: LocalDate): WidgetTermState {
    if (this == null) return WidgetTermState.UNKNOWN
    val start = startDate ?: return WidgetTermState.UNKNOWN
    if (currentTeachingWeek(this, date) != null) return WidgetTermState.DURING
    return if (date.isBefore(semesterWeekOneMonday(start))) {
        WidgetTermState.BEFORE
    } else {
        WidgetTermState.AFTER
    }
}

/**
 * 纯计算：某学期的全部课程 → 今天还没上完的那几块。
 *
 * 抽出来是为了能单测——[loadWidgetState] 要 Context、要读库，测不了。
 *
 * @param toneCount 课程色板容量（`AppColors.courseTones.size`）；传 0 表示不打色号。
 */
internal fun buildState(
    semester: Semester,
    courses: List<Course>,
    periodTimes: List<PeriodTime>,
    now: LocalDateTime,
    toneCount: Int = 12,
): WidgetState {
    val today = now.toLocalDate()
    val term = semester.termStateOn(today)
    val week = currentTeachingWeek(semester, today)
    val header = if (week != null) "${dateLabel(today)} · 第${week}周" else dateLabel(today)

    // 库里一门课是多行（每个上课时段一行）：今天要上的，是「星期对得上、这一周也上」的那些行。
    // 学期前 / 学期后一律没有课（`week == null` 只表示「算不出周次」，不能绕过周过滤）；
    // 只有 startDate 未知（UNKNOWN）时才不做周过滤，和今日页一致。
    val todays = if (term == WidgetTermState.BEFORE || term == WidgetTermState.AFTER) {
        emptyList()
    } else {
        courses.filter { course ->
            course.dayOfWeek == today.dayOfWeek.value &&
                (week == null || week in WeekExpression.parse(course.weeksExpr, semester.totalWeeks))
        }
    }
    // 同一门课排了两段（1-2 节与 3-4 节分开存）就显示成两块：合并要先判断「是否连续」，
    // 很容易把同名但不同段的课并掉。桌面上一块一块反而更好扫。
    val nowTime = now.toLocalTime()
    val remaining = todays
        .mapNotNull { course -> slotOf(course, periodTimes) }
        .filter { it.end.isAfter(nowTime) }
        .sortedBy { it.start }

    // 色号与课表页 / 今日页同一口径：冲突感知分配（同一天 · 节次相交 · 周次相交的课不同色）。
    // 这里必须调同一个函数，不能自己按课名顺序取模，否则桌面上那块的色会和课表里那门课对不上。
    val indexByName = assignCourseColorIndexes(courses, semester.totalWeeks, toneCount)
    fun colored(item: TimedSlot): WidgetSlot {
        val index = indexByName[item.slot.name] ?: 0
        return item.slot.copy(toneIndex = if (toneCount > 0) index % toneCount else 0)
    }

    // 正在上的那一节单拎出来做主块；其余（还没开始）才进下面的等大网格和「还有 N 节」计数。
    // 正在上的判断用 [start, end)：开始时刻之前算「下一节」，结束时刻起就不再是「还剩」。
    // 重叠两节（调课/坏数据）取开始最晚的那节——那才是此刻真正在上的。
    val ongoingItem = remaining.lastOrNull { !it.start.isAfter(now.toLocalTime()) }
    val ongoing = ongoingItem?.let(::colored)
    val slots = remaining.filter { it !== ongoingItem }.map(::colored)

    return WidgetState(
        header = header,
        // 数「还没上完」的全部节数（含进行中）：网格放不下的课只剩这个数字能表达，
        // 必须和 remaining.size 一致，用户才能从「看到 2 块 / 还有 3 节」推出有 1 块没画。
        countLabel = if (remaining.isEmpty()) "" else "还有 ${remaining.size} 节",
        ongoing = ongoing,
        slots = slots,
        // 今天本来就一节课都没有时说「都上完了」，会让人以为弄错了。
        // 只有正在上的那节、没有后续课时不算空：正文有主块，不该说「都上完了」。
        // 学期前 / 学期后 / 空课表分别给一句准确的话，不能一律「今天没有课」。
        emptyText = when {
            ongoing != null || slots.isNotEmpty() -> null
            term == WidgetTermState.BEFORE -> "学期还没开始"
            term == WidgetTermState.AFTER -> "学期已结束"
            courses.isEmpty() -> "这张课表还没有课程"
            todays.isNotEmpty() -> "今天的课都上完了"
            else -> "今天没有课"
        },
    )
}

/** 一门课 → 开始时刻 + 挂件块 + 结束时刻；节次超出作息表范围的行直接丢掉（坏数据）。 */
private fun slotOf(course: Course, periodTimes: List<PeriodTime>): TimedSlot? {
    val start = periodTimes.firstOrNull { it.period == course.startPeriod }?.start ?: return null
    val end = periodTimes.firstOrNull { it.period == course.endPeriod }?.end ?: return null
    return TimedSlot(
        start = start,
        end = end,
        slot = WidgetSlot(
            name = course.name,
            timeLabel = "${start.format(WidgetTime)}-${end.format(WidgetTime)}",
            endsAt = end.format(WidgetTime),
            // 挂件格子窄，用短地点（去掉「湖光校区」这类前缀），和课表格子同一套处理。
            location = shortLocation(course.location),
            toneIndex = 0,
        ),
    )
}

private data class TimedSlot(val start: java.time.LocalTime, val end: java.time.LocalTime, val slot: WidgetSlot)
