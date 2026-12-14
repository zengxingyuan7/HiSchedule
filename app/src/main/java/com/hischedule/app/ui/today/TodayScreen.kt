package com.hischedule.app.ui.today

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Exam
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
import com.hischedule.app.ui.components.CourseDetailSheet
import com.hischedule.app.ui.components.EmptyScheduleHint
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.courseBarBand
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsDivider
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
import com.hischedule.app.ui.theme.DimmedCourseTone
import com.hischedule.app.ui.theme.InteractionFill
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.WarningBg
import com.hischedule.app.ui.theme.WarningInk
import com.hischedule.app.ui.theme.courseToneMap
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 今日页：只讲今天，一眼看到「现在上到哪」。
 *
 * 页面三层：页头一块（问候 · 日期 · 三个入口）→ 焦点大卡（今天最该关注的那一节课，
 * 所有信息逐行铺开）→ 其余课的紧凑清单。
 *
 * 之前的版本把一天所有课压在一条时间轴上，一行里同时塞时间、课名、节次、地点、倒计时，
 * 结果地点被省略号吞掉、信息挤成一小坨。现在把「当前这一节」单独提出来做大卡：
 * 它是今天唯一值得放大读的课，其余课只要能扫到时间地点就够。
 *
 * 课表口径和课前提醒一致（`reminderSemester`）：选中的那张今天在学期范围内就用它，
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
    onOpenCourseEditor: (Long) -> Unit,
) {
    val reminderSemester by vm.reminderSemester.collectAsState()
    val selectedSemester by vm.selectedSemester.collectAsState()
    val reminderCourses by vm.reminderCourses.collectAsState()
    val selectedCourses by vm.selectedCourses.collectAsState()
    val semesters by vm.semesters.collectAsState()
    val settings by vm.settings.collectAsState()
    // 今日页也要读考试：考试那天的第一件事不是「上到哪一节」，是「几点考、在哪考」。
    val exams by vm.exams.collectAsState()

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
    // 同一门课在今日页和本周页是同一个颜色，大卡的色带和清单行的竖条都靠它认。
    val tones = CourseTones
    val toneMap = remember(courses, tones) {
        courseToneMap(courses.sortedBy { it.id }.map { it.name }, tones)
    }
    // 点清单里的一行：摊开这门课这一节的详情卡（和本周页点课表格子同一个卡片）。
    var detailCourse by remember { mutableStateOf<Course?>(null) }

    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // 今天有考试就先摆考试：考试那天「今天要干什么」不是按课表算的，课可以不去，考试不能不去。
    // 只挑 `date == 今天` 的场次，不跟学期走——今天这场无论从哪个学期导进来的都该露出来；
    // 同一天上午一场、下午一场时按开考时间排，缺时间的排最后。
    val todayExams = remember(exams, today) {
        exams.filter { it.date == today }
            .sortedWith(compareBy(nullsFirst()) { it.start })
    }
    // 页头要报的三个数：今天几节、已上几节、还剩几节（进行中的那节算「还剩」）。
    val doneCount = slots.count { it.state == SlotState.PAST }
    // 今天没课时补一句「下一节课在哪天几点」：空着的页面最该回答的就是「下次什么时候来」。
    val nextCourse = remember(semester, courses, settings.periodTimes, today) {
        nextCourseAfter(semester, courses, settings.periodTimes, today)
    }

    ScrollPage(
        contentPadding = PaddingValues(
            // 顶部留白由页头自己带，这里不再重复垫一档。
            top = 0.dp,
            // 页面内容停在 dock 上沿再往上留一档：dock 是浮层，滚到底时不该压住最后一行。
            bottom = navBar + DOCK_BOTTOM_MARGIN + DOCK_HEIGHT + AppSpacing.Xl,
        ),
    ) {
        // 顶部是这一页的「数据头」：日期 + 周次 + 今天过到哪了 + 三个入口。
        TodayHeaderModule(
            today = today,
            semester = semester,
            week = semester?.let { currentTeachingWeek(it, today) },
            courseCount = slots.size,
            doneCount = doneCount,
            examCount = todayExams.size,
            nextCourse = nextCourse,
            onOpenEmptyRooms = onOpenEmptyRooms,
            onOpenExams = onOpenExams,
            onOpenGrades = onOpenGrades,
        )

        todayExams.forEach { exam ->
            Spacer(Modifier.height(AppSpacing.Md))
            TodayExamCard(exam = exam, now = now, onClick = onOpenExams)
        }

        // 已经上完的课不再画：这一页回答的是「现在这节、接下来还有什么」，
        // 把过去的课留在清单里只会让页面越到晚上越长，还得靠灰色去解释它们不重要。
        // 计数不丢——数据头的「已上 N 节」和那条进度条仍然按全部课时算。
        val liveSlots = slots.filter { it.state != SlotState.PAST }
        if (liveSlots.isEmpty()) {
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
                        .heightIn(min = if (slots.isEmpty()) EmptyCardMinHeight else DoneCardMinHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    if (slots.isEmpty()) {
                        EmptyScheduleHint(
                            // 「有没有课表」和「今天有没有课」是两件事：一张表都没有时别急着说今天没课。
                            text = when {
                                semester == null && semesters.orEmpty().isEmpty() -> "还没有课表"
                                semester == null -> "还没有选择课表"
                                else -> "今天没有课"
                            },
                            modifier = Modifier.padding(AppSpacing.Xl),
                        )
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
        } else {
            // 焦点课：正在上 > 下一节（已经没有「今天最后一节」这种兜底——那节课上完就消失了）。
            val focusIndex = focusSlotIndex(liveSlots)
            Spacer(Modifier.height(AppSpacing.Md))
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
                    onCourseClick = { detailCourse = it },
                )
            }
        }
    }

    // 详情卡只讲今天这一节：周次写今天所在的周，教室 / 老师也只取这一行。
    CourseDetailSheet(
        courses = listOfNotNull(detailCourse),
        semester = semester,
        periodTimes = settings.periodTimes,
        toneMap = toneMap,
        week = semester?.let { currentTeachingWeek(it, today) },
        // 先收起详情卡再跳整门课详情，不然卡片窗口会停在新页面上方。
        onEdit = { course ->
            detailCourse = null
            onOpenCourseEditor(course.id)
        },
        onDismiss = { detailCourse = null },
    )
}

/**
 * 顶部模块：这一页的**数据头**——日期、周次、今天过到哪了、三个入口，直接落在页面底色上。
 *
 * 为什么不是问候语：原来最显眼那行字是「下午好」，信息量约等于零（用户自己知道是下午），
 * 却把真正的数据挤进 12sp 的同一行里，得逐字读完才知道有几个信息。现在那一行的位置
 * 给日期，第二行给周次与考试，第三行是「已上 N 节 ── 还剩 M 节」加一条 2dp 进度——
 * 存在感来自结构，不靠字号（课名仍然是全页唯一的 22sp）。
 *
 * 三条规矩：
 * - **不套白卡**：这页只有焦点大卡和清单两张卡；页头再包一层，三张卡同色同圆角、体量相近，
 *   页面就没有主角了。抬头也不是「一块可以点的内容」。
 * - **数据成对出现**：已上 / 还剩夹着一条进度条，一眼看出今天走到哪；只有一个数字时
 *   读者还得自己算「总共几节」。
 * - **入口从左往右排、每格定宽**（[ShortcutCellWidth]）：图标落在格子正中，名字长短不会把
 *   别的按钮推走；加第四个功能就接着往后放，前三个的位置一个像素都不动
 *   （早先按 `weight(1f)` 等分整行，三格被摊到屏幕两端）。入口由 [TodayShortcut] 驱动，
 *   顺序就是列表顺序。
 *
 * 今天没课时不画空进度条，改成「下一节课在哪天几点」——空页面最该回答的就是「下次什么时候来」。
 * 还没有课表时不摆入口，只留日期：没有课表，考试 / 成绩 / 空教室点进去都没内容。
 */
@Composable
private fun TodayHeaderModule(
    today: LocalDate,
    semester: Semester?,
    week: Int?,
    courseCount: Int,
    doneCount: Int,
    examCount: Int,
    nextCourse: NextCourse?,
    onOpenEmptyRooms: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenGrades: () -> Unit,
) {
    // 一个入口 = 列表里的一项；顺序 = 屏幕上的顺序。加新功能只加一行，不碰下面的 Row。
    val shortcuts = listOf(
        TodayShortcut(AppIcons.Building, "空教室", onOpenEmptyRooms),
        TodayShortcut(AppIcons.ClipboardCheck, "考试", onOpenExams),
        TodayShortcut(AppIcons.ChartColumn, "成绩", onOpenGrades),
    )
    val remainingCount = (courseCount - doneCount).coerceAtLeast(0)
    // 第二行：星期 + 今天的考试场次 + 学期进度。日期本身在第一行已经写过了，这里不重复。
    val subtitle = buildString {
        append(WeekdayLabels[today.dayOfWeek.value - 1])
        if (examCount > 0) {
            append("  ·  今天 $examCount 场考试")
        }
        if (week != null && semester != null) {
            append("  ·  第 $week 周 / 共 ${semester.totalWeeks} 周")
        }
        if (semester != null && courseCount == 0) {
            append("  ·  今天没课")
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
        Text(
            text = "${today.monthValue}月${today.dayOfMonth}日",
            fontSize = AppType.Title,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
        )
        Spacer(Modifier.height(AppSpacing.Xs))
        Text(
            text = subtitle,
            fontSize = AppType.Footnote,
            lineHeight = 16.sp,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (semester != null && courseCount > 0) {
            Spacer(Modifier.height(AppSpacing.Sm))
            // 已上 / 还剩夹着一条进度：数字管「还有几节」，形状管「过到哪了」。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "已上 $doneCount 节",
                    fontSize = AppType.Footnote,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.width(AppSpacing.Sm))
                ThinProgress(
                    progress = doneCount.toFloat() / courseCount.toFloat(),
                    track = InteractionFill,
                    fill = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(AppSpacing.Sm))
                Text(
                    text = "还剩 $remainingCount 节",
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        } else if (semester != null && nextCourse != null) {
            // 今天没课：把「下一节课」写出来，比一行「今天没课」有用得多。
            Spacer(Modifier.height(AppSpacing.Sm))
            Text(
                text = buildString {
                    append(nextCourse.dayLabel)
                    append("第一节")
                    if (nextCourse.time != null) {
                        append(" ${nextCourse.time}")
                    }
                    append("  ·  ${nextCourse.name}")
                },
                fontSize = AppType.Footnote,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (semester != null) {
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
        SlotState.NEXT -> "即将开始"
    }
    val countdown = when (slot.state) {
        SlotState.NOW -> nowCountdown(slot)
        SlotState.NEXT -> startCountdown(slot, now)
        SlotState.PAST -> null
    }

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
                        Text(
                            text = countdown,
                            fontSize = AppType.Title,
                            fontWeight = FontWeight.SemiBold,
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
                        Text(
                            text = buildString {
                                append(slot.course.location)
                                if (slot.course.teacher.isNotBlank()) {
                                    if (slot.course.location.isNotBlank()) append("  ·  ")
                                    append(slot.course.teacher)
                                }
                            },
                            fontSize = AppType.BodySmall,
                            color = TextPrimary,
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
 * 2dp 圆头进度条。两处共用：焦点大卡（课程色：轨道 `header`、已过 `ink`）和
 * 页头数据头（中性色：轨道 `InteractionFill`、已过 `TextPrimary`）。
 *
 * 不用 LinearProgressIndicator：Material 那条自带 4dp 高、圆角和高亮过渡，
 * 在这两处都太"重"，而且它的颜色参数走 M3 主题，和课程色对不上。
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

/**
 * 今天有考试时的那张卡：类型标签 + 倒计时、课名、时间 · 考场 · 座位，点一下进考试页。
 *
 * 只在这门考试确实落在今天时出现（不管它属于哪个学期），不预告、不占位——
 * 这页讲的是「今天」，把下周的考试也塞进来就变成第二个考试页了。
 * 类型标签取暖色（`WarningBg` / `WarningInk`）：和课程那十二个色系分得开，
 * 一眼能看出「这块不是课」。
 */
@Composable
private fun TodayExamCard(exam: Exam, now: LocalDateTime, onClick: () -> Unit) {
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
                .padding(AppSpacing.Lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppTag(
                    text = shortExamType(exam.examType),
                    container = WarningBg,
                    content = WarningInk,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = exam.countdown(now).label,
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(AppSpacing.Sm))
            Text(
                text = exam.courseName,
                fontSize = AppType.Title,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = examTodayMeta(exam)
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = meta,
                    fontSize = AppType.BodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                )
            }
        }
    }
}

/**
 * 考试卡的第二行：`09:00 – 11:00 · 钟海楼 04017 · 座位 23`。
 *
 * 不写日期——这张卡只在考试当天出现，写日期是废话。时间缺了就退到教务原文
 * （「时间待定」那种），不能凭日期自己编一段。
 */
private fun examTodayMeta(exam: Exam): String {
    val time = when {
        exam.start != null && exam.end != null ->
            "${exam.start.format(TimeLabel)} – ${exam.end.format(TimeLabel)}"
        exam.start != null -> exam.start.format(TimeLabel)
        else -> exam.rawTime.trim()
    }
    val place = listOfNotNull(
        exam.location.ifBlank { null },
        exam.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" },
    ).joinToString("  ·  ")
    return listOf(time, place)
        .filter { it.isNotBlank() }
        .joinToString("  ·  ")
}

/**
 * 其余课：一张紧凑清单，一行一节——行首一个课程色点 + 课名/节次地点 + 右侧时间。
 *
 * 色点只给「还没上 / 已上完」的课：这一列是「后面还有什么」，点是最轻的识别标记，
 * 一列色带反而抢戏（色带留给当前那节课的大卡）。点一行摊开这门课这一节的详情卡
 * （和本周页点课表格子同一个）。
 *
 * 已结束的压成次级色，和焦点大卡形成「主一次多」的层级。
 */
@Composable
private fun TodayList(
    slots: List<TodaySlot>,
    toneMap: Map<String, CourseTone>,
    fallbackTone: CourseTone,
    onCourseClick: (Course) -> Unit,
) {
    val dimmedTone = DimmedCourseTone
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
                        dimmedTone = dimmedTone,
                        onClick = { onCourseClick(slot.course) },
                    )
                }
                if (index < slots.lastIndex) {
                    // 缩进按清单自己的行文来：起点落在课名起点（Lg 内边距 + 色点 + Sm），
                    // 不用 SettingsStyle 那套「图标槽」的 43dp——这里行首不是图标。
                    SettingsDivider(
                        start = AppSpacing.Lg + ListDotSize + AppSpacing.Sm,
                        end = AppSpacing.Lg,
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayListRow(
    slot: TodaySlot,
    tone: CourseTone,
    dimmedTone: CourseTone,
    onClick: () -> Unit,
) {
    val isPast = slot.state == SlotState.PAST
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 行高定死 56dp：有没有结束时间、课名长短，行都不跟着变——列表最怕一高一矮。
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
        // 行首色点：一列「后面还有什么」，点是最轻的标记；色带只留给当前那节大卡。
        // 颜色和大卡色带同一条规则：小尺寸识别标记用 `ink`（深），已结束退成灰调里的
        // `ink`——原来用 `dimmedTone.header`（#D8DBE0）在白卡上几乎看不见，等于没有。
        Box(
            Modifier
                .size(ListDotSize)
                .background(if (isPast) dimmedTone.ink else tone.ink, CircleShape),
        )
        Spacer(Modifier.width(AppSpacing.Sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = slot.course.name,
                fontSize = AppType.RowTitle,
                fontWeight = if (isPast) FontWeight.Normal else FontWeight.Medium,
                color = if (isPast) TextSecondary else TextPrimary,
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
        Spacer(Modifier.width(AppSpacing.Sm))
        Column(horizontalAlignment = Alignment.End) {
            if (slot.start != null) {
                Text(
                    text = slot.start.format(TimeLabel),
                    fontSize = AppType.RowTitle,
                    fontWeight = FontWeight.Medium,
                    color = if (isPast) TextSecondary else TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (slot.end != null && !isPast) {
                Text(
                    text = slot.end.format(TimeLabel),
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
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
}

/**
 * 今天该放大看哪一门：正在上 > 即将开始的第一节 > 今天最后一节。
 * 全上完时仍留一张大卡（标「已结束」），让人一眼知道今天上了什么，而不是只剩一串灰字。
 */
private fun focusSlotIndex(slots: List<TodaySlot>): Int =
    slots.indexOfFirst { it.state == SlotState.NOW }
        .takeIf { it >= 0 }
        ?: slots.indexOfFirst { it.state == SlotState.NEXT }
            .takeIf { it >= 0 }
        ?: slots.lastIndex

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
    val startAt = slot.start?.let { LocalDateTime.of(now.toLocalDate(), it) } ?: return null
    val minutes = minutesUntil(now, startAt)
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

/** 清单行的课程色点与行高：点 8dp，行高定死 56dp。 */
private val ListDotSize = 8.dp
private val TodayRowHeight = 56.dp

/**
 * 没课时那张空态卡的最小高度：320dp 让卡片在常见高屏上占住页头与 dock 之间的大半。
 */
private val EmptyCardMinHeight = 320.dp

/** 「今天的课都上完了」那张卡：只有两行字，不需要空态那么大，200dp 够立住又不显得空。 */
private val DoneCardMinHeight = 200.dp

private val TimeLabel: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
/** 页头日期行用的星期几个字：只写「周六」，不写「星期六」。 */
private val WeekdayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
