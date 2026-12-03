package com.hischedule.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.R
import com.hischedule.app.CrashMarker
import com.hischedule.app.FirstRunMarker
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.semesterWeekOneMonday
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.courseToneMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val WEEKDAYS = listOf("一", "二", "三", "四", "五", "六", "日")
private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 主页：日期条 + 一周七天的胶囊 + 一张白色大卡片。
 *
 * 版式参考主流课表 App 的首页：上面一行「几月几日 第几周 ｜ 周几」加学期名，
 * 下面七个可点的日期胶囊（今天默认选中，深色反白），再往下是一整块白色卡片放当天的课。
 */
@Composable
fun HomeScreen(vm: ScheduleViewModel) {
    val courses by vm.courses.collectAsState()
    // 主页只用到作息时间，就别订阅整份 settings：周课表每次翻周都会写「上次浏览的周次」，
    // 整份订阅会让主页跟着白重组一轮。distinctUntilChanged 挡住值相等但引用不同的发射
    // （DataStore 每次都重新 decodePeriods 出新 List，不去重的话 parked 的首页照样重录）。
    val periodTimes by remember { vm.settings.map { it.periodTimes }.distinctUntilChanged() }
        .collectAsState(DEFAULT_PERIOD_TIMES)
    val settings = remember(periodTimes) { UserSettings(periodTimes = periodTimes) }
    val semester by vm.currentSemester.collectAsState(initial = null)

    val today = LocalDate.now()
    val week = currentTeachingWeek(semester, today)
    val totalWeeks = semester?.totalWeeks ?: DEFAULT_SEMESTER_WEEKS
    // 与周课表共用同一套配色，同一门课在两个页面颜色一致。
    val toneMap = remember(courses) { courseToneMap(courses.sortedBy { it.id }.map { it.name }) }

    // 本周周一：有学期就用学期锚点换算，没有学期退回自然周（周一开头）。
    val monday = remember(semester?.id, week, today) {
        val anchor = semester?.let { semesterWeekOneMonday(it.startDate) }
        if (anchor != null && week != null) anchor.plusWeeks((week - 1).toLong())
        else today.minusDays((today.dayOfWeek.value - 1).toLong())
    }

    var selectedDay by remember { mutableStateOf(today.dayOfWeek.value) }
    // 换了周（或换了学期）就回到今天；点过别的日期时不要被重置掉。
    LaunchedEffect(monday) { selectedDay = today.dayOfWeek.value }

    val selectedDate = monday.plusDays((selectedDay - 1).toLong())

    // 「Hi，初次见面」必须是真的零数据首开：无历史标记 + 库里没课，两个同时成立。
    // 只看标记不够——老版本升级上来（有数据、无标记）不能算第一次；
    // 只看空课表也不够——删光课程不该再「初次见面」一次。
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val firstLaunch = remember(courses) { FirstRunMarker.isFirstRun && courses.isEmpty() }
    // 问候语一展示就写标记：之后无论课表空不空都不再是「第一次」。
    LaunchedEffect(Unit) {
        FirstRunMarker.mark(appContext)
    }

    // 问候语的「当前时刻」：每 15 秒对一次表。跨过时段、临近上课时文案自动换，
    // 打字机组件检测到变化会先把旧句删掉再重打。这个时钟同时喂给「进行中」标签：
    // 不然标签用的是组合瞬间的 now，参数不变就不会重组，到点永远不翻新，得重开 App。
    // App 在后台被冻结也无妨——解冻后过期的 delay 会立刻补发一次，自动对表。
    var clockNow by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            clockNow = LocalTime.now()
        }
    }

    // 今天（真实日期）的课：问候语要感知「快上课了 / 正在上课」，用的是今天而不是选中日。
    val todayCourses = remember(courses, week, totalWeeks, today) {
        if (week == null) {
            emptyList()
        } else {
            courses
                .filter { it.dayOfWeek == today.dayOfWeek.value }
                .filter { week in WeekExpression.parse(it.weeksExpr, totalWeeks) }
                .sortedBy { it.startPeriod }
        }
    }

    // 问候语等数据就绪再开口：刚启动的头几百毫秒里课程/作息还在从库里读，此时算
    // 出来的是时段问候（早上好），数据到位后变成「上课中」就要删掉重打，看起来像
    // 两句话在打架。就绪前传 null，打字机只画一个等待中的光标；就绪后第一句就是
    // 最终答案，不会再中途改口。
    val greetingReady by remember { vm.greetingReady }.collectAsState(false)
    val greeting = if (greetingReady) {
        homeGreeting(
            GreetingContext(
                now = clockNow,
                firstLaunch = firstLaunch,
                crashedLastTime = CrashMarker.lastRunCrashed,
                todayCourses = todayCourses,
                periodTimes = periodTimes,
            ),
        )
    } else {
        null
    }

    // 问候语上方的留白按屏幕高度取比例，而不是写死一个 dp：
    // 在 914dp 高的常见手机上正好是 94dp，小窗、矮屏不会顶到状态栏，平板上也不会太空。
    val topSpace = (LocalConfiguration.current.screenHeightDp * 0.103f).dp.coerceIn(72.dp, 140.dp)

    // 底部 dock 的占位：卡片铺到这里就停，正好在 tab 栏上方留一口气。
    val dockSpace = 124.dp
    // 头部（问候语 + 日期行 + 日期胶囊）的高度先给个估值，量到真实值再替换。
    // 用估值起步是为了第一帧别让卡片先长满一屏再缩回来。
    var headerHeight by remember { mutableStateOf(150.dp) }
    val density = LocalDensity.current

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // 视口高度减掉头部和底部留白，剩下的全部给课程卡片：
            // 课少时卡片一直铺到 dock 上方，课多时卡片跟着长，整页照旧可以滚。
            val cardMinHeight = (maxHeight - topSpace - headerHeight - dockSpace - 14.dp)
                .coerceAtLeast(260.dp)

            LazyColumn(
                // 问候语跟着列表一起滚：它是内容的第一行，不是钉在顶上的标题。
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topSpace,
                    bottom = dockSpace,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Column(
                        // 头部整体量一次高，卡片才知道自己最少要长多高。
                        modifier = Modifier.onSizeChanged {
                            headerHeight = with(density) { it.height.toDp() }
                        },
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TypewriterGreeting(
                            greeting = greeting,
                            // 标题比正文大一号，底下多留一点气口，接着才是日期行。
                            modifier = Modifier.padding(bottom = 2.dp),
                        )

                        DateHeader(
                            date = selectedDate,
                            week = week,
                            dayOfWeek = selectedDay,
                            semesterName = semester?.name,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(7) { index ->
                                val day = index + 1
                                val date = monday.plusDays(index.toLong())
                                DayPill(
                                    label = WEEKDAYS[index],
                                    day = date.dayOfMonth,
                                    selected = day == selectedDay,
                                    isToday = date.isEqual(today),
                                    onClick = { selectedDay = day },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                item {
                    // 切换星期时整张卡片带方向地滑入滑出：往右切（明天）旧卡向左走，
                    // 往左切（昨天）旧卡向右走，配合淡入淡出像翻页一样。
                    AnimatedContent(
                        targetState = selectedDay,
                        transitionSpec = {
                            val move = tween<IntOffset>(durationMillis = 240)
                            val alpha = tween<Float>(durationMillis = 240)
                            if (targetState > initialState) {
                                (
                                    slideInHorizontally(move) { full -> full / 5 } +
                                        fadeIn(alpha)
                                    ) togetherWith (
                                    slideOutHorizontally(move) { full -> -full / 5 } +
                                        fadeOut(alpha)
                                    )
                            } else {
                                (
                                    slideInHorizontally(move) { full -> -full / 5 } +
                                        fadeIn(alpha)
                                    ) togetherWith (
                                    slideOutHorizontally(move) { full -> full / 5 } +
                                        fadeOut(alpha)
                                    )
                            }
                        },
                        label = "dayCardSwitch",
                    ) { day ->
                        val dayCourses = if (week == null) {
                            emptyList()
                        } else {
                            courses
                                .filter { it.dayOfWeek == day }
                                .filter { week in WeekExpression.parse(it.weeksExpr, totalWeeks) }
                                .sortedBy { it.startPeriod }
                        }
                        DayCard(
                            courses = dayCourses,
                            now = clockNow,
                            isToday = day == today.dayOfWeek.value,
                            isTeachingWeek = week != null,
                            hasSemester = semester != null,
                            settings = settings,
                            toneMap = toneMap,
                            minHeight = cardMinHeight,
                        )
                    }
                }
            }
        }
    }
}

/** 日期行：「11月30日 第14周 ｜ 周一」+ 右侧学期名。 */
@Composable
private fun DateHeader(
    date: LocalDate,
    week: Int?,
    dayOfWeek: Int,
    semesterName: String?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${date.monthValue}月${date.dayOfMonth}日",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = buildString {
                if (week != null) append("第${week}周")
                append(" ｜ ")
                append("周${WEEKDAYS.getOrElse(dayOfWeek - 1) { "—" }}")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        if (semesterName != null) {
            Text(
                text = semesterName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 120.dp),
            )
        }
    }
}

/** 一天的胶囊：选中＝黑底白字；没选中今天是白底黑字 + 黑色描边。 */
@Composable
private fun DayPill(
    label: String,
    day: Int,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (selected) Color.Black else Color.White,
        border = if (!selected && isToday) BorderStroke(1.dp, Color.Black) else null,
        shadowElevation = if (selected) 0.dp else 1.dp,
        modifier = modifier.height(60.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Color.White else TextPrimary,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "$day",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) Color.White.copy(alpha = 0.85f) else TextSecondary,
            )
        }
    }
}

/** 当天的课：一整块白色卡片，一行一门课；没有课就放一句轻提示。 */
@Composable
private fun DayCard(
    courses: List<Course>,
    /** 上层每 15 秒对一次表的时钟：「进行中」标签靠它到点自动亮/灭。 */
    now: LocalTime,
    isToday: Boolean,
    isTeachingWeek: Boolean,
    hasSemester: Boolean,
    settings: UserSettings,
    toneMap: Map<String, CourseTone>,
    minHeight: Dp,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        shadowElevation = 0.dp,
        // 课少的时候也保持一块像样的正文卡片：一直铺到底部 dock 上方。
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight),
    ) {
        if (courses.isEmpty()) {
            EmptyDay(
                isToday = isToday,
                isTeachingWeek = isTeachingWeek,
                hasSemester = hasSemester,
            )
        } else {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                courses.forEachIndexed { index, course ->
                    CourseRow(
                        course = course,
                        settings = settings,
                        tone = toneMap[course.name] ?: CourseTones[0],
                        ongoing = isToday && isOngoing(course, now, settings),
                    )
                    if (index != courses.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            modifier = Modifier.padding(start = 18.dp, end = 18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 一门课一行：左侧节次(黑色) + 起止时间(灰色小字)两行 + 色条 + 课程名/教室。 */
@Composable
private fun CourseRow(
    course: Course,
    settings: UserSettings,
    tone: CourseTone,
    ongoing: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // 节次在最上（黑色、比时间大一点），下面跟着缩小的起止时间两行。
        val start = startOf(course, settings)
        val end = endOf(course, settings)
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                text = if (course.startPeriod == course.endPeriod) {
                    "第${course.startPeriod}节"
                } else {
                    "第${course.startPeriod}-${course.endPeriod}节"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = start?.format(TIME_FORMAT) ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = end?.format(TIME_FORMAT) ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))

        // 左侧一条这门课的颜色，替代参考版式里的圆形头像，更贴近课表的色块语言。
        Box(
            modifier = Modifier
                .padding(top = 3.dp)
                .width(5.dp)
                .fillMaxHeight()
                .heightIn(min = 36.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(tone.header),
        )
        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = course.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (ongoing) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = tone.header,
                        contentColor = tone.ink,
                    ) {
                        Text(
                            text = "进行中",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (course.location.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = course.location,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 这天没有课：灰表情 + 一句轻提示，居中放在卡片里。 */
@Composable
private fun EmptyDay(isToday: Boolean, isTeachingWeek: Boolean, hasSemester: Boolean) {
    val title = when {
        !hasSemester -> "还没有课表"
        !isTeachingWeek -> "不在教学周"
        isToday -> "今天没有课噢"
        else -> "这天没有课"
    }
    val body = when {
        !hasSemester -> "到「课表」页从教务导入，或手动添加课程。"
        !isTeachingWeek -> "学期已结束，或者还没开始。"
        isToday -> "好好想想去哪玩吧～"
        else -> "换个日期看看，或者去「课表」翻翻本周。"
    }

    Column(
        modifier = Modifier
            // 卡片现在会一直铺到 dock 上方，空状态就跟着整块居中，而不是挤在卡片顶上。
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xFFF1F3F6)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.SentimentSatisfied,
                contentDescription = null,
                tint = Color(0xFFB9BEC7),
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        )
    }
}

private fun startOf(course: Course, settings: UserSettings) =
    settings.periodTimes.find { it.period == course.startPeriod }?.start

private fun endOf(course: Course, settings: UserSettings) =
    settings.periodTimes.find { it.period == course.endPeriod }?.end

private fun isOngoing(course: Course, now: LocalTime, settings: UserSettings): Boolean {
    val s = startOf(course, settings) ?: return false
    val e = endOf(course, settings) ?: return false
    return !now.isBefore(s) && !now.isAfter(e)
}
