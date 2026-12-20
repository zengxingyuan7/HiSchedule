package com.hischedule.app.ui.today

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
import com.hischedule.app.domain.countdown
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.shortExamType
import com.hischedule.app.domain.semesterWeekOneMonday
import com.hischedule.app.domain.shortLocation
import com.hischedule.app.ui.DOCK_BOTTOM_MARGIN
import com.hischedule.app.ui.DOCK_HEIGHT
import com.hischedule.app.ui.LocalTabVisible
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AgendaCard
import com.hischedule.app.ui.components.AgendaStatusCell
import com.hischedule.app.ui.components.AgendaDivider
import com.hischedule.app.ui.components.AgendaRow
import com.hischedule.app.ui.components.agendaStatusCellHeight
import com.hischedule.app.ui.components.EmptyScheduleHint
import com.hischedule.app.ui.components.FadeAwayTitle
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.InlineEntry
import com.hischedule.app.ui.design.InlineEntryRow
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.CardDivider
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
import java.time.temporal.ChronoUnit

/**
 * 今日页 · 方案 A「白卡日视图」（2026-12-19 第二版重做，取代同日早先的「大字节目单」）：
 * 这一页只回答「今天是什么日子、此刻最该看哪节课、接下来还有哪些」。
 *
 * 版面自上而下：
 * 1. **海报页头**：`12月19日`（`Display` 36sp，月与日同一字号）在上、`周六` 在下，两行随滚动淡出
 *    （`FadeAwayTitle`）；`周六` 同一行右端内联三入口（空教室 / 考试 / 成绩，`InlineEntryRow`，
 *    入口用 `Accent` 系统蓝——HIG「控件要和内容分得开」）。周次不在这里重复写——页脚「每周课量」
 *    右上角已有「第 N / 总周数 周」。
 * 2. **议程卡**（`AgendaCard`）：一张白卡收住「此刻」和今天剩下的条目，读成一页日程纸。
 *    焦点格（`FocusCell`）：8dp 课程色圆点 + 13sp 状态字（进行中 / 下一节 / 即将开始）；
 *    右上 13sp 倒计时；44sp 开始时间 + 17sp 结束时间（`10:15 – 11:50`，一眼看出起止）；
 *    22sp 课名；12sp 节次 · 地点 · 老师；底部 3dp 进度条（轨道 `CardDivider`、填充 `tone.ink`）。
 *    卡内其余课走 `AgendaRow`（68dp 行、3dp 色条、发丝线左起 16dp）。
 * 3. **今日小注**：卡下一行 12sp 次级灰「今天 N 节 · HH:mm 结束」。
 * 4. **页脚每周课量**（`WeeklyFoot`）：整学期每周课量柱阵，已过淡灰 14%、本周 `Accent`、未来 6% 淡灰；
 *    钉在页面底部（dock 上方那档）不随内容长短移动——课多时只有页头 / 议程卡 / 小注在滚动区里滚。
 *
 * 为什么从「彩块」改成白卡（2026-12-19，用户选方案 A）：课程色在一块卡上出现四次（胶囊底、彩字、
 * 进度、色条）等于把「这门课的天气」写成了背景；改成白卡后彩色只留在三个小记号上（圆点、色条、
 * 进度），层次靠字号与字重，和设置页 / 我的页同一套系统灰阶语言（Apple HIG：color sparingly）。
 *
 * 已结束的课不再出现在今日页（2026-12-19 用户：「把已经结束的删掉」，数据不动——课表本体仍留着，
 * 只是今日页只回答「此刻」「接下来」；全上完时由空态卡「今天的课都上完了」收尾）。
 *
 * 考试日（`todayExams` 非空）：焦点格换成暖色（`WarningBg` 底 + `WarningInk` 标记）的考试内容，
 * 其余考试与当天剩余的课退回卡内条目——那天的第一件事是「几点考、在哪考」，课可以让位。
 *
 * 数据口径不变：`activeSemester` 选表、`LocalTabVisible` 可见时才跑每分钟 tick（驱动倒计时与跨天）。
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
    // activeCourses（读到课 → 页头出现），id 到达后 selectedSemester 变成同一张表、
    // 数据源却切到 selectedCourses（此刻停在 stateIn 初值 emptyList()）→ 节数归零 → 那行消失。
    // 直接看 activeSemester：它非空时 semester 就是它、课程取 activeCourses；它为空时
    // semester 退到 selectedSemester、课程取 selectedCourses。数据源全程不换。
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
    // 同一门课在今日页和本周页是同一个颜色，大色块和节目单色条都靠它认。
    val tones = CourseTones
    // 与课表页同一个分配函数：不在同一格子里的课才可能同色。
    val totalWeeks = semester?.totalWeeks ?: 0
    val toneMap = remember(courses, tones, totalWeeks) {
        courseToneMap(courses, tones, totalWeeks)
    }

    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomContentPadding = navBar + DOCK_BOTTOM_MARGIN + DOCK_HEIGHT + AppSpacing.Xl

    // 今天有考试就先摆考试：只挑 `date == 今天` 的场次，不跟学期走——今天这场无论从哪个
    // 学期导进来的都该露出来；同一天上午一场、下午一场时按开考时间排，缺时间的排最后。
    val todayExams = remember(exams, today) {
        exams.filter { it.date == today }
            .sortedWith(compareBy(nullsFirst()) { it.start })
    }
    // 已经结束的课不再出现在今日页（不列、也不单独留一行），只把进行中 + 还没上的列出来。
    val liveSlots = slots.filter { it.state != SlotState.PAST }
    // 今天没课时补一句「下一节课在哪天几点」：空着的页面最该回答的就是「下次什么时候来」。
    val nextCourse = remember(semester, courses, settings.periodTimes, today) {
        nextCourseAfter(semester, courses, settings.periodTimes, today)
    }
    // 周次与每周课量：开学日未知就不画（不编假日期），页脚也只在算得出来时出现。
    val currentWeek = semester?.let { currentTeachingWeek(it, today) }
    val weeklyCounts = remember(semester, courses) { weeklyLessonCounts(semester, courses) }
    // 学期边界：第 1 周的周一算开学（与 `currentTeachingWeek` 同一口径），第 totalWeeks 周最后一天算结课。
    // 「今天有没有课」和「今天是不是在学期内」是两件事——放假时前者为假，但不能因此说「今天没有课」。
    val termStart = semester?.startDate?.let(::semesterWeekOneMonday)
    val termEnd = semester?.let { termStart?.plusWeeks(it.totalWeeks.toLong())?.minusDays(1) }

    // 页脚「每周课量」钉在底部（dock 上方那一档）：短内容时它本来就在底部，课多时只有中间的
    // 页头 / 主视觉 / 节目单在滚动区里滚，页脚不再被节目单推下去、也不会挪位置。
    // 滚动内容的底部按页脚实测高度留白，最后一行能滚到页脚上方不被压住。
    val footWeek: Int? = currentWeek?.takeIf { weeklyCounts.any { count -> count > 0 } }
    var footHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

    val scrollState = rememberScrollState()
    Box(modifier = Modifier.fillMaxSize()) {
        ScrollPage(
            scrollState = scrollState,
            contentPadding = PaddingValues(
                top = 0.dp,
                bottom = bottomContentPadding + if (footWeek != null) footHeight else 0.dp,
            ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                DayHeader(
                    today = today,
                    scrollState = scrollState,
                    onOpenEmptyRooms = onOpenEmptyRooms,
                    onOpenExams = onOpenExams,
                    onOpenGrades = onOpenGrades,
                )

                // 考试日先摆考试：焦点只给一场，其余考试退回卡内条目；课程随后让位。
                val examFocusIndex = focusExamIndex(todayExams, now)
                val focusExam = examFocusIndex?.let { todayExams[it] }
                val otherExams = if (examFocusIndex == null) {
                    todayExams
                } else {
                    todayExams.filterIndexed { index, _ -> index != examFocusIndex }
                }
                // 没有考试时焦点是「正在上 > 下一节」；有考试时课程全部退成条目。
                val focusSlot = if (focusExam == null && liveSlots.isNotEmpty()) {
                    liveSlots[focusSlotIndex(liveSlots)]
                } else {
                    null
                }
                val courseRows = if (focusSlot == null) {
                    liveSlots
                } else {
                    liveSlots.filter { it !== focusSlot }
                }
                val rows = buildList {
                    otherExams.forEachIndexed { index, exam -> add(exam.toAgendaEntry(index, onOpenExams)) }
                    courseRows.forEach { slot ->
                        add(slot.toAgendaEntry(toneMap[slot.course.name] ?: tones.first()))
                    }
                }
                val hasFocus = focusExam != null || focusSlot != null

                if (hasFocus || rows.isNotEmpty()) {
                    AgendaCard(
                        modifier = Modifier
                            .padding(horizontal = SettingsStyle.ScreenPadding)
                            .padding(top = AppSpacing.Sm),
                    ) {
                        if (focusExam != null) {
                            ExamFocusCell(exam = focusExam, now = now, onClick = onOpenExams)
                        } else if (focusSlot != null) {
                            CourseFocusCell(
                                slot = focusSlot,
                                tone = toneMap[focusSlot.course.name] ?: tones.first(),
                                now = now,
                            )
                        }
                        // 有焦点格时，第一条之前也要一条发丝线；没有焦点时第一条直接贴卡顶。
                        rows.forEachIndexed { index, row ->
                            key(row.key) {
                                if (index > 0 || hasFocus) AgendaDivider()
                                AgendaRow(
                                    start = row.start,
                                    end = row.end,
                                    barColor = row.bar,
                                    title = row.title,
                                    meta = row.meta,
                                    onClick = row.onClick,
                                )
                            }
                        }
                    }

                    // 今天还剩多少：考试日不说「N 节」（那是另一套口径），只在课程日补这一行。
                    if (todayExams.isEmpty() && slots.isNotEmpty()) {
                        val lastEnd = slots.lastOrNull()?.end?.format(TimeLabel)
                        DayNote(
                            text = if (lastEnd != null) {
                                "今天 ${slots.size} 节 · $lastEnd 结束"
                            } else {
                                "今天 ${slots.size} 节"
                            },
                        )
                    }
                } else {
                    // 空页面按「为什么空」分四种说法：没课表 / 还没开学 / 已结课 / 今天没课（或课上完了）。
                    // 老写法一律说「今天没有课」，于是在开学前、结课后都会说错话（2026-12-19 修）。
                    when {
                        semester == null || courses.isEmpty() -> NoScheduleCard(
                            hint = when {
                                semesters.orEmpty().isEmpty() -> "还没有课表"
                                semester == null -> "还没有选择课表"
                                else -> "这张课表还没有课程"
                            },
                            subtitle = when {
                                semesters.orEmpty().isEmpty() -> "在「我的」里用教务账号导入，也可以手动新建一张。"
                                semester == null -> "在课表管理里选一张，这里就会显示今天的课。"
                                else -> "在课表里添加课程，或重新从教务导入。"
                            },
                        )

                        termStart != null && semester != null && today.isBefore(termStart) -> TermStartCard(
                            semester = semester,
                            start = termStart,
                            daysLeft = ChronoUnit.DAYS.between(today, termStart),
                            firstDay = todayCourses(semester, courses, termStart).firstOrNull(),
                            firstDayCount = todayCourses(semester, courses, termStart).size,
                            periodTimes = settings.periodTimes,
                        )

                        termEnd != null && termStart != null && semester != null && today.isAfter(termEnd) -> TermEndCard(
                            semester = semester,
                            start = termStart,
                            end = termEnd,
                        )

                        else -> AgendaCard(
                            modifier = Modifier
                                .padding(horizontal = SettingsStyle.ScreenPadding)
                                .padding(top = AppSpacing.Sm),
                        ) {
                            EmptyDayBody(
                                text = if (slots.isEmpty()) "今天没有课" else "今天的课都上完了",
                            )
                            if (nextCourse != null) {
                                AgendaDivider()
                                AgendaRow(
                                    start = nextCourse.dayLabel,
                                    end = nextCourse.time,
                                    barColor = (toneMap[nextCourse.name] ?: tones.first()).ink,
                                    title = nextCourse.name,
                                    meta = nextCourse.meta,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (footWeek != null) {
            // 底色一路铺到屏幕底（含给 dock 留的那截空白），滚动内容从页脚下面经过时不会被透出来。
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(AppBackground)
                    .padding(bottom = bottomContentPadding),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { footHeight = with(density) { it.height.toDp() } },
                ) {
                    WeeklyFoot(counts = weeklyCounts, currentWeek = footWeek)
                }
            }
        }
    }
}

/**
 * 海报页头：`12月19日` 一行 → 下一行左 `周六`、右端三入口同排。
 *
 * 位置（2026-12-19 用户两轮调整后定）：日期组不再贴死状态栏，上方留 `AppSpacing.Lg`；
 * 三入口与 `周六` 同行（不再单占一行 —— 曾放页头首行占掉 44dp 把日期压下去，也试过挪到
 * `周六` 下一行，用户最终要「周六和功能在同一行」）。仍不另起满宽工具条
 * （满宽三段条 + dock 上下「三条」并列太乱）。
 * `周六` 与三入口同排、都在 `FadeAwayTitle` 之外：只随页面正常上滚，不参与日期大数字的淡出缩放——
 * 贴右的按钮不该在滚动时往左漂。
 * 日期读成一个完整日期：`12月19日` 整串同字号（`Display` 36sp）——用户反馈「月日放成一样大、
 * 现在的日太大了」，原先 72sp 的日和 22sp 的月、以及更早在首行角落当 12sp 灰字的月份都已废；
 * `周六` 单独落第二行。周次不写在页头：页脚「每周课量」右上角已经是「第 N / 总周数 周」。
 * 日期两行随滚动缩小淡出（`FadeAwayTitle`），不钉顶栏、不反白（用户指定）；
 * 入口行只随页面正常滚走。
 *
 * 三个入口常驻，不跟有没有课表挂钩：考试 / 成绩各有自己的缓存与登录抓取，没课表也能查；
 * 空教室点进去会提示先导入课表。入口是全 App 唯一去处，藏起来就等于没有这一功能。
 * 顺序 = 屏幕上的顺序：加新功能只加一项，不碰下面的布局。
 */
@Composable
private fun DayHeader(
    today: LocalDate,
    scrollState: ScrollState,
    onOpenEmptyRooms: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenGrades: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding)
            .padding(top = AppSpacing.Lg),
    ) {
        FadeAwayTitle(scrollState = scrollState) {
            Text(
                text = "${today.monthValue}月${today.dayOfMonth}日",
                style = AppTabular,
                fontSize = AppType.Display,
                lineHeight = DateLineHeight,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                softWrap = false,
            )
        }
        // 周六与三入口同一行：周六随滚动和日期一起淡出，三入口只随页面正常上滚。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FadeAwayTitle(scrollState = scrollState) {
                Text(
                    text = WeekdayLabels[today.dayOfWeek.value - 1],
                    fontSize = AppType.Hero,
                    lineHeight = WeekdayLineHeight,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            InlineEntryRow(
                entries = listOf(
                    InlineEntry(AppIcons.DoorOpen, "空教室", onOpenEmptyRooms),
                    InlineEntry(AppIcons.ClipboardCheck, "考试", onOpenExams),
                    InlineEntry(AppIcons.ChartColumn, "成绩", onOpenGrades),
                ),
                // 系统蓝：这三个是这一页唯一的动作，按 iOS 导航栏按钮的做法与「周六」分家
                // （2026-12-19 方案 A；HIG：differentiate controls from content）。
                tint = Accent,
            )
        }
    }
}

@Composable
private fun CourseFocusCell(slot: TodaySlot, tone: CourseTone, now: LocalDateTime) {
    val status = when (slot.state) {
        SlotState.NOW -> "进行中"
        SlotState.PAST -> "已结束"
        // 「即将开始」只留给真的快上课的那一会儿；离得远就老实说「下一节」，多久由倒计时照实报。
        SlotState.NEXT -> if (slot.isStartingSoon(now)) "即将开始" else "下一节"
    }
    val trailing = when (slot.state) {
        SlotState.NOW -> nowCountdown(slot)
        SlotState.NEXT -> startCountdown(slot, now)
        SlotState.PAST -> null
    }
    val meta = listOfNotNull(
        slot.periodLabel,
        slot.course.location.takeIf { it.isNotBlank() },
        slot.course.teacher.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    AgendaStatusCell(
        accent = tone.ink,
        status = status,
        trailing = trailing,
        value = slot.start?.format(TimeLabel) ?: "--:--",
        // 开始时刻都没配就别报结束：「--:-- – 11:50」比只写「--:--」更像坏掉了。
        unit = slot.end?.format(TimeLabel)?.let { "– $it" }.takeIf { slot.start != null },
        title = slot.course.name,
        meta = meta,
        progress = slot.progressAt(now),
    )
}

/**
 * 考试日焦点格：同一副骨架换成暖色（`WarningBg` 底 + `WarningInk` 标记），整格可点去考试页。
 *
 * 这是白卡里**唯一会染底的一格**：考试日的第一件事是「几点考、在哪考」，暖色面比一个圆点
 * 更能把这件事和普通课区分开；卡片本身仍是白的，页面不会退回「一张彩卡」。
 */
@Composable
private fun ExamFocusCell(exam: Exam, now: LocalDateTime, onClick: () -> Unit) {
    val status = examStatusText(exam, now)
    // 大钟点只报开考时刻；教务原文里的时间（缺解析时）退回在下面这行里，不丢信息。
    val meta = listOfNotNull(
        examTimeText(exam).takeIf { exam.start == null && it.isNotBlank() },
        examPlaceText(exam).takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    AgendaStatusCell(
        accent = WarningInk,
        status = "${shortExamType(exam.examType)} · $status",
        trailing = examCountdownText(exam, now),
        value = exam.start?.format(TimeLabel) ?: "待定",
        unit = exam.end?.format(TimeLabel)?.let { "– $it" }.takeIf { exam.start != null },
        title = exam.courseName,
        meta = meta,
        progress = examProgressAt(exam, now),
        background = WarningBg,
        onClick = onClick,
    )
}

/** 议程卡里的一行：只读数据，交给 [AgendaRow] 画。 */
private class AgendaEntry(
    val key: String,
    /** 开始时间（`HH:mm`）或「待定」；没有就不画这一列。 */
    val start: String?,
    val end: String?,
    /** 左侧 3dp 课程色条的颜色：课程取 `tone.ink`，考试取 `WarningInk`（小尺寸标记用深色才立得住）。 */
    val bar: Color,
    val title: String,
    val meta: String,
    /** 只有考试行可点（去考试页）；课程行只读。 */
    val onClick: (() -> Unit)? = null,
)

private fun TodaySlot.toAgendaEntry(tone: CourseTone): AgendaEntry = AgendaEntry(
    key = "c:${course.id}:${start?.toString()}:${end?.toString()}",
    start = start?.format(TimeLabel),
    end = end?.format(TimeLabel),
    bar = tone.ink,
    title = course.name,
    meta = listOfNotNull(
        periodLabel,
        shortLocation(course.location).takeIf { it.isNotBlank() },
    ).joinToString(" · "),
)

/** 考试 → 议程条目；`WarningInk` 是 composable getter，所以这个映射跟着 @Composable。 */
@Composable
private fun Exam.toAgendaEntry(index: Int, onClick: () -> Unit): AgendaEntry = AgendaEntry(
    key = "e:$id:$index",
    start = start?.format(TimeLabel) ?: "待定",
    end = end?.format(TimeLabel),
    bar = WarningInk,
    title = courseName,
    meta = listOfNotNull(
        shortExamType(examType).takeIf { it.isNotBlank() },
        examPlaceText(this).takeIf { it.isNotBlank() },
    ).joinToString(" · "),
    onClick = onClick,
)

/**
 * 议程卡下面的一行小注：「今天 N 节 · 21:10 结束」。
 *
 * 页脚讲的是整个学期，这里补的是**今天**这一步的份量；数字取 `slots`（含已经上完的），
 * 所以一天之内不会缩水——读的是「今天有多少课」，不是倒计时。考试日不写这一行，
 * 那天的口径是场次与开考时间，混在一起会变成两套计数。
 */
@Composable
private fun DayNote(text: String) {
    Text(
        text = text,
        fontSize = AppType.Footnote,
        color = TextSecondary,
        modifier = Modifier
            .padding(horizontal = SettingsStyle.ScreenPadding)
            .padding(top = AppSpacing.Md, start = AppSpacing.Xs),
    )
}

/**
 * 页脚「每周课量」：一整学期的周课量柱阵（几周就几根柱，不写死 20）。
 *
 * 配色走灰阶降调（方案 A，2026-12-19）：已过周 `TextPrimary` 14% 淡灰柱（不再用 86% 近黑，
 * 整排不压眼）、本周唯一 `Accent`、未来周 6% 更淡——三层只靠深浅拉开，彩色只给「现在」。
 * 柱顶全圆头（`WeekBarShape`）；柱高按当学期最大周课量归一、最矮也留 4dp（0 节的周不消失）。
 * 右上角写「第 N / 总周数 周」（如「第 7 / 20 周」）：N 用 `Accent` Bold 唱主角，
 * 「第」「/ 总周数 周」退到 `TextSecondary` Medium——一眼先落到当前周；它给的是
 * 「整项任务走到哪」的形状，比只写「第 16 周」更能看出学期过了大半。
 */
@Composable
private fun WeeklyFoot(
    counts: List<Int>,
    currentWeek: Int,
    modifier: Modifier = Modifier,
) {
    val maxCount = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding)
            .padding(top = AppSpacing.Xl),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(text = "每周课量", fontSize = AppType.Footnote, color = TextSecondary)
            Spacer(Modifier.weight(1f))
            // 重要度分层：当前周数用强调色加粗唱主角（与下方本周柱同色），「第 / 总周数 / 周」
            // 退到次级灰——一眼先看到「第几周」，总周数只是参照。
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = TextSecondary, fontWeight = FontWeight.Medium)) {
                        append("第 ")
                    }
                    withStyle(SpanStyle(color = Accent, fontWeight = FontWeight.Bold)) {
                        append("$currentWeek")
                    }
                    withStyle(SpanStyle(color = TextSecondary, fontWeight = FontWeight.Medium)) {
                        append(" / ${counts.size} 周")
                    }
                },
                style = AppTabular,
                fontSize = AppType.Footnote,
            )
        }
        Spacer(Modifier.height(AppSpacing.Sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(WeekBarMaxHeight),
            horizontalArrangement = Arrangement.spacedBy(WeekBarGap),
            verticalAlignment = Alignment.Bottom,
        ) {
            counts.forEachIndexed { index, count ->
                val week = index + 1
                val barHeight = (WeekBarMaxHeight * (count.toFloat() / maxCount))
                    .coerceAtLeast(WeekBarMinHeight)
                val barColor = when {
                    week < currentWeek -> TextPrimary.copy(alpha = WeekBarPastAlpha)
                    week == currentWeek -> Accent
                    else -> TextPrimary.copy(alpha = WeekBarFutureAlpha)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(barHeight)
                        .background(barColor, WeekBarShape),
                )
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
 * 「今天没有课 / 今天的课都上完了」那张安静区：细线日历 + 一句 13sp 灰字，居中。
 *
 * 高度与议程卡的状态格一致（[agendaStatusCellHeight]），有课 ↔ 没课切换时卡片不跳；
 * 「下次」不写在这里，交给卡内下面那一条 `AgendaRow`——同一张卡里，一行事一行读。
 */
@Composable
private fun EmptyDayBody(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().height(agendaStatusCellHeight()),
        contentAlignment = Alignment.Center,
    ) {
        EmptyScheduleHint(text = text, modifier = Modifier.padding(AppSpacing.Xl))
    }
}

/**
 * 还没有课表 / 还没有选课表 / 这张表没有课：卡片里给一句说明 + 一行去处，**不放按钮**。
 *
 * 为什么不在今日页放「去导入」按钮（2026-12-19 用户定）：真要去的地方在「我的 → 教务登录」
 * 或「课表管理」，今日页多一颗按钮就要多一条跳转链路，也和欢迎页的主行动重复。
 */
@Composable
private fun NoScheduleCard(hint: String, subtitle: String) {
    AgendaCard(
        modifier = Modifier
            .padding(horizontal = SettingsStyle.ScreenPadding)
            .padding(top = AppSpacing.Sm),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(agendaStatusCellHeight())
                .padding(AppSpacing.Lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            EmptyScheduleHint(text = hint)
            Spacer(Modifier.height(AppSpacing.Sm))
            Text(
                text = subtitle,
                fontSize = AppType.Footnote,
                lineHeight = 17.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * 还没开学：白卡里报「距开学天数」，而不是说「今天没有课」。
 *
 * 大字是天数（44sp），右上补开学日期；标题是学期名，meta 写「周几 · 第 1 周 · 共 N 周」；
 * 卡下一行报开学第一天几节、几点开始——放假期间这页能回答的只有「还有多久、那天什么样」。
 * 不画页脚（没有「本周」，柱阵会全落在「未来」那一档）。
 */
@Composable
private fun TermStartCard(
    semester: Semester,
    start: LocalDate,
    daysLeft: Long,
    firstDay: Course?,
    firstDayCount: Int,
    periodTimes: List<PeriodTime>,
) {
    AgendaCard(
        modifier = Modifier
            .padding(horizontal = SettingsStyle.ScreenPadding)
            .padding(top = AppSpacing.Sm),
    ) {
        AgendaStatusCell(
            accent = TextSecondary,
            status = "还没开学",
            trailing = "${start.monthValue}月${start.dayOfMonth}日",
            value = daysLeft.toString(),
            unit = "天后开学",
            title = semester.name,
            meta = "${WeekdayLabels[start.dayOfWeek.value - 1]} · 第 1 周 · 共 ${semester.totalWeeks} 周",
        )
    }
    val firstStart = periodTimes.firstOrNull { it.period == firstDay?.startPeriod }?.start
    DayNote(
        when {
            firstDayCount <= 0 -> "开学第一天没有课"
            firstStart != null -> "开学第一天 $firstDayCount 节 · ${firstStart.format(TimeLabel)} 开始"
            else -> "开学第一天 $firstDayCount 节"
        },
    )
}

/**
 * 学期已结束：大字报「共 N 周」，右上结课日，卡下说明「新学期课表导入后这里会显示距开学天数」。
 *
 * 不报「放假 N 天」：没有下一张表时这个数字会一天天涨成三位数，用户真正关心的是「下一张表在哪」。
 * 同理页脚不画（没有「本周」）。
 */
@Composable
private fun TermEndCard(semester: Semester, start: LocalDate, end: LocalDate) {
    AgendaCard(
        modifier = Modifier
            .padding(horizontal = SettingsStyle.ScreenPadding)
            .padding(top = AppSpacing.Sm),
    ) {
        AgendaStatusCell(
            accent = TextSecondary,
            status = "学期已结束",
            trailing = "${end.monthValue}月${end.dayOfMonth}日 结课",
            value = semester.totalWeeks.toString(),
            unit = "周",
            title = semester.name,
            meta = "${start.monthValue}月${start.dayOfMonth}日 开学 · ${end.monthValue}月${end.dayOfMonth}日 结课",
        )
    }
    DayNote("新学期课表导入后，这里会显示距开学天数")
}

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
 * 今天该放大看哪一门：正在上 > 还没上的第一节。
 * 传进来的已经是没上完的课，不存在「已结束」的主视觉。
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

/** 主视觉右上角的倒计时：未开考报「多久后开考」，进行中报「还剩多久」。 */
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

/** 考试时间：不写日期，考试只出现在当天。 */
private fun examTimeText(exam: Exam): String = when {
    exam.start != null && exam.end != null ->
        "${exam.start.format(TimeLabel)} – ${exam.end.format(TimeLabel)}"
    exam.start != null -> exam.start.format(TimeLabel)
    else -> exam.rawTime.trim()
}

/** 考场 + 座位：地点和座位之间用两格间距，和课程主视觉的 `节次 · 地点 · 老师` 同一种读法。 */
private fun examPlaceText(exam: Exam): String = listOfNotNull(
    exam.location.takeIf { it.isNotBlank() },
    exam.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" },
).joinToString(" · ")

/** 进行中那张主视觉的倒计时；没配结束时间或已经上完时不报。 */
private fun nowCountdown(slot: TodaySlot): String? {
    if (slot.state != SlotState.NOW) return null
    if (slot.end == null) return null
    return if (slot.remainingMinutes <= 0) {
        "即将下课"
    } else {
        "还剩 ${durationText(slot.remainingMinutes)}"
    }
}

/** 下一节那张主视觉的倒计时：多久以后上课。 */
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
 * 每周课量：第 1 周到第 `totalWeeks` 周，每周有几门课落在这一天（周次表达式包含该周即算）。
 *
 * 只认显式教学周：开学日未知（`startDate == null`）时返回空——没有校历就不画柱阵，
 * 和「不显示第 X 周」同一口径，不编一个第 1 周出来。
 */
private fun weeklyLessonCounts(semester: Semester?, courses: List<Course>): List<Int> {
    if (semester == null || semester.startDate == null) return emptyList()
    val totalWeeks = semester.totalWeeks
    if (totalWeeks <= 0) return emptyList()
    val weekSets = courses.map { WeekExpression.parse(it.weeksExpr, totalWeeks) }
    return (1..totalWeeks).map { week -> weekSets.count { week in it } }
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
    /** `明天` / `周一`：没有课的那天，「下次」是星期几比日期好读。 */
    val dayLabel: String,
    val time: String?,
    val name: String,
    /** 条目副行：`下次 · 第 1–2 节 · 明德楼A1201`（不写老师）。 */
    val meta: String,
)

/**
 * 今天之后的第一节课：往后找两周，按「哪一天有课 + 那天最早的一节」取。
 *
 * 窗口从 7 天放宽到 14 天（2026-12-19）：国庆 / 寒假那种连着停课一周多的假期，
 * 7 天窗口会什么都取不到，空页面就只剩一句「今天没有课」，答不了「下次什么时候来」。
 * 算不出来（没课表、往后两周都没课）仍返回 null——不编一句「好好休息」。
 */
private fun nextCourseAfter(
    semester: Semester?,
    courses: List<Course>,
    periodTimes: List<PeriodTime>,
    today: LocalDate,
): NextCourse? {
    if (semester == null) return null
    val byPeriod = periodTimes.associateBy { it.period }
    for (offset in 1..14) {
        val date = today.plusDays(offset.toLong())
        val first = todayCourses(semester, courses, date).firstOrNull() ?: continue
        val dayLabel = if (offset == 1) "明天" else WeekdayLabels[date.dayOfWeek.value - 1]
        return NextCourse(
            dayLabel = dayLabel,
            time = byPeriod[first.startPeriod]?.start?.format(TimeLabel),
            name = first.name,
            meta = listOfNotNull(
                "下次",
                coursePeriodLabel(first),
                shortLocation(first.location).takeIf { it.isNotBlank() },
            ).joinToString(" · "),
        )
    }
    return null
}

/** 「第1-8节」：起止节次相同就只写一节（`NextCourse` 与今日条目同一读法）。 */
private fun coursePeriodLabel(course: Course): String =
    if (course.startPeriod == course.endPeriod) {
        "第${course.startPeriod}节"
    } else {
        "第${course.startPeriod}-${course.endPeriod}节"
    }

/** 向上取整到分钟：08:10 的课在 08:09:01 显示「1 分钟」，不显示「0」。 */
private fun minutesUntil(from: LocalDateTime, to: LocalDateTime): Long {
    val seconds = Duration.between(from, to).seconds
    if (seconds <= 0) return 0
    return (seconds + 59) / 60
}

// ── 尺寸与文案 ─────────────────────────────────────────────────────────────

/** 日期行 `12月19日` 的行高（`Display` 36sp）。 */
private val DateLineHeight = 42.sp

/** 第二行星期的行高（`Hero` 22sp）。 */
private val WeekdayLineHeight = 28.sp

/** 每周课量柱：高 28dp 封顶、最矮 4dp、全圆头、柱间 5dp；已过 14% 灰、未来 6% 灰。 */
private val WeekBarMaxHeight = 28.dp
private val WeekBarMinHeight = 4.dp
private val WeekBarShape = RoundedCornerShape(percent = 50)
private val WeekBarGap = 5.dp
private const val WeekBarPastAlpha = 0.14f
private const val WeekBarFutureAlpha = 0.06f

/** 进度条高度：3dp 圆头（2dp 在染底卡片上太细，看不出走了多少）。 */
private val ProgressHeight = 3.dp

/**
 * 「即将开始」的时间边界：距离上课 30 分钟内才这么叫。
 *
 * 取半小时是因为一节课 45 分钟——上一节还没下课，「下一节快到了」才有意义；
 * 再远（例如 7 小时后）就是「下一节」，具体多久由倒计时照实报。
 */
private const val SoonStartMinutes = 30L

private val TimeLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
/** 页头日期行用的星期几个字：只写「周六」，不写「星期六」。 */
private val WeekdayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
