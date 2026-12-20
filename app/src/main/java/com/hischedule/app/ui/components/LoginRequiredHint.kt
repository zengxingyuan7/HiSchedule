package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 需要教务会话才能显示的空态：本页线稿图标 + 一句说明 + 「去登录」文字入口。
 *
 * 什么时候用：考试 / 成绩 / 空教室三页的**无数据**空态——它们的数据全靠教务会话抓取，
 * 没登录时说「还没有 X」是把「没登录」谎报成「没数据」。有本地缓存时不走这里，照常显示缓存。
 *
 * 什么时候别用：课表类空态用 [com.hischedule.app.ui.design.EmptyScheduleHint]；
 * 加载中 / 失败用 [HintSlot] + [com.hischedule.app.ui.design.CenteredHint]。
 *
 * @param verb 拼进文案的动作短句：「查看考试安排」/「查看成绩」/「查询空教室」。
 * @param expired 调用方按**真实会话态**传入：确认会话失效（请求被打回登录页 / 票据被拒）才传 true。
 *   **不要**用「本机存过账号」来推断——刚登录成功时账号已经落盘、但缓存还没拉回来，
 *   那种情况说「登录已过期」是谎报（2026-12-20 用户反馈：首启登录后成绩 / 考试页仍显示已过期）。
 * @param onLogin 由调用方接 `openLogin(ROUTE_XXX)`；登录成功后 AppRoot 按 origin 回来源页并补刷。
 */
@Composable
fun LoginRequiredHint(
    icon: ImageVector,
    verb: String,
    onLogin: () -> Unit,
    expired: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyHint(
            icon = icon,
            text = if (expired) {
                "登录已过期，重新登录后可$verb"
            } else {
                "登录教务后可$verb"
            },
        )
        Spacer(Modifier.height(AppSpacing.Sm))
        Text(
            text = "去登录",
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            color = Accent,
            modifier = Modifier.noRippleClick(onLogin),
        )
    }
}

/**
 * 页面内的会话失效提示条：缓存还在、但刷新失败时的安静反馈。
 *
 * 什么时候用：考试 / 成绩页**已有本地缓存**，用户点刷新时会话失效——缓存照常显示，
 * 在列表顶部挂这一行「登录已过期，去登录」。它取代原来那条全局 Snackbar：
 * Snackbar 一闪而过、和页面内容没有归属关系，行内这一条跟着列表走，点刷新失败
 * 用户也能立刻明白「数据是旧的、更新要重新登录」，不会以为刷新成功但数据没变。
 *
 * 什么时候别用：缓存为空时用 [LoginRequiredHint]（那档整页都是引导，没有列表可挂）。
 * 网络 / 解析失败仍走 Snackbar 报具体原因，别用本组件把真错误也说成登录问题。
 *
 * 只在**已确认会话失效**时调用（调用点都判过共享账号状态为 `Offline`），
 * 文案固定写「已过期」，不再用「本机存过账号」反推。
 *
 * @param verb 拼进文案的动作短句：「更新考试安排」/「更新成绩」。
 * @param onLogin 由调用方接 `openLogin(ROUTE_XXX)`。
 */
@Composable
fun SessionExpiredBanner(
    verb: String,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "登录已过期，重新登录可$verb",
            fontSize = AppType.BodySmall,
            color = TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "去登录",
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            color = Accent,
            modifier = Modifier.noRippleClick(onLogin),
        )
    }
}
