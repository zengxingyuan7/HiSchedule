package com.hischedule.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.OnAccent
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 玻璃面板里的周次网格：单选「选择周次」与多选「课程周期」共用。
 *
 * 格子是正圆：一周一颗，符合日历的直觉，也和上方那一行文字动作读成一套。
 *
 * **5 列、直径 50dp、间隙 8dp**：圆不再撑满列宽，否则「圆多大」被面板宽度决定——5 列 60dp
 * 像一排扣子，7 列 42dp 又太小。定尺后整块网格居中，左右各留约 29dp。
 *
 * 两种画法（[WeekPickStyle]），按「一次能选几周」分工，不是审美偏好：
 * - [WeekPickStyle.Solid]：单选（选择周次）。全场只有一颗实心圆，面积小、信号最强，
 *   「我现在看的是第几周」必须一眼落到那一颗上。
 * - [WeekPickStyle.Ring]：多选（课程周期）。选中是空心环，不铺色——多选经常一选十几周，
 *   实心圆排成三行就是一堵蓝墙，环只留轮廓，墨水量降下来但「这一周被选」仍然闭合可辨。
 *
 * 三种状态（全 App 只有这里用蓝色，蓝色专指「周次被选中」）：
 * - 已选：实心圆 + 反色数字（Solid）/ 2dp 环 + 同色加粗数字（Ring）
 * - 本周未选：透明底 + 蓝色描边 + 蓝色数字（只提示位置，不表达已选）；Ring 下用 1dp 细环，
 *   和已选的 2dp 靠线宽 + 字重分开，不另借颜色
 * - 本周且已选：Solid 合并成实心圆，描边收进填充里；Ring 取已选的环，不叠加本周
 * - 其余：Solid 是 0.5dp 淡化灰边空心圆（2026-12-19 用户嫌原先 1dp 灰边脏、又嫌纯裸数字
 *   分不清边界，取中间值：线宽减半保住格子边界，墨水降下来）；Ring 仍是发丝灰边空心环
 *
 * 颜色全部走 [animateColorAsState] 过渡：连点勾选时一格格硬跳会显得在闪，
 * 150ms 补间让「点亮」这件事是长出来的。
 *
 * 反馈用按下微缩而不是 Material 涟漪：填充色在蓝 / 透明之间翻转时，
 * 白色涟漪落在刚变蓝的圆上会「闪一下」，微缩则不会留下任何残影。
 *
 * @param style 选中态画法，默认单选用的 [WeekPickStyle.Solid]；多选面板显式传
 *   [WeekPickStyle.Ring]，别的调用点不要跟着改。
 * @param columns 每行格数，默认 5；最后一行不满时用等宽空位补齐，上面几行的列才不会错位。
 * @param currentWeek 本周周次，null 表示还没读出学期，此时不画任何标识。
 * @param weekOneMonday 第 1 周的周一：给了它，单选网格的每格读屏语义会带上 `M月D日`；
 *   多选「课程周期」不关心日期，可不传。
 */
@Composable
fun WeekPickerGrid(
    totalWeeks: Int,
    isSelected: (Int) -> Boolean,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 5,
    currentWeek: Int? = null,
    style: WeekPickStyle = WeekPickStyle.Solid,
    weekOneMonday: LocalDate? = null,
) {
    // 格子是定尺的，不再用 weight 把列宽吃满：撑满列宽时「圆多大」由面板宽度决定，
    // 5 列会到 60dp（像一排扣子），7 列又缩到 42dp（太小）。定尺后直径只跟 [CellSize]
    // 有关，圆与圆的间隙恒为一个 [CELL_GAP]，整块网格居中——圆变大变小都不会把间隙带歪。
    BoxWithConstraints(modifier) {
        val fit = (maxWidth - CELL_GAP * (columns - 1).toFloat()) / columns.toFloat()
        val cell = minOf(fit, CellSize)
        if (style == WeekPickStyle.Solid) {
            // 单选：一次只落一颗圆、点完就关面板，整块网格合并成一个 Canvas，
            // 二十几颗圆不再各建「背景 + 描边 + 文字 + 点击」四套节点。
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SolidWeekGrid(
                    totalWeeks = totalWeeks,
                    isSelected = isSelected,
                    currentWeek = currentWeek,
                    columns = columns,
                    cell = cell,
                    onPick = onPick,
                    weekOneMonday = weekOneMonday,
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(CELL_GAP),
            ) {
                (1..totalWeeks).chunked(columns).forEach { rowWeeks ->
                    Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                        rowWeeks.forEach { week ->
                            WeekPickerCell(
                                week = week,
                                selected = isSelected(week),
                                isCurrent = week == currentWeek,
                                onClick = { onPick(week) },
                                modifier = Modifier.size(cell),
                            )
                        }
                        repeat(columns - rowWeeks.size) { Spacer(Modifier.size(cell)) }
                    }
                }
            }
        }
    }
}

/**
 * 单选网格的整块自绘版本：一颗圆不是四个节点，而是 [Canvas] 里的一段路径与一行文字。
 *
 * 冷启动第一次打开周次面板时，二十几颗圆各自组合、测量、建图层，就是那一帧的停顿；
 * 合并之后绘制节点数与周数无关，只有「一个 Canvas + 一次点击命中」。
 * 读屏仍要逐格成立：上面叠一层**透明语义节点**（只挂 semantics，不挂 pointerInput，不吃触摸）。
 * **按下不缩放**（2026-12-18 用户要求：「按压圆的时候，那个圆不要缩小」）：早先按下会把
 * 那一格绕圆心缩到 0.92，看着像圆被压瘪了一下；这个菜单是「点一下换周并收起」，
 * 缩放既看不出目的、又和面板收起撞在一起。点击即翻周，反馈由面板收起本身承担。
 * 多选（课程周期）要逐周的颜色过渡与按压微缩，仍走 [WeekPickerCell]。
 */
@Composable
private fun SolidWeekGrid(
    totalWeeks: Int,
    isSelected: (Int) -> Boolean,
    currentWeek: Int?,
    columns: Int,
    cell: Dp,
    onPick: (Int) -> Unit,
    weekOneMonday: LocalDate?,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val cellPx = with(density) { cell.toPx() }
    val gapPx = with(density) { CELL_GAP.toPx() }
    val softBorderPx = with(density) { 0.5.dp.toPx() }
    val currentBorderPx = with(density) { 1.5.dp.toPx() }
    val baseLabel = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp)
    // 语义色在组合期先取出来：Canvas 的绘制 lambda 不是 @Composable，读不到主题。
    val accent = Accent
    val divider = Divider
    val onAccent = OnAccent
    val textPrimary = TextPrimary
    val rows = (totalWeeks + columns - 1) / columns
    val gridWidth = cell * columns + CELL_GAP * (columns - 1).toFloat()
    val gridHeight = cell * rows + CELL_GAP * (rows - 1).toFloat()
    val stepPx = cellPx + gapPx
    // 每格文字按「常态 / 本周 / 选中」三档字重各排一次就存住：绘制期不再给二十几段文字
    // 逐帧重新 measure（Canvas 有任何重绘都会重新排一遍，那是白花的）。
    // 颜色不参与排版，drawText 时再按状态给，颜色主题切换不需要重排。
    val textLayouts = remember(measurer, baseLabel, totalWeeks) {
        arrayOfNulls<TextLayoutResult>(totalWeeks * 3)
    }

    fun weekAt(pos: Offset): Int? {
        if (pos.x < 0f || pos.y < 0f) return null
        val col = (pos.x / stepPx).toInt()
        val row = (pos.y / stepPx).toInt()
        if (col !in 0 until columns || row !in 0 until rows) return null
        val week = row * columns + col + 1
        return week.takeIf { it <= totalWeeks }
    }

    Box(modifier = Modifier.size(gridWidth, gridHeight)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // 命中按格子算：圆占满格子，点圆的边缘和点格子的角落是同一周。
                .pointerInput(totalWeeks, columns, cellPx, gapPx) {
                    detectTapGestures(
                        onTap = { pos -> weekAt(pos)?.let(onPick) },
                    )
                },
        ) {
            for (week in 1..totalWeeks) {
                val index = week - 1
                val center = Offset(
                    x = (index % columns) * stepPx + cellPx / 2f,
                    y = (index / columns) * stepPx + cellPx / 2f,
                )
                val selected = isSelected(week)
                val current = week == currentWeek
                val radius = cellPx / 2f
                if (selected) {
                    drawCircle(color = accent, radius = radius, center = center)
                }
                // 每颗圆都保留一圈轮廓，但分两档：已选/本周是 1.5dp 蓝环，其余是
                // 0.5dp 的极淡灰边（原来是 1dp Divider 发丝边，二十几圈叠起来显脏；
                // 2026-12-19 试过纯裸数字，用户说分不清边界，改回淡化边框）。
                // 线宽减半既保住格子的边界感，又把这些重复轮廓的墨水降下来。
                val strokeWidth = if (selected || current) currentBorderPx else softBorderPx
                drawCircle(
                    color = if (selected || current) accent else divider,
                    radius = radius - strokeWidth / 2f,
                    center = center,
                    style = Stroke(width = strokeWidth),
                )
                val weightSlot = when {
                    selected -> 2
                    current -> 1
                    else -> 0
                }
                val cacheIndex = (week - 1) * 3 + weightSlot
                val layout = textLayouts[cacheIndex] ?: measurer.measure(
                    text = week.toString(),
                    style = baseLabel.copy(
                        fontWeight = when (weightSlot) {
                            2 -> FontWeight.SemiBold
                            1 -> FontWeight.Medium
                            else -> FontWeight.Normal
                        },
                    ),
                ).also { textLayouts[cacheIndex] = it }
                drawText(
                    textLayoutResult = layout,
                    color = when {
                        selected -> onAccent
                        current -> accent
                        else -> textPrimary
                    },
                    topLeft = Offset(
                        x = center.x - layout.size.width / 2f,
                        y = center.y - layout.size.height / 2f,
                    ),
                )
            }
        }
        // 透明语义层：只让读屏逐格聚焦、朗读并可触发选择，不拦截任何触摸（触摸仍归 Canvas）。
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(CELL_GAP),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            (1..totalWeeks).chunked(columns).forEach { rowWeeks ->
                Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                    rowWeeks.forEach { week ->
                        val isChosen = isSelected(week)
                        val description = weekGridDescription(week, weekOneMonday, currentWeek, isChosen)
                        Box(
                            modifier = Modifier
                                .size(cell)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = description
                                    role = Role.Button
                                    selected = isChosen
                                    onClick(label = "选择第${week}周") {
                                        onPick(week)
                                        true
                                    }
                                },
                        )
                    }
                    repeat(columns - rowWeeks.size) { Spacer(Modifier.size(cell)) }
                }
            }
        }
    }
}

/** 单选网格每格的读屏文案：`第 N 周，M月D日，[本周]，[当前查看]`。 */
private fun weekGridDescription(
    week: Int,
    weekOneMonday: LocalDate?,
    currentWeek: Int?,
    selected: Boolean,
): String = buildString {
    append("第")
    append(week)
    append("周")
    if (weekOneMonday != null) {
        val monday = weekOneMonday.plusWeeks((week - 1).toLong())
        append("，")
        append(monday.monthValue)
        append("月")
        append(monday.dayOfMonth)
        append("日")
    }
    if (week == currentWeek) append("，本周")
    if (selected) append("，当前查看")
}

/**
 * 周次选中态的画法，按「一次能选几周」分工：单选铺色（[Solid]），多选留环（[Ring]）。
 *
 * 不要按好看在两者之间来回换：多选铺色会积成一堵色块，单选留环会让人看不出在看哪一周。
 */
enum class WeekPickStyle {
    /** 蓝色实心圆 + 反色数字。只用于单选，全场最多一颗。 */
    Solid,

    /** 空心环 + 同色加粗数字。用于多选，连选十几周也不会糊成一片。 */
    Ring,
}

/**
 * 多选面板的一颗空心圆：边长由 [CellSize] 决定，选中态要靠颜色过渡与按压微缩表达，
 * 所以仍保持独立节点。单选（Solid）走上面的 [SolidWeekGrid]，不经过这里。
 */
@Composable
private fun RowScope.WeekPickerCell(
    week: Int,
    selected: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "weekCellPress",
    )
    val spec = tween<Color>(durationMillis = 150)
    val stroke by animateColorAsState(
        targetValue = if (selected || isCurrent) Accent else Divider,
        animationSpec = spec,
        label = "weekCellStroke",
    )
    // 已选不再有反色底，数字要自己承担颜色，否则和未选读不出差别。
    val label by animateColorAsState(
        targetValue = if (selected || isCurrent) Accent else TextPrimary,
        animationSpec = spec,
        label = "weekCellLabel",
    )
    /**
     * 线宽是唯一区分「已选 / 本周未选」的量：2dp 对 1dp，在 50dp 的圆上一眼能分开，
     * 且不必再借一种颜色。
     */
    val strokeWidth = if (selected) 2.dp else 1.dp

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .border(strokeWidth, stroke, CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$week",
            style = MaterialTheme.typography.labelLarge,
            fontSize = 13.sp,
            fontWeight = if (selected || isCurrent) FontWeight.Medium else FontWeight.Normal,
            color = label,
        )
    }
}

/**
 * 周次快捷项（单周 / 双周 / 全选）：三个文字动作，等分铺满，共用一条滑动横杠。
 *
 * 为什么不再是胶囊：面板里的周次是「空心环」，胶囊却是「实心色块」，两种选中语言并置时
 * 最抢眼的偏偏是顶部那颗药丸，注意力被从「选了哪几周」带走。退成文字后，面板里只剩圆
 * 和一条 2dp 横杠，选中这件事收敛到一处。
 *
 * 横杠是**一条**（不是每项各带一条）：切换时从旧位置滑到新位置，三个都没命中（手点成
 * 混合周次）时原地淡出。「移动 / 出现 / 消失」都由这一条完成，才读得出是指示器。
 *
 * 点已生效的那一项会回调一次（由调用方决定清空）：横杠因此淡出，正好表达「不再有任何
 * 预设生效」。**别把它变成幂等**——那会顺手把唯一的「一键清空」入口也删掉（2026-12-11
 * 试过，被退回）。
 */
@Composable
fun WeekPresetTabs(
    labels: List<String>,
    activeIndex: Int?,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val segPx = with(density) { (maxWidth / labels.size).toPx() }
        val barPx = with(density) { PresetBarWidth.toPx() }

        // 位置和透明度各一套动画：换项时只滑，不重播淡入；三个都没命中时只淡出、不滑回去。
        val barX = remember { Animatable(0f) }
        val barAlpha = remember { Animatable(0f) }
        LaunchedEffect(activeIndex, segPx, barPx) {
            if (activeIndex == null) {
                barAlpha.animateTo(0f, tween(AppMotion.Fade))
            } else {
                launch { barAlpha.animateTo(1f, tween(AppMotion.Fade)) }
                barX.animateTo(
                    targetValue = segPx * activeIndex + (segPx - barPx) / 2f,
                    animationSpec = tween(AppMotion.Expand, easing = FastOutSlowInEasing),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PresetRowHeight),
        ) {
            Row(Modifier.fillMaxSize()) {
                labels.forEachIndexed { index, label ->
                    val active = index == activeIndex
                    val color by animateColorAsState(
                        targetValue = if (active) Accent else TextSecondary,
                        animationSpec = tween(durationMillis = 150),
                        label = "presetTabLabel",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .noRippleClick { onPick(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = AppType.RowTitle,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                            color = color,
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset { IntOffset(barX.value.roundToInt(), 0) }
                    .alpha(barAlpha.value)
                    .size(PresetBarWidth, PresetBarHeight)
                    .background(Accent, CircleShape),
            )
        }
    }
}

/** 三个文字动作那一行的高度：给足触控，又不至于把面板顶高。 */
private val PresetRowHeight = 44.dp

/** 横杠比文字窄一档，居中于每一段——太宽会读成一条分割线。 */
private val PresetBarWidth = 22.dp

private val PresetBarHeight = 2.dp

/**
 * 一颗圆的直径。
 *
 * 50dp 是量出来的偏小中间值：撑满 5 列列宽时约 60dp，一颗颗像扣子（2026-12-10 反馈偏大）；
 * 收到 42dp（7 列）又嫌小；54dp 仍略大，再收一档。50dp 配上 8dp 间隙，一行 5 颗总宽 282dp，
 * 在面板内容宽里左右各留约 29dp，看起来是一块居中的、排齐的格子，而不是铺满的一条。
 */
private val CellSize = 50.dp

/**
 * 圆与圆之间的空隙。
 *
 * 定尺之后这个值就是唯一决定「挤不挤」的量，别再让它随列数或圆径变化。
 */
private val CELL_GAP = 8.dp
