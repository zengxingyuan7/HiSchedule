package com.hischedule.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch

/**
 * 玻璃控件的尺寸补间：内容和 [androidx.compose.animation.animateContentSize] 一样，
 * 量到子节点的新尺寸后按弹簧补间过去，但**不挂 `clipToBounds()`**。
 *
 * 为什么不能直接用 `animateContentSize()`：它等价于
 * `Modifier.clipToBounds() then SizeAnimationModifier`，而 `clipToBounds()` 是
 * `graphicsLayer { clip = true }` —— 玻璃按钮外面多出一层离屏合成层，`drawBackdrop`
 * 自绘的阴影就被按矩形边界裁掉了：圆钮/胶囊的四个角上多出一块**正方形浅灰块**，
 * 形状像「方形底 + 圆形挖空」。2026-12-09 顶栏返回键和「管理」胶囊就是踩了这个。
 *
 * 这里去掉裁剪是安全的：玻璃按钮的内容本来就被 `placeWithLayer(clip = true, shape)`
 * 裁在形状里（见 backdrop 的 DrawBackdropNode），补间期间内容超出也不会漏出来。
 *
 * 与官方实现的其余差别：不处理 lookahead（顶栏不在 lookahead 作用域里）。
 *
 * @param alignment 内容在补间尺寸里的对齐方式。顶栏按钮要 [Alignment.Center]：
 *        圆态和文字态宽度不同，居中时图标不会跟着左边跑。
 */
fun Modifier.animateGlassSize(
    animationSpec: FiniteAnimationSpec<IntSize> = spring(
        stiffness = Spring.StiffnessMediumLow,
        visibilityThreshold = IntSize.VisibilityThreshold,
    ),
    alignment: Alignment = Alignment.Center,
): Modifier = this then GlassSizeElement(animationSpec, alignment)

private class GlassSizeElement(
    private val animationSpec: FiniteAnimationSpec<IntSize>,
    private val alignment: Alignment,
) : ModifierNodeElement<GlassSizeNode>() {

    override fun create(): GlassSizeNode = GlassSizeNode(animationSpec, alignment)

    override fun update(node: GlassSizeNode) {
        node.animationSpec = animationSpec
        node.alignment = alignment
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "animateGlassSize"
        properties["animationSpec"] = animationSpec
        properties["alignment"] = alignment
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GlassSizeElement) return false
        return other.animationSpec == animationSpec && other.alignment == alignment
    }

    override fun hashCode(): Int = animationSpec.hashCode() * 31 + alignment.hashCode()
}

private class GlassSizeNode(
    var animationSpec: FiniteAnimationSpec<IntSize>,
    var alignment: Alignment,
) : LayoutModifierNode, Modifier.Node() {

    private var anim: Animatable<IntSize, AnimationVector2D>? by mutableStateOf(null)

    override fun onReset() {
        super.onReset()
        // 节点被复用（换 key / 复用池）时动画状态已失效，丢掉重来。
        anim = null
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val contentSize = IntSize(placeable.width, placeable.height)
        // 读 anim.value 会在快照里建立订阅：补间每跑一帧就重新量一次，父节点看到的是中间尺寸。
        val animated = animateTo(contentSize)
        // 收进父给的约束里，否则父容器会把我们居中，按钮会往屏幕里缩。
        val width = animated.width.coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = animated.height.coerceIn(constraints.minHeight, constraints.maxHeight)
        return layout(width, height) {
            placeable.place(alignment.align(contentSize, IntSize(width, height), layoutDirection))
        }
    }

    private fun animateTo(target: IntSize): IntSize {
        val current = anim ?: Animatable(
            initialValue = target,
            typeConverter = IntSize.VectorConverter,
            visibilityThreshold = IntSize(1, 1),
        ).also { anim = it }

        if (target != current.targetValue) {
            coroutineScope.launch { current.animateTo(target, animationSpec) }
        }
        return current.value
    }
}
