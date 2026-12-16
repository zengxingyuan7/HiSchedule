package com.hischedule.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.GlassSheetFill
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.OnAccent
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.RoundedRectangle
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first

/** 一屏正好排几周：按视口宽度等分，卡片有多宽就用多宽，不再固定五周。 */
private const val WeeksPerWeekRow = 6

/** 周号与下一周之间的缝。 */
private val WeekRailGap = 4.dp

/** 选中周的实心圆直径：36dp 装得下两位数字，又不会显得太空。 */
private val WeekRailCircle = 36.dp

/** 单周的点击区高度：圆（36）+ 缝（2）+ 本周圆点（4）上下各留 3dp，保证 48dp 触控高度。 */
private val WeekRailItemHeight = 48.dp

/** 当前周在周号下方的小圆点直径：只当「本周」标记，不再写一行日期。 */
private val WeekRailDot = 4.dp

/** 头行高度：无论右侧有没有「回到本周」，卡片高度都保持一致。 */
private val WeekRailHeaderHeight = 32.dp

/** 周次带左右边缘的渐隐宽度：手动横滑时内容滚到边不留硬切口。 */
private val WeekRailEdgeFade = 20.dp

/** 卡片离屏左右的距离（与设置页卡片同档）。 */
private val RibbonHorizontalInset = AppSpacing.Lg

/** 卡片内左右缩进：头行日期区间与下面时间轴首项的左缘对齐。 */
private val RibbonInnerInset = AppSpacing.Lg

/** 玻璃浮卡圆角：比设置卡（20dp）大一档，和弹出菜单（22dp）同一类浮层。 */
private val RibbonCardShape = RoundedRectangle(24.dp)

/**
 * 进场展开的缩放原点：钉在顶栏「第 X 周」标题处（卡片左缘 16dp、标题中心约在卡片
 * 宽度 16% 的位置），看起来就是「从标题处弹开」。比例固定，不随周数字数抖动。
 */
private val RibbonGrowOrigin = TransformOrigin(pivotFractionX = 0.16f, pivotFractionY = 0f)

/**
 * 展开弹簧：与 [AnimatedPopupMenu] 同一档（刚度 480 / 横向阻尼略低于纵向）。
 * 横向落定前过冲约 5%、纵向约 2%，弹开时像被轻轻捏了一下再松手；
 * 淡入走 130ms 单独 tween，先看清再落定。
 */
private val RibbonGrowX = spring<Float>(dampingRatio = 0.68f, stiffness = 480f)
private val RibbonGrowY = spring<Float>(dampingRatio = 0.76f, stiffness = 480f)
private const val RibbonFadeInMs = 130
private const val RibbonFadeOutMs = 100

/**
 * 浮卡投影：与 [AnimatedPopupMenu] 同一档（24dp 半径 / 4dp 下移 / 黑 12%）。
 * 阴影由玻璃库在离屏层里按圆角轮廓绘制，阴影跟着卡片一起位移，不会被矩形裁成方角。
 */
private val RibbonShadowRadius = 24.dp
private val RibbonShadowOffset = 4.dp
private const val RibbonShadowAlpha = 0.12f

/** 采样背景的模糊半径：与 `GlassSheet` / `AppDialog` 同一档（16dp）。 */
private val RibbonBlur = 16.dp

/** 液态玻璃折射：与 `AnimatedPopupMenu` 同一档（厚度 24dp / 高度 48dp）。 */
private val RibbonLens = 24.dp
private val RibbonLensDepth = 48.dp

/**
 * 周次选择：贴在顶栏下方展开的**液态玻璃**浮卡，横向时间轴。
 *
 * 为什么不是底部大面板：半屏面板加蒙层把课表整块盖住，选周时看不到目标周。
 * 现在这张卡：
 * - 不遮住整屏：只占顶栏下一小条，课表始终留在眼前；
 * - 材质走 `drawBackdrop`（真实 backdrop + vibrancy + blur + lens + 库高光/投影），
 *   与弹出菜单、底部玻璃面板同源；没有采样源（首帧 / 预览）时退化成只有高光与投影的半透明白；
 * - 一屏按视口宽度等分排 [WeeksPerWeekRow] 周，铺满整张卡；首尾周贴着视口两端，
 *   不会滑到中间去；还有内容的边缘一侧贴边 20dp 渐隐，提示「还能滑」；
 * - 每项只显示周号，不再逐周标日期；选中周是唯一的 `Accent` 实心圆；当前周在周号下方
 *   标一颗 `Accent` 圆点（当前周被选中时不重复）；头行只给选中周的日期区间（`M.d – M.d`），
 *   正在本周时前面加「本周 ·」；不在本周时头行右侧给「回到本周」；点周立即翻周并收起，
 *   点卡片外 / 再点标题 / 返回键收起（由调用方接 [onDismiss] 与 BackHandler）。
 *
 * 展开 / 收起与弹出菜单同一套：从标题处一个点缩放弹开（X / Y 两条弹簧，落定前轻微过冲）
 * + 淡入；收起反向缩回标题处。缩放 / 透明度在绘制阶段读，不触发重组。
 *
 * 选中周以函数传入：翻周时 `pagerState.currentPage` 每跨过半页就变一次，在 WeekScreen
 * 顶层读它会把整页（含 Pager 与网格）重新组合；放进本组件内部读，只有这张浮卡自己重组。
 *
 * @param visible 是否展开；true/false 都播缩放 + 淡入淡出（同弹出菜单）。
 * @param totalWeeks 这张课表的总周数。
 * @param selectedWeek 当前正在看的周次（从 1 开始），只在浮卡内部读取。
 * @param currentWeek 今天所在的教学周；开学日未知或已超出学期范围时为 null。
 * @param weekOneMonday 第 1 周的周一，所有日期以它为锚点。
 * @param onPick 选中某一周（包含「回到本周」）。
 * @param onDismiss 点卡片外或按返回键收起。
 * @param backdrop 玻璃采样源（本周页的课表录制层）；null 时用空采样，只有高光与投影。
 * @param modifier 由调用方定位（顶栏下方、状态栏内缩由调用方给）。
 */
@Composable
fun WeekRibbonPicker(
    visible: Boolean,
    totalWeeks: Int,
    selectedWeek: () -> Int,
    currentWeek: Int?,
    weekOneMonday: LocalDate,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    val weekDates = remember(totalWeeks, weekOneMonday) {
        (1..totalWeeks).map { week -> week to weekOneMonday.plusWeeks((week - 1).toLong()) }
    }
    // 卡片自己管挂载与缩放动画（同 AnimatedPopupMenu）：不用 AnimatedVisibility 包卡片，
    // 它的 expandVertically 是硬裁剪展开，和「从触发点弹开」的弹窗不是一回事。
    var mounted by remember { mutableStateOf(visible) }
    val growX = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = RibbonGrowX,
        label = "ribbonGrowX",
    )
    val growY = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = RibbonGrowY,
        label = "ribbonGrowY",
    )
    val fade = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(if (visible) RibbonFadeInMs else RibbonFadeOutMs),
        label = "ribbonFade",
    )
    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
        } else if (mounted) {
            // 等缩到 1% 以下、肉眼不可见再卸载，避免动画没收完就硬生生消失。
            snapshotFlow { growX.value }.first { it <= 0.01f }
            mounted = false
        }
    }
    Box(modifier) {
        // 透明点击层：只负责收起和挡住底下的滚动，不压暗屏幕（课表要一直看得见）。
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(AppMotion.Fade)),
            exit = fadeOut(tween(AppMotion.SheetOut)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            )
        }
        if (mounted) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // 与弹出菜单同款：从标题处一个点缩放弹开 + 淡入。缩放/透明度在绘制期读，
                    // 不触发重组；下限夹 0.02 避免弹簧过冲穿到负值把卡片翻面。
                    .graphicsLayer {
                        scaleX = growX.value.coerceAtLeast(0.02f)
                        scaleY = growY.value.coerceAtLeast(0.02f)
                        alpha = fade.value
                        transformOrigin = RibbonGrowOrigin
                    },
            ) {
                WeekRibbonCard(
                    weeks = weekDates,
                    selectedWeek = selectedWeek(),
                    currentWeek = currentWeek,
                    onPick = onPick,
                    backdrop = backdrop,
                )
            }
        }
    }
}

@Composable
private fun WeekRibbonCard(
    weeks: List<Pair<Int, LocalDate>>,
    selectedWeek: Int,
    currentWeek: Int?,
    onPick: (Int) -> Unit,
    backdrop: Backdrop?,
) {
    val selectedMonday = remember(weeks, selectedWeek) {
        weeks.firstOrNull { it.first == selectedWeek }?.second ?: weeks.firstOrNull()?.second
    }
    val rangeText = remember(selectedMonday) {
        if (selectedMonday == null) {
            ""
        } else {
            val sunday = selectedMonday.plusDays(6)
            "${selectedMonday.monthValue}.${selectedMonday.dayOfMonth} – " +
                "${sunday.monthValue}.${sunday.dayOfMonth}"
        }
    }
    // 表面色必须在绘制期读（GlassDock / GlassSheetCard 同款）：否则切深浅色时卡片停在旧色。
    val fill = rememberUpdatedState(GlassSheetFill)
    // 阴影 lambda 用 remember 钉住引用：equals 比的是 lambda 身份，每帧新建会反复重录阴影。
    val shadow: () -> Shadow = remember {
        {
            Shadow(
                radius = RibbonShadowRadius,
                offset = DpOffset(0.dp, RibbonShadowOffset),
                color = Color.Black.copy(alpha = RibbonShadowAlpha),
            )
        }
    }
    val fallbackBackdrop = remember { emptyBackdrop() }
    val samplingBackdrop = backdrop ?: fallbackBackdrop

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = RibbonHorizontalInset)
            .drawBackdrop(
                backdrop = samplingBackdrop,
                shape = { RibbonCardShape },
                shadow = shadow,
                highlight = { Highlight.Plain },
                effects = {
                    vibrancy()
                    blur(RibbonBlur.toPx())
                    lens(RibbonLens.toPx(), RibbonLensDepth.toPx(), depthEffect = true)
                },
                onDrawSurface = { drawRect(fill.value) },
            )
            // 吞掉落在卡片空白处的点击，避免穿透到背后那层透明点击层而把面板关掉。
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(
            modifier = Modifier.padding(top = AppSpacing.Md, bottom = AppSpacing.Sm),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WeekRailHeaderHeight)
                    .padding(start = RibbonInnerInset, end = AppSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (currentWeek != null && currentWeek == selectedWeek) {
                        "本周 · $rangeText"
                    } else {
                        rangeText
                    },
                    fontSize = AppType.BodySmall,
                    lineHeight = 18.sp,
                    color = TextSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                when {
                    // 正在看本周时下面那颗周已经写了「本周」，右上角不再重复一遍。
                    currentWeek == null || currentWeek == selectedWeek -> Unit
                    else -> Box(
                        modifier = Modifier
                            .clip(AppRadius.Capsule)
                            .clickable(
                                interactionSource = null,
                                indication = pressHighlight(InteractionPale),
                                role = Role.Button,
                                onClick = { onPick(currentWeek) },
                            )
                            .padding(horizontal = AppSpacing.Md, vertical = AppSpacing.Sm),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "回到本周",
                            fontSize = AppType.Footnote,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = Accent,
                        )
                    }
                }
            }
            Spacer(Modifier.height(AppSpacing.Xs))
            WeekRibbonRail(
                weeks = weeks,
                selectedWeek = selectedWeek,
                currentWeek = currentWeek,
                onPick = onPick,
            )
        }
    }
}

@Composable
private fun WeekRibbonRail(
    weeks: List<Pair<Int, LocalDate>>,
    selectedWeek: Int,
    currentWeek: Int?,
    onPick: (Int) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = RibbonInnerInset),
    ) {
        // 一屏正好排 [WeeksPerWeekRow] 周：每项等分视口宽度，铺满整条卡，能看多少看多少。
        val itemWidth = (maxWidth - WeekRailGap * (WeeksPerWeekRow - 1)) / WeeksPerWeekRow
        val density = LocalDensity.current
        val stepPx = with(density) { (itemWidth + WeekRailGap).roundToPx() }
        val itemPx = with(density) { itemWidth.toPx() }
        val viewportPx = constraints.maxWidth.toFloat()
        val edgePx = with(density) { WeekRailEdgeFade.toPx() }
        val scrollState = rememberScrollState()
        // DstIn 只看 alpha，颜色取任意不透明前景色即可（不引入新的 Color.Black 字面量）。
        val maskColor = TextPrimary
        // 首尾贴边：只有「那一侧还有内容」时才渐隐，滚到最左 / 最右时那一端的周完整显示。
        val atStart = remember(scrollState) { derivedStateOf { scrollState.value <= 0 } }
        val atEnd = remember(scrollState) {
            derivedStateOf { scrollState.value >= scrollState.maxValue }
        }
        val leftFade = animateFloatAsState(
            targetValue = if (atStart.value) 0f else 1f,
            animationSpec = tween(160),
            label = "ribbonLeftFade",
        )
        val rightFade = animateFloatAsState(
            targetValue = if (atEnd.value) 0f else 1f,
            animationSpec = tween(160),
            label = "ribbonRightFade",
        )

        // 打开时把正在看的那一周滚到视口中央；首末周滚不动，自然停在两端（不再留大片空白居中）。
        // 先等布局把 maxValue 量出来：ScrollState 初值是 Int.MAX_VALUE，没量完就滚会被夹住。
        LaunchedEffect(selectedWeek, stepPx, viewportPx) {
            snapshotFlow { scrollState.maxValue }
                .filter { it != Int.MAX_VALUE }
                .first()
            val center = (selectedWeek - 1) * stepPx + itemPx / 2f
            val target = (center - viewportPx / 2f).coerceIn(0f, scrollState.maxValue.toFloat())
            scrollState.scrollTo(target.roundToInt())
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 边缘渐隐用 DstIn 擦掉视口两端的像素；只作用于这一条，单独离屏合成。
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val width = size.width
                    if (width <= 0f || edgePx <= 0f) return@drawWithContent
                    val fade = edgePx.coerceAtMost(width / 2f)
                    // DstIn：alpha 0 擦掉、1 保留。leftFade / rightFade 为 1 表示「这一侧还有
                    // 内容，要渐隐」，所以端点写 1 - fade；到边时为 0，端头那一周完整显示。
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to maskColor.copy(alpha = 1f - leftFade.value),
                            fade / width to maskColor,
                            (1f - fade / width) to maskColor,
                            1f to maskColor.copy(alpha = 1f - rightFade.value),
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            Row(
                modifier = Modifier.horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(WeekRailGap),
                verticalAlignment = Alignment.Top,
            ) {
                weeks.forEach { (week, monday) ->
                    WeekRibbonItem(
                        week = week,
                        monday = monday,
                        width = itemWidth,
                        isSelected = week == selectedWeek,
                        isCurrent = week == currentWeek,
                        onClick = { onPick(week) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekRibbonItem(
    week: Int,
    monday: LocalDate,
    width: Dp,
    isSelected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val description = buildString {
        append("第")
        append(week)
        append("周，")
        append(monday.monthValue)
        append("月")
        append(monday.dayOfMonth)
        append("日")
        if (isCurrent) append("，本周")
        if (isSelected) append("，当前查看")
    }
    Column(
        modifier = Modifier
            .width(width)
            .height(WeekRailItemHeight)
            .clip(RoundedCornerShape(AppRadius.Chip))
            .clickable(
                interactionSource = null,
                indication = pressHighlight(InteractionPale),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(WeekRailCircle)
                .clip(CircleShape)
                .background(if (isSelected) Accent else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = week.toString(),
                fontSize = AppType.Title,
                lineHeight = 22.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isSelected) OnAccent else TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(2.dp))
        // 当前周只标一颗圆点；被选中时实心圆已经说明了，不重复画点。
        Box(
            modifier = Modifier
                .size(WeekRailDot)
                .clip(CircleShape)
                .background(if (isCurrent && !isSelected) Accent else Color.Transparent),
        )
    }
}
