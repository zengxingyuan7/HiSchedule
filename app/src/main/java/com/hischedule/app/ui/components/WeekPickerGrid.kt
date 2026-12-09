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
 * 三种状态（全 App 只有这里用蓝色，蓝色专指「周次被选中」）：
 * - 已选：蓝色实心圆 + 反色数字
 * - 本周未选：透明底 + 蓝色描边 + 蓝色数字（只提示位置，不表达已选）
 * - 本周且已选：合并成实心圆，描边收进填充里
 * - 其余：透明底 + 发丝灰边 + 常规数字
 *
 * 颜色全部走 [animateColorAsState] 过渡：连点勾选时一格格硬跳会显得在闪，
 * 150ms 补间让「点亮」这件事是长出来的。
 *
 * 反馈用按下微缩而不是 Material 涟漪：填充色在蓝 / 透明之间翻转时，
 * 白色涟漪落在刚变蓝的圆上会「闪一下」，微缩则不会留下任何残影。
 *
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
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CELL_GAP)) {
        (1..totalWeeks).chunked(columns).forEach { rowWeeks ->
            Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                rowWeeks.forEach { week ->
                    WeekPickerCell(
                        week = week,
                        selected = isSelected(week),
                        isCurrent = week == currentWeek,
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
 * 一颗周次圆：直径跟着列宽走（`aspectRatio(1f)`）。
 *
 * 不能再用固定的 44dp 高度——5 列时宽度约 52dp，套圆形就会拉成椭圆。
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
    val fill by animateColorAsState(
        targetValue = if (selected) Accent else Color.Transparent,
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
            selected -> OnAccent
            isCurrent -> Accent
            else -> TextPrimary
        },
        animationSpec = spec,
        label = "weekCellLabel",
    )
    // 只有「本周但没选」需要更粗的描边去撑住那一圈蓝；已选时描边被填充盖住，粗细无所谓。
    val strokeWidth = if (isCurrent && !selected) 1.5.dp else 1.dp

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
