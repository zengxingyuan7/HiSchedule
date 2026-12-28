package com.hischedule.app.ui.settings

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ProfileAvatar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.confirm
import com.hischedule.app.ui.components.givenNameOf
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.TabularDigits
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 身份行头像直径（本页比「我的」账号卡大一档；2026-12-28 先缩到 52dp 后回调到 60dp）。 */
private val AccountPageAvatarSize = 60.dp

/** 学籍卡与退出卡之间的竖向间隔（2026-12-28 随参考图口径与全局 CardGap 一起收到 16dp）。 */
private val AccountPageCardGap = 16.dp

/**
 * 学生账号页（`ROUTE_ACCOUNT`）：从「我的」账号卡点进来的二级页（2026-12-28 v3 重排）。
 *
 * 结构：
 * - 顶栏沿用 [PageTopBar] 原样式：左玻璃返回圆钮 + 居中 17pt SemiBold「学生账号」+
 *   右上玻璃刷新圆钮（点击重新获取学籍，刷新中转圈，离线时置灰）；
 * - 身份行直接坐在灰底上（不进卡片）：64dp 头像 + 20pt 姓名 + 14pt 学号（只显示数字）；
 * - 「学籍信息」分组：子页普通行，无图标、无箭头——左侧标签黑色 17pt、右侧值次级灰 17pt
 *   （学院 / 专业 / 年级 / 班级，拿不到的字段整行隐藏；一个都没有时只显示「状态」一行）；
 * - 底部独立「退出登录」卡（红字居中，走现有贴底确认面板）+ 卡下 13pt 说明。
 *
 * 本页不显示登录过期提示，也不设「重新登录」「重新获取学籍信息」按钮或学籍告警卡；
 * 学号在身份行副行显示，学籍卡里不再重复。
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
    val name = profile?.name?.takeIf { it.isNotBlank() }
    val displayName = name ?: user.ifBlank { "未登录" }
    val online = account != null && when (accountStatus) {
        AccountStatus.Online -> true
        AccountStatus.Offline, AccountStatus.NotSignedIn -> false
        AccountStatus.Unknown -> state.online
    }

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
                // 刷新入口只留顶栏右上圆钮：在线且拿到学号才可点；转圈复用顶栏自带的等待逻辑。
                actionIcon = AppIcons.Refresh,
                actionIconDescription = "重新获取学籍信息",
                actionIconEnabled = online && user.isNotBlank() && !refreshing,
                actionIconRotating = refreshing,
                onActionIcon = { refreshProfile(force = true) },
            )
        },
        contentPadding = PaddingValues(
            top = 4.dp,
            bottom = AppSpacing.Xxl,
        ),
        spacing = 0.dp,
    ) {
        // ------------------------------------------------------------ 身份行（灰底直排）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = SettingsStyle.ScreenPadding + 4.dp,
                    end = SettingsStyle.ScreenPadding + 4.dp,
                    top = 6.dp,
                    bottom = 16.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(
                givenName = givenNameOf(name),
                size = AccountPageAvatarSize,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    fontSize = SettingsStyle.IdentityNameSize,
                    lineHeight = SettingsStyle.IdentityNameLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // 学号只显示数字，不加「账号：」前缀。
                if (user.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = user,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = SettingsStyle.IdentitySubtitleSize,
                            lineHeight = SettingsStyle.IdentitySubtitleLineHeight,
                            fontFeatureSettings = TabularDigits,
                        ),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // ------------------------------------------------------------ 学籍信息（左文字 · 右信息）
        SettingsCard(
            title = "学籍信息",
            dividerStart = SettingsStyle.DividerStartNoIcon,
        ) {
            infoRows.forEachIndexed { index, (label, value) ->
                if (index > 0) SettingsDivider()
                SettingsRow(
                    title = label,
                    value = value,
                    valueMaxWidth = 240.dp,
                    tabularValue = true,
                    showChevron = false,
                )
            }
            // 拿不到任何学籍字段时只保留一行状态，不做额外提示或告警。
            if (infoRows.isEmpty()) {
                SettingsRow(
                    title = "状态",
                    value = if (account == null) "未登录" else "暂未获取学籍信息",
                    showChevron = false,
                )
            }
        }

        Spacer(Modifier.height(AccountPageCardGap))

        // ------------------------------------------------------------ 退出登录
        SettingsCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SettingsStyle.RowHeight)
                    .clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                    ) {
                        glassSheet?.confirm(
                            title = "退出登录",
                            onConfirm = { onLogout() },
                            note = "退出后本机不再保留学号和密码，下次需重新登录。",
                            confirmText = "退出登录",
                            destructive = true,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "退出登录",
                    // 与「我的」页设置行标题同一档（2026-12-28 全局设置页标准）。
                    fontSize = SettingsStyle.RowTitleSize,
                    lineHeight = SettingsStyle.RowTitleLineHeight,
                    fontWeight = FontWeight.Medium,
                    color = DangerInk,
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "退出后本机不再保留学号与密码，下次需重新登录。\n已导入的课表、成绩和考试不受影响。",
            fontSize = AppType.BodySmall,
            lineHeight = 18.sp,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = SettingsStyle.ScreenPadding + 4.dp),
        )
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
    val online = JwTicketStore.loadBound(context, school, account.user) != null
    return AccountPageState(
        account = account,
        online = online,
        profile = JwProfileStore.load(context, account.user),
    )
}
