package com.hischedule.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.AppHaptics
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AccentFill
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.OnAccent
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 玻璃面板里的周次网格：课表「选择周次」与添课「课程周期」共用这同一套，全 App 只有一种画法。
 *
 * 格子是正圆：一周一颗，符合日历的直觉，也和上方那一行文字动作读成一套。
 *
 * **5 列、直径 50dp、间隙 8dp**：圆不再撑满列宽，否则「圆多大」被面板宽度决定——5 列 60dp
 * 像一排扣子，7 列 42dp 又太小。定尺后整块网格居中，左右各留约 29dp。
 *
 * 线宽两面板完全一致，都是细线档（2026-12-21 用户要求「手动添课和选择周次一样用细线」）：
 * 未选 0.5dp 灰边、已选/本周 1.5dp 蓝边；不再给多选单独用 1dp / 2dp 粗一档。
 * 选中态按用途分工：[WeekPickStyle.Solid]（课表跳周）是实心蓝圆 + 反色数字，全场最多一颗；
 * [WeekPickStyle.Ring]（添课周期）是蓝色描边空心圆 + 蓝字，绝不填充——多选常一选十几周，
 * 铺色会积成一堵蓝墙。两面板的壳、网格几何、位置与命中共用同一份实现，改一处另一处跟着变。
 *
 * 整块网格合并成一个 [Canvas]（[SolidWeekGrid]）：绘制节点数与周数无关，冷启动第一次打开
 * 面板不会为二十几颗圆各建「背景 + 描边 + 文字 + 点击」四套节点。上面叠一层**透明语义节点**
 * 供读屏逐格聚焦、朗读、触发选择，不拦截任何触摸（触摸仍归 Canvas）。
 *
 * @param style 选中态画法：单选跳周传 [WeekPickStyle.Solid]，多选周期传 [WeekPickStyle.Ring]。
 * @param columns 每行格数，默认 5；最后一行不满时用等宽空位补齐，上面几行的列才不会错位。
 * @param currentWeek 本周周次，null 表示还没读出学期，此时不画任何标识；添课选周期刻意传 null。
 * @param weekOneMonday 第 1 周的周一：给了它，每格读屏语义会带上 `M月D日`；添课不关心日期，可不传。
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
                style = style,
                onPick = onPick,
                weekOneMonday = weekOneMonday,
            )
        }
    }
}

/**
 * 周次选择面板：课表「选择周次」与添课「课程周期」共用同一个壳子，全 App 只有这一种。
 *
 * 两个页面以前各写一份 `WeekPickerSheet`，壳子、标题、按钮、间距各拢一套，长得像两种东西。
 * 现在统一到这里，差异全部收进参数，不再允许页面各自造壳：
 * - [multiSelect] = false（课表跳周）：[WeekPickStyle.Solid] 实心圆、点一下即生效、只留「取消」、
 *   标本周与日期；
 * - [multiSelect] = true（课程周期）：[WeekPickStyle.Ring] 蓝色描边空心圆、多一行「单周/双周/全选」、
 *   要点「确定」才写回、不标本周（2026-12-09 用户明令添课不标本周）。
 *
 * 结果统一成集合 [onResult]：单选永远是单点、多选是任意组合，调用方按自己的模式解释。
 */
@Composable
fun WeekPickerSheet(
    title: String,
    totalWeeks: Int,
    initial: Set<Int>,
    onResult: (Set<Int>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    multiSelect: Boolean = false,
    currentWeek: Int? = null,
    weekOneMonday: LocalDate? = null,
) {
    var selected by remember { mutableStateOf(initial) }
    val allWeeks = remember(totalWeeks) { (1..totalWeeks).toSet() }
    val oddWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 1 }.toSet() }
    val evenWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 0 }.toSet() }

    GlassSheet(
        title = title,
        modifier = modifier,
        confirmText = if (multiSelect) "确定" else null,
        confirmEnabled = selected.isNotEmpty(),
        onDismiss = onDismiss,
        onConfirm = { onResult(selected) },
    ) {
        if (multiSelect) {
            // 三个文字动作等分铺满，和下方网格共用一个左右缘；选中只靠一条 2dp 横杠。
            // 已生效的那一项再点一次就清空（开关），这是唯一的一键清空入口。
            WeekPresetTabs(
                labels = listOf("单周", "双周", "全选"),
                activeIndex = when {
                    selected == allWeeks -> 2
                    selected == oddWeeks -> 0
                    selected == evenWeeks -> 1
                    else -> null
                },
                onPick = { index ->
                    val preset = when (index) {
                        0 -> oddWeeks
                        1 -> evenWeeks
                        else -> allWeeks
                    }
                    selected = if (selected == preset) emptySet() else preset
                },
            )
            Spacer(Modifier.height(10.dp))
        }
        WeekPickerGrid(
            totalWeeks = totalWeeks,
            isSelected = { it in selected },
            onPick = { week ->
                if (multiSelect) {
                    selected = if (week in selected) selected - week else selected + week
                } else {
                    // 单选点一下就生效：直接交回单点集合，调用方负责收起面板再跳周。
                    onResult(setOf(week))
                }
            },
            // 添课选周期不标本周、不读日期；课表跳周要标出「现在第几周」。
            currentWeek = if (multiSelect) null else currentWeek,
            // 添课多选是蓝描边空心圆，课表单选是实心圆（2026-12-21 用户要求恢复）。
            style = if (multiSelect) WeekPickStyle.Ring else WeekPickStyle.Solid,
            weekOneMonday = if (multiSelect) null else weekOneMonday,
            modifier = if (multiSelect) {
                Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier
            },
        )
    }
}

/**
 * 周次网格的整块自绘版本：一颗圆不是四个节点，而是 [Canvas] 里的一段路径与一行文字。
 *
 * 冷启动第一次打开周次面板时，二十几颗圆各自组合、测量、建图层，就是那一帧的停顿；
 * 合并之后绘制节点数与周数无关，只有「一个 Canvas + 一次点击命中」。
 * 读屏仍要逐格成立：上面叠一层**透明语义节点**（只挂 semantics，不挂 pointerInput，不吃触摸）。
 * **按下不缩放**（2026-12-18 用户要求：「按压圆的时候，那个圆不要缩小」）：早先按下会把
 * 那一格绕圆心缩到 0.92，看着像圆被压瘪了一下；这个菜单是「点一下换周并收起」，
 * 缩放既看不出目的、又和面板收起撞在一起。点击即翻周，反馈由面板收起本身承担。
 *
 * 线宽两面板统一为细线档：未选 0.5dp 灰边、已选/本周 1.5dp 蓝边（添课不再用 1/2dp 粗线）。
 * 选中态按 [style] 分支：课表单选实心填充 + 反色数字，添课多选只描蓝环、绝不填充
 * （一选十几周的实心会积成蓝墙）。
 */
@Composable
private fun SolidWeekGrid(
    totalWeeks: Int,
    isSelected: (Int) -> Boolean,
    currentWeek: Int?,
    columns: Int,
    cell: Dp,
    style: WeekPickStyle,
    onPick: (Int) -> Unit,
    weekOneMonday: LocalDate?,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val cellPx = with(density) { cell.toPx() }
    val gapPx = with(density) { CELL_GAP.toPx() }
    // 两个面板共用同一档细线：未选 0.5dp 灰边、已选/本周 1.5dp 蓝边（2026-12-21 用户要求
    // 「手动添课和选择周次一样用细线」）。
    val softBorderPx = with(density) { 0.5.dp.toPx() }
    val currentBorderPx = with(density) { 1.5.dp.toPx() }
    val baseLabel = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp)
    // 语义色在组合期先取出来：Canvas 的绘制 lambda 不是 @Composable，读不到主题。
    val accent = Accent
    // 实心选中格压白字（13sp）：底色走 AccentFill（深色 #0974DF，白字 4.59:1），
    // 描边 / 文字仍走 Accent。
    val accentFill = AccentFill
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
    val textLayouts = remember(measurer, baseLabel, totalWeeks, style) {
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
                        onTap = { pos ->
                            weekAt(pos)?.let { week ->
                                // HIG Selection：点中周次格且选中值变化时轻「嗒」一次；
                                // 单选跳周重复点当前周不震，读屏语义点击也不走这里。
                                if (style != WeekPickStyle.Solid || !isSelected(week)) {
                                    AppHaptics.selection(haptic)
                                }
                                onPick(week)
                            }
                        },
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
                val solid = style == WeekPickStyle.Solid
                // 只有课表单选铺实心蓝底；添课多选是蓝色描边空心圆，绝不填充。
                if (selected && solid) {
                    drawCircle(color = accentFill, radius = radius, center = center)
                }
                // 两面板线宽完全一致：未选 0.5dp 灰边、已选/本周 1.5dp 蓝边。
                // 差别只在选中态——课表实心填充，添课蓝色描边不填充。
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
                            2 -> if (solid) FontWeight.SemiBold else FontWeight.Medium
                            1 -> FontWeight.Medium
                            else -> FontWeight.Normal
                        },
                    ),
                ).also { textLayouts[cacheIndex] = it }
                drawText(
                    textLayoutResult = layout,
                    color = when {
                        selected && solid -> onAccent
                        selected || current -> accent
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
        // 固定高度（不能改 heightIn：网格在可滚动兄弟节点旁会塌成 0 高，见 2026-12-21 记录），
        // 但也不整行 ×fontScale（2.0 下 44→88dp 空一大截）：只保证「文字行高 + 上下 6dp」，
        // 1.0 字号仍是 44dp，2.0 约 52dp。
        val labelLineHeight = MaterialTheme.typography.labelLarge.lineHeight
        val rowHeight = if (labelLineHeight.isSpecified) {
            maxOf(PresetRowHeight, with(density) { labelLineHeight.toDp() } + 12.dp)
        } else {
            PresetRowHeight
        }

        // 位置和透明度各一套动画：换项时只滑，不重播淡入；三个都没命中时只淡出、不滑回去。
        val barX = remember { Animatable(0f) }
        val barAlpha = remember { Animatable(0f) }
        LaunchedEffect(activeIndex, segPx, barPx) {
            if (activeIndex == null) {
                barAlpha.animateTo(0f, tween(MotionScale.of(AppMotion.Fade)))
            } else {
                launch { barAlpha.animateTo(1f, tween(MotionScale.of(AppMotion.Fade))) }
                barX.animateTo(
                    targetValue = segPx * activeIndex + (segPx - barPx) / 2f,
                    animationSpec = tween(MotionScale.of(AppMotion.Expand), easing = FastOutSlowInEasing),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight),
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
 * 选中态画法，按「一次能选几周」分工——两面板共用同一个网格，只有选中态不同。
 *
 * 2026-12-21 用户要求恢复原本的细线：添课选中的圆是蓝色描边、不填充。
 */
enum class WeekPickStyle {
    /** 课表跳周：实心蓝圆 + 反色数字，全场最多一颗。 */
    Solid,

    /** 添课周期：蓝色描边空心圆 + 蓝字，连选十几周也不会糊成蓝墙。 */
    Ring,
}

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
