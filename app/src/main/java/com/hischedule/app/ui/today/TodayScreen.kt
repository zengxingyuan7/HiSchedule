package com.hischedule.app.ui.today

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.ExamPhase
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.countdown
import com.hischedule.app.domain.shortExamType
import com.hischedule.app.domain.shortLocation
import com.hischedule.app.ui.DOCK_BOTTOM_MARGIN
import com.hischedule.app.ui.DOCK_HEIGHT
import com.hischedule.app.ui.LocalTabVisible
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyScheduleHint
import com.hischedule.app.ui.components.FadeAwayTitle
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.courseBarBand
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppTag
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.FlatIconAction
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.WarningBg
import com.hischedule.app.ui.theme.WarningInk
import com.hischedule.app.ui.theme.courseToneMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 今日页：只讲今天，一眼看到「现在上到哪」。
 *
 * 页面三层：页头（大号粗体日期 + 星期 / 周次 + 三个入口，跟着内容滚）→ 考试区
 * （当天有考试时，焦点考试 + 其余考试）或课程区（焦点课或紧凑清单）。考试日先回答「几点考、在哪考」，没有考试时课程才占焦点位。
 *
 * 之前的版本把一天所有课压在一条时间轴上，一行里同时塞时间、课名、节次、地点、倒计时，
 * 结果地点被省略号吞掉、信息挤成一小坨。现在把「当前这一节」单独提出来做大卡：
 * 它是今天唯一值得放大读的课，其余课只要能扫到时间地点就够。已上完的课不再画——
 * 全上完时收尾卡一句「今天的课都上完了」就够，清单只列还没上的。
 *
 * 课表口径（`activeSemester`）：选中的那张今天在学期范围内就用它，
 * 否则用今天真正在上的那张；两者都没有才退回用户选中的那张。
 *
 * 时间来源是页面自己的每分钟 tick：既驱动倒计时，也负责跨天后自动换成新的一天。
 * tick 只在 tab 可见时跑（[LocalTabVisible]），切走就停——后台页不该持续重组。
 */
@Composable
fun TodayScreen(
    vm: ScheduleViewModel,
    onOpenExams: () -> Unit,
    onOpenGrades: () -> Unit,
    onOpenEmptyRooms: () -> Unit,
) {
    val activeSemester by vm.activeSemester.collectAsState()
    val selectedSemester by vm.selectedSemester.collectAsState()
    val activeCourses by vm.activeCourses.collectAsState()
    val selectedCourses by vm.selectedCourses.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val settings by vm.settings.collectAsState()
    // 今日页也要读考试：考试那天的第一件事不是「上到哪一节」，是「几点考、在哪考」。
    val exams by vm.exams.collectAsState()

    // 页面要画的那张课表：先按今天口径取，取不到再退回用户选中的那张。
    val semester = activeSemester ?: selectedSemester
    // 课程数据源必须和 semester 的**来源**一一对应，不能按「两张表是不是同一张」选：
    //
    // 冷启动时 semesters 先到、selectedSemesterId 晚一拍。老写法在 id 到达前走
    // activeCourses（读到课 → 页头「还剩 N 节」出现），id 到达后 selectedSemester
    // 变成同一张表、判断翻成 true → 数据源切到 selectedCourses，而它此刻还停在 stateIn
    // 的初值 emptyList() → 节数归零 → 那行消失；等那路读完又出现。用户看到的就是
    // 那行字一会出现一会消失。
    //
    // 改成直接看 activeSemester：它非空时 semester 就是它、课程自然取 activeCourses；
    // 它为空时 semester 退到 selectedSemester、课程取 selectedCourses。数据源全程不换，
    // 冷启动只会有一次「空 → 课到齐」，不再来回跳。
    val courses = if (activeSemester != null) activeCourses else selectedCourses

    // 只看状态对象、在副作用里收可见性：切走那一帧今日页不用重组（否则整个页面要
    // 重算 buildSlots / todayCourses 这一套，都算在点 tab 的响应里）。
    val tabVisibility = LocalTabVisible.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(tabVisibility) {
        snapshotFlow { tabVisibility.visible }
            .distinctUntilChanged()
            .collectLatest { visible ->
                if (!visible) return@collectLatest
                while (true) {
                    val current = LocalDateTime.now()
                    now = current
                    // 对齐到下一分钟：倒计时是按分钟读的，整分跳字比每 30 秒抖一次稳。
                    val toNextMinute = 60_000L - (current.second * 1_000L + current.nano / 1_000_000L)
                    delay(toNextMinute.coerceAtLeast(1_000L))
                }
            }
    }

    val today = now.toLocalDate()
    val slots = buildSlots(todayCourses(semester, courses, today), settings.periodTimes, today, now)
    // 同一门课在今日页和本周页是同一个颜色，大卡的色带和清单行的竖条都靠它认。
    val tones = CourseTones
    // 与课表页同一个分配函数：不在同一格子里的课才可能同色。
    val totalWeeks = semester?.totalWeeks ?: 0
    val toneMap = remember(courses, tones, totalWeeks) {
        courseToneMap(courses, tones, totalWeeks)
    }

    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // 今天有考试就先摆考试：考试那天「今天要干什么」不是按课表算的，课可以不去，考试不能不去。
    // 只挑 `date == 今天` 的场次，不跟学期走——今天这场无论从哪个学期导进来的都该露出来；
    // 同一天上午一场、下午一场时按开考时间排，缺时间的排最后。
    val todayExams = remember(exams, today) {
        exams.filter { it.date == today }
            .sortedWith(compareBy(nullsFirst()) { it.start })
    }
    // 还没上完的课（进行中 + 即将开始）才是这一页要列的内容；已结束的不再画——
    // 原来把过去的课留在清单里，页面越到晚上越长，还得靠灰色解释它们不重要。
    val liveSlots = slots.filter { it.state != SlotState.PAST }
    // 「还剩几节」按还没上完的算，进行中的那节也算还剩，和「已上完」严格分开。
    val remainingCount = liveSlots.size
    // 今天没课时补一句「下一节课在哪天几点」：空着的页面最该回答的就是「下次什么时候来」。
    val nextCourse = remember(semester, courses, settings.periodTimes, today) {
        nextCourseAfter(semester, courses, settings.periodTimes, today)
    }

    val scrollState = rememberScrollState()
    ScrollPage(
        scrollState = scrollState,
        contentPadding = PaddingValues(
            // 顶部留白由页头自己带，这里不再重复垫一档。
            top = 0.dp,
            // 页面内容停在 dock 上沿再往上留一档：dock 是浮层，滚到底时不该压住最后一行。
            bottom = navBar + DOCK_BOTTOM_MARGIN + DOCK_HEIGHT + AppSpacing.Xl,
        ),
    ) {
        // 页头就是滚动内容的第一块：日期抬头 + 三个入口，跟着内容一起滚，
        // 不钉在顶栏、不压灰幕也不反白（用户指定）；日期两行上划时缩小变淡往左上消失。
        TodayHeaderModule(
            today = today,
            week = semester?.let { currentTeachingWeek(it, today) },
            scrollState = scrollState,
            onOpenEmptyRooms = onOpenEmptyRooms,
            onOpenExams = onOpenExams,
            onOpenGrades = onOpenGrades,
        )

        // 考试日先摆考试：焦点只给一场，其余考试走紧凑清单；课程随后让位到清单。
        val examFocusIndex = focusExamIndex(todayExams, now)
        val focusExam = examFocusIndex?.let { todayExams[it] }
        val otherExams = if (examFocusIndex == null) {
            todayExams
        } else {
            todayExams.filterIndexed { index, _ -> index != examFocusIndex }
        }
        if (todayExams.isNotEmpty()) {
            TodaySectionLabel(prefix = "今天 ", count = todayExams.size, suffix = " 场考试")
            if (focusExam != null) {
                TodayExamFocusCard(exam = focusExam, now = now, onClick = onOpenExams)
            }
            if (otherExams.isNotEmpty()) {
                if (focusExam != null) Spacer(Modifier.height(AppSpacing.Md))
                TodayExamList(exams = otherExams, now = now, onClick = onOpenExams)
            }
        }

        if (liveSlots.isNotEmpty()) {
            TodaySectionLabel(prefix = "今天还剩 ", count = remainingCount, suffix = " 节")
            if (focusExam != null) {
                // 考试已经占了焦点位，今天剩下的课只保留能扫读的清单。
                TodayList(
                    slots = liveSlots,
                    toneMap = toneMap,
                    fallbackTone = tones.first(),
                )
            } else {
                // 没有考试时仍是课程焦点卡：正在上 > 下一节。
                val focusIndex = focusSlotIndex(liveSlots)
                FocusCard(
                    slot = liveSlots[focusIndex],
                    tone = toneMap[liveSlots[focusIndex].course.name] ?: tones.first(),
                    now = now,
                )
                // 其余课：一张紧凑清单，能扫到时间和地点就够，不再和焦点课抢篇幅。
                val rest = liveSlots.filterIndexed { index, _ -> index != focusIndex }
                if (rest.isNotEmpty()) {
                    Spacer(Modifier.height(AppSpacing.Md))
                    TodayList(
                        slots = rest,
                        toneMap = toneMap,
                        fallbackTone = tones.first(),
                    )
                }
            }
        } else if (focusExam == null) {
            Spacer(Modifier.height(AppSpacing.Md))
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
                    if (slots.isEmpty()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            EmptyScheduleHint(
                                // 「有没有课表」「这张表有没有课」「今天有没有课」是三件事：
                                // 一张表都没有、或选中的表还是空的，都别急着替它下「今天没课」的结论——
                                // 首启自动建的那张空表就会落在这一档，说「今天没有课」等于替一张没填的表说话。
                                text = when {
                                    semester == null && semesters.orEmpty().isEmpty() -> "还没有课表"
                                    semester == null -> "还没有选择课表"
                                    courses.isEmpty() -> "这张课表还没有课程"
                                    else -> "今天没有课"
                                },
                                modifier = Modifier.padding(AppSpacing.Xl),
                            )
                            if (nextCourse != null) {
                                Spacer(Modifier.height(AppSpacing.Sm))
                                Text(
                                    text = buildString {
                                        append(nextCourse.dayLabel)
                                        append("第一节")
                                        if (nextCourse.time != null) append(" ${nextCourse.time}")
                                        append("  ·  ${nextCourse.name}")
                                    },
                                    fontSize = AppType.Footnote,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        // 今天的课全上完了：不再拿最后一节课当「焦点」（它已经过去），
                        // 换一句话收尾，并把「下次什么时候来」补上——那才是这一刻想知道的。
                        Column(
                            modifier = Modifier.padding(AppSpacing.Xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "今天的课都上完了",
                                fontSize = AppType.Body,
                                color = TextPrimary,
                                textAlign = TextAlign.Center,
                            )
                            if (nextCourse != null) {
                                Spacer(Modifier.height(AppSpacing.Xs))
                                Text(
                                    text = buildString {
                                        append(nextCourse.dayLabel)
                                        append("第一节")
                                        if (nextCourse.time != null) append(" ${nextCourse.time}")
                                        append("  ·  ${nextCourse.name}")
                                    },
                                    fontSize = AppType.Footnote,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 页头：这一页的**数据头**——大号日期抬头 + 星期 / 周次副标题 + 三个入口，直接落在页面底色上。
 *
 * 日期用 `headlineMedium` Bold（和「我的」页大标题同档），下面一行用 `bodySmall`
 * 写「周三 · 第 14 周」（和课表页的学期名同档），让它像「我的」「第 X 周」一样代表这一页。
 * 整块跟着内容滚，不钉在顶栏、不压灰幕也不反白（用户指定）。
 *
 * 为什么不是问候语：原来最显眼那行字是「下午好」，信息量约等于零；现在那一行给日期，
 * 第二行给周次。
 *
 * 两条规矩：
 * - **不套白卡**：这页只有焦点大卡和清单两张卡；页头再包一层，三张卡同色同圆角、体量相近，
 *   页面就没有主角了。抬头也不是「一块可以点的内容」。
 * - **入口从左往右排、每格定宽**（[ShortcutCellWidth]）：图标落在格子正中，名字长短不会把
 *   别的按钮推走；加第四个功能就接着往后放，前三个的位置一个像素都不动
 *   （早先按 `weight(1f)` 等分整行，三格被摊到屏幕两端）。入口由 [TodayShortcut] 驱动，
 *   顺序就是列表顺序。
 *
 * 「还剩几节 / 下一节课何时」不放在这里——那是课程区的概要，由调用方画在页头下方、
 * 焦点卡上方，跟页头只隔一档距离。
 *
 * 三个入口常驻，不跟有没有课表挂钩：考试 / 成绩各有自己的缓存与登录抓取，
 * 没课表也能查；空教室点进去会提示先导入课表。入口是全 App 唯一去处，藏起来
 * 就等于没有这一功能，宁可让空教室给一句提示，也不能让入口凭空消失。
 */
@Composable
private fun TodayHeaderModule(
    today: LocalDate,
    week: Int?,
    scrollState: ScrollState,
    onOpenEmptyRooms: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenGrades: () -> Unit,
) {
    // 一个入口 = 列表里的一项；顺序 = 屏幕上的顺序。加新功能只加一行，不碰下面的 Row。
    val shortcuts = listOf(
        TodayShortcut(AppIcons.DoorOpen, "空教室", onOpenEmptyRooms),
        TodayShortcut(AppIcons.ClipboardCheck, "考试", onOpenExams),
        TodayShortcut(AppIcons.ChartColumn, "成绩", onOpenGrades),
    )
    // 副标题：星期 + 周次。考试场次已经挪到考试卡上方的小节，这里不再重复。
    // 「今天没课」只由下面那张空态卡说一次（2026-12-15 用户反馈）——页头只负责
    // 「今天是什么日子」，有没有课由课程区自己回答。
    val subtitle = buildString {
        append(WeekdayLabels[today.dayOfWeek.value - 1])
        if (week != null) {
            append("  ·  第 $week 周")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = SettingsStyle.ScreenPadding,
                end = SettingsStyle.ScreenPadding,
                top = AppSpacing.Xl,
            ),
    ) {
        // 日期两行随上划慢慢变小、变淡、往左上角偏移，最后消失（见 FadeAwayTitle）。
        FadeAwayTitle(scrollState = scrollState) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${today.monthValue}月${today.dayOfMonth}日",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // 三个入口常驻：有没有课表都要显示。考试 / 成绩各有自己的本地缓存与教务刷新，
        // 不依赖课表；空教室在没有课表时进页会给出「先导入一张课表」的提示，不是无效按钮。
        Spacer(Modifier.height(AppSpacing.Sm))
        // 入口从左往右一件件排，**不等分整行**（见上面的说明）。
        Row(modifier = Modifier.fillMaxWidth()) {
            shortcuts.forEach { shortcut ->
                key(shortcut.label) {
                    FlatIconAction(
                        icon = shortcut.icon,
                        text = shortcut.label,
                        onClick = shortcut.onClick,
                        modifier = Modifier.width(ShortcutCellWidth),
                    )
                }
            }
        }
    }
}

/**
 * 焦点大卡：今天最该关注的那一节课。
 *
 * 只留四块：状态 + 倒计时同一行、课名、时间区间 + 节次、教室 · 老师同一行；
 * 进行中时最底下一条 2dp 进度。原先「状态」和「倒计时」各占一行、教室和老师各占一行，
 * 中间还夹一条分隔线——信息一共就这么点，却堆了六层，卡白白高出一截，一眼也扫不完。
 *
 * 左缘一条 4dp 课程竖色带认颜色（和课表里同一门课同色）；课名是页面唯一的 22sp。
 * 教室用教务存的完整原文，不再用课表格子那套短名 + 省略号。
 */
@Composable
private fun FocusCard(slot: TodaySlot, tone: CourseTone, now: LocalDateTime) {
    val statusText = when (slot.state) {
        SlotState.NOW -> "进行中"
        SlotState.PAST -> "已结束"
        // 「即将开始」只留给真的快上课的那一会儿。原来不分远近一律这么写，
        // 下午两点的课在早上七点就被标成「即将开始」，右边倒计时却写着「7 小时后开始」，
        // 标签和数字自相矛盾。离得远就老实说「下一节」，具体多久交给倒计时念。
        SlotState.NEXT -> if (slot.isStartingSoon(now)) "即将开始" else "下一节"
    }
    val countdown = when (slot.state) {
        SlotState.NOW -> nowCountdown(slot)
        SlotState.NEXT -> startCountdown(slot, now)
        SlotState.PAST -> null
    }
    val countdownIsUrgent = slot.state == SlotState.NOW || slot.isStartingSoon(now)

    Surface(
        shape = RoundedCornerShape(AppRadius.Card),
        color = AppSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 课程色带竖着贴左缘：横带像把卡片切了一刀。竖带画在内容区外面
                // （Lg 内边距里还空着 11dp），文字位置不动。
                // 用 `courseBarBand` 而不是画一条矩形：两端按比卡片圆角更平缓的弧往外偏，
                // 被 Surface 自己的圆角裁细、收成尖——和课程详情卡左边那条是同一个效果。
                //
                // 颜色用 `tone.ink`（深色）而不是 `tone.header`（浅色）：这么窄的一条，
                // 浅色在白卡上对比度只有 1.4:1，几乎看不见，等于白画一条。深色是这门课
                // 的「文字色」，和倒计时、标签同色，识别成本最低；课表格子才用浅色——
                // 那里色带是铺在 `body` 底的格子上的「染色」，大块面积自己会说话。
                .courseBarBand(color = tone.ink),
        ) {
            Column(modifier = Modifier.padding(AppSpacing.Lg)) {
                // 状态 + 倒计时一行：标签只占自己那么宽，倒计时靠右。两件事本来就是一句
                // 「上到哪了」，拆两行只是把卡撑高。
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppTag(text = statusText, container = tone.body, content = tone.ink)
                    Spacer(Modifier.weight(1f))
                    if (countdown != null) {
                        // 倒计时每分钟改写一次，等宽数字才不会让右端的卡片边缘跟着数字宽度跳。
                        Text(
                            text = countdown,
                            style = AppTabular,
                            fontSize = if (countdownIsUrgent) AppType.Title else AppType.Body,
                            fontWeight = if (countdownIsUrgent) FontWeight.SemiBold else FontWeight.Medium,
                            color = tone.ink,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.height(AppSpacing.Sm))
                Text(
                    text = slot.course.name,
                    fontSize = AppType.Hero,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = buildString {
                        if (slot.start != null && slot.end != null) {
                            append("${slot.start.format(TimeLabel)} – ${slot.end.format(TimeLabel)}")
                        }
                        append("  ·  ${slot.periodLabel}")
                    },
                    fontSize = AppType.BodySmall,
                    color = TextSecondary,
                )

                // 教室 · 老师合成一行：教室用完整原文（主色），老师跟在后面（次级色）。
                if (slot.course.location.isNotBlank() || slot.course.teacher.isNotBlank()) {
                    Spacer(Modifier.height(AppSpacing.Sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.MapPin,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(FocusIconSize),
                        )
                        Spacer(Modifier.width(AppSpacing.Xs))
                        val locationColor = TextPrimary
                        val secondaryColor = TextSecondary
                        Text(
                            text = buildAnnotatedString {
                                if (slot.course.location.isNotBlank()) {
                                    withStyle(SpanStyle(color = locationColor)) {
                                        append(slot.course.location)
                                    }
                                }
                                if (slot.course.teacher.isNotBlank()) {
                                    if (slot.course.location.isNotBlank()) {
                                        withStyle(SpanStyle(color = secondaryColor)) {
                                            append("  ·  ")
                                        }
                                    }
                                    withStyle(SpanStyle(color = secondaryColor)) {
                                        append(slot.course.teacher)
                                    }
                                }
                            },
                            fontSize = AppType.BodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 进度：只有「正在上」才画。倒计时是数字，这条是形状——一眼看得出这节
                // 已经过去多少，不用在心算「还剩 3 小时 59 分」时先想这节课有几个小时。
                val progress = slot.progressAt(now)
                if (progress != null) {
                    Spacer(Modifier.height(AppSpacing.Md))
                    ThinProgress(
                        progress = progress,
                        track = tone.header,
                        fill = tone.ink,
                    )
                }
            }
        }
    }
}

/**
 * 正在上的这一节走到哪了：`0f..1f`。
 *
 * 不是进行中的课、或者缺开始 / 结束时刻（教务没配时段）时返回 null——这时不画进度条，
 * 而不是画一条 0% 的空轨道去解释「为什么没有进度」。
 */
private fun TodaySlot.progressAt(now: LocalDateTime): Float? {
    if (state != SlotState.NOW) return null
    val start = start ?: return null
    val end = end ?: return null
    val total = Duration.between(start, end).seconds.toFloat()
    if (total <= 0f) return null
    val passed = Duration.between(start, now.toLocalTime()).seconds.toFloat()
    return (passed / total).coerceIn(0f, 1f)
}

/**
 * 2dp 圆头进度条，只用在焦点大卡：正在上的那节课走到哪了（轨道 `header`、已过 `ink`）。
 *
 * 原来页头数据头也有一条（「已上 / 还剩」夹着），和这里这条进行中进度同屏出现、
 * 一屏两条，把「现在这节」压小了；页头那条已删，此组件只此一处。
 *
 * 不用 LinearProgressIndicator：Material 那条自带 4dp 高、圆角和高亮过渡，
 * 在这里太"重"，而且它的颜色参数走 M3 主题，和课程色对不上。
 */
@Composable
private fun ThinProgress(
    progress: Float,
    track: Color,
    fill: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(ProgressHeight)
            .background(track, CircleShape),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(fill, CircleShape),
        )
    }
}

/** 考试区/课程区上方的小节标题：数字用主色 Medium，其余仍退到 Footnote。 */
@Composable
private fun TodaySectionLabel(prefix: String, count: Int, suffix: String) {
    val numberColor = TextPrimary
    Text(
        text = buildAnnotatedString {
            append(prefix)
            withStyle(SpanStyle(color = numberColor, fontWeight = FontWeight.Medium)) {
                append(count.toString())
            }
            append(suffix)
        },
        fontSize = AppType.Footnote,
        color = TextSecondary,
        maxLines = 1,
        modifier = Modifier.padding(
            start = SettingsStyle.ScreenPadding,
            end = SettingsStyle.ScreenPadding,
            top = AppSpacing.Lg,
            bottom = AppSpacing.Sm,
        ),
    )
}

/**
 * 考试日的焦点卡：和课程焦点卡同一套骨架，但身份始终是暖色。
 *
 * 左缘 4dp 用 `WarningInk`，标签里保留考试类型（期末考 / 补考…）再拼状态；
 * 课名用 `Hero` 22sp，和课程焦点卡同一档——考试日它才是主角，课程退到下面的清单。
 */
@Composable
private fun TodayExamFocusCard(exam: Exam, now: LocalDateTime, onClick: () -> Unit) {
    val status = examStatusText(exam, now)
    val countdown = examCountdownText(exam, now)
    val progress = examProgressAt(exam, now)
    Surface(
        shape = RoundedCornerShape(AppRadius.Card),
        color = AppSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = null,
                    indication = pressHighlight(RowPressed),
                    role = Role.Button,
                    onClick = onClick,
                )
                .courseBarBand(color = WarningInk),
        ) {
            Column(modifier = Modifier.padding(AppSpacing.Lg)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppTag(
                        text = "${shortExamType(exam.examType)} · $status",
                        container = WarningBg,
                        content = WarningInk,
                    )
                    Spacer(Modifier.weight(1f))
                    if (countdown != null) {
                        Text(
                            text = countdown,
                            style = AppTabular,
                            fontSize = AppType.Title,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.height(AppSpacing.Sm))
                Text(
                    text = exam.courseName,
                    fontSize = AppType.Hero,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val time = examTimeText(exam)
                if (time.isNotBlank()) {
                    Spacer(Modifier.height(AppSpacing.Xs))
                    Text(
                        text = time,
                        fontSize = AppType.BodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                    )
                }
                val location = exam.location.trim()
                val seat = exam.seat.trim()
                if (location.isNotBlank() || seat.isNotBlank()) {
                    Spacer(Modifier.height(AppSpacing.Sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.MapPin,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(FocusIconSize),
                        )
                        Spacer(Modifier.width(AppSpacing.Xs))
                        val locationColor = TextPrimary
                        val secondaryColor = TextSecondary
                        Text(
                            text = buildAnnotatedString {
                                if (location.isNotBlank()) {
                                    withStyle(SpanStyle(color = locationColor)) {
                                        append(location)
                                    }
                                }
                                if (seat.isNotBlank()) {
                                    if (location.isNotBlank()) {
                                        withStyle(SpanStyle(color = secondaryColor)) {
                                            append("  ·  ")
                                        }
                                    }
                                    withStyle(SpanStyle(color = secondaryColor)) {
                                        append("座位 $seat")
                                    }
                                }
                            },
                            fontSize = AppType.BodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (progress != null) {
                    Spacer(Modifier.height(AppSpacing.Md))
                    ThinProgress(progress = progress, track = WarningBg, fill = WarningInk)
                }
            }
        }
    }
}

/** 当天其余考试：一张紧凑清单，和课程清单同一种行高与左锚点。 */
@Composable
private fun TodayExamList(exams: List<Exam>, now: LocalDateTime, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(AppRadius.Card),
        color = AppSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding),
    ) {
        Column {
            exams.forEachIndexed { index, exam ->
                key(exam.id, index) {
                    TodayExamListRow(exam = exam, now = now, onClick = onClick)
                }
                if (index < exams.lastIndex) {
                    SettingsDivider(
                        start = AppSpacing.Lg + RowBarWidth + AppSpacing.Sm +
                            TodayTimeWidth + AppSpacing.Sm,
                        end = AppSpacing.Lg,
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayExamListRow(exam: Exam, now: LocalDateTime, onClick: () -> Unit) {
    val status = examStatusText(exam, now)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TodayRowHeight)
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(RowBarWidth)
                .height(RowBarHeight)
                .background(WarningInk, RoundedCornerShape(RowBarRadius)),
        )
        Spacer(Modifier.width(AppSpacing.Sm))
        Column(
            modifier = Modifier.width(TodayTimeWidth),
            horizontalAlignment = Alignment.Start,
        ) {
            if (exam.start != null) {
                Text(
                    text = exam.start.format(TimeLabel),
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (exam.end != null) {
                Text(
                    text = exam.end.format(TimeLabel),
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (exam.start == null && exam.end == null) {
                Text(
                    text = "待定",
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(AppSpacing.Sm))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = exam.courseName,
                    fontSize = AppType.RowTitle,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(AppSpacing.Sm))
                Text(
                    text = status,
                    fontSize = AppType.Footnote,
                    color = if (status == "已结束") TextSecondary else WarningInk,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            val meta = listOfNotNull(
                shortExamType(exam.examType).ifBlank { null },
                examPlaceText(exam).ifBlank { null },
            ).joinToString("  ·  ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 考试时间：不写日期，考试卡只出现在当天。缺时间时退回教务原文。 */
private fun examTimeText(exam: Exam): String = when {
    exam.start != null && exam.end != null ->
        "${exam.start.format(TimeLabel)} – ${exam.end.format(TimeLabel)}"
    exam.start != null -> exam.start.format(TimeLabel)
    else -> exam.rawTime.trim()
}

/** 考场 + 座位：地点和座位之间用两格间距，和课程卡的 `地点 · 老师` 同一种读法。 */
private fun examPlaceText(exam: Exam): String = listOfNotNull(
    exam.location.ifBlank { null },
    exam.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" },
).joinToString("  ·  ")

/**
 * 其余课：一张紧凑清单，一行一节——行首一条课程短色条 + 时间列 + 课名/节次地点。
 *
 * **一行的主角只有课名**。原来开始时间也是 `RowTitle` + `Medium` + 主色，和课名同级，
 * 一行里两个「重的东西」并排，视线没有落点，去掉色点后整行更是散成一片（用户反馈）。
 * 现在时间统一退成次级色、小一号：开始时间 13sp Medium、结束时间 12sp Regular，
 * 时间只负责「定位」，不再和课名抢。全行唯一的主色重字就是课名。
 *
 * 行首用**短竖色条**（[RowBarWidth] × [RowBarHeight]）而不是圆点：点是「一个标记」，
 * 竖条是「一条边」，它给每一行立一个左锚点、又按课程分色，扫读时先认色再认字；
 * 比色点更有形，比整条色带轻（只有 34dp 高，不贯穿行高），不会和焦点大卡那条 4dp 抢。
 * 颜色取 `tone.ink`（深）而不是 `header`（浅）——3dp 的浅色在白卡上等于没画。
 *
 * 不画时间线：竖线 + 圆点连成一串是比色带还重的骨架，会把这张只读清单变成第二张时刻表。
 * 清单只读：点一行不展开详情卡，今日页只回答「今天要上什么」，改课去本周页或课程管理。
 */
@Composable
private fun TodayList(
    slots: List<TodaySlot>,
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
        Column {
            slots.forEachIndexed { index, slot ->
                key(slot.course.id, index) {
                    TodayListRow(
                        slot = slot,
                        tone = toneMap[slot.course.name] ?: fallbackTone,
                    )
                }
                if (index < slots.lastIndex) {
                    // 缩进落在课名起点：Lg 内边距 + 色条 + 两道 Sm + 定宽时间列，
                    // 不用设置页那套 43dp 图标槽——这里行首不是图标。
                    SettingsDivider(
                        start = AppSpacing.Lg + RowBarWidth + AppSpacing.Sm +
                            TodayTimeWidth + AppSpacing.Sm,
                        end = AppSpacing.Lg,
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayListRow(slot: TodaySlot, tone: CourseTone) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 行高定死 58dp：有没有结束时间、课名长短，行都不跟着变——列表最怕一高一矮。
            .height(TodayRowHeight)
            .padding(horizontal = AppSpacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 行首短色条：给每行立一个左锚点，顺带把「这门课是哪个颜色」带出来。
        Box(
            Modifier
                .width(RowBarWidth)
                .height(RowBarHeight)
                .background(tone.ink, RoundedCornerShape(RowBarRadius)),
        )
        Spacer(Modifier.width(AppSpacing.Sm))
        // 时间列定宽、**左对齐**：HH:mm 位数固定，左边缘对齐本身就是一列；
        // 右对齐会让「列宽 - 文字宽」的余量全压在左边，色条到时间空一大截、
        // 时间到课名几乎贴住，整行看着往一边歪（真机截图才发现）。
        // 都是次级色，靠字号和字重分层（开始 13 Medium / 结束 12 Regular），
        // 不用主色——时间不是这一行要读的内容，是它的索引。
        Column(
            modifier = Modifier.width(TodayTimeWidth),
            horizontalAlignment = Alignment.Start,
        ) {
            if (slot.start != null) {
                Text(
                    text = slot.start.format(TimeLabel),
                    style = AppTabular,
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (slot.end != null) {
                Text(
                    text = slot.end.format(TimeLabel),
                    style = AppTabular,
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.width(AppSpacing.Sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = slot.course.name,
                fontSize = AppType.RowTitle,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append(slot.periodLabel)
                val location = shortLocation(slot.course.location)
                if (location.isNotBlank()) {
                    append(" · ")
                    append(location)
                }
            }
            Text(
                text = meta,
                fontSize = AppType.Footnote,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 页头的一个功能入口：名字既是标签也是稳定 key（同一页里不会重名）。 */
private data class TodayShortcut(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
)

// ── 数据 ──────────────────────────────────────────────────────────────────

/** 一门课在今天这一刻处在哪一段。 */
private enum class SlotState { PAST, NOW, NEXT }

/** 一节课：课程 + 起止时刻 + 当前状态 + 距离结束的分钟。 */
private class TodaySlot(
    val course: Course,
    val start: LocalTime?,
    val end: LocalTime?,
    val state: SlotState,
    val remainingMinutes: Long,
) {
    /** 「第1-8节」：起止节次相同就只写一节。 */
    val periodLabel: String = if (course.startPeriod == course.endPeriod) {
        "第${course.startPeriod}节"
    } else {
        "第${course.startPeriod}-${course.endPeriod}节"
    }

    /** 距离上课还有几分钟；没配开始时刻时返回 null（算不出来就别猜）。 */
    fun startInMinutes(now: LocalDateTime): Long? {
        val start = start ?: return null
        return minutesUntil(now, LocalDateTime.of(now.toLocalDate(), start))
    }

    /** 是不是「马上要上了」：只有 [SoonStartMinutes] 以内才配叫「即将开始」。 */
    fun isStartingSoon(now: LocalDateTime): Boolean =
        (startInMinutes(now) ?: Long.MAX_VALUE) <= SoonStartMinutes
}

/**
 * 今天该放大看哪一门：正在上 > 即将开始的第一节。
 * 传进来的已经是没上完的课，不存在「已结束」的大卡——全上完走的是收尾卡那条分支。
 */
private fun focusSlotIndex(slots: List<TodaySlot>): Int =
    slots.indexOfFirst { it.state == SlotState.NOW }
        .takeIf { it >= 0 }
        ?: slots.indexOfFirst { it.state == SlotState.NEXT }
            .takeIf { it >= 0 }
        ?: slots.lastIndex

/**
 * 今天只聚焦一场考试：进行中优先，否则最近一场还没结束的。
 * 全部结束就返回 null，焦点还给课程。
 */
private fun focusExamIndex(exams: List<Exam>, now: LocalDateTime): Int? {
    var next: Int? = null
    exams.forEachIndexed { index, exam ->
        val phase = exam.countdown(now).phase
        if (phase == ExamPhase.PAST) return@forEachIndexed
        val start = examStartAt(exam)
        if (phase == ExamPhase.TODAY && start != null && !now.isBefore(start)) return index
        if (next == null) next = index
    }
    return next
}

/** 考试标签里的状态：类型保留，状态只补「待考 / 即将开考 / 进行中 / 已结束」。 */
private fun examStatusText(exam: Exam, now: LocalDateTime): String {
    val phase = exam.countdown(now).phase
    val start = examStartAt(exam)
    return when {
        phase == ExamPhase.PAST -> "已结束"
        start != null && !now.isBefore(start) -> "进行中"
        start != null && minutesUntil(now, start) <= SoonStartMinutes -> "即将开考"
        else -> "待考"
    }
}

/** 焦点卡右侧的倒计时：未开考报「多久后开考」，进行中报「还剩多久」。 */
private fun examCountdownText(exam: Exam, now: LocalDateTime): String? {
    val phase = exam.countdown(now).phase
    if (phase == ExamPhase.PAST) return null
    val start = examStartAt(exam)
    val end = examEndAt(exam)
    if (start != null && !now.isBefore(start)) {
        if (end == null) return "进行中"
        val remaining = minutesUntil(now, end)
        return if (remaining > 0) "还剩 ${durationText(remaining)}" else "即将结束"
    }
    if (start != null) return "${durationText(minutesUntil(now, start))}后开考"
    return "今日考试"
}

/** 进行中的考试进度：只在有开始、结束时刻时画；其他时候不画空轨道。 */
private fun examProgressAt(exam: Exam, now: LocalDateTime): Float? {
    val start = examStartAt(exam) ?: return null
    val end = examEndAt(exam) ?: return null
    if (now.isBefore(start) || !now.isBefore(end)) return null
    val total = Duration.between(start, end).seconds.toFloat()
    if (total <= 0f) return null
    return (Duration.between(start, now).seconds.toFloat() / total).coerceIn(0f, 1f)
}

private fun examStartAt(exam: Exam): LocalDateTime? {
    val date = exam.date ?: return null
    val start = exam.start ?: return null
    return LocalDateTime.of(date, start)
}

private fun examEndAt(exam: Exam): LocalDateTime? {
    val date = exam.date ?: return null
    val end = exam.end ?: exam.start?.plusHours(2) ?: return null
    return LocalDateTime.of(date, end)
}

/** 进行中那张卡的倒计时；没配结束时间或已经上完时不报。 */
private fun nowCountdown(slot: TodaySlot): String? {
    if (slot.state != SlotState.NOW) return null
    if (slot.end == null) return null
    return if (slot.remainingMinutes <= 0) {
        "即将下课"
    } else {
        "还剩 ${durationText(slot.remainingMinutes)}"
    }
}

/** 未开始那张卡的倒计时：多久以后上课。 */
private fun startCountdown(slot: TodaySlot, now: LocalDateTime): String? {
    if (slot.state != SlotState.NEXT) return null
    val minutes = slot.startInMinutes(now) ?: return null
    return if (minutes > 0) "${durationText(minutes)}后开始" else "即将开始"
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

/** 今天之后的下一次上课：用在哪天、几点、什么课。 */
private class NextCourse(
    val dayLabel: String,
    val time: String?,
    val name: String,
)

/**
 * 今天之后的第一节课：往后找 7 天，按「哪一天有课 + 那天最早的一节」取。
 *
 * 只在今天没课时用来补一句「下次什么时候来」。算不出来（没课表、往后一周都没课）返回 null，
 * 页头就只留日期——不编一句「好好休息」之类的话。
 */
private fun nextCourseAfter(
    semester: Semester?,
    courses: List<Course>,
    periodTimes: List<PeriodTime>,
    today: LocalDate,
): NextCourse? {
    if (semester == null) return null
    val byPeriod = periodTimes.associateBy { it.period }
    for (offset in 1..7) {
        val date = today.plusDays(offset.toLong())
        val first = todayCourses(semester, courses, date).firstOrNull() ?: continue
        val dayLabel = if (offset == 1) "明天" else WeekdayLabels[date.dayOfWeek.value - 1]
        return NextCourse(
            dayLabel = dayLabel,
            time = byPeriod[first.startPeriod]?.start?.format(TimeLabel),
            name = first.name,
        )
    }
    return null
}

/** 向上取整到分钟：08:10 的课在 08:09:01 显示「1 分钟」，不显示「0」。 */
private fun minutesUntil(from: LocalDateTime, to: LocalDateTime): Long {
    val seconds = Duration.between(from, to).seconds
    if (seconds <= 0) return 0
    return (seconds + 59) / 60
}

// ── 尺寸与文案 ─────────────────────────────────────────────────────────────

/** 页头一个功能入口的格子宽度：定宽才排得成一列「从左往右」，加功能不影响前三个的位置。 */
private val ShortcutCellWidth = 76.dp

/** 进度条高度：2dp 圆头，数据头和焦点卡同一档。 */
private val ProgressHeight = 2.dp

/** 大卡里教室那枚图标的尺寸：14dp，和课程详情卡同一档。 */
private val FocusIconSize = 14.dp

/**
 * 「即将开始」的时间边界：距离上课 30 分钟内才这么叫。
 *
 * 取半小时是因为一节课 45 分钟——上一节还没下课，「下一节快到了」才有意义；
 * 再远（例如 7 小时后）就是「下一节」，具体多久由右边的倒计时照实报。
 */
private const val SoonStartMinutes = 30L

/** 清单行高：定死 58dp，有没有结束时间、课名长短，行都不跟着变。 */
private val TodayRowHeight = 58.dp

/** 清单行首那条课程短色条：3dp 宽、34dp 高、2dp 圆角，不贯穿行高。 */
private val RowBarWidth = 3.dp
private val RowBarHeight = 34.dp
private val RowBarRadius = 2.dp

/** 清单行首时间列的宽度：13sp 的 HH:mm 实宽约 33dp，留 3dp 余量；定宽才让每行课名起点对齐。 */
private val TodayTimeWidth = 36.dp

/**
 * 没课 / 课都上完那张空态卡的最小高度，和焦点卡同一基准。
 *
 * 焦点卡骨架算下来约 133–147dp（`AppSpacing.Lg` 上下 16×2 + 状态行 ~21 +
 * 8 + 课名 `Hero` lineHeight 28 + 4 + 时间行 ~16 + 8 + 教室行 ~16，进行中再多
 * 12 + 2 的进度条）。空态卡只放一句提示，用同一个高度，同一屏里才不会出现
 * 「一张大一张小」的落差（用户反馈空卡面积太大）。不再按「没课 / 上完课」分两档。
 */
private val EmptyCardMinHeight = 148.dp

private val TimeLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
/** 页头日期行用的星期几个字：只写「周六」，不写「星期六」。 */
private val WeekdayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
