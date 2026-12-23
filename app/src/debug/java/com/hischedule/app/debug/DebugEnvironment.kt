package com.hischedule.app.debug

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseOrigin
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.SoftPillButton
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 所有演练页共享的数据样本。极端样本专门用来找 2.0 字号 / 窄屏下的裁字与折行问题。
 */
internal enum class DebugSample(
    val label: String,
    val courseName: String,
    val teacher: String,
    val location: String,
) {
    NORMAL("常规", "返回韩国hhhh", "李娜", "主楼B203"),
    LONG("超长文本", "高等数学与应用数学建模方法（双语实验班）", "欧阳明远教授", "湖光校区主教学楼B座203阶梯教室"),
    EMPTY("空字段", "数据结构", "", ""),
    DENSE("密集日程", "线性代数", "王芳", "明德楼A301"),
}

/** 贯穿所有演练页的环境状态，由 [DebugLabActivity] 统一持有。 */
internal data class DebugEnv(
    val fontScale: Float = 1f,
    /** null = 跟随系统深色开关。 */
    val dark: Boolean? = null,
    val sample: DebugSample = DebugSample.NORMAL,
    val animatorScale: Float = 1f,
)

/** 造一门只用于演练的假课；不写库、不碰任何真实课表数据。 */
internal fun sampleCourse(
    sample: DebugSample,
    id: Long = 1L,
    dayOfWeek: Int = 3,
    startPeriod: Int = 9,
    endPeriod: Int = 10,
    name: String = sample.courseName,
): Course = Course(
    id = id,
    semesterId = "debug",
    name = name,
    teacher = sample.teacher,
    location = sample.location,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    origin = CourseOrigin.MANUAL,
)

/** 读系统「动画时长缩放」；0 = 移除动画。 */
internal fun readAnimatorScale(context: Context): Float = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
}.getOrDefault(1f).coerceIn(0f, 10f)

/**
 * 尝试切换系统动画缩放。debug 包通常没有 WRITE_SECURE_SETTINGS，
 * 失败时返回提示，让用户用 adb 命令切——不假装已生效。
 */
internal fun writeAnimatorScale(context: Context, off: Boolean): String? = runCatching {
    Settings.Global.putFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        if (off) 0f else 1f,
    )
    null
}.getOrElse {
    "adb shell settings put global animator_duration_scale ${if (off) 0 else 1}"
}

@Composable
internal fun DebugEnvBar(
    env: DebugEnv,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onEnvChange: (DebugEnv) -> Unit,
    onToggleMotion: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
        ) {
            SoftPillButton(
                text = "环境：${env.fontScale}x · ${themeLabel(env.dark)} · ${env.sample.label} · 动画${env.animatorScale}",
                primary = expanded,
                onClick = onToggleExpanded,
            )
        }
        if (expanded) {
            Text(
                text = "字号（仅作用于演练内容，不改系统设置）",
                fontSize = AppType.Footnote,
                color = TextSecondary,
            )
            PillGroup {
                listOf(1f, 1.5f, 2f).forEach { candidate ->
                    SoftPillButton(
                        text = "${candidate}x",
                        primary = env.fontScale == candidate,
                        onClick = { onEnvChange(env.copy(fontScale = candidate)) },
                    )
                }
            }
            Text(text = "深浅色", fontSize = AppType.Footnote, color = TextSecondary)
            PillGroup {
                listOf<Boolean?>(null, false, true).forEach { candidate ->
                    SoftPillButton(
                        text = when (candidate) {
                            null -> "跟随系统"
                            false -> "浅色"
                            true -> "深色"
                        },
                        primary = env.dark == candidate,
                        onClick = { onEnvChange(env.copy(dark = candidate)) },
                    )
                }
            }
            Text(text = "数据样本", fontSize = AppType.Footnote, color = TextSecondary)
            PillGroup {
                DebugSample.entries.forEach { candidate ->
                    SoftPillButton(
                        text = candidate.label,
                        primary = env.sample == candidate,
                        onClick = { onEnvChange(env.copy(sample = candidate)) },
                    )
                }
            }
            Text(text = "移除动画（MotionScale 实时读系统值）", fontSize = AppType.Footnote, color = TextSecondary)
            PillGroup {
                SoftPillButton(
                    text = if (env.animatorScale == 0f) "恢复动画" else "模拟移除动画",
                    primary = env.animatorScale == 0f,
                    onClick = onToggleMotion,
                )
            }
        }
    }
}

@Composable
internal fun PillGroup(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
        content = content,
    )
}

private fun themeLabel(dark: Boolean?): String = when (dark) {
    null -> "跟随系统"
    false -> "浅色"
    true -> "深色"
}

@Composable
internal fun ControlCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
    ) {
        Text(
            text = title,
            fontSize = AppType.RowTitle,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
        content()
    }
}
