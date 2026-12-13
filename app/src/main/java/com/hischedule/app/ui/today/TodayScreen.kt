package com.hischedule.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTag
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.FlatIconAction
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.Divider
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
 * 今日页：只讲今天，一条时间轴从早到晚。
 *
 * 页面只有三层：页头一行上下文（问候 · 日期 · 星期 · 周次）→ 三个固定入口 → 今天的时间轴。
 * 和本周页的分工不变：本周页回答「这一周长什么样」，这一页回答「现在上到哪、之后还有什么」。
 *
 * 时间轴本身就是「现在」的答案：进行中的那一行在轴上原地放大、铺浅色、报倒计时，
 * 不再另开一张现在卡——同一门课只说一次，用户读的是同一条线。
 *
 * 课表口径和课前提醒一致（`reminderSemester`）：选中的那张今天在学期范围内就用它，
 * 否则用今天真正在上的那张；两者都没有才退回用户选中的那张。
 *
 * 时间来源是页面自己的每分钟 tick：既驱动倒计时和「现在」细线，也负责跨天后自动换成新的一天。
 * tick 只在 tab 可见时跑（[LocalTabVisible]），切走就停——后台页不该持续重组。
 */
@Composable
fun TodayScreen(
    vm: ScheduleViewModel,
    onOpenExams: () -> Unit,
    onOpenGrades: () -> Unit,
    onOpenEmptyRooms: () -> Unit,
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
    val slots = buildSlots(todayCourses(semester, courses, today), settings.periodTimes, today, now)
    // 同一门课在今日页和本周页是同一个颜色，时间轴上的圆点也靠它认。
    val tones = CourseTones
    val toneMap = remember(courses, tones) {
        courseToneMap(courses.sortedBy { it.id }.map { it.name }, tones)
    }

    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    ScrollPage(
        contentPadding = PaddingValues(
            // 顶部留白由页头自己带，这里不再重复垫一档。
            top = 0.dp,
            // 页面内容停在 dock 上沿再往上留一档：dock 是浮层，滚到底时不该压住最后一行。
            bottom = navBar + DOCK_BOTTOM_MARGIN + DOCK_HEIGHT + AppSpacing.Xl,
        ),
    ) {
        // 顶部是一整块「今天」抬头：问候 + 日期 + 三个入口。
        // 以前页头只是一行 12sp 小字，上半截靠留白撑；收成一块后，下面的时间轴才有依托。
        TodayHeaderModule(
            now = now,
            today = today,
            semester = semester,
            onOpenEmptyRooms = onOpenEmptyRooms,
            onOpenExams = onOpenExams,
            onOpenGrades = onOpenGrades,
        )
        Spacer(Modifier.height(AppSpacing.Md))

        if (slots.isEmpty()) {
            // 空态继续用与本周页同款的那张卡：这是「确实没有课」，不是这一页的另一种版式。
            Surface(
                shape = RoundedCornerShape(AppRadius.Card),
                color = AppSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsStyle.ScreenPadding),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = EmptyCardMinHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyScheduleHint(
                        // 「有没有课表」和「今天有没有课」是两件事：一张表都没有时别急着说今天没课。
                        text = when {
                            semester == null && semesters.orEmpty().isEmpty() -> "还没有课表"
                            semester == null -> "还没有选择课表"
                            else -> "今天没有课"
                        },
                        modifier = Modifier.padding(AppSpacing.Xl),
                    )
                }
            }
        } else {
            TodayTimeline(
                slots = slots,
                now = now,
                toneMap = toneMap,
                fallbackTone = tones.first(),
            )
        }
    }
}

/**
 * 顶部模块：问候 + 日期 + 三个入口，收在同一张白卡里。
 *
 * 以前页头只是一行 12sp 小字，上半截是靠留白撑着的；问候语单独放大成一块「今天」的抬头，
 * 下面的时间轴才有依托。模块按内容长，不固定高度；还没有课表时不摆入口，只留问候 + 日期。
 * 学期名和周次都不进这一页——那是「这行日期属于哪张课表 / 第几周」的注脚，本周页顶栏已经写着。
 */
@Composable
private fun TodayHeaderModule(
    now: LocalDateTime,
    today: LocalDate,
    semester: Semester?,
    onOpenEmptyRooms: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenGrades: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(AppRadius.Card),
        color = AppSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = SettingsStyle.ScreenPadding,
                end = SettingsStyle.ScreenPadding,
                top = AppSpacing.Xl,
            ),
    ) {
        Column(modifier = Modifier.padding(AppSpacing.Lg)) {
            Text(
                text = greetingText(now.hour),
                fontSize = AppType.Hero,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.height(AppSpacing.Xs))
            Text(
                text = "${today.monthValue}月${today.dayOfMonth}日 " +
                    WeekdayLabels[today.dayOfWeek.value - 1],
                fontSize = AppType.BodySmall,
                lineHeight = 18.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (semester != null) {
                Spacer(Modifier.height(AppSpacing.Lg))
                TodayShortcuts(
                    onOpenEmptyRooms = onOpenEmptyRooms,
                    onOpenExams = onOpenExams,
                    onOpenGrades = onOpenGrades,
                )
            }
        }
    }
}

/**
 * 今天的时间轴：一节课一行，一条竖线贯到底。
 *
 * 不再拆成「现在卡 + 接下来」两套说法：进行中就在轴上原地强调（圆点加大、时间用课程色、
 * 行底铺一层很浅的课程色、倒计时同行），用户读的是同一条线，不是两个模块。
 * 已结束的课压成一行灰字，保留今天的轨迹；「现在」细线插在最后一节已结束和第一节未结束之间。
 */
@Composable
private fun TodayTimeline(
    slots: List<TodaySlot>,
    now: LocalDateTime,
    toneMap: Map<String, CourseTone>,
    fallbackTone: CourseTone,
) {
    // 第一条还没结束的课：现在线画在它前面；今天全上完了就不画。
    val markerIndex = slots.indexOfFirst { it.state != SlotState.PAST }

    Surface(
        shape = RoundedCornerShape(AppRadius.Card),
        color = AppSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding),
    ) {
        Column(modifier = Modifier.padding(vertical = AppSpacing.Sm)) {
            slots.forEachIndexed { index, slot ->
                if (index == markerIndex) {
                    NowMarker(now = now)
                }
                key(slot.course.id, index) {
                    TimelineRow(
                        slot = slot,
                        tone = toneMap[slot.course.name] ?: fallbackTone,
                    )
                }
            }
        }
    }
}

/**
 * 「现在」细线：左列是现在时刻，轴线继续往下走，内容区一条发丝线。
 *
 * 它只负责回答「我走到哪了」，不承担倒计时——倒计时属于进行中那一行本身。
 */
@Composable
private fun NowMarker(now: LocalDateTime) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(NowMarkerHeight)
            .padding(start = SettingsStyle.RowPaddingStart, end = SettingsStyle.RowPaddingEnd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.width(TimeColumnWidth),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = "现在",
                fontSize = AppType.Footnote,
                color = TextSecondary,
            )
            Text(
                text = now.format(TimeLabel),
                fontSize = AppType.Footnote,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
            )
        }
        TimelineRail(modifier = Modifier.fillMaxHeight())
        Spacer(Modifier.width(AppSpacing.Sm))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(AppSpacing.Hairline)
                .background(Divider),
        )
    }
}

/**
 * 一节课在时间轴上的样子。
 *
 * 三种状态只差在「读它的顺序」：已结束只留时间和课名（一行灰字）；未开始是课名 + 节次地点；
 * 进行中再多一层浅色底、加大的圆点和一句「还剩 X 分钟」。底色只给进行中，整页只有一个焦点。
 */
@Composable
private fun TimelineRow(slot: TodaySlot, tone: CourseTone) {
    val isNow = slot.state == SlotState.NOW
    val isPast = slot.state == SlotState.PAST
    val start = slot.start
    val end = slot.end

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(start = SettingsStyle.RowPaddingStart, end = SettingsStyle.RowPaddingEnd),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier
                .width(TimeColumnWidth)
                .padding(top = if (isNow) AppSpacing.Md else AppSpacing.Sm),
            horizontalAlignment = Alignment.End,
        ) {
            if (start != null) {
                Text(
                    text = start.format(TimeLabel),
                    fontSize = if (isPast) AppType.Footnote else AppType.BodySmall,
                    fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        isNow -> tone.ink
                        isPast -> TextSecondary
                        else -> TextPrimary
                    },
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (!isPast && end != null) {
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = end.format(TimeLabel),
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        TimelineRail(
            modifier = Modifier.fillMaxHeight(),
            dotColor = if (isPast) TextSecondary.copy(alpha = PastDotAlpha) else tone.ink,
            dotSize = when {
                isNow -> NowDotSize
                isPast -> PastDotSize
                else -> DotSize
            },
            dotTop = if (isNow) NowDotTop else DotTop,
            ringColor = if (isNow) AppSurface else null,
        )
        Spacer(Modifier.width(AppSpacing.Sm))

        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (isNow) {
                        Modifier
                            .background(tone.body, RoundedCornerShape(AppRadius.Media))
                            .padding(AppSpacing.Md)
                    } else {
                        Modifier.padding(vertical = AppSpacing.Sm)
                    },
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = slot.course.name,
                    fontSize = when {
                        isNow -> AppType.Title
                        isPast -> AppType.Body
                        else -> AppType.RowTitle
                    },
                    fontWeight = when {
                        isNow -> FontWeight.SemiBold
                        isPast -> FontWeight.Normal
                        else -> FontWeight.Medium
                    },
                    color = if (isPast) TextSecondary else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isNow) {
                    Spacer(Modifier.width(AppSpacing.Sm))
                    AppTag(text = "进行中", container = AppSurface, content = tone.ink)
                }
            }
            if (!isPast) {
                Spacer(Modifier.height(AppSpacing.Xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = rowMeta(slot),
                        fontSize = AppType.Footnote,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    val countdown = nowCountdown(slot)
                    if (countdown != null) {
                        Spacer(Modifier.width(AppSpacing.Sm))
                        Text(
                            text = countdown,
                            fontSize = AppType.BodySmall,
                            fontWeight = FontWeight.Medium,
                            color = tone.ink,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 轴线与圆点：竖线用中性色从头贯到尾，圆点才带课程色。
 *
 * 以前整条线跟着每门课变色，一天看下来像几条彩带；现在线只负责「连续」，
 * 颜色集中在每个节次的那个点上，进行中的点再大一圈、套一圈底色。
 */
@Composable
private fun TimelineRail(
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    dotSize: Dp = DotSize,
    dotTop: Dp = DotTop,
    ringColor: Color? = null,
) {
    Box(modifier = modifier.width(RailWidth).fillMaxHeight()) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .width(RailLineWidth)
                .fillMaxHeight()
                .background(Divider),
        )
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = dotTop)
                    .size(dotSize)
                    .background(dotColor, CircleShape)
                    .then(
                        if (ringColor != null) {
                            Modifier.border(RailRingWidth, ringColor, CircleShape)
                        } else {
                            Modifier
                        },
                    ),
            )
        }
    }
}

/**
 * 顶部模块里的三个入口：三列扁平图标入口，图标在上、文字在下，64dp 高。
 *
 * 这三个是页面级功能，不是说明文字：16dp 图标 + 一行小字会被当成备注，
 * 所以用 `FlatIconAction` 给足图标和点击区，三列横铺，和问候语同处一张白卡。
 * 有课没课都在这里，不跟内容长度跑到页尾，也不换成另一种形状。
 *
 * 还没有课表时不出这一排——没有课表，考试 / 成绩 / 空教室点进去都没有内容。
 */
@Composable
private fun TodayShortcuts(
    onOpenEmptyRooms: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenGrades: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlatIconAction(
            icon = AppIcons.Door,
            text = "空教室",
            onClick = onOpenEmptyRooms,
        )
        FlatIconAction(
            icon = AppIcons.ClipboardCheck,
            text = "考试",
            onClick = onOpenExams,
        )
        FlatIconAction(
            icon = AppIcons.ChartColumn,
            text = "成绩",
            onClick = onOpenGrades,
        )
    }
}

// ── 数据 ──────────────────────────────────────────────────────────────────

/** 一门课在今天这一刻处在哪一段。 */
private enum class SlotState { PAST, NOW, NEXT }

/** 时间轴的一行：课程 + 起止时刻 + 当前状态 + 剩余分钟。 */
private class TodaySlot(
    val course: Course,
    val start: LocalTime?,
    val end: LocalTime?,
    val state: SlotState,
    val remainingMinutes: Long,
) {
    /** 「第1-2节」：起止节次相同就只写一节。 */
    val periodLabel: String = if (course.startPeriod == course.endPeriod) {
        "第${course.startPeriod}节"
    } else {
        "第${course.startPeriod}-${course.endPeriod}节"
    }
}

/** 时间轴副行：`第3-4节 · 主楼 A101`；时间已经在左列，这里不重复。 */
private fun rowMeta(slot: TodaySlot): String {
    val location = shortLocation(slot.course.location).ifBlank { null }
    return listOfNotNull(slot.periodLabel, location).joinToString(" · ")
}

/** 进行中那一行右下角的倒计时；没配结束时间或已经上完时不报。 */
private fun nowCountdown(slot: TodaySlot): String? {
    if (slot.state != SlotState.NOW) return null
    if (slot.end == null) return null
    return if (slot.remainingMinutes <= 0) {
        "即将下课"
    } else {
        "还剩 ${durationText(slot.remainingMinutes)}"
    }
}

/**
 * 时长的读法：不足一小时只报分钟（「35 分钟」），超过一小时先报小时再补分钟（「1 小时 12 分钟」）。
 * 整小时不补「0 分钟」（「2 小时」）。
 */
private fun durationText(minutes: Long): String {
    if (minutes < 60) return "$minutes 分钟"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0L) "$hours 小时" else "$hours 小时 $rest 分钟"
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
        )
    }
}

/** 向上取整到分钟：08:10 的课在 08:09:01 显示「1 分钟」，不显示「0」。 */
private fun minutesUntil(from: LocalDateTime, to: LocalDateTime): Long {
    val seconds = Duration.between(from, to).seconds
    if (seconds <= 0) return 0
    return (seconds + 59) / 60
}

/**
 * 页头第一段：按时段问候。
 *
 * 边界按「人的一天」而不是按整点平均切：5–11 早上、11–13 中午、13–18 下午、
 * 18–23 晚上，剩下的是深夜。0–4 点写「夜深了」而不是「早上好」——
 * 那个点还在看课表的人，被问候「早上好」只会觉得这行字没在读表。
 */
private fun greetingText(hour: Int): String = when (hour) {
    in 5..10 -> "早上好"
    in 11..12 -> "中午好"
    in 13..17 -> "下午好"
    in 18..22 -> "晚上好"
    else -> "夜深了"
}

// ── 尺寸与文案 ─────────────────────────────────────────────────────────────

/** 时间列宽度：按「08:10」在 13sp 下不折行留够，再宽就开始挤压课名。 */
private val TimeColumnWidth = 48.dp

/** 轴列宽度：竖线在正中，左边留给时间列，右边留 8dp 给内容。 */
private val RailWidth = 20.dp

private val RailLineWidth = 1.dp
private val RailRingWidth = 2.dp

private val DotSize = 6.dp
private val PastDotSize = 5.dp
private val NowDotSize = 10.dp

/** 圆点顶部位置：对齐课名第一行中心（标准行 8 + 10 - 3）。 */
private val DotTop = 15.dp

/** 进行中那一行内容顶到 12dp，课名 24sp 行高，10dp 圆点对齐它的中心。 */
private val NowDotTop = 19.dp

private const val PastDotAlpha = 0.35f

private val NowMarkerHeight = 36.dp

/**
 * 没课时那张空态卡的最小高度。
 *
 * 320dp 让卡片在常见的 780dp 高屏上占住页头与 dock 之间的大半，
 * 和参考图里「没课也是一张撑满的卡」一致；内容一多会自己往下长，不会截断。
 */
private val EmptyCardMinHeight = 320.dp

private val TimeLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
/** 页头日期行用的星期几个字：只写「周六」，不写「星期六」——三个字已经够读，四个字显得笨重。 */
private val WeekdayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
