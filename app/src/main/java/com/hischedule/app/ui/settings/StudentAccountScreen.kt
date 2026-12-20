package com.hischedule.app.ui.settings

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hischedule.app.scraper.JwAccount
import com.hischedule.app.scraper.JwAccountStore
import com.hischedule.app.scraper.JwProfileStore
import com.hischedule.app.scraper.JwProfileSync
import com.hischedule.app.scraper.JwSchool
import com.hischedule.app.scraper.JwSchools
import com.hischedule.app.scraper.JwStudentProfile
import com.hischedule.app.scraper.JwTicketStore
import com.hischedule.app.ui.AccountStatus
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AvatarPresence
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.PrimaryPillButton
import com.hischedule.app.ui.components.ProfileAvatar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.TextActionButton
import com.hischedule.app.ui.components.confirm
import com.hischedule.app.ui.components.givenNameOf
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 状态文字不再配圆点：在线绿点 / 离线灰点由头像右下角表达，离线另有一行文字提示。 */

/**
 * 学生账号页（`ROUTE_ACCOUNT`）：从「我的」第一张卡（已登录态）点进来的社交平台式主页。
 *
 * 结构：身份头（彩底字标头像 + 状态点：在线绿点 / 离线灰点 + 姓名 + 学号（不挂 @）；状态点是唯一
 * 状态标记，离线时多一行灰色「离线 · 需重新登录」文字）→ 学籍信息卡
 * （学院 / 专业 / 年级 / 班级，拿不到的字段整行隐藏；学号、姓名已在身份头展示，不重复）→ 退出登录。
 *
 * 离线时身份头下方多一段说明 + 「重新登录」主按钮；退出登录走贴底确认面板，
 * 确认后由 [onLogout] 清账号并回到「我的」。
 *
 * 不做：课表 / 课程 / 成绩统计（各自功能页里看）、清除登录缓存（统一走退出登录）。
 */
@Composable
fun StudentAccountScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
    refreshSignal: Int = 0,
) {
    val context = LocalContext.current
    // 账号真实状态：全 App 唯一一份，和成绩 / 考试 / 空教室 / 我的页同步。
    val accountStatus by vm.accountStatus.collectAsState()
    LaunchedEffect(Unit) { vm.syncAccountSession(context) }
    val school = remember {
        JwSchools.all.firstOrNull { it.native != null } ?: JwSchools.all.first()
    }
    val scope = rememberCoroutineScope()
    val glassSheet = LocalGlassSheetHost.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var state by remember { mutableStateOf(readAccountState(context, school)) }
    var refreshing by remember { mutableStateOf(false) }

    fun reload() {
        state = readAccountState(context, school)
    }

    LaunchedEffect(refreshSignal) {
        reload()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) reload()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val account = state.account
    val user = account?.user.orEmpty()
    val profile = state.profile
    // 以共享账号状态为准；只有核验中（Unknown）才用本机票据作为过渡显示。
    val online = account != null && when (accountStatus) {
        AccountStatus.Online -> true
        AccountStatus.Offline, AccountStatus.NotSignedIn -> false
        AccountStatus.Unknown -> state.online
    }
    val name = profile?.name?.takeIf { it.isNotBlank() }
    val displayName = name ?: user.ifBlank { "未登录" }
    val missingProfile = profile == null || profile.name.isBlank()

    fun refreshProfile(force: Boolean) {
        if (user.isBlank() || refreshing || !online) return
        refreshing = true
        scope.launch {
            withContext(Dispatchers.IO) {
                runCatching { JwProfileSync.refresh(context, school, user, force = force) }
            }
            refreshing = false
            reload()
        }
    }

    // 在线时补拉学籍：没缓存 / 缓存过期 / 上次没拿到姓名，都静默拉一次（拉不到不影响页面）。
    LaunchedEffect(user, online) {
        if (user.isBlank() || !online) return@LaunchedEffect
        val cached = JwProfileStore.load(context, user)
        if (cached == null || cached.isStale() || cached.name.isBlank()) {
            refreshing = true
            val fetched = withContext(Dispatchers.IO) {
                runCatching { JwProfileSync.refresh(context, school, user, force = false) }.getOrNull()
            }
            refreshing = false
            if (fetched != null) reload()
        }
    }

    val infoRows = buildList {
        profile?.college?.takeIf { it.isNotBlank() }?.let { add("学院" to it) }
        profile?.major?.takeIf { it.isNotBlank() }?.let { add("专业" to it) }
        profile?.grade?.takeIf { it.isNotBlank() }?.let { add("年级" to it) }
        profile?.className?.takeIf { it.isNotBlank() }?.let { add("班级" to it) }
    }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "学生账号",
                onBack = onBack,
            )
        },
        contentPadding = PaddingValues(
            top = AppSpacing.Xl,
            bottom = AppSpacing.Xxl,
        ),
    ) {
        // ------------------------------------------------------------ 身份头
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 彩底头像按名字稳定取色，与我的页账号区同一规格（2026-12-19 用户嫌白底太单调）。
            // 状态点描边由头像组件自己取页面底色，标记压在头像圆里；离线换灰点，未登录（无账号）不叠点。
            ProfileAvatar(
                givenName = givenNameOf(name),
                presence = when {
                    account == null -> null
                    online -> AvatarPresence.Online
                    else -> AvatarPresence.Offline
                },
                size = 72.dp,
            )
            Spacer(Modifier.height(AppSpacing.Md))
            Text(
                text = displayName,
                fontSize = AppType.Hero,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = SettingsStyle.ScreenPadding),
            )
            Spacer(Modifier.height(AppSpacing.Xs))
            Text(
                text = if (user.isBlank()) "未登录" else user,
                fontSize = AppType.BodySmall,
                color = TextSecondary,
            )
            // 在线时不再显示「圆点 + 在线」：绿点已经贴在头像右下角，文字和第二个圆点
            // 都是重复信息（2026-12-17 用户要求去掉）。离线才补一行文字说明。
            if (account != null && !online) {
                Spacer(Modifier.height(AppSpacing.Sm))
                Text(
                    text = "离线 · 需重新登录",
                    fontSize = AppType.BodySmall,
                    color = TextSecondary,
                )
            }
        }

        // ------------------------------------------------------------ 离线提示
        if (account != null && !online) {
            Spacer(Modifier.height(AppSpacing.Lg))
            Text(
                text = "登录状态已过期，重新登录后可查看最新成绩与考试",
                fontSize = AppType.BodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsStyle.ScreenPadding),
            )
            Spacer(Modifier.height(AppSpacing.Md))
            PrimaryPillButton(
                text = "重新登录",
                onClick = onOpenLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsStyle.ScreenPadding),
            )
        }

        Spacer(Modifier.height(AppSpacing.Xl))

        // ------------------------------------------------------------ 学籍信息
        SettingsCard(
            title = "学籍信息",
            dividerStart = SettingsStyle.DividerStartNoIcon,
        ) {
            infoRows.forEachIndexed { index, (label, value) ->
                if (index > 0) SettingsDivider()
                SettingsRow(
                    title = label,
                    value = value,
                    valueColor = TextPrimary,
                    valueMaxWidth = 240.dp,
                    showChevron = false,
                )
            }
            if (infoRows.isEmpty()) {
                SettingsRow(
                    title = "状态",
                    value = if (account == null) "未登录" else "暂未获取学籍信息",
                    showChevron = false,
                )
            }
            if (missingProfile && online && account != null) {
                SettingsDivider()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.Lg, vertical = AppSpacing.Md),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    TextActionButton(
                        text = if (refreshing) "获取中…" else "重新获取学籍信息",
                        enabled = !refreshing,
                        contentColor = Accent,
                        emphasized = true,
                        onClick = { refreshProfile(force = true) },
                    )
                }
            }
        }

        Spacer(Modifier.height(SettingsStyle.CardGap))

        // ------------------------------------------------------------ 退出登录
        SettingsCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SettingsStyle.RowHeight)
                    .clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                    ) {
                        glassSheet?.confirm(
                            title = "退出登录",
                            onConfirm = { onLogout() },
                            note = "退出后本机不再保留学号和密码，下次需重新登录并完成企业微信验证。已导入的课表、成绩和考试不受影响。",
                            confirmText = "退出登录",
                            destructive = true,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "退出登录",
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.Medium,
                    color = DangerInk,
                )
            }
        }
    }
}

/** 本页要读的一份状态：账号、是否在线（有未过期票据）、缓存资料。 */
private data class AccountPageState(
    val account: JwAccount?,
    val online: Boolean,
    val profile: JwStudentProfile?,
)

private fun readAccountState(context: Context, school: JwSchool): AccountPageState {
    val account = JwAccountStore.load(context) ?: return AccountPageState(null, false, null)
    val online = school.routes.any { route ->
        JwTicketStore.load(context, route.casLoginUrl, account.user) != null
    }
    return AccountPageState(
        account = account,
        online = online,
        profile = JwProfileStore.load(context, account.user),
    )
}
