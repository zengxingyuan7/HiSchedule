package com.hischedule.app.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.components.AgendaCard
import com.hischedule.app.ui.components.AgendaDivider
import com.hischedule.app.ui.components.AgendaRow
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.SoftPillButton
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.today.CourseFocusCell
import com.hischedule.app.ui.today.DayHeader
import com.hischedule.app.ui.today.ExamFocusCell
import com.hischedule.app.ui.today.buildSlots
import com.hischedule.app.ui.today.focusExamIndex
import com.hischedule.app.ui.today.focusSlotIndex
import com.hischedule.app.ui.today.todayCourses
import com.hischedule.app.ui.widget.WidgetSlot
import com.hischedule.app.ui.widget.WidgetState
import com.hischedule.app.ui.widget.buildState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private val BASE_DATE = LocalDate.of(2026, 12, 23)

private enum class ClockScenario(val label: String, val date: LocalDate, val minute: Int) {
    BEFORE_CLASS("课前 19:00", BASE_DATE, 19 * 60),
    IN_CLASS("上课中 20:00", BASE_DATE, 20 * 60),
    AFTER_CLASS("已下课 21:20", BASE_DATE, 21 * 60 + 20),
    EARLY("清晨 08:10", BASE_DATE, 8 * 60 + 10),
    EXAM_BEFORE("考试前 13:30", BASE_DATE, 13 * 60 + 30),
    EXAM_IN("考试中 14:30", BASE_DATE, 14 * 60 + 30),
    SUNDAY("无课周日", BASE_DATE.plusDays(4), 20 * 60),
    CROSS_DAY("跨天 00:05", BASE_DATE.plusDays(1), 5),
}

/**
 * 全局虚拟时钟：注入任意 now，驱动真实的今日页页头、聚焦卡、议程行与挂件数据计算，
 * 不必等真实上课 / 考试 / 跨天时刻。
 */
@Composable
internal fun ClockLabPage(env: DebugEnv) {
    var scenario by remember { mutableStateOf(ClockScenario.BEFORE_CLASS) }
    var minuteOfDay by remember { mutableIntStateOf(ClockScenario.BEFORE_CLASS.minute) }
    var showExam by remember { mutableStateOf(false) }

    val now = LocalDateTime.of(scenario.date, LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))
    val semester = remember {
        Semester(id = "debug-term", name = "演练学期", startDate = LocalDate.of(2026, 9, 7), totalWeeks = 18)
    }
    val courses = remember(env.sample) {
        buildList {
            add(sampleCourse(env.sample, id = 1, dayOfWeek = 3, startPeriod = 9, endPeriod = 10))
            if (env.sample == DebugSample.DENSE) {
                add(sampleCourse(env.sample, id = 2, dayOfWeek = 3, startPeriod = 1, endPeriod = 2, name = "大学英语"))
                add(sampleCourse(env.sample, id = 3, dayOfWeek = 3, startPeriod = 3, endPeriod = 4, name = "计算机组成原理"))
                add(sampleCourse(env.sample, id = 4, dayOfWeek = 3, startPeriod = 5, endPeriod = 6, name = "概率论与数理统计"))
                add(sampleCourse(env.sample, id = 5, dayOfWeek = 3, startPeriod = 7, endPeriod = 8, name = "操作系统"))
            }
        }
    }
    val exam = remember(env.sample) {
        Exam(
            id = "debug-exam",
            termKey = "2026-2027 第1学期",
            termOrder = 20261,
            courseName = env.sample.courseName,
            courseCode = "DEBUG001",
            examType = "期末考",
            date = BASE_DATE,
            start = LocalTime.of(14, 0),
            end = LocalTime.of(16, 0),
            rawTime = "14:00-16:00",
            location = env.sample.location,
            seat = "A12",
            campus = "",
            invigilator = env.sample.teacher,
        )
    }
    val today = now.toLocalDate()
    val slots = buildSlots(todayCourses(semester, courses, today), DEFAULT_PERIOD_TIMES, today, now)
    val liveSlots = slots.filter { it.state != com.hischedule.app.ui.today.SlotState.PAST }
    val todayExams = if (showExam && exam.date == today) listOf(exam) else emptyList()
    val focusExamIndex = focusExamIndex(todayExams, now)
    val focusExam = focusExamIndex?.let { todayExams[it] }
    val focusSlot = if (focusExam == null && liveSlots.isNotEmpty()) {
        liveSlots[focusSlotIndex(liveSlots)]
    } else null
    val rowSlots = if (focusExam == null) {
        liveSlots.filter { it !== focusSlot }
    } else emptyList()
    val widget = remember(semester, courses, now) {
        buildState(semester, courses, DEFAULT_PERIOD_TIMES, now)
    }
    val tones = CourseTones

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Xl),
    ) {
        ControlCard("虚拟时刻 · ${scenario.date} ${String.format("%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)}") {
            PillGroup {
                ClockScenario.entries.forEach { candidate ->
                    SoftPillButton(
                        text = candidate.label,
                        primary = scenario == candidate && minuteOfDay == candidate.minute,
                        onClick = {
                            scenario = candidate
                            minuteOfDay = candidate.minute
                        },
                    )
                }
                SoftPillButton(
                    text = if (showExam) "隐藏考试" else "加入今天考试",
                    primary = showExam,
                    onClick = { showExam = !showExam },
                )
            }
            Slider(
                value = minuteOfDay.toFloat(),
                valueRange = 0f..1439f,
                onValueChange = { minuteOfDay = it.toInt() },
                colors = SliderDefaults.colors(
                    activeTrackColor = Accent,
                    inactiveTrackColor = Divider,
                    thumbColor = Accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "拖动时间轴看今日页页头、聚焦卡、议程行与挂件数据同步变化。",
                fontSize = AppType.Footnote,
                color = TextSecondary,
            )
        }

        // 真实页头组件（含 FadeAwayTitle 与眉题）
        DayHeader(
            today = today,
            scrollState = rememberScrollState(),
            onOpenEmptyRooms = {},
            onOpenExams = {},
            onOpenGrades = {},
        )

        if (focusExam != null) {
            AgendaCard { ExamFocusCell(exam = focusExam, now = now, onClick = {}) }
        } else if (focusSlot != null) {
            AgendaCard {
                CourseFocusCell(
                    slot = focusSlot,
                    tone = tones.first(),
                    now = now,
                )
            }
        } else {
            AgendaCard {
                Text(
                    text = "（此刻没有待上或进行中的课程，看下方挂件状态）",
                    fontSize = AppType.Body,
                    color = TextSecondary,
                    modifier = Modifier.padding(AppSpacing.Lg),
                )
            }
        }

        if (rowSlots.isNotEmpty()) {
            AgendaCard {
                rowSlots.forEachIndexed { index, slot ->
                    if (index > 0) AgendaDivider()
                    AgendaRow(
                        start = slot.start?.format(com.hischedule.app.ui.today.TimeLabel),
                        end = slot.end?.format(com.hischedule.app.ui.today.TimeLabel),
                        barColor = tones[index % tones.size].ink,
                        title = slot.course.name,
                        meta = listOf(slot.course.location, slot.course.teacher)
                            .filter { it.isNotBlank() }.joinToString(" · "),
                    )
                }
            }
        }

        ControlCard("桌面挂件数据 · 真实 buildState 计算，非 Glance 渲染") {
            WidgetPreview(widget)
        }
    }
}

@Composable
private fun WidgetPreview(state: WidgetState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(AppSpacing.Md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = state.header,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            if (state.countLabel.isNotEmpty()) {
                Text(text = state.countLabel, fontSize = AppType.BodySmall, color = TextSecondary)
            }
        }
        state.ongoing?.let { WidgetBlock(it, ongoing = true) }
        state.slots.forEach { WidgetBlock(it, ongoing = false) }
        if (state.emptyText != null) {
            Text(text = state.emptyText, fontSize = AppType.BodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun WidgetBlock(slot: WidgetSlot, ongoing: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.Xs),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
    ) {
        Text(
            text = if (ongoing) "进行中 · 至 ${slot.endsAt}" else slot.timeLabel,
            fontSize = AppType.Footnote,
            color = if (ongoing) Accent else TextSecondary,
        )
        Text(
            text = slot.name,
            fontSize = AppType.Footnote,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(text = slot.location, fontSize = AppType.Footnote, color = TextSecondary)
    }
}

