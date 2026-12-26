package com.hischedule.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppHaptics
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 学年 / 学期轨道选择器：学年直接排在一条横轨上，学期只展示当前学年下的选项。
 *
 * 什么时候用：成绩页、考试页这类「先确定学年，再确定该学年下的学期」的二级选择，
 * 并且同一屏还要保留一个结论数字（绩点 / 场次）。
 * 什么时候别用：选项很多且没有层级关系（用 `AnimatedPopupMenu`），或者只需要选一个值
 * （用 `SettingsRow` 一行即可）。
 *
 * 和旧的两个下拉相比，同学年切学期是一次点击，跨学年也只点一次年份；
 * 年份多时横轨可滚动，并自动把当前学年带进可见区域。视觉用字重 + 2dp `Accent` 短线
 * 表示选中（与空教室校区轨同一套选中指示），不新增实心胶囊。
 *
 * @param currentKey 当前选中的学期 key；找不到时退回第一项。
 * @param terms 全部可选学期，顺序不限；组件内部按学年升序、学期升序排列。
 * @param onPick 选中某个学期后回调，调用方只维护一个 `termKey` 即可。
 * @param trailingLabel 右侧结论的标签（「绩点」「共」），和 [trailingValue] 一起才显示。
 * @param trailingValue 右侧结论的主数字（「2.72」「2 场」）。
 * @param trailingLabelEmphasized 标签是否跟主数字同色同字重（「共 5 场」连成一句）；
 *   默认 false 保持「灰色小标签 + 黑色主数字」的主次。
 */
@Composable
fun TermRailPicker(
    currentKey: String,
    terms: List<SplitTerm>,
    onPick: (SplitTerm) -> Unit,
    modifier: Modifier = Modifier,
    trailingLabel: String? = null,
    trailingValue: String? = null,
    trailingLabelEmphasized: Boolean = false,
) {
    if (terms.isEmpty()) return

    val current = terms.firstOrNull { it.termKey == currentKey } ?: terms.first()
    val years = remember(terms) { terms.map { it.year }.distinct().sorted() }
    val semesters = remember(terms, current.year) {
        terms.filter { it.year == current.year }.sortedBy { it.termOrder }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = SettingsStyle.ScreenPadding + AppSpacing.Xs,
                end = SettingsStyle.ScreenPadding + AppSpacing.Xs,
                bottom = AppSpacing.Md,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = RailRowMinHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RailLabel("学年")
            RailTrack(
                entries = years.map { year ->
                    RailEntry(
                        key = year,
                        label = year,
                        active = year == current.year,
                        onClick = {
                            terms.filter { it.year == year }
                                .maxByOrNull { it.termOrder }
                                ?.let(onPick)
                        },
                    )
                },
                activeIndex = years.indexOf(current.year),
                fontSize = AppType.Footnote,
                spacing = AppSpacing.Lg,
                underlineWidth = YearUnderlineWidth,
                modifier = Modifier.weight(1f),
                autoScrollToActive = true,
            )
        }
        if (current.semester.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = RailRowMinHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RailLabel("学期")
                RailTrack(
                    entries = semesters.map { term ->
                        RailEntry(
                            key = term.termKey,
                            label = "第 ${term.semester} 学期",
                            active = term.termKey == current.termKey,
                            onClick = { onPick(term) },
                        )
                    },
                    activeIndex = semesters.indexOfFirst { it.termKey == current.termKey },
                    fontSize = AppType.RowTitle,
                    spacing = AppSpacing.Xl,
                    underlineWidth = TermUnderlineWidth,
                    modifier = Modifier.weight(1f),
                )
                if (trailingValue != null) {
                    RailMetric(
                        label = trailingLabel,
                        value = trailingValue,
                        labelEmphasized = trailingLabelEmphasized,
                    )
                }
            }
        }
    }
}

private data class RailEntry(
    val key: String,
    val label: String,
    val active: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun RailTrack(
    entries: List<RailEntry>,
    activeIndex: Int,
    fontSize: TextUnit,
    spacing: Dp,
    underlineWidth: Dp,
    modifier: Modifier = Modifier,
    autoScrollToActive: Boolean = false,
) {
    if (entries.isEmpty()) return

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val centers = remember(entries.map { it.key }) { mutableStateMapOf<Int, Float>() }
    val textWidths = remember(entries.map { it.key }) { mutableStateMapOf<Int, Float>() }
    val barX = remember { Animatable(0f) }
    val barW = remember { Animatable(0f) }
    val positioned = remember { mutableStateOf(false) }
    val lineBottom = remember { mutableStateOf(0f) }
    val underlinePx = with(density) { underlineWidth.toPx() }
    val bottomInsetPx = with(density) { (TabPaddingV + UnderlineHeight).toPx() }
    val maxUnderlinePx = with(density) { UnderlineMaxWidth.toPx() }
    val activeCenter = centers[activeIndex]
    val activeWidth = textWidths[activeIndex]

    LaunchedEffect(activeCenter, activeWidth, underlinePx, maxUnderlinePx) {
        val center = activeCenter ?: return@LaunchedEffect
        // 下划线不跟文字等宽（通栏线太像输入框下划线），也不写死过短：
        // 取实测宽度但封顶到 [UnderlineMaxWidth]，居中压在选中文字下面。
        val width = (activeWidth ?: underlinePx).coerceAtMost(maxUnderlinePx)
        val target = center - width / 2f
        if (!positioned.value) {
            barX.snapTo(target)
            barW.snapTo(width)
            positioned.value = true
        } else {
            val spec = tween<Float>(MotionScale.of(AppMotion.Expand), easing = FastOutSlowInEasing)
            coroutineScope {
                launch { barX.animateTo(targetValue = target, animationSpec = spec) }
                launch { barW.animateTo(targetValue = width, animationSpec = spec) }
            }
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val viewportPx = with(density) { maxWidth.toPx() }

        LaunchedEffect(activeIndex, activeCenter, autoScrollToActive, scrollState.maxValue) {
            if (!autoScrollToActive || activeCenter == null) return@LaunchedEffect
            val target = (activeCenter - viewportPx / 2f)
                .coerceIn(0f, scrollState.maxValue.toFloat())
            if (abs(scrollState.value - target) > 1f) {
                scrollState.animateScrollTo(target.roundToInt())
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                entries.forEachIndexed { index, entry ->
                    RailTab(
                        text = entry.label,
                        active = entry.active,
                        fontSize = fontSize,
                        underlineWidth = underlineWidth,
                        modifier = Modifier.onGloballyPositioned { coordinates ->
                            centers[index] = coordinates.positionInParent().x +
                                coordinates.size.width / 2f
                            lineBottom.value = coordinates.positionInParent().y +
                                coordinates.size.height
                        },
                        onTextWidth = { width ->
                            if (textWidths[index] != width) textWidths[index] = width
                        },
                        onClick = {
                            // HIG Selection：学年 / 学期轨切到新项时轻「嗒」一次；
                            // 重复点当前项或程序化选中都不震。
                            if (!entry.active) AppHaptics.selection(haptic)
                            entry.onClick()
                        },
                    )
                }
            }
            if (positioned.value) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = barX.value.roundToInt(),
                                // 贴着文字下沿留 [UnderlineGap]，不再压到行底 padding 上。
                                y = (lineBottom.value - bottomInsetPx).roundToInt(),
                            )
                        }
                        .width(with(density) { barW.value.toDp() })
                        .height(UnderlineHeight)
                        .background(Accent, AppRadius.Capsule),
                )
            }
        }
    }
}

@Composable
private fun RailLabel(text: String) {
    // 用 widthIn(min) 而不是定宽：2.0 字号下「学年」「学期」需要约 44dp，
    // 定宽 28dp 会把两个字裁成只剩「学」。日常字号仍按 28dp 对齐。
    Text(
        text = text,
        modifier = Modifier
            .widthIn(min = LabelWidth)
            .padding(end = AppSpacing.Sm),
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.Medium,
        color = TextSecondary,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun RailTab(
    text: String,
    active: Boolean,
    fontSize: TextUnit,
    underlineWidth: Dp,
    modifier: Modifier = Modifier,
    onTextWidth: (Float) -> Unit = {},
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AppSpacing.Xs))
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.Xs, vertical = TabPaddingV),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) TextPrimary else TextSecondary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.onGloballyPositioned { coordinates ->
                onTextWidth(coordinates.size.width.toFloat())
            },
        )
        Spacer(Modifier.height(UnderlineGap))
        Box(
            modifier = Modifier
                .width(underlineWidth)
                .height(UnderlineHeight),
        )
    }
}

@Composable
private fun RailMetric(label: String?, value: String, labelEmphasized: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(AppSpacing.Sm))
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                fontSize = if (labelEmphasized) AppType.BodySmall else AppType.Footnote,
                fontWeight = if (labelEmphasized) FontWeight.SemiBold else FontWeight.Normal,
                color = if (labelEmphasized) TextPrimary else TextSecondary,
                maxLines = 1,
            )
            Spacer(Modifier.width(AppSpacing.Xs))
        }
        Text(
            text = value,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private val LabelWidth = 28.dp
private val RailRowMinHeight = 48.dp
private val TabPaddingV = AppSpacing.Xs
private val UnderlineGap = 3.dp
private val UnderlineHeight = 2.dp

/** 下划线最长封顶：比选中文字短、居中，视觉是一枚短划而不是通栏线。 */
private val UnderlineMaxWidth = 18.dp
private val YearUnderlineWidth = 15.dp
private val TermUnderlineWidth = 22.dp
