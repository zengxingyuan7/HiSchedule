package com.hischedule.app.ui.components.settings

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.AvatarPresence
import com.hischedule.app.ui.components.ProfileAvatar
import com.hischedule.app.ui.components.noRippleClick
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/** 头像直径：与 `StudentAccountScreen` 身份头同尺寸，两页切换时头像不跳。 */
private val HeroAvatarSize = 72.dp

/** 整块的高度留白：上没有顶栏、下接第一张卡，上下各给 12dp 加上外面 20/24 的间隙。 */
private val HeroPaddingV = AppSpacing.Md

/**
 * 我的页顶部的账号区：**居中头像 + 姓名 + 一行副行**，整块可点。
 *
 * 取代原来的「我的」大标题和卡内一行的账号行（2026-12-18 用户指定：中间是头像、下面是名字）。
 * 它不是卡片：直接坐在页面灰底上，与下面的设置卡形成「身份区 / 设置区」两段。
 *
 * 姓名之下最多一行副行：在线纯学号（不挂 @）、离线 `WarningInk` 重登提示；
 * **未登录时不显示副行**（2026-12-19 用户要求：只留头像 + 姓名，删掉引导语小字）。
 * **学籍摘要不再出现在这里**
 * （2026-12-18 用户：「字太多了，都有三行字了」）：专业 / 学院 / 年级是账号页的内容，
 * 我的页只要「这是我 + 学号」就够。
 * **正常态不写「在线」**：在线标记只有头像右下角那枚绿点（与 `ProfileAvatar` 的既有约定一致）；
 * 离线时同一位置换灰点（有账号身份就有点，未登录才没有点）。
 *
 * 离线 / 未登录时不额外放按钮：居中结构里塞一枚主按钮会破坏对称，整块点击本身就是动作
 * （由调用方决定去账号页还是登录页）。
 *
 * 什么时候别用：需要「一行图标 + 标题 + 右侧值」的设置项用 `SettingsRow`；
 * 需要卡内左对齐的账号行不要再回来抄一份，这一页只有这一种账号形态。
 *
 * @param title 姓名；未登录传「未登录」
 * @param subtitle 副行（状态位）：在线纯学号（不挂 @）/ 离线「离线 · 需重新登录」；未登录传 null 不渲染副行
 * @param subtitleTone 副行颜色：正常 `TextSecondary`，离线提示传 `WarningInk`
 * @param givenName 姓名去掉姓后的名（`givenNameOf` 取）；null 时头像退回人形占位
 * @param online 是否有有效票据：决定头像右下角是绿点还是灰点
 * @param signedIn 是否已登录：决定标题用主文字色还是次级灰，未登录时头像不叠点
 */
@Composable
fun AccountHero(
    title: String,
    subtitle: String?,
    givenName: String?,
    online: Boolean,
    signedIn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitleTone: Color = TextSecondary,
) {
    // 可点区域**只包住内容**，不通栏：Column 按内容宽收紧、整块在页面里居中。
    // 之前 fillMaxWidth + 左右 16dp 内缩，按下去是「一整块灰卡」（屏宽 - 32dp × 约 130dp），
    // 比头像本身宽出一大截，反馈看着像多了一张卡片（2026-12-18 用户指出）。
    // 现在块宽 = 头像与两行文字里最宽的那个 + 两侧 16dp，按下去是「刚好托住账号信息」的一块。
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        // 上限收到屏宽 - 32dp：万一某条提示语很长，省略号落在屏幕边之内。
        val heroMaxWidth = maxWidth - SettingsStyle.ScreenPadding * 2
        Column(
            modifier = Modifier
                .widthIn(max = heroMaxWidth)
                // 点击仍生效，但**不给底色反馈**（2026-12-18 用户：「把账号的卡片式按压反馈去掉」）。
                // 之前是 pressHighlight + 20dp 圆角裁切，按下去会在头像和名字后面浮出一块灰卡；
                // 这块区域本来就不是卡片，凭空多出一块圆角色块读起来像页面里插了张卡。
                // 用 noRippleClick（文字入口那一档）而不是 pressHighlight（整行那一档）。
                .noRippleClick(onClick)
                .padding(horizontal = AppSpacing.Lg, vertical = HeroPaddingV),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 72dp 彩底头像按名字稳定取色（2026-12-19 用户嫌白底太单调），不套描边环：
            // 描边只会压在右下角绿点旁边、把在线标记挤成一粒带边的小点。
            // 绿点描边由头像组件自己取页面底色，从彩底上干净切出。
            ProfileAvatar(
                givenName = givenName,
                presence = when {
                    !signedIn -> null
                    online -> AvatarPresence.Online
                    else -> AvatarPresence.Offline
                },
                size = HeroAvatarSize,
            )

            Spacer(Modifier.height(AppSpacing.Sm))
            Text(
                text = title,
                fontSize = AppType.Hero,
                fontWeight = FontWeight.SemiBold,
                color = if (signedIn) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // 未登录时副行为 null：连间距一起不渲染，账号区只剩头像 + 姓名两件。
            if (subtitle != null) {
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = subtitle,
                    fontSize = AppType.BodySmall,
                    color = subtitleTone,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // 宽度上限由外层 widthIn 兜住；这里再留 8dp，文字不贴块的左右边。
                    modifier = Modifier.padding(horizontal = AppSpacing.Sm),
                )
            }
        }
    }
}
