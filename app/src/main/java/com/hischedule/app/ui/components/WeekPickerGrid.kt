package com.hischedule.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.OnAccent
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 玻璃面板里的周次网格：单选「选择周次」与多选「课程周期」共用。
 *
 * 格子是正圆，不再是圆角矩形——同一块面板里上方快捷项是胶囊、下方格子是 10dp 方角，
 * 两种形状并排像两套设计拼起来；改成圆之后上下读成一套，一周一颗也符合日历的直觉。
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
 * - 其余：透明底 + 发丝灰边 + 常规数字
 *
 * 颜色全部走 [animateColorAsState] 过渡：连点勾选时一格格硬跳会显得在闪，
 * 150ms 补间让「点亮」这件事是长出来的。
 *
 * 反馈用按下微缩而不是 Material 涟漪：填充色在蓝 / 透明之间翻转时，
 * 白色涟漪落在刚变蓝的圆上会「闪一下」，微缩则不会留下任何残影。
 *
 * @param style 选中态画法，默认单选用的 [WeekPickStyle.Solid]；多选面板显式传
 *   [WeekPickStyle.Ring]，别的调用点不要跟着改。
 * @param columns 每行格数；最后一行不满时用等宽空位补齐，上面几行的列才不会错位。
 * @param currentWeek 本周周次，null 表示还没读出学期，此时不画任何标识。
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
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CELL_GAP)) {
        (1..totalWeeks).chunked(columns).forEach { rowWeeks ->
            Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                rowWeeks.forEach { week ->
                    WeekPickerCell(
                        week = week,
                        selected = isSelected(week),
                        isCurrent = week == currentWeek,
                        style = style,
                        onClick = { onPick(week) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - rowWeeks.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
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
 * 一颗周次圆：直径跟着列宽走（`aspectRatio(1f)`）。
 *
 * 不能再用固定的 44dp 高度——5 列时宽度约 52dp，套圆形就会拉成椭圆。
 */
@Composable
private fun RowScope.WeekPickerCell(
    week: Int,
    selected: Boolean,
    isCurrent: Boolean,
    style: WeekPickStyle,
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
    val ring = style == WeekPickStyle.Ring
    val spec = tween<Color>(durationMillis = 150)
    // 只有 Solid 会铺色；Ring 的「已选」全靠下面那圈环，底色永远是透明的。
    val fill by animateColorAsState(
        targetValue = if (selected && !ring) Accent else Color.Transparent,
        animationSpec = spec,
        label = "weekCellFill",
    )
    val stroke by animateColorAsState(
        targetValue = when {
            selected -> Accent
            isCurrent -> Accent
            else -> Divider
        },
        animationSpec = spec,
        label = "weekCellStroke",
    )
    val label by animateColorAsState(
        targetValue = when {
            // Ring 下已选不再有反色底，数字要自己承担颜色，否则和下面前两行读不出差别。
            selected && ring -> Accent
            selected -> OnAccent
            isCurrent -> Accent
            else -> TextPrimary
        },
        animationSpec = spec,
        label = "weekCellLabel",
    )
    /**
     * 线宽是 Ring 里唯一区分「已选 / 本周未选」的量：2dp 对 1dp，在 52dp 的圆上一眼能分开，
     * 且不必再借一种颜色。Solid 里已选的描边被填充盖住，粗细无所谓，只有本周未选需要撑住。
     */
    val strokeWidth = when {
        !ring -> if (isCurrent && !selected) 1.5.dp else 1.dp
        selected -> 2.dp
        isCurrent -> 1.dp
        else -> 1.dp
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(fill)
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
 * 周次快捷项（单周 / 双周 / 全选）：和格子同一套颜色语言。
 *
 * 形状仍保持胶囊——这三位是带文字的快捷动作，做成圆会挤字；
 * 但「选中」一律是蓝色，和下方格子读成同一个语义，不再一蓝一墨两种。
 *
 * 三颗互斥，最多只有一颗是实心蓝，不会在面板顶部铺出一条蓝。
 */
@Composable
fun WeekPresetChip(text: String, active: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "presetChipPress",
    )
    val spec = tween<Color>(durationMillis = 150)
    val fill by animateColorAsState(
        targetValue = if (active) Accent else Color.Transparent,
        animationSpec = spec,
        label = "presetChipFill",
    )
    val stroke by animateColorAsState(
        targetValue = if (active) Accent else Divider,
        animationSpec = spec,
        label = "presetChipStroke",
    )
    val label by animateColorAsState(
        targetValue = if (active) OnAccent else TextSecondary,
        animationSpec = spec,
        label = "presetChipLabel",
    )
    val shape = RoundedCornerShape(percent = 50)

    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(fill)
            .border(1.dp, stroke, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            color = label,
        )
    }
}

/** 圆与圆之间的空隙：圆形比矩形更需要呼吸，8dp 会显得挤成一团。 */
private val CELL_GAP = 10.dp
