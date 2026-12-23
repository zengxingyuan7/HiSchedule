package com.hischedule.app.debug

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.hischedule.app.ui.components.AgendaCard
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.SoftPillButton
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.today.CourseFocusCell
import com.hischedule.app.ui.today.SlotState
import com.hischedule.app.ui.today.TodaySlot
import com.hischedule.app.ui.theme.CourseTones
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val CLASS_MINUTES = 100L
private const val BEFORE_CLASS = -313f
private const val STARTING_SOON = -15f
private const val IN_CLASS = 30f
private const val AFTER_CLASS = 120f

/** 聚焦卡时刻轴：所有状态一律从时刻轴推导，倒计时与进度条永不矛盾。 */
@Composable
internal fun FocusLabPage(env: DebugEnv) {
    var minutesOffset by remember { mutableFloatStateOf(BEFORE_CLASS) }
    var autoCycle by remember { mutableStateOf(false) }
    var showCard by remember { mutableStateOf(true) }

    LaunchedEffect(autoCycle) {
        while (autoCycle) {
            delay(1200)
            minutesOffset = if (minutesOffset < 0) IN_CLASS else BEFORE_CLASS
        }
    }

    val state = when {
        minutesOffset < 0 -> SlotState.NEXT
        minutesOffset < CLASS_MINUTES -> SlotState.NOW
        else -> SlotState.PAST
    }
    val courseStart = LocalTime.of(19, 30)
    val courseEnd = LocalTime.of(21, 10)
    val now = LocalDateTime.of(LocalDate.of(2026, 12, 23), courseStart)
        .plusMinutes(minutesOffset.toLong())
    val remaining = when (state) {
        SlotState.NOW -> (CLASS_MINUTES - minutesOffset).toLong().coerceAtLeast(0)
        SlotState.NEXT -> (-minutesOffset).toLong().coerceAtLeast(0)
        SlotState.PAST -> 0L
    }
    val demoCourse = remember(env.sample) { sampleCourse(env.sample) }
    val slot = remember(demoCourse, state, remaining) {
        TodaySlot(demoCourse, courseStart, courseEnd, state, remaining)
    }
    val tone = CourseTones.first()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Xl),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().animateContentSize(
                animationSpec = MotionScale.springOrSnap(
                    dampingRatio = 0.9f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        ) {
            if (showCard) {
                AgendaCard {
                    CourseFocusCell(slot = slot, tone = tone, now = now)
                }
            } else {
                Text(
                    text = "（空态：点下方按钮切回有课，看高度弹簧）",
                    fontSize = AppType.Body,
                    color = TextSecondary,
                )
            }
        }

        ControlCard("状态切换 · 观察 180ms 淡切") {
            PillGroup {
                SoftPillButton(
                    text = "下一节",
                    primary = minutesOffset == BEFORE_CLASS,
                    onClick = { autoCycle = false; minutesOffset = BEFORE_CLASS },
                )
                SoftPillButton(
                    text = "即将开始",
                    primary = minutesOffset == STARTING_SOON,
                    onClick = { autoCycle = false; minutesOffset = STARTING_SOON },
                )
                SoftPillButton(
                    text = "进行中",
                    primary = minutesOffset == IN_CLASS,
                    onClick = { autoCycle = false; minutesOffset = IN_CLASS },
                )
                SoftPillButton(
                    text = "已结束",
                    primary = minutesOffset == AFTER_CLASS,
                    onClick = { autoCycle = false; minutesOffset = AFTER_CLASS },
                )
                SoftPillButton(
                    text = if (autoCycle) "停止循环" else "自动循环 课前↔课中",
                    primary = autoCycle,
                    onClick = {
                        autoCycle = !autoCycle
                        if (autoCycle) minutesOffset = BEFORE_CLASS
                    },
                )
            }
        }

        ControlCard("时刻轴 · ${offsetLabel(minutesOffset)}") {
            Slider(
                value = minutesOffset,
                valueRange = -360f..150f,
                onValueChange = {
                    minutesOffset = it
                    autoCycle = false
                },
                colors = SliderDefaults.colors(
                    activeTrackColor = Accent,
                    inactiveTrackColor = Divider,
                    thumbColor = Accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "滑过 0 = 上课（19:30 → 21:10 淡切）；滑过 100 = 下课。",
                fontSize = AppType.Footnote,
                color = TextSecondary,
            )
        }

        ControlCard("有课 / 空态") {
            PillGroup {
                SoftPillButton(
                    text = if (showCard) "切到空态" else "切回有课",
                    onClick = { showCard = !showCard },
                )
            }
        }
    }
}

private fun offsetLabel(offset: Float): String = when {
    offset < 0 -> "距上课 ${(-offset).toInt()} 分钟"
    offset < CLASS_MINUTES -> "已上 ${offset.toInt()} 分钟"
    else -> "已下课 ${(offset - CLASS_MINUTES).toInt()} 分钟"
}
