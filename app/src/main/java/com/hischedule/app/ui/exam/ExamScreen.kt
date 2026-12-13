package com.hischedule.app.ui.exam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.ExamPhase
import com.hischedule.app.domain.countdown
import com.hischedule.app.domain.shortExamType
import com.hischedule.app.domain.shortWeekday
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDateTime

/**
 * 考试页：教务「考试安排」的一份本地缓存，进页面先画缓存，右上角刷新才去抓。
 *
 * 分组只有两种：还 **没结束的**（含今天、时间待定）与 **已结束的**。
 * 不按月份或学期再切一层——一个人一学期也就几场考试，切多了反而每一组都只有一行。
 */
@Composable
fun ExamScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
    val exams by vm.exams.collectAsState()
    val semester by vm.selectedSemester.collectAsState()
    val syncing by vm.examsSyncing.collectAsState()
    val context = LocalContext.current
    // 倒计时在一帧内算一次就够：这一页不是秒表，分钟级变化看得见的就是「还有几天」。
    val now = LocalDateTime.now()

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "考试",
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
                    EmptyHint(icon = AppIcons.ClipboardCheck, text = "这张课表还没有考试安排")
                }
            }
        } else {
            // 仓库已按开考时间升序（时间待定在最后），这里只管分组：
            // 「即将进行」顺着往下读，「已结束」反过来——最近考完的排最前才有用。
            val upcoming = exams.filter { it.countdown(now).phase != ExamPhase.PAST }
            val past = exams.filter { it.countdown(now).phase == ExamPhase.PAST }.asReversed()
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm)) {
                // 这批考试属于哪张课表：考试分学期缓存，切课表就换一批，
                // 不写清楚会被读成「我的全部考试」。
                semester?.let { shown ->
                    Text(
                        text = "${shown.name} · ${exams.size} 场",
                        fontSize = AppType.Footnote,
                        color = TextSecondary,
                        modifier = Modifier.padding(start = SettingsStyle.ScreenPadding + AppSpacing.Xs),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap)) {
                    if (upcoming.isNotEmpty()) ExamGroup(title = "即将进行", exams = upcoming, now = now)
                    if (past.isNotEmpty()) ExamGroup(title = "已结束", exams = past, now = now)
                }
            }
        }
    }
}

/** 一组考试：一行一场，副标题两行写时间（含星期）与考场 / 座位，行尾是倒计时。 */
@Composable
private fun ExamGroup(title: String, exams: List<Exam>, now: LocalDateTime) {
    SettingsCard(title = title) {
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

/**
 * 副标题两行：第一行日期 + 星期 + 时段，第二行考场 + 座位。
 *
 * 拆成两行而不是用「·」串一行：一行串起来超过 20 个字就会被省略号切掉，
 * 而末尾的座位号恰恰是进场前最需要看的那一项。
 */
private fun examDetail(exam: Exam): String {
    val date = exam.date
    val time = if (date != null) {
        buildString {
            append(date.monthValue).append("月").append(date.dayOfMonth).append("日")
            append(" ").append(date.shortWeekday())
            if (exam.start != null && exam.end != null) {
                append(" ").append(exam.start).append('-').append(exam.end)
            }
        }
    } else {
        exam.rawTime
    }
    val place = listOfNotNull(
        exam.location.ifBlank { null },
        exam.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" },
    ).joinToString(" · ")
    return if (place.isBlank()) time else "$time\n$place"
}
