package com.hischedule.app.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

/**
 * 一次按压/拖拽产生的形变：两轴缩放 + 平移。
 *
 * 单独抽出来，是因为「玻璃自己」和「玻璃底下给别人挖的洞」必须用同一份数学。
 * 前者只需要往 GraphicsLayer 里写值，后者要在 DrawScope 里画一个同样被压扁/拉长的椭圆洞——
 * 两处各写一遍迟早会走散，所以只留这一份公式，两边都调它。
 */
internal data class LiquidPressTransform(
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
)

/**
 * 仓库 LiquidButton 的按压/拖拽形变，原样搬过来给 app 的玻璃按钮用。
 *
 * 两段行为：
 * 1. 跟手位移：手指压下后拖动时，按钮按 `tanh` 曲线往手指方向偏一点，
 *    近处近似线性、远处自动收敛，不会拖出本体太远。
 * 2. 方向性拉伸：按拖动方向拆成 X/Y 两个增益——横向拖就横向拉长、纵向压一点，
 *    斜着拖则按角度分两轴，幅度上限是 [pressScaleDp] 对应的比例。
 *
 * [width] / [height] 是本体尺寸（px）。缩放绕本体中心，平移是本体中心的位移。
 * [translationScale] 缩放位移（默认 1f）：菜单面板传 0.35，保留一点跟手感但不被拖着走。
 * [pressScaleDp] 形变基准 dp（默认 4f）：菜单面板传 10f 让方向拉伸明显。
 * [growOnPress] 按下时是否均匀放大（默认 true）：菜单面板传 false——它要的形变只来自
 *   拖动方向，按下就鼓一下会显得面板在「吸气」，而且和胶囊的按下反馈撞在一起。
 */
internal fun Density.liquidPressTransform(
    pressProgress: Float,
    dragOffset: Offset,
    width: Float,
    height: Float,
    translationScale: Float = 1f,
    pressScaleDp: Float = 4f,
    growOnPress: Boolean = true,
): LiquidPressTransform {
    if (width <= 0f || height <= 0f) return LiquidPressTransform(1f, 1f, 0f, 0f)

    // 按压放大基准：默认 4dp 换算成本体高度的比例，和仓库的 LiquidButton 同一个量。
    // growOnPress=false 时按下不放大（scale 恒为 1），方向拉伸仍用这个基准。
    val pressScalePx = pressScaleDp.dp.toPx()
    val scale = if (growOnPress) lerp(1f, 1f + pressScalePx / height, pressProgress) else 1f

    // 跟手位移：maxOffset 取短边，tanh 让偏转在边缘自然收敛。
    val maxOffset = minOf(width, height)
    val initialDerivative = 0.05f
    val translationX = maxOffset * tanh(initialDerivative * dragOffset.x / maxOffset) * translationScale
    val translationY = maxOffset * tanh(initialDerivative * dragOffset.y / maxOffset) * translationScale

    // 方向性拉伸：拖得越远拉得越长，但两轴都封顶在 pressScaleDp 对应的比例（见 maxDragScale）。
    // 这里必须 coerceAtMost(1f)：dragOffset 是手指相对起点的真实像素位移、没有上限，
    // 少了这一句，按住按钮拖出本体几十上百 dp 时拉伸会一路线性涨上去（拖一屏能拉长一倍），
    // 与「上限 pressScaleDp」的约定不符——顶栏那几颗最容易顺手拖远，看着就是被扯变形。
    val maxDragScale = pressScalePx / height
    val offsetAngle = atan2(dragOffset.y, dragOffset.x)
    val maxDimension = maxOf(width, height)
    val stretchX = abs(cos(offsetAngle) * dragOffset.x / maxDimension).coerceAtMost(1f)
    val stretchY = abs(sin(offsetAngle) * dragOffset.y / maxDimension).coerceAtMost(1f)
    val scaleX = scale + maxDragScale * stretchX * (width / height).coerceAtMost(1f)
    val scaleY = scale + maxDragScale * stretchY * (height / width).coerceAtMost(1f)
    return LiquidPressTransform(scaleX, scaleY, translationX, translationY)
}

/**
 * 把上面的形变作用到玻璃自己那层。
 *
 * 必须放在 `drawBackdrop` 的 `layerBlock` 里调用：缩放和位移作用在玻璃自己那层，
 * 玻璃、高光、阴影一起形变，不是只缩放内容。
 *
 * 三个可选参数原样透传给 [liquidPressTransform]，默认值维持 dock / 圆钮 / 动作按钮
 * 的老手感；只有需要「微移 + 明显方向形变 + 按下不放大」的调用方（菜单面板）才传非默认值。
 */
internal fun GraphicsLayerScope.applyLiquidPress(
    pressProgress: Float,
    dragOffset: Offset,
    translationScale: Float = 1f,
    pressScaleDp: Float = 4f,
    growOnPress: Boolean = true,
) {
    if (pressProgress <= 0f && dragOffset == Offset.Zero) return
    if (size.width <= 0f || size.height <= 0f) return

    val transform = liquidPressTransform(
        pressProgress, dragOffset, size.width, size.height,
        translationScale, pressScaleDp, growOnPress,
    )
    scaleX = transform.scaleX
    scaleY = transform.scaleY
    translationX = transform.translationX
    translationY = transform.translationY
}
