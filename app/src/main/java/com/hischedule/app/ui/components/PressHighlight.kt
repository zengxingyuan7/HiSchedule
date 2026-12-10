package com.hischedule.app.ui.components

import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
 * 这里用 draw 阶段的 Indication：按下画色块、松手立刻还原，状态只被 `draw()` 读，
 * 变化只触发重绘不触发重组，长按多久都稳稳地灰。
 * 色块画在 `drawContent()` 之前，垫在文字底下；形状由调用点的 `clip()` 决定。
 *
 * 用法：`Modifier.clickable(interactionSource = null, indication = pressHighlight(RowPressed), …)`
 */
fun pressHighlight(color: Color): Indication = PressHighlightIndication(color)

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

    private var pressed by mutableStateOf(false)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressed = true
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                    else -> Unit
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        if (pressed) drawRect(color)
        drawContent()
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
    this.clickable(
        interactionSource = null,
        indication = null,
        onClick = onClick,
    )
