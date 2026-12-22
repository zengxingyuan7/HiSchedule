package com.hischedule.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 表单行：左边标签、右边内容，右侧可带箭头。行高与设置页单行一致，
 * 取 [SettingsStyle.RowHeight]，不随行尾部件的尺寸浮动。
 *
 * 右侧那根对齐线由两种行共同决定：
 * - 带箭头的行（`chevron = true`）：箭头贴在最右边；
 * - 键盘输入行（`inputRow = true`）：什么也不画，但**留出和箭头等宽的一列**，
 *   让输入值和提示词的右边缘停在箭头行的值那一条线上。
 * 其余行（选择器、菜单这类非键盘输入）不留空列，内容直接贴到最右边——
 * 它们右边没有东西，硬留 30dp 会读成「这里缺了个箭头」。
 *
 * 行内不画分隔线——整页每行一条线会让表单看起来碎成一格一格。
 * 需要分组时由页面自己插一条缩进线；放进白卡里的页面（AddCourseScreen）改用卡片间的分组，
 * 行与行之间是卡片内那条发丝线，见 [horizontalPadding]。
 *
 * @param horizontalPadding 行首/行尾留白。平铺在页面上时是 20dp（离屏幕边就是 20dp）；
 * 放进白卡（卡外再留 16dp）时传 16dp，文字最终距屏幕边 32dp，和设置页的分组列表对齐。
 * @param trailing 行尾那一列里画什么（如「点开候选」的折叠箭头）。给了就占用 [chevron] /
 *        [inputRow] 预留的同一列，输入框右边缘位置不变。默认 null：只留空列或普通右箭头，
 *        现有调用点都不传，行为不变。
 */
@Composable
fun FormRow(
    label: String,
    chevron: Boolean = false,
    inputRow: Boolean = false,
    onClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 20.dp,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 按压反馈与设置行同一套（整块浅灰、无涟漪）：同一张卡里的「通道」和
            // 关于页的「更新渠道」是同一个动作，反馈不能一个涟漪一个色块。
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
            // 和设置页单行一样以 58dp 为下限：原来用 vertical = 19.dp 撑高度，
            // 行内放 40dp 的下箭头时整行被顶到 78dp，放 30dp 的普通箭头又只有 68dp，
            // 同一张卡里的行高忽高忽低。定下限后常规尾部件都落在同一行高上；
            // 系统字号放大时行能跟着文字长高（Dynamic Type），不会裁字。
            .heightIn(min = SettingsStyle.RowHeight)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(end = 16.dp),
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
        // 行尾那一列：箭头行放箭头，键盘输入行留空 / 交给 trailing，三者同宽，右侧内容才对得齐。
        // 非键盘输入行不占这一列（内容直接贴最右），理由见上面 KDoc。
        if (chevron || inputRow || trailing != null) {
            Box(
                modifier = Modifier.width(ChevronStyle.Size),
                contentAlignment = Alignment.CenterEnd,
            ) {
                when {
                    trailing != null -> trailing()
                    chevron -> Chevron(
                        direction = ChevronDirection.Right,
                        tint = ChevronStyle.Tint,
                    )
                }
            }
        }
    }
}

/**
 * 行内的输入框：右对齐、无边框。空值时右侧可以有一句浅灰占位（[placeholder]）。
 *
 * 字号比左侧标签小一档（bodyLarge 16 → bodyMedium 14），颜色默认走次级灰：
 * 一行里「标签」是这条要填什么，「值」是已经填进去的内容，右侧整体退后半档，
 * 一列扫下来先读到的是左侧的标签。需要强调时由调用方传 [valueColor] 覆盖。
 *
 * @param placeholder 空值时贴着右端的提示词，例如「请输入课程名称」。它画在输入框里面、
 *        不占宽度也不吃触摸——点提示词就是点输入框，直接就进入输入状态。
 *        聚焦后自动隐藏，免得和光标叠在一起。
 */
@Composable
fun InlineTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    // 输入文字色：默认次级灰，和右侧那列「已填内容」同一档。
    valueColor: Color = TextSecondary,
    // 密码这类要遮起来的内容：传 PasswordVisualTransformation()。
    visualTransformation: VisualTransformation = VisualTransformation.None,
    // 还没轮到填的时候（例：验证码没发出去之前）压成更浅的一档，且不可编辑。
    enabled: Boolean = true,
    placeholder: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = if (enabled) valueColor else valueColor.copy(alpha = 0.4f),
            textAlign = TextAlign.End,
        ),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        visualTransformation = visualTransformation,
        // 光标统一用 App 区别色蓝（和搜索框、地址栏一致），不用主题黑。
        cursorBrush = SolidColor(Accent),
        interactionSource = interaction,
        modifier = modifier,
        decorationBox = { inner ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                if (placeholder != null && value.isEmpty() && !focused) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        // 占位是有效提示，用实色次级灰；不叠 alpha（2026-12-21 C2）。
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                }
                inner()
            }
        },
    )
}
