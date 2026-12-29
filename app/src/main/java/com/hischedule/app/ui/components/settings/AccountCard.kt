package com.hischedule.app.ui.components.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.components.Chevron
import com.hischedule.app.ui.components.ChevronDirection
import com.hischedule.app.ui.components.ChevronStyle
import com.hischedule.app.ui.components.ProfileAvatar
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/** 账号卡首行最小高度：56dp 头像 + 上下各 15dp。 */
private val AccountRowMinHeight = 86.dp

/** 账号卡头像直径（我的页账号卡；2026-12-28 先缩到 48dp 后用户反馈偏小，回调到 56dp）。 */
private val AccountAvatarSize = 56.dp

/** 账号卡分隔线左缩进 = 18（行留白）+ 56（头像）+ 14（头像与文字间距）。 */
private val AccountDividerStart = 88.dp

/**
 * 「我的」页首卡：**账号卡**（左 56dp 头像 + 20pt 姓名 / 14pt 副行 + 箭头），整行可点。
 *
 * 替代旧的居中账号区 [AccountHero]（2026-12-28 按 iOS 26 设置页重排）：身份成为第一张
 * 分组卡的首行，下面直接接课表卡。学号、退出登录都不在这里，留在学生账号页。
 *
 * 副行四态：在线「教务在线 · 管理教务账号」、离线「教务离线 · 查看学籍信息」、
 * 未登录「登录教务账号，同步课表成绩」、缓存未就绪「正在读取…」，一律次级灰、只陈述状态。
 * 离线 / 会话过期时（[alertText] 非空），卡片内第二行长出告警行：文案 + 8dp 红点 + 箭头，
 * 点整行去登录页——重新登录的提示与入口只在这里出现一次（2026-12-29 用户定稿）。
 *
 * @param title 姓名；未登录传「未登录」
 * @param subtitle 副行（状态 / 引导）
 * @param subtitleTone 副行颜色，默认 `TextSecondary`（状态文案不染色，告警只走 [alertText]）
 * @param titleColor 标题颜色：已登录 `TextPrimary`；未登录传 `Accent`，让「未登录」读起来是
 *   一个可点的行动入口而不是禁用态灰字（2026-12-28 HIG 审查）
 * @param givenName 姓名去掉姓后的名（`givenNameOf` 取）；null 时头像退回人形占位
 * @param onClick 整行点击；null 时不可点、不显示箭头（账号状态还在读取时）
 * @param alertText 告警行文案；null 不渲染告警行
 * @param onAlertClick 点告警行的动作
 */
@Composable
fun AccountCard(
    title: String,
    subtitle: String?,
    givenName: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitleTone: Color = TextSecondary,
    titleColor: Color = TextPrimary,
    alertText: String? = null,
    onAlertClick: (() -> Unit)? = null,
) {
    SettingsCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AccountRowMinHeight)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = null,
                            indication = pressHighlight(RowPressed),
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(
                    start = SettingsStyle.RowPaddingStart,
                    end = SettingsStyle.RowPaddingEnd,
                    top = 15.dp,
                    bottom = 15.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(
                givenName = givenName,
                size = AccountAvatarSize,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = SettingsStyle.IdentityNameSize,
                    lineHeight = SettingsStyle.IdentityNameLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = SettingsStyle.IdentitySubtitleSize,
                        lineHeight = SettingsStyle.IdentitySubtitleLineHeight,
                        color = subtitleTone,
                        // 2026-12-28 HIG 审查：副行只给 1 行时被截成「…同步课表与…」；
                        // iOS 允许说明文字折两行，这里同样放到 2 行，大字号时整句可读。
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onClick != null) {
                Chevron(
                    direction = ChevronDirection.Right,
                    tint = ChevronStyle.Tint,
                    size = SettingsStyle.ChevronSize,
                )
            }
        }
        if (alertText != null) {
            SettingsDivider(start = AccountDividerStart, end = SettingsStyle.RowPaddingEnd)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SettingsStyle.RowHeight)
                    .clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                        onClick = { onAlertClick?.invoke() },
                    )
                    .padding(
                        start = SettingsStyle.RowPaddingStart,
                        end = SettingsStyle.RowPaddingEnd,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = alertText,
                    // 告警行与设置行标题同档（17sp Medium），整行可点。
                    fontSize = SettingsStyle.RowTitleSize,
                    lineHeight = SettingsStyle.RowTitleLineHeight,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.2).sp,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(DangerInk),
                )
                Spacer(Modifier.width(8.dp))
                Chevron(
                    direction = ChevronDirection.Right,
                    tint = ChevronStyle.Tint,
                    size = SettingsStyle.ChevronSize,
                )
            }
        }
    }
}
