package com.hischedule.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.scaledByFontScale
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.hischedule.app.ui.theme.AppBackground
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * 二级页的统一骨架：固定顶栏 + 一整块可滚动内容。
 *
 * 内容不是「关在顶栏下面的盒子里」，而是从屏幕最顶端开始铺，静止时用一段等高的
 * 空白把它推到顶栏下方。这样往上拖时内容会一直滑进状态栏，顶栏那一行下面露出
 * 的是**真实的内容**，再由 [PageTopBlur] 在顶栏高度范围内糊掉——
 * 也就是课表页那套「模糊透视」，只是这里没有灰幕、顶栏文字也不反白。
 *
 * 为什么模糊条必须画在录制层外面：`LayerBackdrop` 只能采样同一 Window 里的
 * `GraphicsLayer`，模糊条自己也在录制范围里的话就会采到自己（见 GlassSheet.kt
 * 里那次 native 崩溃）。所以结构固定为：录制层（内容）→ 模糊条 → 顶栏 → 底栏。
 *
 * 定这个组件的目的就是「以后新增页面不用再单独实现一遍」：新页只要把内容塞进
 * [content]，滚动、模糊、顶栏固定、状态栏透视全都自动具备。
 *
 * @param topBar 固定不动的顶栏，通常直接传 [PageTopBar]。传 null 表示这页没有顶栏
 *        （如「我的」），内容仍会滚进状态栏、仍会出现模糊带。
 * @param topBarHeight 顶栏自身高度（不含状态栏），用来把内容的静止位置推到它下方。
 *        顶栏换高度时这里要跟着改，否则静止时第一行会压在标题上。
 * @param contentPadding 内容的内边距，等价于 LazyColumn 的 contentPadding。
 *        底栏是浮层，内容底部留白要自己把底栏高度算进去。
 * @param spacing 相邻两块内容之间的固定间距，等价于 `Arrangement.spacedBy`。
 * @param bottomBar 钉在屏幕底部的行动区（如 [GlassDockSlot] 包一颗 [GlassDock]），浮在内容之上。
 * @param topBlur 顶栏模糊带开关：默认 true，滚起来时把滑到状态栏 / 顶栏按钮下的内容
 *        由下往上逐级加重模糊，并越往上越向页面底色淡出，到按钮下沿以下 [PageBlurTail] 收干净；
 *        传 false 表示这页只要自然上翻、不要顶部模糊。
 * @param scrollState 这一页的滚动状态。默认在内部新建，只有「顶栏要读滚动位置」的页面
 *        才需要从外面传进来（例如顶栏要跟着滚动位置变色，见 [PageTopScrim]）。
 */
@Composable
fun ScrollPage(
    modifier: Modifier = Modifier,
    topBar: (@Composable () -> Unit)? = null,
    // 默认跟随 PageTopBar 的基准高度并按系统字号放大；传 0.dp 表示无标题栏页面。
    topBarHeight: Dp? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    spacing: Dp = 0.dp,
    bottomBar: (@Composable () -> Unit)? = null,
    topBlur: Boolean = true,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    // 顶栏自己带 statusBarsPadding（见 PageTopBar），所以这里只补状态栏这一截，
    // 就能算出「内容静止时应该从哪开始」。
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val resolvedTopBarHeight = topBarHeight ?: PageTopBarBaseHeight.scaledByFontScale()
    val contentTop = statusBarHeight + if (topBar == null) 0.dp else resolvedTopBarHeight

    // 模糊带到顶栏按钮下沿为止，再留一小段 [PageBlurTail] 渐隐收边（不往内容区糊 64dp）。
    // 顶栏按钮（返回圆钮 / 右侧动作胶囊）在标题行里垂直居中，下沿 = (行高 + 按钮高) / 2；
    // 悬浮顶栏槽（topBarHeight = 0.dp，如「我的」的「更多」圆钮）固定 64dp 高，同样按此推导。
    val topButtonRowHeight = when {
        topBar == null -> 0.dp
        resolvedTopBarHeight == 0.dp -> FloatingTopBarRow
        else -> resolvedTopBarHeight
    }
    val fullBlurHeight = statusBarHeight +
        if (topBar == null) 0.dp else (topButtonRowHeight + PillStyle.Height) / 2
    val blurBandHeight = fullBlurHeight + PageBlurTail

    // 录制层里必须垫一层不透明底色：页面底色是 AppRoot / SubPage 画的，不在录制范围里，
    // 只录内容的话糊出来是一层「透明底的虚影」，叠在清晰原文上几乎看不出来。
    // 垫的就是页面底色本身（AppBackground 纯色），和 AppRoot / SubPage 同源，
    // 滚动时模糊带里的底色才和静止时严丝合缝（不再铺环境柔光）。
    val pageBackground = AppBackground
    val topBlurBackdrop = rememberLayerBackdrop {
        drawRect(pageBackground)
        drawContent()
    }
    // 顶部模糊带是否出现：滚离顶部立刻出，回顶后延迟 220ms 再收——等模糊带 140ms 的淡出走完。
    // 它现在**只管模糊带的显隐**，不再顺带决定录制层挂不挂（见下面的 [backdropMounted]）。
    var topBlurVisible by remember { mutableStateOf(false) }
    LaunchedEffect(scrollState, topBlur) {
        if (!topBlur) {
            topBlurVisible = false
            return@LaunchedEffect
        }
        snapshotFlow { scrollState.value > 0 }
            .collectLatest { scrolled ->
                if (scrolled) {
                    topBlurVisible = true
                } else {
                    delay(220)
                    topBlurVisible = false
                }
            }
    }

    // 录制层（= 玻璃按钮的采样源）和上面的模糊带分开管：只要这页有玻璃控件
    // （顶栏圆钮 / 动作胶囊 / 贴底胶囊），录制层就一直挂着。
    //
    // 原来它跟着「有没有滚动」走，滚动时挂、回顶 220ms 后摘。对顶部模糊带没问题，
    // 但对玻璃按钮是错的：摘掉之后采样源变 null，按钮立刻从「0.45 薄白 + 8dp 真模糊」
    // 掉回「0.72 厚白 + 空采样」，两个状态是两套材质，回顶时会看到一次材质硬切
    // （2026-12-18 用户反馈：课程详情页的「删除课程」拉到顶部变透、下拉时是模糊的）。
    //
    // 代价可控：静止时内容不变，LayerBackdrop 只留一份缓存帧，不会逐帧重录。
    val backdropMounted = topBar != null || bottomBar != null

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    // 页面有玻璃控件就常挂：玻璃按钮的材质不能随滚动状态换档。
                    if (backdropMounted) Modifier.layerBackdrop(topBlurBackdrop) else Modifier,
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
            ) {
                // 静止时内容从顶栏下方开始；往上拖时这一段空白先滚走，
                // 之后内容就一路滑进标题行和状态栏。
                Spacer(Modifier.height(contentTop))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(contentPadding),
                    verticalArrangement = if (spacing > 0.dp) {
                        Arrangement.spacedBy(spacing)
                    } else {
                        Arrangement.Top
                    },
                ) {
                    content()
                }
            }
        }

        // 先糊、再画顶栏：顶栏文字和按钮必须压在模糊带上面，才始终是清楚的。
        // 模糊带仍只跟着滚动状态出现（[topBlurVisible]），和录制层是否挂着无关。
        if (topBlurVisible) {
            PageTopBlur(
                backdrop = topBlurBackdrop,
                scrollState = scrollState,
                height = blurBandHeight,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        // 顶栏 / 底栏里的玻璃按钮真采样「滚动区」这一层：它们在录制层外面（是兄弟节点），
        // 采自己不会形成自引用。只要录制层挂着就一直下发——
        // 别再跟着滚动状态开关，否则回顶那一刻按钮的材质会换档（见 [backdropMounted]）。
        val glassSource = if (backdropMounted) topBlurBackdrop else null
        if (topBar != null) {
            CompositionLocalProvider(LocalGlassSamplingBackdrop provides glassSource) {
                Box(modifier = Modifier.align(Alignment.TopCenter)) { topBar() }
            }
        }
        if (bottomBar != null) {
            CompositionLocalProvider(LocalGlassSamplingBackdrop provides glassSource) {
                Box(modifier = Modifier.align(Alignment.BottomCenter)) { bottomBar() }
            }
        }
    }
}

/**
 * 模糊带越过顶栏按钮下沿后继续往下收的尾巴：模糊带的下沿 = 顶栏按钮下沿 + 这段高度。
 * 已带渐进模糊与底色淡出，尾巴里只剩最轻的一两档在平滑收 0（看得到柔和的边界，不是硬切），
 * 所以比最初没有渐进过渡时给得宽一些；课表页的模糊范围保持不变（见 `WeekScreen.TopBlurStrip`）。
 */
private val PageBlurTail = 28.dp

/** 无标题栏、只有悬浮圆钮的顶栏槽高度（如「我的」右上角「更多」圆钮，与课表页「+」同源）。 */
private val FloatingTopBarRow = 64.dp

/**
 * 分级模糊半径：从屏幕最顶端到按钮下沿，由强到弱排五档。
 *
 * 顶端把字化成雾，往下逐档收轻，最后在尾巴里收到清晰——单一半径画满整条带会「一刀糊、
 * 一刀清」，这里靠多档交叉淡出做连续过渡，曲线才像异步衰减而不是台阶。
 */
private val PageBlurRadii = listOf(18.dp, 11.dp, 6.5.dp, 3.5.dp, 1.5.dp)

/** 最顶端保持最强模糊、也是底色淡出最实的比例（大致是状态栏那一段）；往下才开始逐级过渡。 */
private const val PageBlurHoldFraction = 0.22f

/** 顶部向页面底色淡出的峰值不透明度：到屏幕最顶端正文几乎完全隐没，只剩页面底色。 */
private const val PageBlurFadePeak = 0.94f

/**
 * 每一档模糊层的上下蒙版：从 [start] 开始按 smoothstep 淡出到 [end]，两层首尾相接。
 *
 * 上层（更强模糊）先画在上面、在 [start, end] 里渐隐，露出下面一档半径的模糊图；
 * 相邻蒙版无缝衔接，总不透明度恒为 1，所以不会漏出未糊的清晰原图，也看不到分档台阶。
 * 两端取 smoothstep（斜率 0）：不会在过渡带上下沿留下斜率突变的那道横线。
 */
private fun blurLayerMaskStops(start: Float, end: Float): Array<Pair<Float, Color>> {
    val steps = 12
    return buildList {
        if (start > 0f) add(0f to Color.Black)
        for (i in 0..steps) {
            val u = i / steps.toFloat()
            val fade = 1f - u * u * (3f - 2f * u)
            add(start + (end - start) * u to Color.Black.copy(alpha = fade))
        }
        if (end < 1f) add(1f to Color.Transparent)
    }.toTypedArray()
}

/** 与 [PageBlurRadii] 一一对应的五段蒙版（从最上档到最下档）。 */
private val PageBlurLayerMasks: List<Array<Pair<Float, Color>>> = run {
    val count = PageBlurRadii.size
    val span = (1f - PageBlurHoldFraction) / count
    List(count) { index ->
        val start = PageBlurHoldFraction + span * index
        blurLayerMaskStops(start, start + span)
    }
}

/**
 * 顶部向页面底色淡出的渐变：顶端实、向下按 smoothstep 收到 0，和模糊带同高。
 *
 * 光靠模糊，字只是被揉开成深色团，顶栏那一带还是会「脏」；叠一层底色淡出，越往上
 * 正文越淡直至看不见，状态栏和顶栏按钮背后只剩干净的底色。上下两端斜率都是 0，
 * 和下方清晰内容衔接时不会出现一条界线。
 */
private fun blurFadeStops(fadeColor: Color): Array<Pair<Float, Color>> {
    val steps = 24
    return Array(steps + 1) { i ->
        val t = i / steps.toFloat()
        val u = ((t - PageBlurHoldFraction) / (1f - PageBlurHoldFraction)).coerceIn(0f, 1f)
        val alpha = PageBlurFadePeak * (1f - u * u * (3f - 2f * u))
        t to fadeColor.copy(alpha = alpha)
    }
}

/**
 * 顶部模糊带：滑进顶栏按钮及状态栏的内容，越往上越模糊、越往上越淡到只剩页面底色。
 *
 * 与课表页的 `TopBlurStrip` 是两套独立口径：这里范围只到顶栏按钮下沿加一小段收边，
 * 课表页不受影响。页面底色浅、卡片是白的，压灰只会让顶栏发脏，所以用页面底色淡出而不是灰幕；
 * 顶栏文字保持原色。
 *
 * 采样源是本页内容的 [LayerBackdrop]（见 [ScrollPage]），模糊带画在那层外面，不会采到自己。
 *
 * @param height 整条模糊带高度（按钮下沿的全糊区 + [PageBlurTail]）。
 */
@Composable
private fun PageTopBlur(
    backdrop: Backdrop,
    scrollState: ScrollState,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val visible by remember(scrollState) {
        derivedStateOf { scrollState.value > 0 }
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "pageTopBlurAlpha",
    )
    if (alpha <= 0.001f) return
    val fadeColor = AppBackground
    val fadeStops = remember(fadeColor) { blurFadeStops(fadeColor) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { this.alpha = alpha }
            .drawWithContent {
                drawContent()
                // 底色淡出叠在所有模糊层之上：越靠顶端 α 越高，正文最终隐没为纯底色。
                drawRect(brush = Brush.verticalGradient(colorStops = fadeStops))
            },
    ) {
        // 从最弱（最下档）到最强（最上档）依次叠：每层只在自己那一段平滑淡出，
        // 露出下面一档的模糊，合起来就是「越往上越糊」的连续过渡。
        for (index in PageBlurRadii.indices.reversed()) {
            PageBlurLayer(
                backdrop = backdrop,
                radius = PageBlurRadii[index],
                maskStops = PageBlurLayerMasks[index],
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/**
 * 单档模糊层：按 [radius] 糊采样源，再用 [maskStops] 做竖向 `DstIn` 蒙版，
 * 让它在自己的过渡带里把位置让给下面一档。
 */
@Composable
private fun PageBlurLayer(
    backdrop: Backdrop,
    radius: Dp,
    maskStops: Array<Pair<Float, Color>>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .graphicsLayer {
                // DstIn 蒙版只该吃掉这一层自己的像素，所以要单独离屏合成一层。
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = { blur(radius.toPx()) },
                // 不要高光 / 投影：这一条只是把下面的内容糊开，不该看起来像一块玻璃。
                highlight = null,
                shadow = null,
            )
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(colorStops = maskStops),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}
