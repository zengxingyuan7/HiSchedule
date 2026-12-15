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

/**
 * 一组考试：一行一场。**日期做行首前缀**、时段与考场在第二行，行尾是倒计时。
 *
 * 日期为什么放在标题行而不是单独一列、也不是副标题：一列窄栏要塞「日期 + 起止时段」两行
 * 小字，字更小、还挤；塞进副标题又只是灰字里的第二层。放在标题前面当**同字号次级色前缀**，
 * 读起来是「什么时候 → 考什么」，而且 `MM-dd` 长度固定，一列下来天然对齐，不需要定宽。
 */
@Composable
private fun ExamGroup(title: String, exams: List<Exam>, now: LocalDateTime) {
    // 这一组的行首没有图标，分割线要从标题文字左缘起笔；
    // 用默认值会按「让开图标」缩进 43dp，看起来就是前面少了一截。
    SettingsCard(title = title, dividerStart = SettingsStyle.DividerStartNoIcon) {
        // 组内类型全都一样时**不标**：一学期常见「整组都是闭卷」，五行五个一样的标签
        // 既是纯噪音，又把课名挤窄。只有真的混着闭卷 / 开卷 / 补考，标签才有信息量。
        val mixedTypes = remember(exams) {
            exams.map { shortExamType(it.examType) }.distinct().size > 1
        }
        exams.forEachIndexed { index, exam ->
            if (index > 0) SettingsDivider()
            val countdown = exam.countdown(now)
            // 已结束 / 时间待定不再补一句：分组标题和副标题已经说过，
            // 每一行都顶一个「已结束」，整张卡就变成一列一样的字。
            val showCountdown = countdown.phase == ExamPhase.UPCOMING ||
                countdown.phase == ExamPhase.TODAY
            SettingsRow(
                title = exam.courseName,
                // 日期解析失败（只有教务原始串）时不往前缀里塞：原串长度不定，
                // 塞进这一格会把课名挤没，交给副标题独占一行更安全。
                titlePrefix = exam.date?.format(MONTH_DAY_FORMAT),
                subtitle = examTimeLine(exam),
                value = countdown.label.takeIf { showCountdown },
                valueColor = TextPrimary,
                tags = if (mixedTypes) listOf(shortExamType(exam.examType)) else emptyList(),
                showChevron = false,
            )
        }
    }
}

/** 日期前缀的写法：`12-10`。月日等宽，一列下来不会左右跳。 */
private val MONTH_DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")

/**
 * 副标题一行：`10:10-12:10 · 钟海楼03028(多) · 座位 12`。
 *
 * 起止时段**必须两个都写**：只留开场时间等于把「考多久」删了（这个坑踩过一次）。
 * 教务只给了开场、或只给了结束，就照实写一个，不补破折号假装齐整。
 *
 * 时间与地点串成一行而不是分两行：日期已经上了标题行，这一行再拆两行，
 * 整条就是三行文字、卡白白高一截；一行串起来的长度（约 24 字）在 12sp 下放得下。
 */
private fun examTimeLine(exam: Exam): String {
    val whenText = if (exam.date == null) {
        // 日期解析失败：教务原串（「2026-06-18(09:00-11:00)」这种）照原样铺在这一行。
        exam.rawTime
    } else when {
        exam.start != null && exam.end != null -> "${exam.start}-${exam.end}"
        exam.start != null -> "${exam.start}"
        exam.end != null -> "${exam.end}"
        else -> ""
    }
    val place = listOfNotNull(
        exam.location.ifBlank { null },
        exam.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" },
    ).joinToString(" · ")
    return listOf(whenText, place)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
}
