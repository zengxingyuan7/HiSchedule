package com.hischedule.app.ui.week

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.PeriodTime
import kotlin.math.roundToInt

/**
 * 读屏语义层开关的测试注入口：`null` = 跟随系统（读屏 / 触摸探索开启才叠加语义节点）。
 *
 * 生产路径不提供这个 Local；只有 Compose 测试会 provide `true` / `false`，
 * 免得测试依赖真机装 TalkBack。
 */
val LocalAccessibilityNavigation = compositionLocalOf<Boolean?> { null }

/**
 * 是否正在用读屏逐项浏览（TalkBack / Voice Access 这类「触摸探索」）。
 *
 * 只看 `isEnabled` 会误判：本机常驻 GKD、ColorOS 取词这类非读屏无障碍服务，
 * 它们不逐项浏览控件。读屏关闭时网格不生成语义层，节点树和性能与原来完全一致。
 */
@Composable
internal fun rememberAccessibilityNavigationEnabled(): Boolean {
    // Compose 的 LocalAccessibilityManager 只暴露超时时长；读屏开关要拿系统 AccessibilityManager。
    val context = LocalContext.current
    val manager = remember(context) {
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    }
    var enabled by remember(manager) {
        mutableStateOf(manager != null && manager.isEnabled && manager.isTouchExplorationEnabled)
    }
    DisposableEffect(manager) {
        if (manager == null) {
            enabled = false
            onDispose {}
        } else {
            val update = {
                enabled = manager.isEnabled && manager.isTouchExplorationEnabled
            }
            val stateListener = AccessibilityManager.AccessibilityStateChangeListener { update() }
            val touchListener = AccessibilityManager.TouchExplorationStateChangeListener { update() }
            manager.addAccessibilityStateChangeListener(stateListener)
            manager.addTouchExplorationStateChangeListener(touchListener)
            update()
            onDispose {
                manager.removeAccessibilityStateChangeListener(stateListener)
                manager.removeTouchExplorationStateChangeListener(touchListener)
            }
        }
    }
    return enabled
}

/** 读屏依次聚焦的一门课：矩形与画面同源（取自 `WeekGridVisuals`），点击走原详情回调。 */
internal class WeekGridA11yTarget(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val day: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val label: String,
    val stack: List<Course>,
    val stackOtherWeekIds: Set<Long>,
)

private val WEEKDAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/**
 * 单块课的读屏句子：「课名，非本周，周一第1至2节，08:10至09:45，地点，教师，叠课注」。
 *
 * 纯函数，UI 测试与 JVM 单测共用。没有的信息整段省略，不读「空」「未知」；
 * 「双击查看」不写进描述，交给 `Role.Button` + `onClickLabel`，免得 TalkBack 重复报动作。
 */
internal fun describeGridBlock(
    course: Course,
    day: Int,
    periodTimes: List<PeriodTime>,
    dimmed: Boolean,
    stackCount: Int,
): String {
    val parts = mutableListOf<String>()
    course.name.trim().takeIf { it.isNotEmpty() }?.let(parts::add)
    if (dimmed) parts += "非本周"
    val weekday = WEEKDAY_NAMES.getOrNull(day - 1)
    val periods = if (course.startPeriod == course.endPeriod) {
        "第${course.startPeriod}节"
    } else {
        "第${course.startPeriod}至${course.endPeriod}节"
    }
    parts += if (weekday != null) weekday + periods else periods
    val start = periodTimes.firstOrNull { it.period == course.startPeriod }?.start
    val end = periodTimes.firstOrNull { it.period == course.endPeriod }?.end
    if (start != null && end != null) {
        parts += "${start.toString().take(5)}至${end.toString().take(5)}"
    }
    course.location.trim().takeIf { it.isNotEmpty() }?.let(parts::add)
    course.teacher.trim().takeIf { it.isNotEmpty() }?.let { parts += "教师$it" }
    if (stackCount > 1) parts += "同格还有 ${stackCount - 1} 门课"
    return parts.joinToString("，")
}

/** 网格根节点的短摘要：有课报周次与块数，空周保留「本周 / 这一周没有课」。 */
internal fun gridSummary(week: Int, blockCount: Int, emptyLabel: String): String =
    if (blockCount == 0) emptyLabel else "第${week}周课表，共${blockCount}门课"

/**
 * Canvas 之上的透明语义层：每块课一个可按节点，矩形与绘制同一份 `WeekGridVisuals`。
 *
 * 只在读屏开启时由 [WeekGrid] 组合；不画任何像素，也不改网格手势。
 * 只负责语义与点击，视觉仍全部由 Canvas 承担。
 */
@Composable
internal fun WeekGridA11yLayer(
    targets: List<WeekGridA11yTarget>,
    onCourseClick: (WeekGridA11yTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (targets.isEmpty()) return
    val density = LocalDensity.current
    Box(modifier = modifier.fillMaxSize()) {
        targets.forEach { target ->
            Box(
                modifier = Modifier
                    .offset { IntOffset(target.left.roundToInt(), target.top.roundToInt()) }
                    .size(
                        width = with(density) { target.width.toDp() },
                        height = with(density) { target.height.toDp() },
                    )
                    .semantics {
                        contentDescription = target.label
                        role = Role.Button
                        onClick(label = "查看课程详情") {
                            onCourseClick(target)
                            true
                        }
                    },
            )
        }
    }
}
