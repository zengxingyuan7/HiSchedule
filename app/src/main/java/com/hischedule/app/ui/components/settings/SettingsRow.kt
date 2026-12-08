package com.hischedule.app.ui.components.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.AppSwitch
import com.hischedule.app.ui.components.Chevron
import com.hischedule.app.ui.components.ChevronStyle
import com.hischedule.app.ui.components.ChevronDirection
import com.hischedule.app.ui.components.FeatureBadge
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** 行尾箭头的颜色：比正文灰再浅一档，存在感刚好够指路。 */
// 行尾箭头统一走 ChevronStyle.Tint，这里不再单独定一份色值。

/**
 * 设置行的唯一实现：左侧可选图标、中间标题（可带副标题 / 状态徽章）、
 * 右侧可选灰值 + 自定尾部件 + 箭头。
 *
 * 版式尺寸全部来自 [SettingsStyle]，所以所有设置页的行天然对齐；
 * 行与行之间的线由调用方插 [SettingsDivider]（卡片知道该缩进多少）。
 *
 * @param icon 传 null 表示这一组没有图标（关于页那种纯文字列表）。
 * @param subtitle 第二行灰色说明，有它就自动变成两行高度。
 * @param badge 标题后的「测试功能」小胶囊。
 * @param tags 标题后的一组小灰标签（如「本科生」「校园网」），排在 badge 之后。
 * @param trailing 行尾自定部件（开关、渠道胶囊…），与 [showChevron] 互斥使用更清爽。
 * @param onClick 传 null 的行不可点、没有按压反馈，也不显示箭头。
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color? = null,
    badge: String? = null,
    tags: List<String> = emptyList(),
    showChevron: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    // 按下状态驱动一层底色：用 draw 阶段的 Indication 而不是 collectIsPressedAsState，
    // 按压不经过重组，长按多久都稳稳地灰、松手立刻还原。
    val interactionSource = remember { MutableInteractionSource() }
    val twoLine = subtitle != null

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = SettingsRowIndication(RowPressed),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            )
            .then(
                if (twoLine) {
                    Modifier
                        .heightIn(min = 76.dp)
                        .padding(vertical = 14.dp)
                } else {
                    Modifier.height(SettingsStyle.RowHeight)
                }
            )
            .padding(
                start = SettingsStyle.RowPaddingStart,
                end = SettingsStyle.RowPaddingEnd,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                // 图标和标题同一个颜色（都取行内的 LocalContentColor），
                // 之前那档 0.82 透明度的灰会让图标比文字轻，行首看起来发灰。
                tint = LocalContentColor.current,
                modifier = Modifier.size(SettingsStyle.IconSize),
            )
            Spacer(Modifier.width(SettingsStyle.IconGap))
        }

        // 标题吃掉剩余宽度：右侧数值再长也只挤标题，不会把行撑破。
        // 徽章要贴着标题，所以标题自己按文字宽收着，[title] + 徽章一起占满剩余空间。
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (badge != null) {
                    Spacer(Modifier.width(6.dp))
                    FeatureBadge(badge)
                }
                tags.forEach { tag ->
                    Spacer(Modifier.width(4.dp))
                    FeatureBadge(tag)
                }
            }
            if (subtitle != null) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // 学期名可能很长，给个上限，别把标题挤没。
                modifier = Modifier.widthIn(max = 170.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        if (trailing != null) {
            trailing()
            Spacer(Modifier.width(4.dp))
        }
        if (showChevron) {
            Chevron(
                direction = ChevronDirection.Right,
                tint = ChevronStyle.Tint,
                modifier = Modifier.size(SettingsStyle.ChevronSize),
            )
        }
    }
}

/**
 * 开关行：右侧一枚 [AppSwitch]，行本身不挂点击——点文字不该误触开关。
 *
 * @param haptic 透传给开关；只有「震动反馈」自己需要关掉，见 [AppSwitch]。
 */
@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    badge: String? = null,
    haptic: Boolean = true,
) {
    SettingsRow(
        title = title,
        modifier = modifier,
        icon = icon,
        subtitle = subtitle,
        badge = badge,
        showChevron = false,
        trailing = { AppSwitch(checked = checked, onCheckedChange = onCheckedChange, haptic = haptic) },
    )
}

/** 跳转行：右侧灰字是可选的当前值，行尾是箭头，整行可点。 */
@Composable
fun SettingsNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    value: String? = null,
    valueColor: Color? = null,
    badge: String? = null,
) {
    SettingsRow(
        title = title,
        modifier = modifier,
        icon = icon,
        value = value,
        valueColor = valueColor,
        badge = badge,
        onClick = onClick,
    )
}

/**
 * 设置行的按压灰：draw 阶段的 Indication。
 *
 * 按下画一层浅灰、松开立刻还原；状态只被 draw() 读，变化只触发重绘不触发重组，
 * 长按期间不会因为动画重启而闪跳。灰底画在 drawContent() 之前，垫在文字底下。
 */
private class SettingsRowIndication(
    private val color: Color,
) : androidx.compose.foundation.IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): Modifier.Node =
        SettingsRowPressNode(interactionSource, color)

    override fun equals(other: Any?): Boolean =
        other is SettingsRowIndication && color == other.color

    override fun hashCode(): Int = color.hashCode()
}

private class SettingsRowPressNode(
    private val interactionSource: InteractionSource,
    private val color: Color,
) : Modifier.Node(), DrawModifierNode {

    private var pressed by mutableStateOf(false)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressed = true
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                    else -> Unit
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        if (pressed) drawRect(color)
        drawContent()
    }
}
