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
import androidx.compose.foundation.layout.widthIn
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
import com.hischedule.app.ui.design.AppLayout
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
 * @param topBlur 顶栏模糊带开关：默认 true，滚起来时把滑到状态栏 / 顶栏下的内容糊开；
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

    // 模糊带 = 顶栏 + 下方 [PageBlurTail]。和课表页同一个口径：
    // 给得够长，模糊→清晰那段才有足够的斜率，下沿不会出现一条「糊到这里为止」的刀切线。
    val blurBandHeight = contentTop + PageBlurTail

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
                // 宽屏单栏收口（M4-b）：内容列最宽 [AppLayout.ContentMaxWidth]（600dp）居中，
                // 横屏 / 平板上正文不再一行拉满整屏。竖屏手机（< 600dp）widthIn 不生效，
                // 行为与改动前逐像素一致；垂直滚动仍在外面这层 Column 上，录制范围不变。
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = AppLayout.ContentMaxWidth)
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
        // 顶栏 / 底栏与正文同一版心（M4-b）：左右边缘对齐，宽屏下不会出现「按钮贴屏幕边、
        // 正文居中」的错位。外层 Box 仍通栏，顶栏自己的 statusBarsPadding 照常生效。
        val glassSource = if (backdropMounted) topBlurBackdrop else null
        if (topBar != null) {
            CompositionLocalProvider(LocalGlassSamplingBackdrop provides glassSource) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = AppLayout.ContentMaxWidth)
                            .fillMaxWidth(),
                    ) { topBar() }
                }
            }
        }
        if (bottomBar != null) {
            CompositionLocalProvider(LocalGlassSamplingBackdrop provides glassSource) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = AppLayout.ContentMaxWidth)
                            .fillMaxWidth(),
                    ) { bottomBar() }
                }
            }
        }
    }
}

/**
 * 模糊带在顶栏（状态栏 + 标题行）下面继续淡出的一小段，单位与课表页的
 * `TopScrimTail` 同值：两页的模糊范围读起来才是一个规格。
 */
private val PageBlurTail = 64.dp

/** 模糊半径：把背后的字迹化开即可，别糊成一片色斑（与课表页同一取值）。 */
private val PageBlurRadius = 9.dp

/**
 * 模糊带的渐隐蒙版：前 45% 全糊（正好盖住整个标题行），之后按 smoothstep 收到 0。
 *
 * 末端取 smoothstep 而不是直线：直线收尾会留下一个「斜率突然变平」的拐角，
 * 那一下就是模糊区和清晰区之间能看见的那道边。
 */
private val PageBlurMaskStops: Array<Pair<Float, Color>> = run {
    val steps = 24
    Array(steps + 1) { i ->
        val t = i / steps.toFloat()
        val v = if (t <= 0.45f) {
            1f
        } else {
            val u = (t - 0.45f) / 0.55f
            1f - u * u * (3f - 2f * u)
        }
        t to Color.Black.copy(alpha = v)
    }
}

/**
 * 顶部模糊带：把滑进顶栏 / 状态栏的那一段内容糊掉，但不压暗。
 *
 * 与课表页的 `TopBlurStrip` 的唯一区别是「没有灰幕」：页面底色浅、卡片是白的，
 * 压一层灰只会让整条顶栏发脏，所以这里只糊不暗，顶栏文字保持原色、不做反白。
 *
 * 采样源是本页内容的 [LayerBackdrop]（见 [ScrollPage]），模糊带画在那层外面，
 * 所以不会采到自己。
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
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                this.alpha = alpha
                // DstIn 蒙版只该吃掉这一条自己的像素，所以要单独离屏合成一层。
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = { blur(PageBlurRadius.toPx()) },
                // 不要高光 / 投影：这一条只是把下面的内容糊开，不该看起来像一块玻璃。
                highlight = null,
                shadow = null,
            )
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(*PageBlurMaskStops),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}
