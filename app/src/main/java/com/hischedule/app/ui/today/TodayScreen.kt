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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.Dp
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
import com.hischedule.app.domain.shortLocation
import com.hischedule.app.ui.DOCK_BOTTOM_MARGIN
import com.hischedule.app.ui.DOCK_HEIGHT
import com.hischedule.app.ui.LocalTabVisible
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyScheduleHint
import com.hischedule.app.ui.components.FadeAwayTitle
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppTag
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.InlineEntry
import com.hischedule.app.ui.design.InlineEntryRow
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionPale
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
 * 今日页 · 方向 B「大字节目单」（2026-12-19 重做）：
 * 这一页只回答「今天是什么日子、此刻最该看哪节课、接下来还有哪些」。
 *
 * 版面自上而下：
 * 1. **海报页头**：`12月19日`（`Display` 36sp，月与日同一字号）在上、`周六` 在下，两行随滚动淡出
 *    （`FadeAwayTitle`）；`周六` 同一行右端内联三入口（空教室 / 考试 / 成绩，`InlineEntryRow`，
 *    不另起工具条）。周次不在这里重复写——页脚「每周课量」右上角已有「第 N / 总周数 周」。
 * 2. **主视觉色块**（`SongHero`）：下一节 / 进行中的那节课，整块 `tone.body` 染底 + `tone.ink` 彩字，
 *    44sp 大钟点 + 课名 + 节次地点；进行中给出下课时间、倒计时与 3dp 进度。紧接页头。
 * 3. **细线节目单**（`ProgramList`）：其余还没上的课，左起时间列 + 4dp 课程色条 + 课名 / 地点。
 * 4. **页脚每周课量**（`WeeklyFoot`）：整学期每周课量柱阵，已过墨色、本周 `Accent`、未来淡灰；
 *    钉在页面底部（dock 上方那档）不随内容长短移动——课多时只有页头 / 主视觉 / 节目单在滚动区里滚。
 *
 * 已结束的课不再出现在今日页（2026-12-19 用户：「把已经结束的删掉」，数据不动——课表本体仍留着，
 * 只是今日页只回答「此刻」「接下来」；全上完时由空态卡「今天的课都上完了」收尾）。
 *
 * 考试日（`todayExams` 非空）：主视觉换成暖色考试块，其余考试与当天剩余的课退回节目单行——
 * 那天的第一件事是「几点考、在哪考」，课可以让位。没有课 / 全上完了仍用原来的空态卡收尾。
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

                // 考试日先摆考试：焦点只给一场，其余考试走节目单行；课程随后让位到清单。
                val examFocusIndex = focusExamIndex(todayExams, now)
                val focusExam = examFocusIndex?.let { todayExams[it] }
                val otherExams = if (examFocusIndex == null) {
                    todayExams
                } else {
                    todayExams.filterIndexed { index, _ -> index != examFocusIndex }
                }

                if (todayExams.isNotEmpty()) {
                    if (focusExam != null) {
                        ExamFocusHero(exam = focusExam, now = now, onClick = onOpenExams)
                    }
                    if (otherExams.isNotEmpty()) {
                        if (focusExam != null) Spacer(Modifier.height(AppSpacing.Md))
                        ProgramList(
                            rows = otherExams.mapIndexed { index, exam ->
                                exam.toProgramRow(index = index, onClick = onOpenExams)
                            },
                        )
                    }
                    if (liveSlots.isNotEmpty()) {
                        if (focusExam != null || otherExams.isNotEmpty()) {
                            Spacer(Modifier.height(AppSpacing.Md))
                        }
                        ProgramList(
                            rows = liveSlots.map { slot ->
                                slot.toProgramRow(tone = toneMap[slot.course.name] ?: tones.first())
                            },
                        )
                    }
                } else if (liveSlots.isNotEmpty()) {
                    // 没有考试时仍是课程主视觉：正在上 > 下一节。
                    val focusIndex = focusSlotIndex(liveSlots)
                    val focusSlot = liveSlots[focusIndex]
                    CourseHero(
                        slot = focusSlot,
                        tone = toneMap[focusSlot.course.name] ?: tones.first(),
                        now = now,
                    )
                    val rest = liveSlots.filterIndexed { index, _ -> index != focusIndex }
                    if (rest.isNotEmpty()) {
                        Spacer(Modifier.height(AppSpacing.Sm))
                        ProgramList(
                            rows = rest.map { slot ->
                                slot.toProgramRow(tone = toneMap[slot.course.name] ?: tones.first())
                            },
                        )
                    }
                }

                if (liveSlots.isEmpty() && focusExam == null) {
                    // 今天有考试但都不再是焦点时，上面已经摆过其他考试的节目单，空态卡和它之间仍留一档间距；
                    // 紧跟页头时由卡片自己的 `HeroTopGap` 接管，不再叠一档 Md（否则和聚焦卡位置对不上）。
                    if (todayExams.isNotEmpty()) Spacer(Modifier.height(AppSpacing.Md))
                    EmptyTodayCard(
                        empty = slots.isEmpty(),
                        // 「有没有课表」「这张表有没有课」「今天有没有课」是三件事：
                        // 别替一张没填的表下「今天没有课」的结论。
                        hint = when {
                            semester == null && semesters.orEmpty().isEmpty() -> "还没有课表"
                            semester == null -> "还没有选择课表"
                            courses.isEmpty() -> "这张课表还没有课程"
                            else -> "今天没有课"
                        },
                        nextCourse = nextCourse,
                    )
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
            )
        }
    }
}

/**
 * 主视觉色块（课程日 / 考试日共用）：整块极浅课程色（`tone.body`）染底 + `tone.ink` 彩字，
 * 大钟点立住，其余全压在它下面。
 *
 * 为什么染 `body` 而不是铺 `header`：`header` 是给色带、小标记定的高饱和粉彩，铺满整张卡
 * 像色卡 / PPT 色块，浅色刺眼、深色发闷；`body` 只比页面灰底深一点点，配同色系 `ink` 彩字
 * （浅色 #2A6FBC / 深色 #A9C9F5）才有「这门课的天气卡」的感觉，又和下面的节目单是同一个 App。
 * 不加顶部色带、不加边框：色块和页面的边界只靠 `body` 这一层底色区分。
 *
 * @param background 块底色：课程日传 `tone.body`，考试日传 `WarningBg`。
 * @param ink 块内全部文字 / 进度条的颜色：课程日传 `tone.ink`，考试日传 `WarningInk`。
 * @param pillContainer / pillInk 左上角状态标签的底与字色（课程色 header + ink / 考试暖色）。
 * @param trailing 右上角倒计时（「还有 26 分钟」「还剩 47 分钟」等），没有就传 null。
 * @param time 44sp 大钟点：下一节 / 进行中传对应时刻。
 * @param progress 进行中才传 0..1，画一条 3dp 进度；其余状态传 null，不画空轨道。
 * @param onClick 非空时整块可点（考试日点了去考试页）；课程主视觉不可点。
 *
 * **高度固定**（2026-12-19）：与 [EmptyTodayCard] 共用 [heroCardHeight]。课名只占一行（长了省略号）、
 * meta 为空也占一行、进度条槽位常驻，因此「下一节 / 即将开始 / 进行中 / 考试 / 空态」切换时卡片不跳；
 * 槽位行高都用固定 sp，字号放大时两张卡一起等比例变高。
 */
@Composable
private fun SongHero(
    background: Color,
    ink: Color,
    pillContainer: Color,
    pillInk: Color,
    pill: String,
    trailing: String?,
    time: String,
    title: String,
    meta: String,
    progress: Float?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(AppRadius.Panel)
    val density = LocalDensity.current
    val cardHeight = heroCardHeight()
    val statusRowHeight = with(density) { HeroTagLineHeight.toDp() } + HeroTagPillPadding
    val metaSlotHeight = with(density) { HeroMetaLineHeight.toDp() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding)
            .padding(top = HeroTopGap)
            .height(cardHeight)
            .clip(shape)
            // 先铺底色再挂点击：`pressHighlight` 画在底色之上，按下去才看得见那一层压暗；
            // 反过来的话高亮会被自己的背景盖掉。
            .background(background)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(HeroPadding),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(statusRowHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppTag(text = pill, container = pillContainer, content = pillInk)
            Spacer(Modifier.weight(1f))
            if (trailing != null) {
                Text(
                    text = trailing,
                    style = AppTabular,
                    fontSize = AppType.Footnote,
                    lineHeight = HeroTagLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    color = ink.copy(alpha = 0.78f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height(HeroTimeTopGap))
        Text(
            text = time,
            style = AppTabular,
            fontSize = AppType.Metric,
            lineHeight = MetricLineHeight,
            fontWeight = FontWeight.Bold,
            letterSpacing = MetricTracking,
            color = ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
        )
        Spacer(Modifier.height(HeroTitleTopGap))
        // 课名只占一行：折两行会把卡片撑高、状态一换就跳；太长用省略号。
        Text(
            text = title,
            fontSize = AppType.Hero,
            lineHeight = HeroTitleLineHeight,
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(HeroMetaTopGap))
        // meta 槽位常驻：没地点没老师也占住这一行，不能让「下一节」比「进行中」矮一截。
        Box(
            modifier = Modifier.fillMaxWidth().height(metaSlotHeight),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    fontSize = AppType.Footnote,
                    lineHeight = HeroMetaLineHeight,
                    fontWeight = FontWeight.Medium,
                    color = ink.copy(alpha = 0.76f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        // 进度条槽位常驻（含上方的 12dp 间隔）：没有进度时只留空，不画空轨道，但高度不变。
        Box(
            modifier = Modifier.fillMaxWidth().height(HeroProgressSlot),
            contentAlignment = Alignment.BottomStart,
        ) {
            if (progress != null) {
                ThinProgress(
                    progress = progress,
                    track = ink.copy(alpha = 0.16f),
                    fill = ink,
                )
            }
        }
    }
}

@Composable
private fun CourseHero(slot: TodaySlot, tone: CourseTone, now: LocalDateTime) {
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
    // 大钟点：下一节报上课时间，进行中报下课时间（此刻最想知道的是「几点解放」）。
    val time = when (slot.state) {
        SlotState.NOW -> slot.end ?: slot.start
        else -> slot.start
    }?.format(TimeLabel) ?: "--:--"
    val meta = listOfNotNull(
        slot.periodLabel,
        slot.course.location.takeIf { it.isNotBlank() },
        slot.course.teacher.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    SongHero(
        background = tone.body,
        ink = tone.ink,
        pillContainer = tone.header,
        pillInk = tone.ink,
        pill = status,
        trailing = trailing,
        time = time,
        title = slot.course.name,
        meta = meta,
        progress = slot.progressAt(now),
    )
}

/** 考试日主视觉：同一副骨架换成暖色（`WarningBg` + `WarningInk`），整块可点去考试页。 */
@Composable
private fun ExamFocusHero(exam: Exam, now: LocalDateTime, onClick: () -> Unit) {
    val status = examStatusText(exam, now)
    // 大钟点只报开考时刻；教务原文里的时间（缺解析时）退回在下面这行里，不丢信息。
    val meta = listOfNotNull(
        examTimeText(exam).takeIf { exam.start == null && it.isNotBlank() },
        examPlaceText(exam).takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    SongHero(
        background = WarningBg,
        ink = WarningInk,
        // 考试没有 header 档：用 WarningInk 16% 当暖色胶囊底（和进度条轨道同一个透明度）。
        pillContainer = WarningInk.copy(alpha = 0.16f),
        pillInk = WarningInk,
        pill = "${shortExamType(exam.examType)} · $status",
        trailing = examCountdownText(exam, now),
        time = exam.start?.format(TimeLabel) ?: "待定",
        title = exam.courseName,
        meta = meta,
        progress = examProgressAt(exam, now),
        onClick = onClick,
    )
}

/** 节目单里的一行：只读数据，交给 [ProgramList] 画。 */
private data class ProgramRow(
    val key: String,
    /** 开始时间（`HH:mm`）或「待定」；没有就不画这一行。 */
    val start: String?,
    val end: String?,
    /** 左侧 4dp 课程色条的颜色：课程取 `tone.ink`，考试取 `WarningInk`（小尺寸标记用深色才立得住）。 */
    val chip: Color,
    val title: String,
    val meta: String,
    /** 只有考试行可点（去考试页）；课程行只读。 */
    val onClick: (() -> Unit)? = null,
)

private fun TodaySlot.toProgramRow(tone: CourseTone): ProgramRow = ProgramRow(
    key = "c:${course.id}:${start?.toString()}:${end?.toString()}",
    start = start?.format(TimeLabel),
    end = end?.format(TimeLabel),
    chip = tone.ink,
    title = course.name,
    meta = listOfNotNull(
        periodLabel,
        shortLocation(course.location).takeIf { it.isNotBlank() },
    ).joinToString(" · "),
)

/** 考试 → 节目单行；`WarningInk` 是 composable getter，所以这个映射跟着 @Composable。 */
@Composable
private fun Exam.toProgramRow(index: Int, onClick: () -> Unit): ProgramRow = ProgramRow(
    key = "e:$id:$index",
    start = start?.format(TimeLabel) ?: "待定",
    end = end?.format(TimeLabel),
    chip = WarningInk,
    title = courseName,
    meta = listOfNotNull(
        shortExamType(examType).takeIf { it.isNotBlank() },
        examPlaceText(this).takeIf { it.isNotBlank() },
    ).joinToString(" · "),
    onClick = onClick,
)

/**
 * 细线节目单：其余课 / 其余考试，一行一节，行与行之间一条发丝线、不套卡。
 *
 * 行内只有两个落点：① 左起定宽时间列（开始时间 `Title` Bold、结束时间 `Footnote` 次级色），
 * ② 4dp 课程色条（`tone.ink`，窄条用深色才在白灰底上立得住）+ 课名（`Title` SemiBold）
 * + 一行节次 · 地点（**不显示老师**，2026-12-19 用户要求）。没有白卡、没有圆角——
 * 节目单就是目录，读的是次序，不需要每行自己再是一张卡。
 */
@Composable
private fun ProgramList(rows: List<ProgramRow>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding),
    ) {
        rows.forEachIndexed { index, row ->
            key(row.key) {
                if (index > 0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(AppSpacing.Hairline)
                            .background(Divider),
                    )
                }
                ProgramRowItem(row = row)
            }
        }
    }
}

@Composable
private fun ProgramRowItem(row: ProgramRow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ProgramRowHeight)
            .then(
                if (row.onClick != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                        role = Role.Button,
                        onClick = row.onClick,
                    )
                } else {
                    Modifier
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.width(ProgramTimeWidth)) {
            if (row.start != null) {
                Text(
                    text = row.start,
                    style = AppTabular,
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (row.end != null) {
                Text(
                    text = row.end,
                    style = AppTabular,
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.width(ProgramGap))
        Box(
            Modifier
                .width(ProgramChipWidth)
                .height(ProgramChipHeight)
                .background(row.chip, RoundedCornerShape(ProgramChipRadius)),
        )
        Spacer(Modifier.width(ProgramGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                fontSize = AppType.Title,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(ProgramMetaTopGap))
            Text(
                text = row.meta,
                fontSize = AppType.Footnote,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 页脚「每周课量」：一整学期的周课量柱阵（几周就几根柱，不写死 20）。
 *
 * 已过周用 `TextPrimary` 86%（墨色柱）、本周唯一 `Accent`（和选周器「当前周」语义一致）、
 * 未来周淡灰 `InteractionPale`；柱高按当学期最大周课量归一、最矮也留 4dp（0 节的周不消失）。
 * 右上角写「第 N / 总周数 周」（如「第 7 / 20 周」）：N 用 `TextPrimary` Bold 唱主角，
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
                    week < currentWeek -> TextPrimary.copy(alpha = 0.86f)
                    week == currentWeek -> Accent
                    else -> InteractionPale
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(barHeight)
                        .background(barColor, RoundedCornerShape(WeekBarRadius)),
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
 * 3dp 圆头进度条，只用在主视觉块里：正在上的那节课 / 正在进行的考试走到哪了。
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
                .height(ProgressHeight)
                .background(fill, CircleShape),
        )
    }
}

/**
 * 没课 / 课都上完那张空态卡（和本周页同款的白卡 + 细线日历）。
 *
 * **和聚焦卡（`SongHero`）等大**（2026-12-19）：同一个 `HeroTopGap`、同一个 `AppRadius.Panel`、
 * 同一个 `heroCardHeight()`，内部内容居中；切换「今天没课 ↔ 有课」时卡片尺寸和位置都不动。
 *
 * @param empty true = 今天本来就没有课（或没课表），false = 今天的课都上完了。
 * @param hint 没有课时那句提示：要分清「没有课表 / 这张表没课 / 今天没课」三件事。
 */
@Composable
private fun EmptyTodayCard(empty: Boolean, hint: String, nextCourse: NextCourse?) {
    Surface(
        shape = RoundedCornerShape(AppRadius.Panel),
        color = AppSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding)
            .padding(top = HeroTopGap)
            .height(heroCardHeight()),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            if (empty) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyScheduleHint(
                        text = hint,
                        modifier = Modifier.padding(AppSpacing.Xl),
                    )
                    if (nextCourse != null) {
                        Spacer(Modifier.height(AppSpacing.Sm))
                        Text(
                            text = nextCourseLine(nextCourse),
                            fontSize = AppType.Footnote,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                // 今天的课全上完了：不再拿最后一节课当「焦点」（它已经过去），
                // 换一句话收尾，并把「下次什么时候来」补上。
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
                            text = nextCourseLine(nextCourse),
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

/** 空态卡里的「下次什么时候来」。 */
private fun nextCourseLine(nextCourse: NextCourse): String = buildString {
    append(nextCourse.dayLabel)
    append("第一节")
    if (nextCourse.time != null) append(" ${nextCourse.time}")
    append("  ·  ${nextCourse.name}")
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
    val dayLabel: String,
    val time: String?,
    val name: String,
)

/**
 * 今天之后的第一节课：往后找 7 天，按「哪一天有课 + 那天最早的一节」取。
 *
 * 只在今天没课时用来补一句「下次什么时候来」。算不出来（没课表、往后一周都没课）返回 null，
 * 空态卡就只留提示——不编一句「好好休息」之类的话。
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

/** 主视觉大钟点的行高与字距（44sp 字号下 `10:15` 收紧 1.9dp）。 */
private val MetricLineHeight = 46.sp
private val MetricTracking = (-1.9).sp

/** 日期行 `12月19日` 的行高（`Display` 36sp）。 */
private val DateLineHeight = 42.sp

/** 第二行星期的行高（`Hero` 22sp）。 */
private val WeekdayLineHeight = 28.sp

/** 主视觉色块的外部上间距：4dp，紧跟页头（已结束行删除后主视觉直接跟页头）。 */
private val HeroTopGap = 4.dp

/** 主视觉色块内边距：16dp 四周（`AppSpacing.Lg`）。 */
private val HeroPadding = AppSpacing.Lg

/** 主视觉内部：状态行 → 钟点 4dp；钟点 → 课名 2dp；课名 → 地点行 3dp。 */
private val HeroTimeTopGap = 4.dp
private val HeroTitleTopGap = 2.dp
private val HeroMetaTopGap = 3.dp

/** 节目单一行的高度：80dp，比旧清单 58dp 松一档——大字版每行要有呼吸。 */
private val ProgramRowHeight = 80.dp

/** 时间列宽 52dp：19sp 的 `HH:mm` 实宽约 45dp，留出余量才让每行课名起点对齐。 */
private val ProgramTimeWidth = 52.dp

/** 时间列 / 色条 / 正文之间的两道间距（11dp，同原型）。 */
private val ProgramGap = 11.dp

/** 节目单行首课程色条：4dp 宽、42dp 高、2dp 圆角，不贯穿行高。 */
private val ProgramChipWidth = 4.dp
private val ProgramChipHeight = 42.dp
private val ProgramChipRadius = 2.dp

/** 课名与元信息之间的间距（2dp）。 */
private val ProgramMetaTopGap = 2.dp

/** 每周课量柱：高 28dp 封顶、最矮 4dp、圆角 2dp、柱间 5dp。 */
private val WeekBarMaxHeight = 28.dp
private val WeekBarMinHeight = 4.dp
private val WeekBarRadius = 2.dp
private val WeekBarGap = 5.dp

/** 进度条高度：3dp 圆头（2dp 在染底卡片上太细，看不出走了多少）。 */
private val ProgressHeight = 3.dp

/**
 * 「即将开始」的时间边界：距离上课 30 分钟内才这么叫。
 *
 * 取半小时是因为一节课 45 分钟——上一节还没下课，「下一节快到了」才有意义；
 * 再远（例如 7 小时后）就是「下一节」，具体多久由倒计时照实报。
 */
private const val SoonStartMinutes = 30L

/**
 * 今日页主视觉卡（聚焦卡 `SongHero` / 空态卡 `EmptyTodayCard` 共用）的固定高度。
 *
 * 聚焦卡里会随状态伸缩的槽位都已固定：课名只占一行（长了省略号）、meta 槽位常驻、进度条槽位常驻；
 * 各槽位行高写死为 sp，在这里按当前 fontScale 换算求和——默认字号下 = 上下内边距 32 + 状态行 28 +
 * 4 + 46 + 2 + 27 + 3 + 24 + 15 = 181dp；系统放大字号时两张卡一起等比例变高，始终等大。
 */
@Composable
private fun heroCardHeight(): Dp {
    val density = LocalDensity.current
    val statusRow = with(density) { HeroTagLineHeight.toDp() } + HeroTagPillPadding
    val time = with(density) { MetricLineHeight.toDp() }
    val title = with(density) { HeroTitleLineHeight.toDp() }
    val meta = with(density) { HeroMetaLineHeight.toDp() }
    return HeroPadding * 2 + statusRow + HeroTimeTopGap + time + HeroTitleTopGap +
        title + HeroMetaTopGap + meta + HeroProgressSlot
}

/**
 * 槽位行高（sp，按 fontScale 缩放）：
 * - `HeroTagLineHeight`：左上胶囊及右上倒计时那一行，`AppTag` 没暴露行高，原先继承 `bodyLarge` 的 24sp，钉住；
 * - `HeroTitleLineHeight`：课名 22sp 单行行高；
 * - `HeroMetaLineHeight`：节次地点那一行，原先继承 `bodyLarge` 的 24sp，钉住。
 */
private val HeroTagLineHeight = 24.sp
private val HeroTitleLineHeight = 27.sp
private val HeroMetaLineHeight = 24.sp

/** `AppTag` 上下各 2dp 内边距，状态行槽位要把这 4dp 算进去。 */
private val HeroTagPillPadding = 4.dp

/** 进度条槽位：上方 12dp 间隔 + 3dp 条高（没有进度时只留空，不画轨道）。 */
private val HeroProgressSlot = AppSpacing.Md + ProgressHeight

private val TimeLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
/** 页头日期行用的星期几个字：只写「周六」，不写「星期六」。 */
private val WeekdayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
