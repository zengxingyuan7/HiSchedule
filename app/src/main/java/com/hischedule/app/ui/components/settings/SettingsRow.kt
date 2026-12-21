package com.hischedule.app.ui.components.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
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
 * **标题优先单行完整**：大字体下标题不换行、不被挤成两行，宽度不够时右侧灰值先让位省略
 * （2026-12-21 用户要求：「我的页在大字体的时候不要让前面的文字被撑到2行，需要优先显示完整」）。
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

    // 行内布局：标题优先拿宽度、右侧值吃剩余空间（2026-12-21 用户要求：大字体下
    // 「我的」页标题不要被挤成两行，优先完整显示）。Compose 的 Row 会先量非 weight 的
    // 右侧值、最后才把剩余分给 weight 的标题，2.0 下「课表管理」只剩约 59dp、被迫换行；
    // 这里改成自定义 Layout，按「固定部件（图标 / 尾部 / 箭头）→ 标题 → 值」的顺序测量：
    // 标题单行完整占先，值只拿剩下的宽度并省略，绝不反过来把标题挤换行。
    Layout(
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
                    // 单行也用 heightIn：大字号下标题/值撑高时行跟着长高，不裁字。
                    Modifier
                        .heightIn(min = SettingsStyle.RowHeight)
                        .padding(vertical = 6.dp)
                }
            )
            .padding(
                start = SettingsStyle.RowPaddingStart,
                end = SettingsStyle.RowPaddingEnd,
            ),
        content = {
            // 固定 6 个槽位（空槽也包一层空 Box），测量时按下标取，不会因可选部件错位。
            // 0：行首图标
            Box {
                if (icon != null) {
                    // 裸描边图标：不套圆角底块，图标和标题同一个颜色（都取行内的 LocalContentColor）。
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = LocalContentColor.current,
                        modifier = Modifier.size(SettingsStyle.IconSize),
                    )
                }
            }
            // 1：标题行（前缀 + 标题 + 徽章/标签）
            Box {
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
                        // 标题只占一行、不换行：宽度不够时由右侧值让位，而不是把标题撑成两行。
                        maxLines = 1,
                        softWrap = false,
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
            }
            // 2：副标题（灰色说明）
            Box {
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 3：右侧灰值
            Box {
                if (value != null) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 4：自定尾部件（开关、渠道胶囊…）
            Box {
                if (trailing != null) trailing()
            }
            // 5：行尾箭头
            Box {
                if (showChevron) {
                    Chevron(
                        direction = ChevronDirection.Right,
                        tint = ChevronStyle.Tint,
                        modifier = Modifier.size(SettingsStyle.ChevronSize),
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        // 图标 / 尾部件 / 箭头是固定开销，先量走，剩下的宽度才轮到标题和值分。
        val iconPlaceable = measurables[0].measure(Constraints())
        val trailingPlaceable = measurables[4].measure(Constraints(maxWidth = width))
        val chevronPlaceable = measurables[5].measure(Constraints())

        val iconGapPx = if (icon != null) SettingsStyle.IconGap.roundToPx() else 0
        val titleValueGapPx = if (value != null) 8.dp.roundToPx() else 0
        val valueGapPx = if (value != null) 6.dp.roundToPx() else 0
        val trailingGapPx = if (trailing != null) 4.dp.roundToPx() else 0
        val fixedWidth = iconPlaceable.width + iconGapPx + titleValueGapPx +
            valueGapPx + trailingPlaceable.width + trailingGapPx + chevronPlaceable.width
        val flexibleWidth = (width - fixedWidth).coerceAtLeast(0)

        // 用 intrinsic 预估值的自然宽度（同一个 Measurable 不能 measure 两次，会抛
        // IllegalStateException）：只为了知道它有多宽，好给标题留出完整单行的空间。
        // 标题优先，但给值留一个最小可见宽度（最多 56dp），避免标题极长时值被挤到完全消失。
        val valueMaxWidthPx = valueMaxWidth.roundToPx()
        val valueIntrinsicPx = if (value != null) {
            minOf(measurables[3].maxIntrinsicWidth(Constraints.Infinity), valueMaxWidthPx)
        } else {
            0
        }
        val valueMinPx = minOf(valueIntrinsicPx, 56.dp.roundToPx())
        // 标题先量：拿到它单行所需的完整宽度（最多到 flexibleWidth - 值的最小可见宽度）。
        val titlePlaceable = measurables[1].measure(
            Constraints(maxWidth = (flexibleWidth - valueMinPx).coerceAtLeast(0)),
        )
        // 值只吃标题剩下的宽度，并且不超过 valueMaxWidth；不够就自己省略。
        val valueMaxPx = minOf(
            (flexibleWidth - titlePlaceable.width).coerceAtLeast(0),
            valueMaxWidthPx,
        )
        val valuePlaceable = measurables[3].measure(Constraints(maxWidth = valueMaxPx))
        // 副标题排在标题下方，不越过值占用的区域。
        val subtitleMaxPx = (flexibleWidth - valuePlaceable.width).coerceAtLeast(0)
        val subtitlePlaceable = measurables[2].measure(Constraints(maxWidth = subtitleMaxPx))

        val subtitleGapPx = if (subtitle != null) 5.dp.roundToPx() else 0
        val titleBlockHeight = titlePlaceable.height +
            if (subtitle != null) subtitleGapPx + subtitlePlaceable.height else 0
        val contentHeight = maxOf(
            iconPlaceable.height,
            titleBlockHeight,
            valuePlaceable.height,
            trailingPlaceable.height,
            chevronPlaceable.height,
        )
        val height = maxOf(contentHeight, constraints.minHeight)

        layout(width, height) {
            val titleX = iconPlaceable.width + iconGapPx
            val chevronX = width - chevronPlaceable.width
            val trailingX = chevronX - trailingGapPx - trailingPlaceable.width
            val valueX = trailingX - valueGapPx - valuePlaceable.width

            iconPlaceable.placeRelative(0, (height - iconPlaceable.height) / 2)
            chevronPlaceable.placeRelative(chevronX, (height - chevronPlaceable.height) / 2)
            trailingPlaceable.placeRelative(trailingX, (height - trailingPlaceable.height) / 2)
            valuePlaceable.placeRelative(valueX, (height - valuePlaceable.height) / 2)

            val titleY = (height - titleBlockHeight) / 2
            titlePlaceable.placeRelative(titleX, titleY)
            if (subtitle != null) {
                subtitlePlaceable.placeRelative(
                    titleX,
                    titleY + titlePlaceable.height + subtitleGapPx,
                )
            }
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
