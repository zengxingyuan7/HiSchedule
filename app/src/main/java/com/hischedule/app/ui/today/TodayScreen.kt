package com.hischedule.app.ui.today

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.ExamPhase
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.countdown
import com.hischedule.app.domain.displayName
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.shortExamType
import com.hischedule.app.domain.semesterWeekOneMonday
import com.hischedule.app.domain.shortLocation
import com.hischedule.app.ui.DOCK_BOTTOM_MARGIN
import com.hischedule.app.ui.dockHeight
import com.hischedule.app.ui.LocalTabVisible
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AgendaCard
import com.hischedule.app.ui.components.AgendaStatusCell
import com.hischedule.app.ui.components.AgendaDivider
import com.hischedule.app.ui.components.AgendaRow
import com.hischedule.app.ui.components.FadeAwayTitle
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.LocalIsLandscape
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.InlineEntry
import com.hischedule.app.ui.design.InlineEntryRow
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AppSurface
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
 * 1. **日历页头**（2026-12-22 按苹果编辑刊头重排，方案 A；2026-12-23 日期收敛）：
 *    顶部 20dp 留白，强调色眉题 `● 今天 · 周二`（Accent 圆点 + Accent 小字）；
 *    下一行只留整串日期 `12月22日`（`Hero` 22sp SemiBold 墨色，不显示年份）。
 *    日期只是静态语境，焦点留给议程卡的 44sp 开始时间；整个日期块随滚动淡出
 *    （`FadeAwayTitle`）；留 16dp 后是一行三张等宽白色快捷卡片
 *    （空教室 / 考试 / 成绩，图标在上文字在下、墨色）。页头不写教学周次。
 * 2. **议程卡**（`AgendaCard`）：一张白卡收住「此刻」和今天剩下的条目，读成一页日程纸。
 *    焦点格（`FocusCell`）：8dp 课程色圆点 + 13sp 状态字（进行中 / 下一节 / 即将开始）；
 *    右上 13sp 倒计时；44sp 主视觉时刻（课前放大开始时刻 `10:15 – 11:50`、课中放大结束时刻
 *    `11:50 下课`，状态切换时淡切 180ms）；22sp 课名；14sp 地点 · 老师；
 *    底部 3dp 进度条（轨道 `CardDivider`、填充 `tone.ink`）。
 *    卡内其余课走 `AgendaRow`（68dp 行、3dp 色条、发丝线左右各 16dp）。
 * 3. **今日小注**：卡下一行 12sp 次级灰「今天 N 节 · HH:mm 结束」。
 *
 * 为什么从「彩块」改成白卡（2026-12-19，用户选方案 A）：课程色在一块卡上出现四次（胶囊底、彩字、
 * 进度、色条）等于把「这门课的天气」写成了背景；改成白卡后彩色只留在三个小记号上（圆点、色条、
 * 进度），层次靠字号与字重，和设置页 / 我的页同一套系统灰阶语言（Apple HIG：color sparingly）。
 *
 * 已结束的课不再出现在今日页（2026-12-19 用户：「把已经结束的删掉」，数据不动——课表本体仍留着，
 * 只是今日页只回答「此刻」「接下来」；全上完时由空态卡「🎉 + 今天的课都上完啦」收尾）。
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
    // H4 空态的下一步：三处直达，均由 AppRoot 决定路由。
    onOpenAccount: () -> Unit,
    onOpenSemesters: () -> Unit,
    onOpenAddCourse: () -> Unit,
    // 议程卡 / 小注首次完成布局时回调一次：宿主据此撤系统 splash（见 AppRoot）。
    onContentLaidOut: () -> Unit = {},
) {
    val activeSemester by vm.activeSemester.collectAsState()
    val selectedSemester by vm.selectedSemester.collectAsState()
    val activeCourses by vm.activeCourses.collectAsState()
    val selectedCourses by vm.selectedCourses.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val settings by vm.settings.collectAsState()
    // 首屏数据就绪（学期 / 当前课表 / 课程都读过一次）。冷启动头几十毫秒里这些流还是初值，
    // 直接画会把「还没有课表」或「今天没有课」的空态卡先摆出来，数据一到再换聚焦卡，
    // 中间的 animateContentSize 就会把卡片从矮拉到高：看到卡片只露出下半截、卡下小注
    // 过一会儿才展开。等 dataReady 之后再画卡片，并让卡片首次出现时不带高度动画。
    val dataReady by vm.dataReady.collectAsState()
    var contentReady by remember { mutableStateOf(dataReady) }
    LaunchedEffect(dataReady) {
        if (!dataReady || contentReady) return@LaunchedEffect
        // 多等两帧：dataReady 只保证库读过一次，stateIn 的课程流可能晚一两帧才铺到界面。
        withFrameNanos { }
        withFrameNanos { }
        contentReady = true
    }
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
    // 横屏 dock 竖排在左侧，底部不再为 dock 留白；竖屏保持原口径。
    val bottomContentPadding = navBar +
        (if (LocalIsLandscape.current) 0.dp else DOCK_BOTTOM_MARGIN + dockHeight()) + AppSpacing.Xl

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
    // 学期边界：第 1 周的周一算开学（与 `currentTeachingWeek` 同一口径），第 totalWeeks 周最后一天算结课。
    // 「今天有没有课」和「今天是不是在学期内」是两件事——放假时前者为假，但不能因此说「今天没有课」。
    val termStart = semester?.startDate?.let(::semesterWeekOneMonday)
    val termEnd = semester?.let { termStart?.plusWeeks(it.totalWeeks.toLong())?.minusDays(1) }

    val scrollState = rememberScrollState()
    Box(modifier = Modifier.fillMaxSize()) {
        ScrollPage(
            scrollState = scrollState,
            contentPadding = PaddingValues(top = 0.dp, bottom = bottomContentPadding),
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

                // M2（2026-12-22）：空态卡不再借状态格 170dp 做下限，按内容自然收紧；「有课 ↔ 没课」
                // 切换时的「不跳」改由这层常驻父容器的高度弹簧补间承担。有课分支与空态分支的
                // AgendaCard 是两个不同调用点，动画必须挂在跨分支一直存在的节点上才生效。
                // 用 Column 而不是 Box：每个分支都是「卡 + 卡下小注」的纵向兄弟，Box 会叠在一起。
                // 只补间高度、内容即时切换（Q2=1）；Reduce Motion 下 springOrSnap 直接跳终态。
                // 冷启动数据未就绪前不画议程卡：先画空态再换聚焦卡，高度弹簧会把卡片
                // 从矮拉到高（卡片先只露下半截、小注后展开）。就绪后整块一次性出现，
                // animateContentSize 只负责之后「有课 ↔ 没课」的切换。
                // 首次布局完成时回调一次（onGloballyPositioned 在 layout 阶段触发，
                // 此时议程卡与小注已经摆好位置，宿主可以立刻放行首屏）。
                var contentLaidOut by remember { mutableStateOf(false) }
                if (contentReady) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned {
                            if (!contentLaidOut) {
                                contentLaidOut = true
                                onContentLaidOut()
                            }
                        }
                        .animateContentSize(
                            animationSpec = MotionScale.springOrSnap(
                                dampingRatio = 0.9f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                ) {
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
                    // H4：说法跟着去处一起分流——三种空态各有一条直达动作，不再只写一句「去我的」。
                    val noScheduleNext = when {
                        semesters.orEmpty().isEmpty() ->
                            EmptyNextStep("去登录教务", AppIcons.Login, onOpenAccount)
                        semester == null ->
                            EmptyNextStep("去课表管理", AppIcons.Calendars, onOpenSemesters)
                        else ->
                            EmptyNextStep("去添加课程", AppIcons.Plus, onOpenAddCourse)
                    }
                    when {
                        semester == null || courses.isEmpty() -> NoScheduleCard(
                            hint = when {
                                semesters.orEmpty().isEmpty() -> "还没有课表"
                                semester == null -> "还没有选择课表"
                                else -> "这张课表还没有课程"
                            },
                            subtitle = when {
                                semesters.orEmpty().isEmpty() -> "用教务账号导入，或者自己新建一张。"
                                semester == null -> "选一张课表，这里就会显示今天的课。"
                                else -> "给这张课表添加课程，就能看到今天的安排。"
                            },
                            actionLabel = noScheduleNext.label,
                            actionIcon = noScheduleNext.icon,
                            onAction = noScheduleNext.onClick,
                        )

                        // 走到这里 semester 必非空（上一分支已收走 semester == null）。
                        termStart != null && today.isBefore(termStart) -> TermStartCard(
                            semester = semester,
                            start = termStart,
                            daysLeft = ChronoUnit.DAYS.between(today, termStart),
                            firstDay = todayCourses(semester, courses, termStart).firstOrNull(),
                            firstDayCount = todayCourses(semester, courses, termStart).size,
                            periodTimes = settings.periodTimes,
                        )

                        termEnd != null && termStart != null && today.isAfter(termEnd) -> TermEndCard(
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
                                text = if (slots.isNotEmpty()) "今天的课都上完啦" else "今天没有课",
                                // 「今天没有课」与周课表「本周没有课」同属课表类空态，统一用纯日历
                                // AppIcons.Calendar（与 EmptyScheduleHint 同一张脸）；只有「课都上完啦」
                                // 保留带勾的 CalendarCheck，表达「今天这一格已完成」。
                                icon = if (slots.isNotEmpty()) AppIcons.CalendarCheck else AppIcons.Calendar,
                                // Q4：往后 14 天都没有课时，空态主句下补一句「接下来两周没有课」，
                                // 回答「下次什么时候来」在算不出来时的真空。
                                subtitle = if (nextCourse == null) "接下来两周没有课" else null,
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
            }
        }
    }
}

/**
 * 编辑刊头式日期页头：强调色眉题 `● 今天 · 周二`，下方整串日期 `12月22日`
 * （`Hero` 22sp SemiBold，不显示年份）；再下方三张等宽白色快捷卡片。
 *
 * 方案 A（2026-12-22 用户选定）：删掉原先独立一行的年份眉题与带底色的星期胶囊——
 * 静态信息不伪装成可点按钮；强调色只落在眉题圆点与文字上（Apple HIG：color sparingly）。
 * 2026-12-23 日期从 `Display` 36sp 降到 `Hero` 22sp：日期在锁屏与状态栏已有，
 * 唯一的主视觉让给议程卡里的 44sp 开始时间（连着倒计时、课名、地点，才是行动信息）；
 * 日期只需清楚可读、一眼确认，不抢第一落点。
 * 整个日期块随滚动淡出（`FadeAwayTitle`），入口行只随页面正常上滚。页头不写教学周次。
 *
 * 三个入口从「周六」右端的一排蓝色小字改成**独立一行三张等宽白卡**：
 * 白卡给出清楚的边界与点击区，墨色与全页黑白灰统一，`Accent` 蓝只留给今日与选中态；
 * 每张卡图标在上、文字在下（对应 `FlatIconAction` 的竖排），水平居中，不再连成一条工具条。
 * 入口与页面左缘对齐，三张卡等宽、间隔 10dp，宽度随屏幕自适应。
 *
 * 三个入口常驻，不跟有没有课表挂钩：考试 / 成绩各有自己的缓存与登录抓取，没课表也能查；
 * 空教室点进去会提示先导入课表。入口是全 App 唯一去处，藏起来就等于没有这一功能。
 * 顺序 = 屏幕上的顺序：加新功能只加一项，不碰下面的布局。
 */
@Composable
internal fun DayHeader(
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
            .padding(top = AppSpacing.Xl),
    ) {
        FadeAwayTitle(scrollState = scrollState, distance = 72.dp) {
            val weekday = WeekdayLabels[today.dayOfWeek.value - 1]
            // 编辑刊头式日期：强调色眉题「● 今天 · 周二」收住语境，下一行给整串「12月22日」
            // （2026-12-22 用户要求去掉年份，只留月日；2026-12-23 收敛到 Hero 22sp SemiBold，
            // 主视觉让给议程卡的 44sp 开始时间）。静态信息不伪装成按钮（Apple HIG：color sparingly）。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {
                        contentDescription = "${today.year}年${today.monthValue}月${today.dayOfMonth}日 $weekday"
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(EmphasisDotSize)
                            .clip(CircleShape)
                            .background(Accent),
                    )
                    Spacer(Modifier.width(AppSpacing.Sm))
                    Text(
                        text = "今天 · $weekday",
                        fontSize = AppType.Footnote,
                        lineHeight = DayMetaLineHeight,
                        fontWeight = FontWeight.SemiBold,
                        color = Accent,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = "${today.monthValue}月${today.dayOfMonth}日",
                    fontSize = AppType.Hero,
                    lineHeight = DayDateLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height(AppSpacing.Lg))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(QuickEntryGap),
        ) {
            QuickEntryCard(
                icon = AppIcons.DoorOpen,
                text = "空教室",
                onClick = onOpenEmptyRooms,
                modifier = Modifier.weight(1f),
            )
            QuickEntryCard(
                icon = AppIcons.FilePenLine,
                text = "考试",
                onClick = onOpenExams,
                modifier = Modifier.weight(1f),
            )
            QuickEntryCard(
                icon = AppIcons.ChartColumn,
                text = "成绩",
                onClick = onOpenGrades,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 今日页页头的快捷入口卡：白底圆角、图标在上文字在下、墨色，按下铺浅灰。
 *
 * 三张卡各自独立（不是连成一条的分段控件），边界由白卡 + 页面浅灰底衬出来，
 * 不再用底色/蓝字强撑存在感；同一行三等分，三个图标落在同一水平线上。
 */
@Composable
private fun QuickEntryCard(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            // 图标 + 文字：大字号下按内容长高，不裁字；1.0 字号仍由 56dp 兜底。
            .heightIn(min = QuickEntryHeight)
            .clip(AppRadius.card())
            .background(AppSurface)
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            // 文字字形的下沿比行框收得更紧，整体下移 0.5dp 做光学居中，上下留白才一样宽。
            modifier = Modifier.padding(top = QuickEntryOpticalShift),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 三个入口统一 22dp、同一套尺寸与排版，不做任何单独放大或光学补偿。
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.requiredSize(QuickEntryIconSize),
            )
            Spacer(Modifier.height(AppSpacing.Xs))
            Text(
                text = text,
                fontSize = AppType.BodySmall,
                lineHeight = QuickEntryLabelLineHeight,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                maxLines = 1,
            )
        }
    }
}

/** 三张快捷卡之间的间距。 */
private val QuickEntryGap = 10.dp

/**
 * 快捷卡高度：56dp——图标 22 + 间距 4 + 一行 13sp 文字居中后上下留 6dp 左右，
 * 和三张等宽卡一起形成横向长方形（宽约 100+dp，接近 2:1），不再是偏方的砖块。
 */
private val QuickEntryHeight = 56.dp

/** 快捷卡图标：与全页裸描边图标同一重量，22dp 配 13sp 文字不压字。 */
private val QuickEntryIconSize = 22.dp

/**
 * 快捷卡文字行高：必须显式指定 16sp。
 * 不写时会继承 Material 默认的 24sp 行高，文字下方多出一大截行距，整组内容看着偏上。
 */
private val QuickEntryLabelLineHeight = 16.sp

/** 视差补偿：Column 顶部加 1dp 内边距，经父级垂直居中后内容净下移 0.5dp。 */
private val QuickEntryOpticalShift = 1.dp

@Composable
internal fun CourseFocusCell(slot: TodaySlot, tone: CourseTone, now: LocalDateTime) {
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
    // 不再写「第几节-第几节」（2026-12-22 用户要求）：起止时刻已在大钟点上，
    // 这一行只留地点与老师。
    val meta = listOfNotNull(
        slot.course.location.takeIf { it.isNotBlank() },
        slot.course.teacher.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    val (value, unit) = focusMetric(slot.start, slot.end, slot.state == SlotState.NOW)
    AgendaStatusCell(
        accent = tone.ink,
        status = status,
        trailing = trailing,
        value = value,
        unit = unit,
        title = slot.course.name,
        meta = meta,
        progress = slot.progressAt(now),
    )
}

/**
 * 聚焦卡主视觉时刻：课前 / 未开考放大开始时刻，进行中放大结束时刻（配「下课 / 结束」标签）。
 * 缺结束时刻时一律退回开始时刻，不把未知时刻报成下课；开始时刻都没配就别报结束
 * （「--:-- – 11:50」比只写「--:--」更像坏掉了）。
 */
internal fun focusMetric(
    start: LocalTime?,
    end: LocalTime?,
    ongoing: Boolean,
    missingStart: String = "--:--",
    endLabel: String = "下课",
): Pair<String, String?> {
    if (ongoing && start != null && end != null) return end.format(TimeLabel) to endLabel
    val startText = start?.format(TimeLabel) ?: missingStart
    val unit = end?.format(TimeLabel)?.let { "– $it" }.takeIf { start != null }
    return startText to unit
}

/**
 * 考试日焦点格：同一副骨架换成暖色（`WarningBg` 底 + `WarningInk` 标记），整格可点去考试页。
 *
 * 这是白卡里**唯一会染底的一格**：考试日的第一件事是「几点考、在哪考」，暖色面比一个圆点
 * 更能把这件事和普通课区分开；卡片本身仍是白的，页面不会退回「一张彩卡」。
 * 开考后主视觉同样切到结束时刻（配「结束」）；教务原文里的时间（缺解析时）退回在下面这行里，不丢信息。
 */
@Composable
internal fun ExamFocusCell(exam: Exam, now: LocalDateTime, onClick: () -> Unit) {
    val status = examStatusText(exam, now)
    val meta = listOfNotNull(
        examTimeText(exam).takeIf { exam.start == null && it.isNotBlank() },
        examPlaceText(exam).takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    val ongoing = exam.countdown(now).phase == ExamPhase.TODAY &&
        examStartAt(exam)?.let { !now.isBefore(it) } == true
    val (value, unit) = focusMetric(
        exam.start,
        exam.end,
        ongoing,
        missingStart = "待定",
        endLabel = "结束",
    )
    AgendaStatusCell(
        accent = WarningInk,
        status = "${shortExamType(exam.examType)} · $status",
        trailing = examCountdownText(exam, now),
        value = value,
        unit = unit,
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
    // 同上，不写节次区间：左侧已经有起止时刻，这里只留地点。
    meta = shortLocation(course.location),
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
 * 今日页空态的图标 + 文字（2026-12-21 H4）：全仓统一的 `AppIcons` 线稿，不再用 Noto 彩色表情。
 *
 * 不复用 `EmptyScheduleHint`：那一份与周课表共用，带副句与固定的空态版式（H4 只改今日页），
 * 这里单独写一份带动作行的线稿版，改它不会波及周课表。图标 24dp、与 17sp 正文同重，
 * `contentDescription = null`（装饰，不参与读屏）；文字仍是墨色主句 + 次级灰副句，
 * 只是把「彩色表情 + 灰字」换成「线稿 + 墨色字」，空态读起来像一页注解而不是一张海报。
 *
 * 苹果口径：`design-principles.md › Delight`「Don't mistake delight for decoration」——
 * 彩色礼花是装饰，不是此刻该有的愉悦；`writing.md › Provide clear next steps on any blank
 * screens`——空态要给明确下一步（下一步由调用方的动作行承担）。
 */
@Composable
private fun EmptyStateHint(
    icon: ImageVector,
    text: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(EmptyStateIconSize),
        )
        Spacer(Modifier.height(AppSpacing.Sm))
        Text(
            text = text,
            fontSize = AppType.Body,
            lineHeight = EmptyStateTitleLineHeight,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(AppSpacing.Xs))
            Text(
                text = subtitle,
                fontSize = AppType.Footnote,
                lineHeight = EmptyStateSubtitleLineHeight,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 线稿 24dp：比彩色表情的 32dp 画框小一档，但和 17sp 主句同重（图标不做注脚）。 */
private val EmptyStateIconSize = 24.dp
private val EmptyStateTitleLineHeight = 20.sp
private val EmptyStateSubtitleLineHeight = 17.sp

/** 空态的下一步：一句说清去干什么的文案 + 一枚属于该动作的图标 + 直达回调。 */
private data class EmptyNextStep(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/**
 * 「今天没有课 / 今天的课都上完啦」那张安静区：线稿 + 一句墨色字（+ 可选副句），居中。
 *
 * M2（2026-12-22，用户拍板 Q1=1）：不再借状态格的 170dp 做下限，按内容自然收紧（1.0 字号
 * 92dp / 带副句约 113dp）；「有课 ↔ 没课」切换的不跳改由外层常驻 Column 的
 * `animateContentSize` 弹簧补间承担。自然高度也让 2.0 字号不再出现「270dp 高盒装一行字」。
 * 「下次」不写在这里，交给卡内下面那一条 `AgendaRow`——同一张卡里，一行事一行读；
 * 因此这一格也不加动作按钮：空态本身已有下一步。副句只在往后两周都没有「下次」课时出现。
 */
@Composable
private fun EmptyDayBody(text: String, icon: ImageVector, subtitle: String? = null) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        EmptyStateHint(
            icon = icon,
            text = text,
            subtitle = subtitle,
            modifier = Modifier.padding(AppSpacing.Xl),
        )
    }
}

/**
 * 还没有课表 / 还没有选课表 / 这张表没有课：一句说明 + **一个**直达下一步的动作。
 *
 * 2026-12-21 H4 修正：旧版只写「在我的里导入」却不给入口，违背
 * `writing.md › Provide clear next steps on any blank screens`——「give them a button or
 * link to do so if possible」。现在按空态原因分三种去处（登录 / 课表管理 / 添加课程），
 * 卡底只放一条，用 [InlineEntryRow] 单项：44dp 命中区、`Role.Button`、按下反馈，
 * 与页头那三颗入口同一套视觉语言，不另造按钮样式。
 *
 * 为什么仍是一颗而不是两颗：空态这一格只回答「为什么空、下一步去哪」，多一颗就变成导航菜单。
 */
@Composable
private fun NoScheduleCard(
    hint: String,
    subtitle: String,
    actionLabel: String,
    actionIcon: ImageVector,
    onAction: () -> Unit,
) {
    AgendaCard(
        modifier = Modifier
            .padding(horizontal = SettingsStyle.ScreenPadding)
            .padding(top = AppSpacing.Sm),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // M2（2026-12-22，Q3=1）：去掉 170dp 下限，与 EmptyDayBody 统一自然高度
                // （1.0 字号下内容 161dp，与原先只差 9dp）；大字号 / 副句换行照旧自然长高。
                .padding(AppSpacing.Lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // 纯日历（Lucide calendar），日期区中间没有点——带点那枚是 CalendarDays。
            EmptyStateHint(icon = AppIcons.Calendar, text = hint)
            Spacer(Modifier.height(AppSpacing.Sm))
            Text(
                text = subtitle,
                fontSize = AppType.Footnote,
                lineHeight = EmptyStateSubtitleLineHeight,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(AppSpacing.Sm))
            InlineEntryRow(
                entries = listOf(InlineEntry(icon = actionIcon, label = actionLabel, onClick = onAction)),
                tint = Accent,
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
            title = semester.displayName,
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
            title = semester.displayName,
            meta = "${start.monthValue}月${start.dayOfMonth}日 开学 · ${end.monthValue}月${end.dayOfMonth}日 结课",
        )
    }
    DayNote("新学期课表导入后，这里会显示距开学天数")
}

// ── 数据 ──────────────────────────────────────────────────────────────────

/** 一门课在今天这一刻处在哪一段。 */
internal enum class SlotState { PAST, NOW, NEXT }

/** 一节课：课程 + 起止时刻 + 当前状态 + 距离结束的分钟。 */
internal class TodaySlot(
    val course: Course,
    val start: LocalTime?,
    val end: LocalTime?,
    val state: SlotState,
    val remainingMinutes: Long,
) {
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
internal fun focusSlotIndex(slots: List<TodaySlot>): Int =
    slots.indexOfFirst { it.state == SlotState.NOW }
        .takeIf { it >= 0 }
        ?: slots.indexOfFirst { it.state == SlotState.NEXT }
            .takeIf { it >= 0 }
        ?: slots.lastIndex

/**
 * 今天只聚焦一场考试：进行中优先，否则最近一场还没结束的。
 * 全部结束就返回 null，焦点还给课程。
 */
internal fun focusExamIndex(exams: List<Exam>, now: LocalDateTime): Int? {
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

/** 考场 + 座位：地点和座位之间用两格间距，和课程主视觉的 `地点 · 老师` 同一种读法。 */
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
 * 某一天要上的课：按星期几 + 教学周过滤，再按节次从早到晚排。
 *
 * 开学日未知时周次无从算起，这时不再按周次过滤（宁可多显示，也不让课凭空消失）；
 * 开学日已知但今天落在学期范围外（放假）时返回空——那几天本来就没有课。
 */
internal fun todayCourses(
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

internal fun buildSlots(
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
    /** 条目副行：`明德楼A1201`（不写「下次」前缀、不写老师，也不写节次区间）。 */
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
            meta = shortLocation(first.location),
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

/** 刊头整串日期（`Hero` 22sp）的行高。 */
private val DayDateLineHeight = 28.sp

/** 眉题「今天 · 周X」前的小圆点直径：6dp 配 12sp 字，是刊头唯一的强调色记号。 */
private val EmphasisDotSize = 6.dp

/** 眉题文字的行高（12sp）。 */
private val DayMetaLineHeight = 18.sp

/** 进度条高度：3dp 圆头（2dp 在染底卡片上太细，看不出走了多少）。 */
private val ProgressHeight = 3.dp

/**
 * 「即将开始」的时间边界：距离上课 30 分钟内才这么叫。
 *
 * 取半小时是因为一节课 45 分钟——上一节还没下课，「下一节快到了」才有意义；
 * 再远（例如 7 小时后）就是「下一节」，具体多久由倒计时照实报。
 */
private const val SoonStartMinutes = 30L

internal val TimeLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
/** 页头日期行用的星期几个字：只写「周六」，不写「星期六」。 */
private val WeekdayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
