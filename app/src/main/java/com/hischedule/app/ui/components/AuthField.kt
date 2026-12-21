package com.hischedule.app.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/** 左侧固定标签的宽度：三个字「验证码」刚好排下，右边输入区不用跟着文字长短挪位。 */
private val AuthFieldLabelWidth = 44.dp

/** 禁用行（二次认证时锁住的学号 / 密码）的压暗程度。 */
private const val AuthFieldDisabledAlpha = 0.5f

/** 占位文字比正文淡一档，又比禁用行实一点。 */
private const val AuthFieldPlaceholderAlpha = 0.55f

/**
 * 卡片表单行：左侧固定标签 + 右侧无边框输入 + 可选尾部部件。
 *
 * 什么时候用：**登录页**这类把两三个输入装进一张白卡（[com.hischedule.app.ui.components.settings.SettingsCard]）的表单。
 * 什么时候别用：设置页里的行内输入（用 `FormRow` + `InlineTextField`）、搜索框。
 *
 * 版式（2026-12-17 登录页改版，跟软件现有白卡 + 发丝线风格统一）：
 * - 自己**不画底板、不画边框**，行高与内缩取 [SettingsStyle]，和外层卡片、分割线对齐；
 * - 标签常驻左侧（「学号 / 密码 / 验证码」），聚焦时标签转 `Accent`，出错转 `DangerInk`；
 * - 输入区无框，光标用 `Accent`，出错用 `DangerInk`；
 * - 禁用（二次认证锁住账密两行）：标签与内容一起压暗，不另铺底色；
 * - 尾部可放密码显隐、图片验证码、发送 / 倒计时文字动作。
 *
 * @param label 左侧常驻标签（学号 / 密码 / 验证码）
 * @param placeholder 输入为空时的引导语，留空表示不放占位
 * @param trailing 输入区右侧的附加部件（密码显隐按钮 / 验证码图 / 发送文字动作）
 * @param focusRequester 需要自动聚焦时传（图片验证码出现、二次认证发出验证码后）
 * @param isError 出错时标签与光标转红（错误文案由页面统一放一行）
 */
@Composable
fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    /** 输入文字的字距：验证码这类逐位字符需要拉开一点。 */
    letterSpacing: TextUnit = TextUnit.Unspecified,
    trailing: (@Composable () -> Unit)? = null,
    focusRequester: FocusRequester? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val labelColor = when {
        !enabled -> TextSecondary.copy(alpha = AuthFieldDisabledAlpha)
        isError -> DangerInk
        focused -> Accent
        else -> TextSecondary
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SettingsStyle.RowHeight)
            .padding(
                start = SettingsStyle.RowPaddingStart,
                end = SettingsStyle.RowPaddingEnd,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = AppType.BodySmall,
            color = labelColor,
            maxLines = 1,
            // 最小宽度：1.0 字号仍是 44dp，大字号下标签按实际宽度撑开不裁字。
            modifier = Modifier.widthIn(min = AuthFieldLabelWidth),
        )
        Spacer(Modifier.width(AppSpacing.Md))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                fontSize = AppType.RowTitle,
                color = if (enabled) {
                    TextPrimary
                } else {
                    TextSecondary.copy(alpha = AuthFieldDisabledAlpha)
                },
                letterSpacing = letterSpacing,
            ),
            cursorBrush = SolidColor(if (isError) DangerInk else Accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            modifier = Modifier
                .weight(1f)
                .then(
                    if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
                ),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            fontSize = AppType.RowTitle,
                            color = TextSecondary.copy(
                                alpha = if (enabled) {
                                    AuthFieldPlaceholderAlpha
                                } else {
                                    AuthFieldDisabledAlpha * 0.7f
                                },
                            ),
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        if (trailing != null) {
            Spacer(Modifier.width(AppSpacing.Sm))
            trailing()
        }
    }
}
