package com.hischedule.app.ui.components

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.scaledByFontScale
import com.hischedule.app.ui.theme.AppBackground
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 二级页的统一骨架：固定顶栏 + 一整块可滚动内容。
 *
 * 内容不是「关在顶栏下面的盒子里」，而是从屏幕最顶端开始铺，静止时用一段等高的
 * 空白把它推到顶栏下方。这样往上拖时内容会一直滑进状态栏，顶栏那一行下面露出
 * 的是**真实的内容**，再由 [ScrollEdgeBlur] 在顶栏高度范围内糊掉——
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
 *        糊开（[ScrollEdgeBlur]：API 33+ 单通道可变半径，低版本退回单层均匀模糊 + 蒙版）。
 *        整条效果带**只覆盖顶栏区域（到按钮下沿为止）**：带内上段满强度、往下半径与
 *        底色淡出同步收 0，出带即完全清晰——不往下方正文拖尾（2026-12-27 修正：
 *        此前拖 28dp 尾巴会把正文第一行拦腰切糊，边缘显得生硬）；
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

    // 效果带就在顶栏区域内：从屏幕顶端到顶栏按钮下沿为止（不往正文区拖尾）。
    // 顶栏按钮（返回圆钮 / 右侧动作胶囊）在标题行里垂直居中，下沿 = (行高 + 按钮高) / 2；
    // 悬浮顶栏槽（topBarHeight = 0.dp，如「我的」的「更多」圆钮）固定 64dp 高，同样按此推导。
    // 带内前 [ScrollEdgeHoldFraction] 保持满半径 / 峰值，之后半径和底色淡出同步收到 0。
    val topButtonRowHeight = when {
        topBar == null -> 0.dp
        resolvedTopBarHeight == 0.dp -> FloatingTopBarRow
        else -> resolvedTopBarHeight
    }
    val fullBlurHeight = statusBarHeight +
        if (topBar == null) 0.dp else (topButtonRowHeight + PillStyle.Height) / 2
    val blurBandHeight = fullBlurHeight

    // 录制层里必须垫一层不透明底色：页面底色是 AppRoot / SubPage 画的，不在录制范围里，
    // 只录内容的话糊出来是一层「透明底的虚影」，叠在清晰原文上几乎看不出来。
    // 垫的就是页面底色本身（AppBackground 纯色），和 AppRoot / SubPage 同源，
    // 滚动时模糊带里的底色才和静止时严丝合缝（不再铺环境柔光）。
    val pageBackground = AppBackground
    val topBlurBackdrop = rememberLayerBackdrop {
        drawRect(pageBackground)
        drawContent()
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
        // 模糊带按滚动状态显隐（回顶后等惯性停稳再收）；与录制层是否挂着无关。
        if (topBlur) {
            ScrollEdgeBlur(
                backdrop = topBlurBackdrop,
                scrollState = scrollState,
                // 顶端 32% 保持满强度，余下 68% 里半径 smoothstep 收到 0，同时底色淡出收 0：
                // 过渡整段都在顶栏区域内，出带就是清晰原文，没有「糊带尾巴」切过正文行。
                solidHeight = blurBandHeight * ScrollEdgeHoldFraction,
                totalHeight = blurBandHeight,
                tintHeight = blurBandHeight,
                hideDelayMillis = 220,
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
 * 效果带内顶端保持满半径 / 底色峰值的比例（与淡出的 hold 段对齐）；余下部分同步收到 0。
 * 过渡段约 58dp：够长，半径沿 y 缓降，不会像短尾巴那样在正文行里切出一条分界。
 */
private const val ScrollEdgeHoldFraction = 0.32f

/** 无标题栏、只有悬浮圆钮的顶栏槽高度（如「我的」右上角「更多」圆钮，与课表页「+」同源）。 */
private val FloatingTopBarRow = 64.dp
