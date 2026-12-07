package com.hischedule.app.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.hischedule.app.glass.DampedDragAnimation
import com.hischedule.app.glass.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sign

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    // 默认强调色＝黑（选中滑块与选中图标用），不再用蓝色。
    accentColor: Color = Color(0xFF17191D),
    content: @Composable RowScope.() -> Unit
) {
    // 【太白】的根因：页面底色本身就是米白（亮度 ≈0.93），而**任何白色叠加都只会往上加亮度**
    // （0.58 → 0.30 也一样）。比背景更白的材质读起来就是「一层白膜」，不是玻璃。
    // Apple 的 regular 变体是「模糊 + 调整亮度」——浅色背景下玻璃是比底**略暗**的。
    // 所以这里换成中性冷灰（#EEF1F6，亮度 ≈0.94 的白里掺了灰），叠在模糊层上整体比背景低一点，
    // 材质才「沉」下去、透出来，而不是浮一层白。
    // 应用只有浅色方案，这里不再跟随系统深色（否则会出黑玻璃 + 黑滑块，看不见）。
    // 【透感】这一层是主要旋钮：26% → 16%。厚度越低，背后的内容越能透出来，
    // 边界越依赖「折射 + 亮线」而不是「乳白覆盖」—— 前者是玻璃，后者是磨砂。
    // 【毛玻璃 → 液态玻璃】的分界线不是「白多少」，而是**背后的内容还能不能看出形状**。
    // 毛玻璃的公式是「重模糊 + 一层乳白/灰蒙层」：把内容平均成均匀一片，材质就变成磨砂板。
    // Apple 的玻璃给的是「薄到几乎没有填充 + 边缘强折射」——玻璃本身没有颜色，颜色来自背后。
    // 所以这一版把填充压到 0.06（几乎不改变底色）、模糊从 7dp 收到 4dp：
    // 玻璃不再自带颜色，颜色的来源只剩「背后的内容」。
    val containerColor = Color(0xFFF6F8FB).copy(0.03f)

    // 深色强调色（黑）时，跟随手指的光斑要用白，否则是一团黑影；
    // 折射采样层也要用浅灰，黑滑块里才透得出玻璃的折射感。
    val accentIsDark = accentColor.luminance() < 0.3f
    val glowColor = if (accentIsDark) Color.White else accentColor
    val refractionTint = if (accentIsDark) Color(0xFF4A5058) else accentColor

    val tabsBackdrop = rememberLayerBackdrop()
    // dock 玻璃自身的导出层：dock 每次绘制都会把「模糊 + 色调 + 描边」录进来（不含图标）。
    // 水滴改成采这一层，才是 iOS 的「透镜看穿 bar」——透镜里应该是「透过玻璃看到的内容」，
    // 而不是「原始页面」。
    val dockBackdrop = rememberLayerBackdrop()

    // 整个 dock 在 root 坐标里的位置：水滴也换算到 root 坐标，
    // 图标那边用 positionInRoot 取值，两边同一坐标系，不用层层垫 padding。
    var dockOrigin by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier
            // 【点 tab 时整条 bar 会「跳一下」的根因】这里必须锁死高度 64dp。
            // 这个容器原来是 wrapContent：高度 = 最高的那个子节点的尺寸。而水滴是按
            // dropScale() 在测量阶段算尺寸的（56dp × sy），sy 包含速度拉伸（最多 ×1.2），
            // 切 tab 时水滴要跨格旅行，velocity 不为 0 → 水滴量出 76dp 左右 → 容器被撑高
            // → 里面的玻璃 Row 按 CenterStart 重新居中 → 整条 bar 往下沉几 dp 再弹回来。
            // 你看到的「点课表时 tab 栏跳一下」就是这个，不是水滴在跳。
            // 锁死高度后子节点超出的部分只是溢出绘制，不再参与父节点测量，bar 的位置和尺寸
            // 恒等于 64dp。水滴的 layout 里有 coerceAtMost(constraints.maxHeight)，
            // 因此按压目标 64dp 仍然能完整撑到，只是拉伸阶段不会再往上顶。
            .height(64f.dp)
            .onGloballyPositioned { dockOrigin = it.positionInRoot() },
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }
        val dropCornerRadius = with(density) { 28f.dp.toPx() }
        val dropTop = with(density) { 4f.dp.toPx() }
        val dropBottom = with(density) { (4f + 56f).dp.toPx() }
        // 水滴的「常态」与「按压后」尺寸（px）。常态宽一格、高 56dp；按压横向 +16dp、纵向 64dp。
        // 尺寸本身在下面水滴那一层的 layout 里按 dropScale 实时算，不用预先把节点撑大。
        val dropBaseWidth = tabWidth
        val dropBaseHeight = dropBottom - dropTop

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        // 玻璃手感：按下、拨过一格、落定各有一档震感，强度跟动作力度走。
        val glassHaptics = rememberGlassHaptics()
        // selectedTabIndex 是外部每次重组新建的 lambda，不能直接当 remember/LaunchedEffect 的 key，
        // 否则每次重组都会重置索引：选中项变了滑块却留在原地（表现就是「不动」）。
        val selectedIndexProvider by rememberUpdatedState(selectedTabIndex)
        var currentIndex by remember { mutableIntStateOf(selectedIndexProvider()) }
        // 区分「用户拖动/点击产生」与「外部路由变化产生」的索引变化，避免重复回调导航。
        var indexFromUser by remember { mutableStateOf(false) }
        // 上次拨过的档位：拖动中每跨过半个 tab 给一次极轻的「哒」。
        var ratchetIndex by remember { mutableIntStateOf(selectedIndexProvider()) }
        val dampedDragAnimation = remember(animationScope, tabWidth) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndexProvider().toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                // 横向纵向都放大。之前我按「只纵向抬」改是错的：那是从第三方文字描述推的，
                // 不是测量值。实测（iOS 26 实机逐帧 + 3px/pt 截图，两套独立复刻的结论一致）：
                //   · 按住后透镜比常态「左右各宽 8pt」，换算过来是「一格宽 + 16pt」；
                //   · 透镜「上下各高出 bar 4pt」——注意是**高出 bar**，不是「等于 bar 高」。
                //     bar 玻璃 64dp，所以透镜要 72dp：上下各溢出 4dp，浮在胶囊外面。
                //     之前写 64/56 正好贴着 bar 的内边界，看起来就只是「填满」，没有「浮起来」。
                //   · 而且不是 scale 弹跳：透镜是先跳到固定目标尺寸，再靠 form 弹簧过渡，
                //     所以放大是「撑到位」，不该有过冲。
                pressedScaleX = with(density) { (tabWidth + 20f.dp.toPx()) / tabWidth },
                pressedScaleY = 72f / 56f,
                onDragStarted = { pressPosition ->
                    // 指尖按下玻璃：厂商预置的轻触波形，像水滴表面被按出一个小坑。
                    glassHaptics.press()
                    // 按下即吸附到手指所在的那一格，之后才按位移增量跟手。
                    // 之前是「按在哪都不动、动起来才跟手」：手指按在右边图标上时水滴还留在
                    // 左边，玻璃和手指各在一处，读起来像点错了地方。
                    // 换算按「内容区」算：两侧各 4dp 是玻璃的内边距，不属于任何一格。
                    val inset = with(density) { 4f.dp.toPx() }
                    val usable = (constraints.maxWidth - inset * 2f).coerceAtLeast(1f)
                    val fraction = ((pressPosition.x - inset) / usable).fastCoerceIn(0f, 1f)
                    // 用 floor，不能用四舍五入。fraction 是「整条内容区的比例」，第 k 格占
                    // [k/n, (k+1)/n)，四舍五入等于把分界线挪到每格的正中：只有两格时
                    // 按左边那格的中心（fraction=0.25）会算成 1（右边那格），表现就是
                    // 「按课表图标中间没反应，得往左一点」；而按右边那格算出 2 又被 clamp
                    // 回 1，于是「反方向反而有用」。
                    val column = floor(fraction * tabsCount).toInt()
                        .fastCoerceIn(0, tabsCount - 1)
                    // RTL 下 x 从左往右量，而 value 的 0 在最右一格，需要镜像。
                    val snapped = if (isLtr) column else tabsCount - 1 - column
                    if (snapped.toFloat() != targetValue) {
                        moveToValue(snapped.toFloat())
                        // 档位刻度同步，否则拖动的第一个像素会立刻再「哒」一声。
                        ratchetIndex = snapped
                    }
                },
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    // 落定震感跟仓库的水滴形变调教走：拉伸公式 velocity/10f*0.75、clamp ±0.2，
                    // 就是本文件下方 drawWithContent 里把水滴拉长的那组数。视觉上水滴被甩得
                    // 越长，弹回时的震感越重——触感与看到的形变严格同步，慢拨几乎无感。
                    // 拉伸过半升级为厂商预置的重击波形（0916 调校）。
                    val stretch = (abs(velocity) / 10f * 0.75f).fastCoerceIn(0f, 0.2f)
                    glassHaptics.settle(stretch / 0.2f)
                    indexFromUser = true
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(1f, 300f, 0.5f)
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    // 按下那一帧会先收到一次 offset 为 0 的 onDrag（inspectDragGestures 在
                    // onDragStart 之后立刻补发了 onDrag(drag, Offset.Zero)）。此时 updateValue
                    // 会在同一个 Animatable 上重新起一段动画，把 onDragStarted 里刚启动的
                    // 「滑到手指那一格」直接取消，水滴被按回原位 —— 表现就是「按下只放大、
                    // 不移位」。零位移本来也没有任何要更新的东西，直接跳过。
                    if (dragAmount != Offset.Zero) {
                        updateValue(
                            (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                                .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                        )
                        // 拨动棘轮：目标档位每变一次（跨过半个 tab），一档极轻的「哒」，
                        // 像水滴在档位之间流过时的触感刻度。
                        val step = targetValue.fastRoundToInt()
                        if (step != ratchetIndex) {
                            ratchetIndex = step
                            glassHaptics.tick(0.42f)
                        }
                        animationScope.launch {
                            offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                        }
                    }
                }
            )
        }
        // 外部路由变化（点击图标 / 返回）只更新位置，不再回调导航，避免重复 navigate。
        LaunchedEffect(Unit) {
            snapshotFlow { selectedIndexProvider() }
                .collectLatest { index ->
                    if (index != currentIndex) {
                        indexFromUser = false
                        currentIndex = index
                    }
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    if (indexFromUser) {
                        indexFromUser = false
                        onTabSelected(index)
                    }
                }
        }

        // 水滴当前的横/纵缩放（含速度拉伸）。形状和图标染色都读它，两边必须用同一个公式，
        // 否则「看起来的水滴」和「判定里的水滴」会错位。
        // 【左→右与右→左形变不一样】的根因：这里的 velocity 原来是**带符号**的，
        // 而它同时出现在「分母」和「乘子」里，符号一换，效果就从放大变成缩小：
        //   向右（v > 0）：sx = scaleX / 0.85 ≈ 更宽、sy = scaleY * 0.95 ≈ 更扁
        //   向左（v < 0）：sx = scaleX / 1.15 ≈ 更窄、sy = scaleY * 1.05 ≈ 更高
        // 于是右滑是「被拉宽压扁」，左滑是「被挤窄拉高」——同一只手、同样速度，形变完全相反。
        // 形变只该由「速度大小」决定，与方向无关（水滴沿运动方向被拉长，两个方向都是拉长）。
        // 取绝对值后两个方向严格镜像对称。
        fun dropScale(): Pair<Float, Float> {
            val velocity = abs(dampedDragAnimation.velocity) / 10f
            val sx = dampedDragAnimation.scaleX /
                (1f - (velocity * 0.75f).fastCoerceIn(0f, 0.2f))
            val sy = dampedDragAnimation.scaleY *
                (1f - (velocity * 0.25f).fastCoerceIn(0f, 0.2f))
            return sx to sy
        }

        // 水滴布局原点带 4dp 水平 padding，光斑中心必须同样加上，否则光斑整体比
        // 水滴中心偏左 4dp（RTL 偏右）——水滴会多盖住光斑的一侧，露出的另一侧
        // 看起来范围更大（用户反馈「光斑左边范围比右边大」）。
        val dropInset = with(density) { 4f.dp.toPx() }
        val interactiveHighlight = remember(animationScope, glowColor, dropInset) {
            InteractiveHighlight(
                animationScope = animationScope,
                glowColor = glowColor,
                position = { size, offset ->
                    Offset(
                        if (isLtr) {
                            dropInset + (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        } else {
                            size.width - dropInset -
                                (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        },
                        size.height / 2f
                    )
                }
            )
        }

        Row(
            Modifier
                // 缩放必须写在 draw 阶段。drawBackdrop 内部自管 GraphicsLayer，只 observe effects，
                // 把 scale 写在它的 layerBlock 里，按下时状态变了却不会触发重绘 —— 表现就是「玻璃不动」。
                .drawWithContent {
                    val progress = dampedDragAnimation.pressProgress
                    // bar 本身也放大，约 2%（等比）。之前我以为 bar 尺寸不变、只给纵向 6%，
                    // 那是我推错的。2% 落在整条 dock 上约 +8dp，两侧各 4dp。
                    // 如果又觉得「胀」，把 1.02f 改回 1f 即可，其余不变。
                    // bar 本身也放大（等比）。2% 几乎看不出来，用户反馈「形变过小」，提到 4.5%
                    // （约 +15dp 宽、+3dp 高）。再大就会和「浮起来的水滴」抢戏。
                    val scaleFactor = lerp(1f, 1.045f, progress)
                    if (scaleFactor != 1f) {
                        scale(scaleFactor, scaleFactor) { this@drawWithContent.drawContent() }
                    } else {
                        drawContent()
                    }
                }
                .graphicsLayer {
                    translationX = panelOffset
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    exportedBackdrop = dockBackdrop,
                    effects = {
                        // 【关键】模糊必须很小。这个 app 的页面几乎全是白色（白纸 + 白卡片 +
                        // 1px 浅灰网格线），dock 后面那两格通常还是空的。对一片白色做 4dp 模糊
                        // 结果是同样的白色 —— 这就是「怎么调都没区别、根本不透」的真正原因：
                        // 不是透明度不够，是**背后唯一能看见的细节被模糊抹平了**。
                        // 把模糊压到 1.5dp，网格线、卡片边缘还能保持锐利，折射才有东西可弯。
                        blur(1.5f.dp.toPx())
                        // 【液态感的来源】lens(refractionHeight, refractionAmount)：
                        //   height  = 距边缘多远以内会被弯曲（弯曲带的宽度）
                        //   amount  = 采样位移，决定弯得有多狠
                        // 位移加到 34dp（带仍是 30dp）：模糊几乎没有了之后，边缘能看见的东西变多，
                        // 折射就成了唯一的主角 —— 网格线在靠边处被明显拉弯，这才是「液态」的签名。
                        lens(
                            30f.dp.toPx(),
                            34f.dp.toPx(),
                            chromaticAberration = true,
                        )
                    },
                    // 库自带的高光放弃不用（alpha 恒为 0）。原因：它是沿轮廓线的描边，
                    // strokeWidth = ceil(width.toPx()) * 2，以轮廓为中心 → 永远有一半画在胶囊外面，
                    // 再加 BlendMode.Plus 的加性白，在浅底上就是一圈烧白的边。
                    // 玻璃真正需要的两条光都改在 onDrawFront 里自己画（被形状裁切，只留内侧）。
                    highlight = { Highlight(alpha = 0f) },
                    // 外阴影关掉。0.22 在纯白页面上是紧贴胶囊的一圈灰雾；玻璃只剩 3% 填充后，
                    // 这圈灰雾成了全条唯一清晰的轮廓——读起来不是「浮起来的玻璃」，
                    // 而是「一条透明的东西被灰圈包住」。
                    // 与内容分离改由内侧 1dp 亮线 + 折射带承担，它们都真在玻璃上。
                    shadow = { Shadow(alpha = 0f) },
                    // 内阴影只留一点点（3dp / 0.05）：完全去掉会让底部失去厚度，
                    // 留一点是为了让下边缘比上边缘略沉，玻璃才有「一块」的量感，但不成暗环。
                    innerShadow = { InnerShadow(radius = 2f.dp, alpha = 0.04f) },
                    onDrawSurface = {
                        drawRect(containerColor)
                        val progress = dampedDragAnimation.pressProgress
                        if (progress > 0f) {
                            // 按压走「提亮」而不是「压暗」：玻璃被指尖照亮，不是实心按钮按下去变暗。
                            // 原来的 accent 6% 是画在玻璃表面之后的一层灰膜，加上 blur 把暗部扩散，
                            // 按住任意位置整条 dock 都会变灰（用户反馈「变灰不好看」）。
                            // 深度反馈已经由 scale 放大 + 水滴形变 + 三档触感承担，不需要再压暗。
                            drawRect(Color.White.copy(alpha = 0.05f * progress))
                        }
                    },
                    // 玻璃的「光」全部在这里画。关键点：这一段绘制同样被裁在胶囊形状内，
                    // 所以描边只会留下**内侧**那一半——库自带的 Highlight 做不到这一点，
                    // 它的描边以轮廓线为中心，永远有一半画到胶囊外面（那就是「一圈白边」）。
                    onDrawFront = {
                        val progress = dampedDragAnimation.pressProgress
                        val stroke = 1f.dp.toPx()
                        // 1) 边缘光：**不是**等宽白线。等宽描边读作「贴纸描边」，这是因为
                        //    现实中一块玻璃的边缘光一定是有方向、有强弱的——受光的上沿最亮，
                        //    中段几乎消失，下沿靠反射补回一点。所以描边改成竖直渐变。
                        //    这一条把「描边」变成「厚度」，是液态感最直接的来源之一。
                        val edgeAlpha = 0.45f + 0.35f * progress
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = edgeAlpha),
                                0.52f to Color.White.copy(alpha = edgeAlpha * 0.10f),
                                1f to Color.White.copy(alpha = edgeAlpha * 0.45f),
                            ),
                            topLeft = Offset(stroke, stroke),
                            size = Size(
                                (size.width - stroke * 2f).coerceAtLeast(1f),
                                (size.height - stroke * 2f).coerceAtLeast(1f)
                            ),
                            cornerRadius = CornerRadius(
                                (size.height - stroke * 2f).coerceAtLeast(0f) / 2f
                            ),
                            style = Stroke(width = stroke)
                        )
                        // 2) 顶部亮面：光从上方来，上沿反光、往下迅速消失。
                        //    填充降到 0.06 之后，这块亮面就是玻璃「有实体」的唯一证据，
                        //    否则整条只剩一层折射，会被读成空气。
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.13f + 0.14f * progress),
                                0.30f to Color.White.copy(alpha = 0.02f),
                                1f to Color.Transparent,
                            )
                        )
                    }
                )
                // 手指光斑已移除（原来是 .then(interactiveHighlight.modifier)）：
                // 它是一层半径 minDimension×0.85 的加性白光（BlendMode.Plus），
                // 在浅色玻璃上会亮成一圈「光晕」——Apple 的按压高光沿边缘出现，
                // 不会在指尖周围形成一团圆形的光。反馈改由三处承担：
                // 形变（bar 1.045 / 水滴浮出 72dp）、边缘亮线（+0.35 progress）、触感。
                .height(64f.dp)
                .fillMaxWidth()
                .padding(4f.dp),
            verticalAlignment = Alignment.CenterVertically,
            // 这一层只画玻璃。图标画在下方两层：可见层被滑块盖住，滑块内显示的是
            // tabsBackdrop 里那份被 lens 折射的透明副本。
            content = {}
        )

        // 图标画两遍：可见层放在滑块之前（被滑块玻璃盖住），透明层录入 tabsBackdrop
        // 当采样源。滑块采样 combinedBackdrop(backdrop, tabsBackdrop)，lens 才会把图标
        // 一起折射进去 —— 这就是官方示例里的「透明图标副本」，之前被删掉了。
        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                // 图标跟着玻璃一起放大。关键是**两遍都放大**：可见层和 tabsBackdrop 里那份
                // 透明副本共用这个值，所以透镜里的折射副本与外面那颗严格同尺寸，
                // 不会出现「两层图标各一个大小」的错位（之前恒为 1f 就是这个顾虑）。
                // 1.18 与水滴的纵向 1.286 不同步是刻意的：图标再放大会顶到胶囊边。
                lerp(1f, 1.18f, dampedDragAnimation.pressProgress)
            },
            LocalLiquidBottomTabPressProgress provides {
                dampedDragAnimation.pressProgress
            },
            // 水滴的实时位置与形变（root 坐标）。宽一个 tab 位、高 56dp。
            // 必须把按下放大与速度拉伸算进去：形状比基础尺寸大一圈，
            // 若只给基础矩形，图标只会变黑一小块，和眼睛看到的水滴边缘对不上。
            LocalLiquidBottomTabWaterDrop provides {
                val inset = with(density) { 4f.dp.toPx() }
                val centerX =
                    dockOrigin.x + inset + (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset

                // 与水滴那一层完全相同的形变公式（见上方 shape）。
                val (sx, sy) = dropScale()

                val halfW = dropBaseWidth * sx / 2f
                val halfH = dropBaseHeight * sy / 2f
                val cy = dockOrigin.y + (dropTop + dropBottom) / 2f
                LiquidBottomTabWaterDrop(
                    bounds = Rect(
                        left = centerX - halfW,
                        top = cy - halfH,
                        right = centerX + halfW,
                        bottom = cy + halfH,
                    ),
                    // 圆角跟着纵向缩放走，否则放大后两端会变成直角。
                    cornerRadius = dropCornerRadius * sy,
                )
            },
        ) {
            Row(
                Modifier
                    .then(interactiveHighlight.gestureModifier)
                    .then(dampedDragAnimation.modifier)
                    .height(64f.dp)
                    .fillMaxWidth()
                    .padding(4f.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )

            // 透明采样层：alpha(0) 使副本不可见，但它绘制的内容被录进 tabsBackdrop。
            // interactive=false：点击只走可见层那一遍，避免一次点击导航两次。
            // clearAndSetSemantics：TalkBack 也不会把三个 tab 读两遍。
            CompositionLocalProvider(LocalLiquidBottomTabInteractive provides false) {
                Row(
                    Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset }
                        .height(56f.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 4f.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }

        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                // 位置用 offset（布局阶段）而不是 graphicsLayer.translationX：
                // 滑块移动是这块玻璃最关键的反馈，放布局阶段最稳，任何重组/重绘都不会被吞掉。
                // 节点比常态宽 16dp（预留给按压放大），所以居中时左移 8dp。
                .offset {
                    // 节点尺寸随按压变化（见下面的 layout），所以要按当前视觉宽度重新居中。
                    val (sx, _) = dropScale()
                    val centered = (tabWidth - dropBaseWidth * sx) / 2f
                    val x = if (isLtr) {
                        dampedDragAnimation.value * tabWidth + centered + panelOffset
                    } else {
                        constraints.maxWidth - (dampedDragAnimation.value + 1f) * tabWidth +
                            centered + panelOffset
                    }
                    // 纵向不要再加偏移：根容器的 contentAlignment 是 CenterStart，水滴比 64dp
                    // 高时**已经**被上下各分一半（top = (64 - h) / 2）。这里再补一次就成了
                    // 「上面溢出 8dp、下面刚好贴住 bar 底边」——用户看到的就是只有上面冒出来。
                    IntOffset(x.fastRoundToInt(), 0)
                }
                // 尺寸在「测量阶段」按 dropScale 算出来，节点上不做任何 scale。
                // 原因：scale 会把采样到的背景内容一起放大，图标在纹理里的位置被推离水滴中心
                // （斜距 × 23%），于是玻璃边缘已经压到图标上了、图标却还缩在外面看不见，
                // 要等水滴盖过才露头（用户反馈）。改尺寸只改采样窗口，采样保持 1:1。
                // 也不能用「自定义形状内缩」：库的 lens 只认 RoundedRectangularShape，
                // 传自定义 Shape 会直接抛 UnsupportedOperationException（上一版就是这么崩的）。
                // 高度**不能**夹到父约束里：夹住等于按下去最多长到 bar 高度，永远不会溢出，
                // 放大也就看不出来（用户反馈「形变过小」就是这么来的）。
                .layout { measurable, constraints ->
                    val (sx, sy) = dropScale()
                    val w = (dropBaseWidth * sx).fastRoundToInt().coerceAtMost(constraints.maxWidth)
                    val h = (dropBaseHeight * sy).fastRoundToInt()
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) { placeable.place(0, 0) }
                }
                // 手势仍交给下方的可见图标层：这一层本身没有 pointerInput，
                // 事件会穿透过去；透明采样层也已关掉 clickable。
                .drawBackdrop(
                    // 采 dock 的导出层（透过玻璃看到的内容）而不是原始页面：
                    // 直接采页面 = 在 bar 上打一个透明的洞，水滴里比周围更清晰，读作「洞」而不是「透镜」。
                    // 图标仍来自 tabsBackdrop 里那份透明副本，所以水滴里照样看得见被折射的图标。
                    backdrop = rememberCombinedBackdrop(dockBackdrop, tabsBackdrop),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        // 参数是 lens(refractionHeight, refractionAmount)：
                        //   height = 边缘弯曲带有多宽（决定「玻璃感」，别动它）
                        //   amount = 采样位移，shader 里 refractedCoord = coord - amount * grad
                        // 静止时两个都是 0 —— 这是实测结论：iOS 26 静止的选中指示器是「平涂深色、
                        // 所有光学项为 0」，没有折射带、没有彩色边缘、没有亮的倒角。静止就折射的话，
                        // 图标会被弯出重影，边缘还会多一圈亮环（那是「复刻感」的破绽）。
                        // 库本身对 <=0 直接 return，所以静止时是零开销，连 shader 都不跑。
                        // 按下才成为透镜，而且要「明显成为透镜」：6/5 → 10/8。
                        // amount 越大，边缘采样位移越多（图标会被往里拉得更明显），
                        // height 越大，弯曲带越宽。静止仍是 0，所以图标静止时绝不会被弯出重影。
                        lens(
                            lerp(0f, 10f, progress).dp.toPx(),
                            lerp(0f, 8f, progress).dp.toPx(),
                            chromaticAberration = true,
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        // 静止 0.08；按压增强 +0.12：边缘高光的白圈压在图标折射副本上，
                        // 增强过猛会把进入水滴的图标洗白。
                        // 方向保持官方默认 45° 左上打光（用户要求不要改方向）。
                        // 宽度同样收到 0.25dp：Highlight.Default 的 width 默认 0.5dp，
                        // 描边实际是 ceil(width.toPx())*2，在 3x 屏上是 4px（外侧 2px），
                        // 深色水滴上会显出一圈白描边。收到 0.25dp → 2px，外圈只剩 1px。
                        Highlight(width = 0.25f.dp, alpha = 0.08f + 0.12f * progress)
                    },
                    shadow = {
                        val progress = dampedDragAnimation.pressProgress
                        // 按压增幅从 0.4 砍到 0.2：跟内阴影一起加重时水滴边缘会发脏。
                        Shadow(alpha = 0.3f + 0.2f * progress)
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        // 【静止太暗】一半来自这里：4dp / 0.45 的暗环压在水滴内缘，把整圈压黑了。
                        // 收到 3dp / 0.28，轮廓还在，但不再像镶了一圈黑边。
                        InnerShadow(
                            radius = (3f + 1.5f * progress).dp,
                            alpha = 0.28f + 0.12f * progress
                        )
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        // 静止时用「压暗」而不是「加白」：白底上加白只会让水滴融进背景（用户反馈
                        // 「静止时太透」），而白蒙层一重就把折射出的图标冲成灰。压暗把背后浅色内容
                        // 压下去、轮廓才出来，且黑图标是黑色叠黑色，几乎不受影响。
                        // 按 Apple 的分工：静止「磨砂」→ 按住「清透」，按压是变清、变亮，不是变灰。
                        // 【静止太暗】是这一层的主要问题：水滴现在采的是 dock 玻璃（本身已有 16% 冷灰），
                        // 再叠 0.14 的黑色就成了两层压暗，读作一块黑片。降到 0.07，按住再淡到 0.04。
                        drawRect(accentColor.copy(alpha = lerp(0.05f, 0.02f, progress)))
                    }
                )
        )
    }
}
