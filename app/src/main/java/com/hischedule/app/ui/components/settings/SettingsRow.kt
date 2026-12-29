package com.hischedule.app.ui.components.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.components.AppSwitch
import com.hischedule.app.ui.components.Chevron
import com.hischedule.app.ui.components.ChevronStyle
import com.hischedule.app.ui.components.ChevronDirection
import com.hischedule.app.ui.components.FeatureBadge
import com.hischedule.app.ui.components.heldPressHighlight
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.design.AppHaptics
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.TabularDigits
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.SettingsValue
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
 * **标题优先单行完整**：大字体下标题不换行、不被挤成两行，宽度不够时右侧灰值先让位
 * （2026-12-21 用户要求：「我的页在大字体的时候不要让前面的文字被撑到2行，需要优先显示完整」）。
 * 右侧值先折到两行（右对齐），两行仍放不下才省略（2026-12-28 HIG 审查）。
 *
 * @param icon 传 null 表示这一组没有图标（关于页那种纯文字列表）。传了就是一枚裸描边图标
 *   （与标题同色），不套任何底框——框会先把一列图标读成装饰，描边本身已经够指路了。
 * @param iconTint 单独给图标上色（「我的」页逐行一色）；不传跟随行内文字色。
 * @param titlePrefix 标题前的一段**次级色同字号**文字（考试页的日期 `12-10`）。
 *   它和标题同一行、同一字号，只有深浅不同，读起来是「什么时候 → 是什么」；
 *   因为前缀长度固定（MM-dd 都是 5 个字符），一列下来天然对齐，不需要定宽列。
 *   别拿它当第二段标题（要分两行就用 [subtitle]），也别传长度会变的前缀——那样就对不齐了。
 * @param subtitle 第二行灰色说明，有它就自动变成两行高度。
 * @param badge 标题后的「测试功能」小胶囊。
 * @param tags 标题后的一组小灰标签（如「本科生」「校园网」），排在 badge 之后。
 * @param value 行尾灰值。成列读数传 [tabularValue] = true，让冒号、短横上下对齐。
 * @param tabularValue 值是否用等宽数字（[TabularDigits]）。
 * @param showChevron 行尾是否画 `›`（表示进入下一页）。[onClick] 为 null 时不会画。
 * @param enabled 仅对可点行生效：false 时压到 45% 透明度、取消点击与按压反馈，
 *   读屏朗读为停用（检查更新 / 下载中这类「正在忙」的行用）。
 * @param trailing 行尾自定部件（开关、渠道胶囊…），与 [showChevron] 互斥使用更清爽。
 * @param pressed 外部让整行保持按压灰底（选择弹窗展开期间用）：true 时一直亮着，
 *   回 false 后按松手同一时长淡出，收起动画播完才松开。
 * @param titleMaxLines 标题允许的最大行数，默认 1（沿用「我的」页大字号标题优先完整单行）。
 *   只有像开源许可页的第三方组件名这类「本来就可能超长、且没有右侧灰值」的行才传 2。
 * @param trailingBelowTitle 尾部件退到副标题行右侧（与 [titleMaxLines] 配合）：
 *   大字号下标题占满整行不截断，标签让位到说明行。默认 false，不影响其他页面。
 * @param clickLabel 读屏动作描述（如「查看 GPL-3.0 许可证正文」）：传入后整行合成一个
 *   Role.Button 节点，TalkBack 直接念出点按会发生什么，而不是只念行内文字。
 * @param onClick 传 null 的行不可点、没有按压反馈，也不显示箭头。
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    titlePrefix: String? = null,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color? = null,
    valueMaxWidth: Dp = 170.dp,
    tabularValue: Boolean = false,
    badge: String? = null,
    tags: List<String> = emptyList(),
    showChevron: Boolean = true,
    enabled: Boolean = true,
    pressed: Boolean = false,
    titleMaxLines: Int = 1,
    trailingBelowTitle: Boolean = false,
    clickLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    // 按下状态驱动一层底色：用 draw 阶段的 Indication 而不是 collectIsPressedAsState，
    // 按压不经过重组，长按多久都稳稳地灰、松手立刻还原。实现统一在 [pressHighlight]。
    val twoLine = subtitle != null
    // 标题 17sp Medium；右侧值比标题小一档（16sp Regular）并压浅一档（[SettingsValue]），
    // 层级由「字号 + 字重 + 颜色」三层拉开（2026-12-28 以「我的」页为全局设置页标准，数值收进 SettingsStyle）。
    val rowTextStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = SettingsStyle.RowTitleSize,
        lineHeight = SettingsStyle.RowTitleLineHeight,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.2).sp,
    )
    val valueTextStyle = rowTextStyle.copy(
        fontSize = SettingsStyle.RowValueSize,
        lineHeight = SettingsStyle.RowValueLineHeight,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.1).sp,
    )

    // 行内布局：标题优先拿宽度、右侧值吃剩余空间（2026-12-21 用户要求：大字体下
    // 「我的」页标题不要被挤成两行，优先完整显示）。Compose 的 Row 会先量非 weight 的
    // 右侧值、最后才把剩余分给 weight 的标题，2.0 下「课表管理」只剩约 59dp、被迫换行；
    // 这里改成自定义 Layout，按「固定部件（图标 / 尾部 / 箭头）→ 标题 → 值」的顺序测量：
    // 标题单行完整占先，值只拿剩下的宽度并省略，绝不反过来把标题挤换行。
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .heldPressHighlight(pressed, RowPressed)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        // 弹窗接管期间关掉行自己的按压指示：那层松手要淡出 120ms，
                        // 和 heldPressHighlight 叠在一起会先深后浅地闪一下。
                        indication = if (pressed) null else pressHighlight(RowPressed),
                        enabled = enabled,
                        onClick = onClick,
                    ).then(
                        if (clickLabel != null) {
                            Modifier.semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = clickLabel
                            }
                        } else {
                            Modifier
                        }
                    )
                } else {
                    Modifier
                }
            )
            // 禁用态整行压淡：标题、值、尾部件一起退到 45%，一眼看出「正在忙，先别点」。
            .then(if (!enabled) Modifier.alpha(0.45f) else Modifier)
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
            // 0：行首图标（28dp 透明占位槽，图标 22dp 居中；不画底框）
            Box {
                if (icon != null) {
                    Box(
                        modifier = Modifier.size(SettingsStyle.IconSlot),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint ?: LocalContentColor.current,
                            modifier = Modifier.size(SettingsStyle.IconSize),
                        )
                    }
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
                        style = rowTextStyle,
                        // 默认标题只占一行、不换行：宽度不够时由右侧值让位，而不是把标题撑成两行。
                        // 仅显式放开行数的行（如第三方组件名）才允许折行，避免大字号下被截断。
                        maxLines = titleMaxLines,
                        softWrap = titleMaxLines > 1,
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
                        style = (if (tabularValue) {
                            valueTextStyle.copy(fontFeatureSettings = TabularDigits)
                        } else {
                            valueTextStyle
                        }).copy(
                            // 折行时按短语均衡断行，避免「2026年8月31 / 日」这种末字掉队。
                            lineBreak = LineBreak.Heading,
                        ),
                        color = valueColor ?: SettingsValue,
                        // 2026-12-28 HIG 审查：单行省略在大字号下把「2026-2027 第1学期」「2026年8月31日」
                        // 都截成半截。值允许折到两行（右对齐），读得全；正常字号下仍是一行。
                        maxLines = 2,
                        textAlign = TextAlign.End,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 4：自定尾部件（开关、渠道胶囊…）
            Box {
                if (trailing != null) trailing()
            }
            // 5：行尾图标（折角表示可继续操作 / 进下一页）。
            // 不画箭头时不占 24dp 槽位，否则纯值行 / 开关行右侧会凭空多出一格空白（2026-12-29 反馈右边不齐）。
            Box(
                modifier = if (showChevron) {
                    Modifier.size(SettingsStyle.ChevronSize)
                } else {
                    Modifier.size(0.dp)
                },
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (showChevron) {
                    Chevron(
                        direction = ChevronDirection.Right,
                        size = ChevronStyle.FoldGlyphSize,
                        tint = ChevronStyle.Tint,
                        modifier = Modifier.size(ChevronStyle.FoldGlyphSize),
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
        // 2026-12-28 HIG 审查：标题与值之间的 8dp / 值与箭头之间 6dp 偏松，右侧值被挤到
        // 「2026-2027 第1…」截断。收紧到 4dp / 2dp 后右侧读数才拿到完整空间，视觉上反而更贴 iOS 的紧凑排布。
        val titleValueGapPx = if (value != null) 8.dp.roundToPx() else 0
        // 值与尾部之间隔 4dp（只有选择器胶囊那类「值 + 图标」并排的行会用到）。
        val valueGapPx = if (value != null && trailing != null) 4.dp.roundToPx() else 0
        // 尾部件与折角并存才需要隔 4dp；只有开关 / 选择器时本身已按光学留白贴右。
        val trailingGapPx = if (trailing != null && showChevron) 4.dp.roundToPx() else 0
        // 无箭头的尾部（开关、选择器图标）与纯值行统一补 7dp 光学留白，和折角尖端对齐。
        val trailingInsetPx = if (trailing != null && !showChevron) {
            SettingsStyle.TrailingEndInset.roundToPx()
        } else {
            0
        }
        val valueInsetPx = if (value != null && trailing == null && !showChevron) {
            SettingsStyle.TrailingEndInset.roundToPx()
        } else {
            0
        }
        // 标题放宽到多行且显式要求让位时，标签退到副标题行右侧：
        // 2.0 字号下组件名占满整行折行，不再被标签挤成省略号（HIG Dynamic Type）。
        val trailingOnSubtitle = titleMaxLines > 1 && trailingBelowTitle &&
            trailing != null && subtitle != null && value == null
        val trailingFixedWidth = if (trailingOnSubtitle) {
            0
        } else {
            trailingPlaceable.width + trailingGapPx + trailingInsetPx
        }
        val fixedWidth = iconPlaceable.width + iconGapPx + titleValueGapPx +
            valueGapPx + valueInsetPx + trailingFixedWidth + chevronPlaceable.width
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
        // 标题先量：拿到它单行所需的完整宽度（最多到 flexibleWidth - 值的最小可见宽度）；
        // 标签让位模式下标题独占整行，不预留尾部件宽度。
        val titleMaxAvailablePx = if (trailingOnSubtitle) {
            flexibleWidth
        } else {
            (flexibleWidth - valueMinPx).coerceAtLeast(0)
        }
        val titlePlaceable = measurables[1].measure(Constraints(maxWidth = titleMaxAvailablePx))
        // 值只吃标题剩下的宽度，并且不超过 valueMaxWidth；不够就折行（最多两行）再省略。
        val valueMaxPx = minOf(
            (flexibleWidth - titlePlaceable.width).coerceAtLeast(0),
            valueMaxWidthPx,
        )
        val valuePlaceable = measurables[3].measure(Constraints(maxWidth = valueMaxPx))
        // 副标题排在标题下方，不越过值占用的区域；标签让位时再让出标签宽度与 8dp 间距。
        val subtitleTrailingPx = if (trailingOnSubtitle) {
            trailingPlaceable.width + 8.dp.roundToPx() +
                SettingsStyle.TrailingEndInset.roundToPx()
        } else {
            0
        }
        val subtitleMaxPx = (flexibleWidth - valuePlaceable.width - subtitleTrailingPx)
            .coerceAtLeast(0)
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
            val titleY = (height - titleBlockHeight) / 2
            // 尾部右缘：仅有尾部时补光学留白贴右；值在尾部左侧；无尾部时值自己按光学留白贴右。
            // 让位模式下标签与说明同排、按光学留白贴右，不再占据标题行宽度。
            val trailingX = if (trailingOnSubtitle) {
                width - SettingsStyle.TrailingEndInset.roundToPx() -
                    (if (showChevron) chevronPlaceable.width else 0) - trailingPlaceable.width
            } else {
                width - trailingInsetPx - trailingGapPx -
                    (if (showChevron) chevronPlaceable.width else 0) - trailingPlaceable.width
            }
            val trailingY = if (trailingOnSubtitle) {
                titleY + titlePlaceable.height + subtitleGapPx +
                    (subtitlePlaceable.height - trailingPlaceable.height) / 2
            } else {
                (height - trailingPlaceable.height) / 2
            }
            val valueX = if (trailing != null) {
                trailingX - valueGapPx - valuePlaceable.width
            } else {
                width - valueInsetPx - chevronPlaceable.width - valueGapPx - valuePlaceable.width
            }

            iconPlaceable.placeRelative(0, (height - iconPlaceable.height) / 2)
            chevronPlaceable.placeRelative(chevronX, (height - chevronPlaceable.height) / 2)
            trailingPlaceable.placeRelative(trailingX, trailingY)
            valuePlaceable.placeRelative(valueX, (height - valuePlaceable.height) / 2)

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
 * 开关行：整行是一个 [Role.Switch] 语义节点 + 热区（读屏念「标题，开关，开 / 关」，
 * 点文字也能切换，与 iOS 设置一致），右侧 [AppSwitch] 只负责外观与动画、不再单独可点。
 */
@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    subtitle: String? = null,
    badge: String? = null,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onValueChange = { next ->
                    // 先落状态再震：关掉「触感反馈」本身时回调已把 AppHaptics 关掉，这一记静默；
                    // 打开时能收到确认的一记轻震（与 AppSwitch 原来的顺序一致）。
                    onCheckedChange(next)
                    AppHaptics.impact(haptic)
                },
            ),
    ) {
        SettingsRow(
            title = title,
            icon = icon,
            iconTint = iconTint,
            subtitle = subtitle,
            badge = badge,
            showChevron = false,
            trailing = {
                AppSwitch(
                    checked = checked,
                    onCheckedChange = null,
                    interactive = false,
                )
            },
        )
    }
}

/** 跳转行：右侧灰字是可选的当前值，行尾是箭头，整行可点。 */
@Composable
fun SettingsNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    value: String? = null,
    valueColor: Color? = null,
    valueMaxWidth: Dp = 170.dp,
    badge: String? = null,
) {
    SettingsRow(
        title = title,
        modifier = modifier,
        icon = icon,
        iconTint = iconTint,
        value = value,
        valueColor = valueColor,
        badge = badge,
        onClick = onClick,
    )
}
