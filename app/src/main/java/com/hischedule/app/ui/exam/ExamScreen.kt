package com.hischedule.app.ui.exam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.EXAM_LOCATION_TBD
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.ExamPhase
import com.hischedule.app.domain.countdown
import com.hischedule.app.domain.shortExamType
import com.hischedule.app.ui.AccountStatus
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.FeatureBadge
import com.hischedule.app.ui.components.LoginRequiredHint
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.SessionExpiredBanner
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.StateTransition
import com.hischedule.app.ui.components.TermRailPicker
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.splitTermKey
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.WarningInk
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 考试页：教务「考试安排」的一份本地缓存，进页面先画缓存，右上角刷新才去抓。
 *
 * 缓存里是**历年的**考试（刷新一次把学籍跨度内的学期都抓回来），页面只画当前选中的
 * 那一学期，入口是卡片上方那行「学年：/ 学期：」，和成绩页同一个组件、同一个拆法。
 *
 * 组内只有两种：还 **没结束的**（含今天、时间待定）与 **已结束的**。
 * 不按月份再切一层——一个人一学期也就几场考试，切多了反而每一组都只有一行。
 */
@Composable
fun ExamScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val exams by vm.exams.collectAsState()
    val syncing by vm.examsSyncing.collectAsState()
    // 账号状态只读共享的唯一一份（在线 / 离线 / 未登录 / 核验中），本页不再自己猜。
    val accountStatus by vm.accountStatus.collectAsState()
    val accountCheckUnreachable by vm.accountCheckUnreachable.collectAsState()
    val sessionExpired = accountStatus == AccountStatus.Offline
    val context = LocalContext.current
    // 倒计时在一帧内算一次就够：这一页不是秒表，分钟级变化看得见的就是「还有几天」。
    val now = LocalDateTime.now()
    // 缓存按学期分组：学期名来自教务，从新到旧排，页面只画选中的那一学期。
    val terms = remember(exams) {
        exams.map { splitTermKey(it.termKey, it.termOrder) }
            .distinctBy { it.termKey }
            .sortedByDescending { it.termOrder }
    }
    var selectedTermKey by remember { mutableStateOf<String?>(null) }
    val currentTermKey = remember(terms, selectedTermKey) {
        terms.firstOrNull { it.termKey == selectedTermKey }?.termKey ?: terms.firstOrNull()?.termKey
    }
    val termExams = remember(exams, currentTermKey) { exams.filter { it.termKey == currentTermKey } }

    // 进页实际请求一次教务核验会话（20 秒内复用启动结果）：确认过期就画出来就挂过期条，
    // 不必等用户点刷新失败才知道；缓存照常显示。
    LaunchedEffect(Unit) { vm.syncAccountSession(context) }
    // 已确认在线且缓存为空（首启刚登录 / 换学期）：自动补抓一次。
    // 只在本进程试一次（见 [ScheduleViewModel.autoFetchExamsIfNeeded]），失败交给右上角刷新。
    LaunchedEffect(accountStatus) {
        if (accountStatus == AccountStatus.Online && exams.isEmpty()) {
            vm.autoFetchExamsIfNeeded(context)
        }
    }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "考试查询",
                onBack = onBack,
                actionIcon = AppIcons.Refresh,
                actionIconDescription = "刷新考试安排",
                // 离线 / 未登录时点刷新也拿不到数据；核验中与在线都允许重试。
                actionIconEnabled = accountStatus != AccountStatus.Offline &&
                    accountStatus != AccountStatus.NotSignedIn,
                actionIconRotating = syncing,
                onActionIcon = { vm.refreshExams(context) },
            )
        },
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            bottom = AppSpacing.Xxl,
        ),
        spacing = SettingsStyle.CardGap,
    ) {
        // 加载中 / 空 / 有内容之间走统一的状态过渡，不再一帧硬切（见 StateTransition）。
        val examState = when {
            exams.isNotEmpty() -> "content"
            syncing -> "loading"
            accountStatus == AccountStatus.Unknown -> "checking"
            else -> "empty"
        }
        StateTransition(state = examState, label = "examState") { state ->
            when (state) {
                "loading" -> HintSlot { CenteredHint("正在获取考试安排…") }
                "checking" -> HintSlot {
                    CenteredHint(
                        if (accountCheckUnreachable) {
                            "无法确认登录状态，请检查网络后重试"
                        } else {
                            "正在确认登录状态…"
                        },
                    )
                }
                "empty" -> HintSlot {
                    // 缓存为空不等于「真没考试」：没登录 / 会话过期时说那句是谎报；
                    // 已确认在线还为空才是真的还没有考试。
                    when (accountStatus) {
                        AccountStatus.Online -> EmptyHint(
                            icon = AppIcons.FilePenLine,
                            text = "还没有考试安排",
                        )
                        AccountStatus.Offline -> LoginRequiredHint(
                            icon = AppIcons.FilePenLine,
                            verb = "查看考试安排",
                            expired = true,
                            onLogin = onOpenLogin,
                        )
                        else -> LoginRequiredHint(
                            icon = AppIcons.FilePenLine,
                            verb = "查看考试安排",
                            expired = false,
                            onLogin = onOpenLogin,
                        )
                    }
                }
                else -> {
                    // 仓库已按「学期从新到旧、同学期开考时间从早到晚」排好，这里只管分组：
                    // 「即将进行」顺着往下读，「已结束」反过来——最近考完的排最前才有用。
                    val upcoming = termExams.filter { it.countdown(now).phase != ExamPhase.PAST }
                    val past = termExams.filter { it.countdown(now).phase == ExamPhase.PAST }.asReversed()
                    Column(verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap)) {
                        // 缓存照常显示；会话失效时在顶部挂一行安静的「登录已过期，去登录」，
                        // 不发 Snackbar——那条一闪而过，用户点过刷新却没变化的困惑消不掉。
                        if (sessionExpired) {
                            SessionExpiredBanner(verb = "更新考试安排", onLogin = onOpenLogin)
                        }
                        // 这一行只属于这页：成绩页是「绩点」，考试页是「几场」。
                        TermRailPicker(
                            currentKey = currentTermKey.orEmpty(),
                            terms = terms,
                            onPick = { selectedTermKey = it.termKey },
                            trailingLabel = "共",
                            trailingValue = if (termExams.isEmpty()) null else "${termExams.size} 场",
                            // 「共」和后面的「5 场」连成一句：同色同字重，不要一个灰小字拖在黑色数字前。
                            trailingLabelEmphasized = true,
                        )
                        if (upcoming.isNotEmpty()) ExamGroup(title = "即将进行", exams = upcoming, now = now)
                        if (past.isNotEmpty()) ExamGroup(title = "已结束", exams = past, now = now)
                    }
                }
            }
        }
    }
}

/**
 * 一组考试：一行一场，日期单独占左列。
 *
 * 课名是这一行唯一的主色重字；时段、考场、座位都退到 13sp 次级色，
 * 并且**时段和考场各占一行**——原来三样挤在一条副标题里，长考场名会整段被省略。
 * 行高固定 [ExamRowMinHeight]，有没有座位、课名长短都不让列表跳动。
 */
@Composable
private fun ExamGroup(title: String, exams: List<Exam>, now: LocalDateTime) {
    // 日期列宽度跟着字号走：定宽 44dp 在 2.0 字号下会把「12-10」和「周四」裁掉。
    val dateWidth = ExamDateWidth * LocalDensity.current.fontScale
    SettingsCard(title = "$title · ${exams.size} 场") {
        exams.forEachIndexed { index, exam ->
            if (index > 0) {
                // 分割线落在课名左缘：日期列 + 两道间距，和今日页清单同一种缩进。
                SettingsDivider(
                    start = AppSpacing.Lg + dateWidth + AppSpacing.Md,
                    end = AppSpacing.Lg,
                )
            }
            ExamListRow(exam = exam, now = now)
        }
    }
}

@Composable
private fun ExamListRow(exam: Exam, now: LocalDateTime) {
    val typeLabel = shortExamType(exam.examType)
    // 闭卷 / 开卷 / 补考这类性质每行都标：整组都是闭卷时也该看见，不能因为「都一样」就藏掉；
    // 只有教务没给类型（空串，短版兜底成「考试」）时不挂，考试页里写「考试」没有信息量。
    val showType = exam.examType.isNotBlank()
    val countdown = exam.countdown(now)
    val showCountdown = countdown.phase == ExamPhase.UPCOMING ||
        countdown.phase == ExamPhase.TODAY
    val past = countdown.phase == ExamPhase.PAST
    val date = exam.date
    val isToday = date == now.toLocalDate()
    val weekday = date?.let { WEEKDAY_LABELS.getOrNull(it.dayOfWeek.value - 1) }
    // 日期列宽度跟着字号走：定宽 44dp 在 2.0 字号下会把「12-10」和「周四」裁掉。
    val dateWidth = ExamDateWidth * LocalDensity.current.fontScale

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ExamRowMinHeight)
            .padding(horizontal = AppSpacing.Lg, vertical = AppSpacing.Md),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier
                .width(dateWidth)
                .padding(top = AppSpacing.Xs),
        ) {
            if (date != null) {
                Text(
                    text = date.format(MONTH_DAY_FORMAT),
                    style = AppTabular,
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = if (isToday) "今天" else weekday.orEmpty(),
                    fontSize = AppType.Footnote,
                    color = if (isToday) WarningInk else TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                // 日期解析失败时不再把教务原串塞进 44dp：原串长度不定，
                // 交给下面“时段”那一行照原样铺开。
                Text(
                    text = "待定",
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(AppSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = exam.courseName,
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.Medium,
                    color = if (past) TextSecondary else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (showType) {
                    Spacer(Modifier.width(AppSpacing.Xs))
                    FeatureBadge(
                        text = typeLabel,
                        modifier = Modifier.widthIn(max = SettingsStyle.TagMaxWidth),
                    )
                }
            }
            val time = examTimeText(exam)
            if (time.isNotBlank()) {
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = time,
                    style = AppTabular,
                    fontSize = AppType.BodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // 校区与考场一起显示：广海湖光 / 海滨两个校区楼名可能重复，只写楼名会分不清在哪个校区。
            // 考场待公布时不带校区（「湖光校区 · 考场待公布」没有信息量）。
            val campus = exam.campus.trim()
            val rawLocation = exam.location.trim()
            val location = if (campus.isNotBlank() && rawLocation.isNotBlank() && rawLocation != EXAM_LOCATION_TBD) {
                "$campus · $rawLocation"
            } else {
                rawLocation
            }
            val seat = exam.seat.trim()
            if (location.isNotBlank() || seat.isNotBlank()) {
                Spacer(Modifier.height(AppSpacing.Xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (location.isNotBlank()) {
                        Text(
                            text = location,
                            fontSize = AppType.BodySmall,
                            color = if (past) TextSecondary else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (seat.isNotBlank()) {
                        if (location.isNotBlank()) {
                            Spacer(Modifier.width(AppSpacing.Xs))
                            Text(
                                text = "·",
                                fontSize = AppType.BodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(AppSpacing.Xs))
                        }
                        Text(
                            text = "座位 $seat",
                            fontSize = AppType.BodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
        if (showCountdown) {
            Spacer(Modifier.width(AppSpacing.Md))
            Text(
                text = countdown.label,
                fontSize = AppType.BodySmall,
                color = TextSecondary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(top = AppSpacing.Xs),
            )
        }
    }
}

/** 日期列的写法：`12-10`。月日等宽，一列下来不会左右跳。 */
private val MONTH_DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")

/** 时段只画到分钟：`09:00`，不把 LocalTime 的秒带出来。 */
private val EXAM_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 一行一场的行高下限；三行内容 + 上下留白，考试再多也不会忽高忽低。 */
private val ExamRowMinHeight = 92.dp

/** 日期列定宽：`MM-dd` 等宽，周几和日期都从这里起笔。 */
private val ExamDateWidth = 44.dp


/**
 * 考试时段：`09:00–11:00`。
 *
 * 起止时段**必须两个都写**：只留开场时间等于把「考多久」删了（这个坑踩过一次）。
 * 教务只给了开场、或只给了结束，就照实写一个，不补破折号假装齐整。
 * 日期解析失败时退回教务原串，不把原串硬塞进日期列。
 */
private fun examTimeText(exam: Exam): String {
    if (exam.date == null) return exam.rawTime.trim()
    val start = exam.start
    val end = exam.end
    return when {
        start != null && end != null ->
            "${start.format(EXAM_TIME_FORMAT)} – ${end.format(EXAM_TIME_FORMAT)}"
        start != null -> start.format(EXAM_TIME_FORMAT)
        end != null -> end.format(EXAM_TIME_FORMAT)
        // 只有日期、没有起止时间时别把原文（可能带「待定」等说明）一起藏掉。
        else -> exam.rawTime.trim()
    }
}
