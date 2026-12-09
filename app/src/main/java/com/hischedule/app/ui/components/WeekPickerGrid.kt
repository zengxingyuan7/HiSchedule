package com.hischedule.app.ui.components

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 当前周在网格里怎么标。
 *
 * 「本周」和「已选」是两种含义，不能共用同一个视觉标记——哪种格子上都同时出现时
 * 会分不清谁是谁。两种面板统一用右下角小圆点标本周，描边只表达「选没选」；
 * 连续多周被选中时也不会变成一整片重描边。
 */
enum class CurrentWeekMark { None, Dot }

/**
 * 玻璃面板里的周次网格：单选「选择周次」与多选「课程周期」共用。
 *
 * 苹果 WWDC25 Group Lab 要求嵌套在玻璃里的控件用 vibrant 填充和标签表现形状，
 * 不要叠第二层材质，也不要用不透明黑块。选中态因此是 vibrant 描边 + 同色 Medium 文字；
 * [selectedFilled] 为真时再加一层 [InteractionPale] 浅底，未选中始终是透明底 + [Divider]
 * 发丝边，不再铺灰块。
 *
 * 反馈用按下微缩而不是 Material 涟漪：选中态在描边之间翻转，
 * 白色涟漪落在刚变浅的格子上会「闪一下」，微缩则不会留下任何残影。
 *
 * @param columns 每行格数；最后一行不满时用等宽空位补齐，上面几行的列才不会错位。
 * @param currentWeek 本周周次，null 表示还没读出学期，此时不画任何标识。
 * @param selectedFilled 选中态是否带浅底。单选「选择周次」传 false：细描边 + 本周小圆点
 *        已经够表达，浅底和描边一起上显得又黑又重；多选「课程周期」保持默认 true，
 *        连片选中时浅底连成一条带比单独一圈描边更整齐。
 */
@Composable
fun WeekPickerGrid(
    totalWeeks: Int,
    isSelected: (Int) -> Boolean,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 5,
    currentWeek: Int? = null,
    currentMark: CurrentWeekMark = CurrentWeekMark.None,
    selectedFilled: Boolean = true,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CELL_GAP)) {
        (1..totalWeeks).chunked(columns).forEach { rowWeeks ->
            Row(horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                rowWeeks.forEach { week ->
                    WeekPickerCell(
                        week = week,
                        selected = isSelected(week),
                        isCurrent = week == currentWeek,
                        currentMark = currentMark,
                        selectedFilled = selectedFilled,
                        onClick = { onPick(week) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - rowWeeks.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 周次格：vibrant 描边 + 可选浅底，不用实心黑块压在玻璃上。 */
@Composable
private fun RowScope.WeekPickerCell(
    week: Int,
    selected: Boolean,
    isCurrent: Boolean,
    currentMark: CurrentWeekMark,
    selectedFilled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "weekCellPress",
    )
    val shape = RoundedCornerShape(10.dp)
    // 描边只表达「选没选」，本周一律走右下角圆点，两者不再抢同一套语言。
    val stroke = if (selected) InteractionInk else Divider
    val dot = isCurrent && currentMark == CurrentWeekMark.Dot

    Box(
        modifier = modifier
            .height(CELL_HEIGHT)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (selected && selectedFilled) InteractionPale else Color.Transparent)
            .border(1.dp, stroke, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$week",
            style = MaterialTheme.typography.labelLarge,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) InteractionInk else TextPrimary,
        )
        if (dot) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 5.dp, bottom = 5.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(InteractionInk),
            )
        }
    }
}

/**
 * 周次快捷项（单周 / 双周 / 全选）：和格子同一套 vibrant 填充语言。
 *
 * 原来选中是黑底白字，多选全选时三颗黑胶囊连着一片黑格，和玻璃面板完全不是一套材质；
 * 现在同样换成浅底 + 描边 + Medium 文字，反馈也和格子一样用微缩。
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
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (active) InteractionPale else Color.Transparent)
            .border(1.dp, if (active) InteractionInk else Divider, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            color = if (active) InteractionInk else TextSecondary,
        )
    }
}

private val CELL_GAP = 8.dp
private val CELL_HEIGHT = 44.dp
