package com.hischedule.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.settings.LocalSettingsDividerInsets
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsDividerInsets
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.ErrorContainer
import com.hischedule.app.ui.theme.OnErrorContainer
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 身份认证卡（校园通行证）：身份归属在上、凭据输入在下，中间沿用一条常规发丝分割线。
 *
 * 什么时候用：**一次校园身份认证**（教务登录页），需要让「给谁认证 / 走哪条通道 /
 * 现在是第几步」始终留在输入区上方，而不是藏在页脚或弹窗里。
 * 什么时候别用：普通设置分组（用 [com.hischedule.app.ui.components.settings.SettingsCard]）、
 * 带图标的一级列表（同上）。
 *
 * 卡片本体沿用 [SettingsCard] 的白底连续曲率圆角与页边距，不另造一套材质；
 * 卡内分割线自动取「无图标」缩进，与 [AuthField] 的文字左缘对齐。
 *
 * @param title 身份头主标题（如「教务系统」），与顶栏校名分工：校名归顶栏，业务归卡头。
 * @param status 通道 / 步骤状态（如「校外 WEBVPN · 已自动接入」「第 2 步 · 企业微信验证」），
 *   带 `liveRegion`，状态变化会被 TalkBack 念出。
 * @param statusLoading 是否在身份头右侧显示转圈（探测通道、续期票据时）。
 */
@Composable
fun CredentialCard(
    title: String,
    status: String,
    modifier: Modifier = Modifier,
    statusLoading: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = AppRadius.continuous(SettingsStyle.CardCorner),
        color = AppSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding),
    ) {
        Column {
            Column(
                modifier = Modifier.padding(
                    start = SettingsStyle.RowPaddingStart,
                    end = SettingsStyle.RowPaddingEnd,
                    top = AppSpacing.Lg,
                    bottom = AppSpacing.Md,
                ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontSize = AppType.Title,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (statusLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(AppSpacing.Lg),
                            strokeWidth = 2.dp,
                            color = Accent,
                        )
                    }
                }
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = status,
                    fontSize = AppType.BodySmall,
                    color = TextSecondary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            CompositionLocalProvider(
                LocalSettingsDividerInsets provides SettingsDividerInsets(
                    SettingsStyle.DividerStartNoIcon,
                    SettingsStyle.DividerEnd,
                ),
            ) {
                SettingsDivider()
                content()
            }
        }
    }
}

/**
 * 字段级 / 卡片外错误行：`ErrorContainer` 浅底 + 警告三角 + `OnErrorContainer` 文案，
 * 不只靠红色区分（`accessibility.md › Vision`）。
 *
 * 什么时候用：表单里某一行明确归属的错误（贴在对应 [AuthField] 下方，分隔线之前），
 * 以及归属不明的网络 / 服务端错误（贴在卡片下方）。
 * 什么时候别用：需要用户决策的提示（用 `AppDialog` / 页内横条）。
 *
 * 带 `liveRegion`，TalkBack 会主动念出错误；`startPadding` / `endPadding` 让它既能对齐
 * 卡内文字左缘，也能对齐卡外屏幕留白。
 */
@Composable
fun InlineFieldError(
    message: String,
    modifier: Modifier = Modifier,
    startPadding: Dp = SettingsStyle.RowPaddingStart,
    endPadding: Dp = SettingsStyle.RowPaddingEnd,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startPadding, end = endPadding, bottom = AppSpacing.Sm)
            .clip(AppRadius.fixed(AppRadius.Chip))
            .background(ErrorContainer)
            .padding(horizontal = AppSpacing.Sm, vertical = AppSpacing.Xs)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = AppIcons.AlertTriangle,
            contentDescription = null,
            tint = DangerInk,
            modifier = Modifier.size(AppSpacing.Lg),
        )
        Spacer(Modifier.width(AppSpacing.Xs))
        Text(
            text = message,
            fontSize = AppType.BodySmall,
            color = OnErrorContainer,
        )
    }
}
