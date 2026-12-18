package com.hischedule.app.ui.components.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.AppSwitch
import com.hischedule.app.ui.components.Chevron
import com.hischedule.app.ui.components.ChevronStyle
import com.hischedule.app.ui.components.ChevronDirection
import com.hischedule.app.ui.components.FeatureBadge
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextSecondary

/** 行尾箭头的颜色：比正文灰再浅一档，存在感刚好够指路。 */
// 行尾箭头统一走 ChevronStyle.Tint，这里不再单独定一份色值。

/**
 * 设置行的唯一实现：左侧可选图标、中间标题（可带副标题 / 状态徽章）、
 * 右侧可选灰值 + 自定尾部件 + 箭头。
 *
 * 版式尺寸全部来自 [SettingsStyle]，所以所有设置页的行天然对齐；
 * 行与行之间的线由调用方插 [SettingsDivider]（卡片知道该缩进多少）。
 *
 * @param icon 传 null 表示这一组没有图标（关于页那种纯文字列表）。传了就是一枚裸描边图标
 *   （与标题同色），不套任何底框——框会先把一列图标读成装饰，描边本身已经够指路了。
 * @param titlePrefix 标题前的一段**次级色同字号**文字（考试页的日期 `12-10`）。
 *   它和标题同一行、同一字号，只有深浅不同，读起来是「什么时候 → 是什么」；
 *   因为前缀长度固定（MM-dd 都是 5 个字符），一列下来天然对齐，不需要定宽列。
 *   别拿它当第二段标题（要分两行就用 [subtitle]），也别传长度会变的前缀——那样就对不齐了。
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
    titlePrefix: String? = null,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color? = null,
    valueMaxWidth: Dp = 170.dp,
    badge: String? = null,
    tags: List<String> = emptyList(),
    showChevron: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    // 按下状态驱动一层底色：用 draw 阶段的 Indication 而不是 collectIsPressedAsState，
    // 按压不经过重组，长按多久都稳稳地灰、松手立刻还原。实现统一在 [pressHighlight]。
    val twoLine = subtitle != null

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            )
            .then(
                if (twoLine) {
                    // 双行同步放宽（2026-12-18 与单行的 58dp 配套）：76/14 → 82/16，
                    // 副行标题与说明之间仍是 5dp，变化全在上下留白。
                    Modifier
                        .heightIn(min = 82.dp)
                        .padding(vertical = 16.dp)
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
            // 裸描边图标：不套圆角底块，图标和标题同一个颜色（都取行内的 LocalContentColor）。
            // 之前那档 0.82 透明度的灰会让图标比文字轻，行首看起来发灰。
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LocalContentColor.current,
                modifier = Modifier.size(SettingsStyle.IconSize),
            )
            Spacer(Modifier.width(SettingsStyle.IconGap))
        }

        // 标题吃掉剩余宽度：右侧数值再长也只挤标题，不会把行撑破。
        // 徽章要贴着标题，所以标题自己按文字宽收着，[title] + 徽章一起占满剩余空间。
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (titlePrefix != null) {
                    // 前缀不参与弹性分配、也不省略：它是一列索引，被压缩就等于这行没了日期。
                    Text(
                        text = titlePrefix,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (badge != null) {
                    Spacer(Modifier.width(6.dp))
                    FeatureBadge(badge, modifier = Modifier.widthIn(max = SettingsStyle.TagMaxWidth))
                }
                tags.forEach { tag ->
                    Spacer(Modifier.width(4.dp))
                    FeatureBadge(tag, modifier = Modifier.widthIn(max = SettingsStyle.TagMaxWidth))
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
                // 学期名可能很长，给个上限，别把标题挤没；学籍卡的长学院名可放宽。
                modifier = Modifier.widthIn(max = valueMaxWidth),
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
) {
    SettingsRow(
        title = title,
        modifier = modifier,
        icon = icon,
        subtitle = subtitle,
        badge = badge,
        showChevron = false,
        trailing = { AppSwitch(checked = checked, onCheckedChange = onCheckedChange) },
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
    valueMaxWidth: Dp = 170.dp,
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
