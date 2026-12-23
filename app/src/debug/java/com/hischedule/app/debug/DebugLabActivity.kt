package com.hischedule.app.debug

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseOrigin
import com.hischedule.app.ui.components.AgendaCard
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.SoftPillButton
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.HiScheduleTheme
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.today.CourseFocusCell
import com.hischedule.app.ui.today.SlotState
import com.hischedule.app.ui.today.TodaySlot
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 仅 debug 构建存在的状态演练台：用假数据直接驱动真实的 [CourseFocusCell]，
 * 不必等真实上课时刻就能反复观察状态切换淡切、大字号折行与有课/空态高度弹簧。
 *
 * 正式版不合并本 Activity（见 app/src/debug/AndroidManifest.xml），也不影响主界面代码。
 */
class DebugLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        setContent {
            HiScheduleTheme(dark = dark) {
                DebugLabScreen()
            }
        }
    }
}

private const val CLASS_MINUTES = 100L
private const val BEFORE_CLASS = -313f
private const val STARTING_SOON = -15f
private const val IN_CLASS = 30f
private const val AFTER_CLASS = 120f

@Composable
private fun DebugLabScreen() {
    var minutesOffset by remember { mutableFloatStateOf(BEFORE_CLASS) }
    var autoCycle by remember { mutableStateOf(false) }
    var showCard by remember { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }

    // 所有状态一律从时刻轴推导，按钮只是把时刻轴拨到对应位置：倒计时、进度条与状态永不矛盾。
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
    val demoCourse = remember {
        Course(
            id = 1L,
            semesterId = "debug",
            name = "返回韩国hhhh",
            teacher = "李娜",
            location = "主楼B203",
            dayOfWeek = 3,
            startPeriod = 9,
            endPeriod = 10,
            origin = CourseOrigin.MANUAL,
        )
    }
    val slot = remember(demoCourse, state, remaining) {
        TodaySlot(demoCourse, courseStart, courseEnd, state, remaining)
    }
    val tone = CourseTones.first()
    val density = LocalDensity.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Xl),
    ) {
        Text(
            text = "今日页状态演练台",
            fontSize = AppType.Title,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
        Text(
            text = "假数据直接驱动真实聚焦卡，不依赖系统时间。拖时刻轴或切换状态即可观察淡切、折行与高度弹簧。",
            fontSize = AppType.BodySmall,
            color = TextSecondary,
        )

        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale = scale),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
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
        }

        ControlCard("状态切换 · 观察 180ms 淡切") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
            ) {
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

        ControlCard("时刻轴 · 现在是 ${offsetLabel(minutesOffset)}") {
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

        ControlCard("预览字号 · 仅作用于上方卡片，不改系统设置") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
            ) {
                listOf(1f, 1.5f, 2f).forEach { candidate ->
                    SoftPillButton(
                        text = "${candidate}x",
                        primary = scale == candidate,
                        onClick = { scale = candidate },
                    )
                }
                SoftPillButton(
                    text = if (showCard) "切到空态" else "切回有课",
                    onClick = { showCard = !showCard },
                )
            }
        }

        Text(
            text = "系统「移除动画」开启时，淡切与弹簧均即时到位（MotionScale 实时读取）。",
            fontSize = AppType.Footnote,
            color = TextSecondary,
        )
    }
}

@Composable
private fun ControlCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
    ) {
        Text(text = title, fontSize = AppType.RowTitle, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        content()
    }
}

private fun offsetLabel(offset: Float): String = when {
    offset < 0 -> "距上课 ${(-offset).toInt()} 分钟"
    offset < CLASS_MINUTES -> "已上 ${offset.toInt()} 分钟"
    else -> "已下课 ${(offset - CLASS_MINUTES).toInt()} 分钟"
}
