package com.hischedule.app.ui.exam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.ExamPhase
import com.hischedule.app.domain.countdown
import com.hischedule.app.domain.shortExamType
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.TermPickerRow
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.splitTermKey
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.theme.TextPrimary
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
fun ExamScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
    val exams by vm.exams.collectAsState()
    val syncing by vm.examsSyncing.collectAsState()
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

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "考试查询",
                onBack = onBack,
                actionIcon = AppIcons.Refresh,
                actionIconDescription = "刷新考试安排",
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
        if (exams.isEmpty()) {
            HintSlot {
                if (syncing) {
                    CenteredHint("正在获取考试安排…")
                } else {
                    EmptyHint(icon = AppIcons.ClipboardCheck, text = "还没有考试安排")
                }
            }
        } else {
            // 仓库已按「学期从新到旧、同学期开考时间从早到晚」排好，这里只管分组：
            // 「即将进行」顺着往下读，「已结束」反过来——最近考完的排最前才有用。
            val upcoming = termExams.filter { it.countdown(now).phase != ExamPhase.PAST }
            val past = termExams.filter { it.countdown(now).phase == ExamPhase.PAST }.asReversed()
            Column(verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap)) {
                // 这一行只属于这页：成绩页是「绩点」，考试页是「几场」。
                TermPickerRow(
                    currentKey = currentTermKey.orEmpty(),
                    terms = terms,
                    onPick = { selectedTermKey = it.termKey },
                    trailingValue = if (termExams.isEmpty()) null else "${termExams.size} 场",
                )
                if (upcoming.isNotEmpty()) ExamGroup(title = "即将进行", exams = upcoming, now = now)
                if (past.isNotEmpty()) ExamGroup(title = "已结束", exams = past, now = now)
            }
        }
    }
}

/** 一组考试：一行一场，副标题两行写时间与考场 / 座位，行尾是倒计时。 */
@Composable
private fun ExamGroup(title: String, exams: List<Exam>, now: LocalDateTime) {
    // 这一组的行首没有图标，分割线要从标题文字左缘起笔；
    // 用默认值会按「让开图标」缩进 43dp，看起来就是前面少了一截。
    SettingsCard(title = title, dividerStart = SettingsStyle.DividerStartNoIcon) {
        exams.forEachIndexed { index, exam ->
            if (index > 0) SettingsDivider()
            val countdown = exam.countdown(now)
            // 已结束 / 时间待定不再补一句：分组标题和副标题已经说过，
            // 每一行都顶一个「已结束」，整张卡就变成一列一样的字。
            val showCountdown = countdown.phase == ExamPhase.UPCOMING ||
                countdown.phase == ExamPhase.TODAY
            SettingsRow(
                title = exam.courseName,
                subtitle = examDetail(exam),
                value = countdown.label.takeIf { showCountdown },
                valueColor = TextPrimary,
                // 考试类型（期末 / 补考 / 重修）跟在课名后面当一个浅灰小标签，
                // 不用再占一行——考期里最容易搞混的就是「这场是不是补考」。
                // 这里再压一次：库里可能还留着改版前抓到的长串，直接显示仍会挤掉课名。
                tags = listOf(shortExamType(exam.examType)),
                showChevron = false,
            )
        }
    }
}

/** 考试日期的定宽写法：`2026-12-20`。补零后每行等宽，扫一列考期不会左右跳。 */
private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/**
 * 副标题两行：第一行「年-月-日（时段）」，第二行考场 + 座位。
 *
 * 拆成两行而不是用「·」串一行：一行串起来超过 20 个字就会被省略号切掉，
 * 而末尾的座位号恰恰是进场前最需要看的那一项。
 *
 * 日期用补零的 `2026-12-20` 而不是「12月20日」：考期表按年看的时候，
 * 带年才不会跨学期混淆；定宽数字也和后面的「09:00-11:00」一路对齐。
 * 不再带星期——考试是按日期排的，星期那两个字纯占宽度，
 * 而且和行尾倒计时（还有 7 天）说的是同一件事。
 */
private fun examDetail(exam: Exam): String {
    val date = exam.date
    val time = if (date != null) {
        val day = date.format(DATE_FORMAT)
        if (exam.start != null && exam.end != null) "$day（${exam.start}-${exam.end}）" else day
    } else {
        exam.rawTime
    }
    val place = listOfNotNull(
        exam.location.ifBlank { null },
        exam.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" },
    ).joinToString(" · ")
    return if (place.isBlank()) time else "$time\n$place"
}
