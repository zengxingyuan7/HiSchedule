package com.hischedule.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.launch

/**
 * 按下高亮：整块铺一层纯色，**不是涟漪**。
 *
 * 为什么不用默认涟漪：
 *  - 涟漪是「以按点为圆心的扩散圆」，面积随动画变大，最终会铺满整块，
 *    但中间那几帧圆没盖住的地方仍透出底色——在玻璃卡片上看就是一块边缘发虚的灰斑，
 *    和「按下这一行亮一下」的直觉不是一回事；
 *  - 白/浅涟漪在深色翻转时还会闪一帧（项目里踩过）。
 *
 * 这里用 draw 阶段的 Indication：按下画色块、松手淡出，状态只被 `draw()` 读，
 * 变化只触发重绘不触发重组，长按多久都稳稳地灰。
 * 色块画在 `drawContent()` 之前，垫在文字底下；形状由调用点的 `clip()` 决定。
 *
 * **松手要淡出 120ms，不能直接归零**：一次轻点总时长往往只有 60~90ms，
 * 归零等于「按下去什么都没有」；涟漪之所以看着有反馈，一半功劳在松手后
 * 还要继续扩散、再淡掉。淡出这一段补的就是这半拍（2026-12-11 用户报
 * 「通道有灰色反馈，更新渠道没有」——两处用的根本不是同一种反馈）。
 *
 * 用法：`Modifier.clickable(interactionSource = null, indication = pressHighlight(RowPressed), …)`
 */
fun pressHighlight(color: Color): Indication = PressHighlightIndication(color)

/** 松手后淡出的时长。够长能被看见，短到不会挡住下一次点击。 */
private const val PRESS_FADE_MS = 120

private class PressHighlightIndication(
    private val color: Color,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): Modifier.Node =
        PressHighlightNode(interactionSource, color)

    override fun equals(other: Any?): Boolean =
        other is PressHighlightIndication && color == other.color

    override fun hashCode(): Int = color.hashCode()
}

private class PressHighlightNode(
    private val interactionSource: InteractionSource,
    private val color: Color,
) : Modifier.Node(), DrawModifierNode {

    /** 0 → 1 的显隐进度：按下瞬间置 1，松手补间回 0。只在 draw 里读。 */
    private val fade = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                // 每个事件单开一支协程：Animatable 的互斥锁会取消上一次 animateTo，
                // 若直接在 collect 里 await，这次取消会把整个收集器一起掐掉（点击一次就永久失效）。
                when (interaction) {
                    // 按下立刻满色：这里再补间的话，手指已经压住了颜色才慢慢上来，像慢半拍。
                    is PressInteraction.Press ->
                        coroutineScope.launch { fade.snapTo(1f) }
                    is PressInteraction.Release, is PressInteraction.Cancel ->
                        coroutineScope.launch { fade.animateTo(0f, tween(PRESS_FADE_MS)) }
                    else -> Unit
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val alpha = fade.value
        if (alpha > 0f) drawRect(color.copy(alpha = color.alpha * alpha))
        drawContent()
    }
}

/**
 * 受控常亮的按压底色：供「点开后原行要保持按下去的灰底」这类场景用。
 *
 * 和 [pressHighlight] 的区别：那个由手指交互驱动、松手 120ms 内必淡出；
 * 这个由外部布尔值决定，`active` 为 true 时一直铺着色（选择弹窗开着期间不撤），
 * 变 false 后再按同一时长淡出——收起动画播完才松开，行不会提前白回去。
 * 同样只在绘制阶段读进度，动画不触发重组。
 *
 * `active` 由 false 变 true 时**立刻满色**（时长 0）：这一下是在手指松开、点击成立的
 * 同一帧接管的，如果再从 0 淡入，会和松手淡出的那层交错成「闪一下」；只有收起时
 * 才走 120ms 淡出。调用方仍需在 active 期间关掉行自己的 pressHighlight，避免两层叠加。
 */
@Composable
fun Modifier.heldPressHighlight(active: Boolean, color: Color): Modifier {
    val alpha = animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = if (active) 0 else PRESS_FADE_MS),
        label = "heldPressHighlight",
    )
    return drawBehind {
        val a = alpha.value
        if (a > 0f) drawRect(color.copy(alpha = color.alpha * a))
    }
}

/**
 * 完全没有按下反馈的点击：给「纯文字入口」用（日期行、重试、查看全部）。
 *
 * 和 [pressHighlight] 的分工：整行可点的行用 pressHighlight（铺一块行色），
 * 只有几个字可点的文字链接用它 —— 一块底色挂在半句话上，会把行读断。
 * 以前更新日志页自己写了一份私有的 `Modifier.noRippleClick`，现在只有这一份。
 */
fun Modifier.noRippleClick(onClick: () -> Unit): Modifier =
    noRippleClick(onClickLabel = null, onClick = onClick)

/** 需要读屏动作描述时传 [onClickLabel]（如「换一张验证码」「重新发送验证码」）。 */
fun Modifier.noRippleClick(
    onClickLabel: String?,
    onClick: () -> Unit,
): Modifier =
    this.clickable(
        interactionSource = null,
        indication = null,
        onClickLabel = onClickLabel,
        onClick = onClick,
    )
