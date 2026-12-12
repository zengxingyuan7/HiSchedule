package com.hischedule.app.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.shortLocation
import com.hischedule.app.ui.DOCK_BOTTOM_MARGIN
import com.hischedule.app.ui.DOCK_HEIGHT
import com.hischedule.app.ui.LocalTabVisible
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyScheduleHint
import com.hischedule.app.ui.components.RoundButtonIconSize
import com.hischedule.app.ui.components.RoundIconButton
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.PageNote
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.courseToneMap
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 今日页：只讲今天，按时间从早到晚排一遍。
 *
 * 和本周页的分工：本周页回答「这一周长什么样」（网格、翻周、看整门课）；
 * 这一页回答「今天接下来还有什么」（顺序、现在上到哪、还有多久）。所以这里没有网格、
 * 不能翻周、也不做昨天/明天——多出来的横向操作会把这两页读成同一页的两种排版。
 *
 * 课表口径和课前提醒一致（`reminderSemester`）：选中的那张今天在学期范围内就用它，
 * 否则用今天真正在上的那张；两者都没有才退回用户选中的那张（放假时也能看「今天原本有什么课」）。
 *
 * 时间来源是页面自己的每分钟 tick：既驱动「还剩 N 分钟」，也负责跨天后自动换成新的一天。
 * tick 只在 tab 可见时跑（[LocalTabVisible]），切走就停——后台页不该持续重组。
 */
@Composable
fun TodayScreen(
    vm: ScheduleViewModel,
    onOpenExams: () -> Unit,
    onOpenGrades: () -> Unit,
) {
    val reminderSemester by vm.reminderSemester.collectAsState()
    val selectedSemester by vm.selectedSemester.collectAsState()
    val reminderCourses by vm.reminderCourses.collectAsState()
    val selectedCourses by vm.selectedCourses.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val settings by vm.settings.collectAsState()

    // 页面要画的那张课表：先按提醒口径取，取不到再退回用户选中的那张。
    val semester = reminderSemester ?: selectedSemester
    // 两路课程各自只跟着自己的课表；选中那张和提醒那张是同一张时，用选中那份，
    // 免得多挂一条 flow 的收集。
    val courses = when {
        semester == null -> emptyList()
        semester.id == selectedSemester?.id -> selectedCourses
        else -> reminderCourses
    }

    val tabVisible = LocalTabVisible.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(tabVisible) {
        if (!tabVisible) return@LaunchedEffect
        while (true) {
            val current = LocalDateTime.now()
            now = current
            // 对齐到下一分钟：倒计时是按分钟读的，整分跳字比每 30 秒抖一次稳。
            val toNextMinute = 60_000L - (current.second * 1_000L + current.nano / 1_000_000L)
            delay(toNextMinute.coerceAtLeast(1_000L))
        }
    }

    val today = now.toLocalDate()
    val dayCourses = todayCourses(semester, courses, today)
    val slots = buildSlots(dayCourses, settings.periodTimes, today, now)
    // 时间线的颜色跟本周页取同一份「课名 → 配色」表：同一门课在两张页面上是同一个颜色。
    // 用创建顺序而不是哈希，十门课里才不会撞色。
    val tones = CourseTones
    val toneMap = remember(courses, tones) {
        courseToneMap(courses.sortedBy { it.id }.map { it.name }, tones)
    }
    // 只有三种行写状态那一句：正在上的、「刚上完的那一门」、以及紧接的下一门。
    // 每门课都挂一句倒计时 / 已结束，整页就变成一块秒表和一堆重复的「已结束」。
    val nextIndex = slots.indexOfFirst { it.state == SlotState.NEXT }
    val lastPastIndex = slots.indexOfLast { it.state == SlotState.PAST }

    val tomorrow = today.plusDays(1)
    val tomorrowCourses = todayCourses(semester, courses, tomorrow)

    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    ScrollPage(
        contentPadding = PaddingValues(
            // 页头那一行自己就是顶栏（64dp），从状态栏下方直接起排 —— 和本周页一样：
            // 再多垫一档，右上角那两颗圆钮就会比课表页低下去一截。
            top = 0.dp,
            // 页面内容停在 dock 上沿再往上留一档：dock 是浮层，滚到底时不该压住最后一行。
            bottom = navBar + DOCK_BOTTOM_MARGIN + DOCK_HEIGHT + AppSpacing.Xl,
        ),
        spacing = AppSpacing.Xl,
    ) {
        TodayHeader(
            today = today,
            onOpenExams = onOpenExams,
            onOpenGrades = onOpenGrades,
        )

        if (slots.isEmpty()) {
            EmptyScheduleHint(
                // 「有没有课表」和「今天有没有课」是两件事：一张表都没有时别急着说今天没课。
                text = when {
                    semester == null && semesters.orEmpty().isEmpty() -> "还没有课表"
                    semester == null -> "还没有选择课表"
                    else -> "今天没有课"
                },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            // 摘要贴着卡片上沿当分组标签：它是「下面这叠课」的注解，不是页头的第二行标题。
            // 放在页头里用主色写，会和「今日」抢同一层视觉。
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm)) {
                daySummary(slots)?.let { summary ->
                    Text(
                        text = summary,
                        fontSize = AppType.Footnote,
                        color = TextSecondary,
                        modifier = Modifier.padding(start = SettingsStyle.ScreenPadding + AppSpacing.Xs),
                    )
                }
                DayAgenda(
                    slots = slots,
                    nextIndex = nextIndex,
                    lastPastIndex = lastPastIndex,
                    toneMap = toneMap,
                    fallbackTone = tones.first(),
                )
            }
        }

        if (semester != null) {
            // 一句「明天」收尾：今天上完了还想知道明天要不要早起，不用切去本周页数格子。
            PageNote(
                text = if (tomorrowCourses.isEmpty()) {
                    "明天没有课"
                } else {
                    "明天 ${tomorrowCourses.size} 节课"
                },
            )
        }
    }
}

/**
 * 页头：大标题是星期几，下面一行小字是日期；右侧两颗圆钮进「考试」「成绩」。
 *
 * 和本周页同一套层级——那边大标题是「第 N 周」，这边是「周六」：
 * 两页都在回答「现在处在哪一天 / 哪一周」，大标题就该是那根时间刻度，而不是「今日」这种页名。
 * 学年、周次不在这里出现：想知道第几周去本周页看顶栏。
 *
 * 两颗按钮用本周页顶栏那套玻璃圆钮（[RoundIconButton]），不另造一种「今日页专属按钮」；
 * 它们和星期几同一行，随页头一起滚走——这是页头，不是固定顶栏。
 */
@Composable
private fun TodayHeader(
    today: LocalDate,
    onOpenExams: () -> Unit,
    onOpenGrades: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 和本周页顶栏同一套：行高 64dp、左右 20 / 16dp、两钮之间 12dp。
            // 两页右上角都是两颗圆钮，尺寸或边距差一点，来回切页时就能看见它们跳一下。
            .height(64.dp)
            .padding(start = AppSpacing.Xl, end = AppSpacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = WeekdayLabels[today.dayOfWeek.value - 1],
                // 和本周页「第 N 周」同一档字号（headlineSmall = 24sp）：
                // 两页大标题都是「现在处在哪一天 / 哪一周」，不该一个大一个小。
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                // 显式绑语义前景色：默认的 LocalContentColor 可能被上层固定成浅色模式的黑字。
                color = TextPrimary,
            )
            // 日期紧跟在大标题下面，不留额外间距——和本周页「第 N 周 / 课表名」两行同一套排法。
            Text(
                text = "${today.monthValue}月${today.dayOfMonth}日",
                fontSize = AppType.BodySmall,
                color = TextSecondary,
            )
        }
        RoundIconButton(onClick = onOpenExams) {
            Icon(
                imageVector = AppIcons.SquarePen,
                contentDescription = "考试",
                tint = InteractionInk,
                modifier = Modifier.size(RoundButtonIconSize),
            )
        }
        // 两颗圆钮之间 12dp，与本周页顶栏一致：8dp 时两枚的投影会连在一起，
        // 看着像一个长条按钮。
        Spacer(Modifier.width(AppSpacing.Md))
        RoundIconButton(onClick = onOpenGrades) {
            Icon(
                imageVector = AppIcons.ChartColumn,
                contentDescription = "成绩",
                tint = InteractionInk,
                modifier = Modifier.size(RoundButtonIconSize),
            )
        }
    }
}

/**
 * 今日课表：一张卡片里按时间排下来的时间轴。
 *
 * 左侧只写**开始时间**，中间是竖线 + 圆点，右侧是课名 / 地点 / 状态。
 * 时间线用课程自己的配色（和本周页那张课表格子一致），一眼就能把这一行和课表上的色块对上；
 * 线比点淡一档——整条线铺满原色会盖过课名，点必须留原色才认得出是哪门课。
 * 深浅只分两层：**课名永远是主色**，时间、地点、节次一律次色；
 * 「现在」再额外用字重和大一号的圆点压一层，不靠铺色块。
 * 已经上完的课只把时间列和色点退淡，课名不退——整行灰掉会让人以为这门课被取消了。
 */
@Composable
private fun DayAgenda(
    slots: List<TodaySlot>,
    nextIndex: Int,
    lastPastIndex: Int,
    toneMap: Map<String, CourseTone>,
    fallbackTone: CourseTone,
) {
    Surface(
        shape = RoundedCornerShape(AppRadius.Card),
        color = AppSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding),
    ) {
        Column(modifier = Modifier.padding(vertical = AppSpacing.Sm)) {
            slots.forEachIndexed { index, slot ->
                // 已上完的课和「还在前头」的课之间拉一条发丝线：时间轴的颜色在这里断开，
                // 但一条线比一次换色更像「分界」，扫一眼就知道今天还剩下几节。
                // 线从时间轴的右边起画，不横切时间轴本身——那根竖线要连着走。
                if (index > 0 &&
                    slots[index - 1].state == SlotState.PAST &&
                    slot.state != SlotState.PAST
                ) {
                    // 用全 App 统一的那条发丝线（SettingsDivider），不用自己拿 Box 铺色：
                    // 它是按屏幕密度折出来的 1 像素，和设置页、表单卡里的分割线同粗细。
                    // 从左内边距起画，时间列一起分——这条线切的是「今天」整行，不只是右边那截文字。
                    SettingsDivider(
                        start = SettingsStyle.RowPaddingStart,
                        end = SettingsStyle.RowPaddingEnd,
                    )
                }
                key(slot.course.id, index) {
                    AgendaRow(
                        slot = slot,
                        tone = toneMap[slot.course.name] ?: fallbackTone,
                        showStatus = slot.state == SlotState.NOW ||
                            slot.state == SlotState.PAST && index == lastPastIndex ||
                            index == nextIndex,
                    )
                }
            }
        }
    }
}

@Composable
private fun AgendaRow(
    slot: TodaySlot,
    tone: CourseTone,
    showStatus: Boolean,
) {
    // 行高由右侧文字块决定，时间列与竖线跟着它走（IntrinsicSize.Min）；
    // 竖线不挂上下内边距，几行之间才能连成一条。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(start = SettingsStyle.RowPaddingStart, end = SettingsStyle.RowPaddingEnd),
    ) {
        Column(
            modifier = Modifier
                .width(TimeColumnWidth)
                .padding(top = AppSpacing.Md),
            horizontalAlignment = Alignment.End,
        ) {
            // 只写开始时间：这一页回答的是「几点开始、接下来是什么」，
            // 结束时间要多看一眼才能换算成「还有多久下课」，那一句已经写在状态行里了。
            Text(
                text = slot.start?.format(TimeLabel).orEmpty(),
                fontSize = AppType.BodySmall,
                fontWeight = if (slot.state == SlotState.NOW) FontWeight.SemiBold else FontWeight.Medium,
                color = if (slot.state == SlotState.PAST) TextSecondary else TextPrimary,
                // 时间折行（08:1 / 0）是最难看的破相：列宽和单行约束一起兜住。
                maxLines = 1,
                softWrap = false,
            )
        }

        TimelineRail(state = slot.state, tone = tone)

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = AppSpacing.Md),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = slot.course.name,
                    fontSize = AppType.RowTitle,
                    fontWeight = if (slot.state == SlotState.NOW) FontWeight.SemiBold else FontWeight.Medium,
                    // 课名不退色：它是这一页要讲的事，灰掉会读成「这门课没了」。
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(AppSpacing.Sm))
                Text(
                    text = slot.periodLabel,
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                )
            }
            val location = shortLocation(slot.course.location)
            if (location.isNotEmpty()) {
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = location,
                    fontSize = AppType.BodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showStatus) {
                val status = slot.statusText()
                if (status != null) {
                    Spacer(Modifier.height(AppSpacing.Sm))
                    Text(
                        text = status,
                        fontSize = AppType.BodySmall,
                        fontWeight = if (slot.state == SlotState.NOW) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (slot.state == SlotState.NOW) TextPrimary else TextSecondary,
                    )
                }
            }
        }
    }
}

/**
 * 时间轴那一条：圆点落在课程时间那一行，竖线铺满整行，颜色取这门课的配色。
 *
 * 每一行都从行顶画到行底，不在首/末行收口：只有一门课时，首末是同一行，
 * 一旦「首行从圆点起、末行到圆点止」，线就整根消失，只剩一粒点。行与行之间本来就紧挨着，
 * 所以画满之后整条时间线是连贯的，颜色在每门课的交界处换。
 */
@Composable
private fun TimelineRail(state: SlotState, tone: CourseTone) {
    // 线比点淡：整条线铺满原色会压过课名，点留原色才认得出是哪门课。
    // 取 ink 而不是 header：header 是课表色块那层很淡的底（浅色模式下接近白），
    // 铺到 1dp 的线上几乎看不见；ink 是同一色相里能读的那一档，浅色深色模式下都成立。
    // 已经上完的那一段整体退成灰色：这节课的颜色在「过去」这件事面前不重要了，
    // 留着彩色反而会把视线从下面还没上的课拉走。
    val past = state == SlotState.PAST
    val lineColor = if (past) TextSecondary.copy(alpha = 0.22f) else tone.ink.copy(alpha = 0.38f)
    val dotColor = if (past) TextSecondary.copy(alpha = 0.5f) else tone.ink
    val dotRadius = if (state == SlotState.NOW) RailDotRadiusNow else RailDotRadius
    Box(
        modifier = Modifier
            .width(RailWidth)
            .fillMaxHeight(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val centerX = size.width / 2f
            val radiusPx = dotRadius.toPx()
            val dotCenterY = RailDotTop.toPx() + radiusPx
            val strokeWidth = AppSpacing.Hairline.toPx()
            // 线在圆点处断开画两段，不从点底下穿过去：
            // 点本身带透明度（已上完的那段只有 0.5），线铺在下面会透出来，看着像点和线叠在一起。
            drawLine(
                color = lineColor,
                start = Offset(centerX, 0f),
                end = Offset(centerX, dotCenterY - radiusPx),
                strokeWidth = strokeWidth,
            )
            drawLine(
                color = lineColor,
                start = Offset(centerX, dotCenterY + radiusPx),
                end = Offset(centerX, size.height),
                strokeWidth = strokeWidth,
            )
            drawCircle(
                color = dotColor,
                radius = radiusPx,
                center = Offset(centerX, dotCenterY),
            )
        }
    }
}

// ── 数据 ──────────────────────────────────────────────────────────────────

/** 一门课在今天这一刻处在哪一段。 */
private enum class SlotState { PAST, NOW, NEXT }

/** 时间轴的一行：课程 + 起止时刻 + 当前状态 + 倒计时。 */
private class TodaySlot(
    val course: Course,
    val start: LocalTime?,
    val end: LocalTime?,
    val state: SlotState,
    val remainingMinutes: Long,
    val untilStartMinutes: Long,
) {
    /** 「第1-2节」：起止节次相同就只写一节。 */
    val periodLabel: String = if (course.startPeriod == course.endPeriod) {
        "第${course.startPeriod}节"
    } else {
        "第${course.startPeriod}-${course.endPeriod}节"
    }

    /** 状态那一句：现在 / 已结束 / 还有多久开始。 */
    fun statusText(): String? = when (state) {
        SlotState.PAST -> "已结束"
        // 不足一分钟时不要说「还剩 0 分钟」：那一刻已经在下课铃上了。
        SlotState.NOW -> if (remainingMinutes <= 0) {
            "上课中 · 即将下课"
        } else {
            "上课中 · 还剩 $remainingMinutes 分钟"
        }
        SlotState.NEXT -> if (untilStartMinutes <= 0) "即将开始" else "$untilStartMinutes 分钟后开始"
    }
}

/**
 * 某一天要上的课：按星期几 + 教学周过滤，再按节次从早到晚排。
 *
 * 开学日未知时周次无从算起，这时不再按周次过滤（宁可多显示，也不让课凭空消失）；
 * 开学日已知但今天落在学期范围外（放假）时返回空——那几天本来就没有课。
 */
private fun todayCourses(
    semester: Semester?,
    courses: List<Course>,
    date: LocalDate,
): List<Course> {
    if (semester == null) return emptyList()
    val week = currentTeachingWeek(semester, date)
    if (semester.startDate != null && week == null) return emptyList()
    val weekday = date.dayOfWeek.value
    return courses
        .filter { course ->
            course.dayOfWeek == weekday &&
                (week == null || week in WeekExpression.parse(course.weeksExpr, semester.totalWeeks))
        }
        .sortedWith(compareBy({ it.startPeriod }, { it.endPeriod }))
}

private fun buildSlots(
    courses: List<Course>,
    periodTimes: List<PeriodTime>,
    today: LocalDate,
    now: LocalDateTime,
): List<TodaySlot> {
    if (courses.isEmpty()) return emptyList()
    val byPeriod = periodTimes.associateBy { it.period }
    return courses.map { course ->
        val start = byPeriod[course.startPeriod]?.start
        val end = byPeriod[course.endPeriod]?.end
        val startAt = start?.let { LocalDateTime.of(today, it) }
        val endAt = end?.let { LocalDateTime.of(today, it) }
        val state = when {
            endAt != null && !now.isBefore(endAt) -> SlotState.PAST
            startAt != null && !now.isBefore(startAt) -> SlotState.NOW
            else -> SlotState.NEXT
        }
        TodaySlot(
            course = course,
            start = start,
            end = end,
            state = state,
            remainingMinutes = endAt?.let { minutesUntil(now, it) } ?: 0L,
            untilStartMinutes = startAt?.let { minutesUntil(now, it) } ?: 0L,
        )
    }
}

/** 向上取整到分钟：08:10 的课在 08:09:01 显示「1 分钟后开始」，不显示「0」。 */
private fun minutesUntil(from: LocalDateTime, to: LocalDateTime): Long {
    val seconds = Duration.between(from, to).seconds
    if (seconds <= 0) return 0
    return (seconds + 59) / 60
}

/** 摘要行：「今天 3 节课 · 08:10 – 11:50」；没有时间的课只报节数。 */
private fun daySummary(slots: List<TodaySlot>): String? {
    if (slots.isEmpty()) return null
    return "今天 ${slots.size} 节课"
}

// ── 尺寸与文案 ─────────────────────────────────────────────────────────────

/** 时间列宽度：按「08:10」在 13sp 下不折行留够，再宽就开始挤压课名。 */
private val TimeColumnWidth = 48.dp

/** 时间轴那一列的宽度：圆点居中，右侧要给课名留出半个格子的呼吸，否则圆点像项目符号。 */
private val RailWidth = AppSpacing.Xl

/** 圆点中心到行顶的距离：对齐右侧课名第一行（行首内边距 12dp + 半行字高）。 */
private val RailDotTop = AppSpacing.Xl

/** 圆点半径。进行中的圆点大一号，是这一行唯一的强调，不再铺色块。 */
private val RailDotRadius = 3.dp
private val RailDotRadiusNow = 5.dp

private val TimeLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
/** 页头大标题用的星期几个字：只写「周六」，不写「星期六」——三个字已经够读，四个字显得笨重。 */
private val WeekdayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
