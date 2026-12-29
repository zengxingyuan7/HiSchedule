package com.hischedule.app.ui.settings

import android.content.Context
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hischedule.app.domain.displayName
import com.hischedule.app.scraper.JwAccount
import com.hischedule.app.scraper.JwAccountStore
import com.hischedule.app.scraper.JwProfileStore
import com.hischedule.app.scraper.JwProfileSync
import com.hischedule.app.scraper.JwSchools
import com.hischedule.app.scraper.JwTicketStore
import com.hischedule.app.ui.AccountStatus
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.givenNameOf
import com.hischedule.app.ui.components.settings.AccountCard
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsNavRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.settings.SettingsSwitchRow
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.LocalIsLandscape
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.LocalAppColors
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 「我的」页：iOS 26 设置式分组卡片（2026-12-28 重排）。
 *
 * 顶部 34/41 Bold 左对齐大标题「我的」；页面灰底上三张 26pt 圆角白卡：
 * ① 账号卡（左 60dp 头像 + 姓名 / 状态副行 + 箭头，离线时卡内长告警行）→
 * ② 课表卡（课表管理 / 开学日期 / 教学周数 / 上课时间 / 显示非本周课程开关）→
 * ③ 通用卡（设置 / 备份与恢复 / 关于）。
 *
 * 图标为 22dp 无底框中性灰线性图标（浅色 #636366 / 深色 #98989D），不上色，文字承担语义。
 * 「显示非本周课程」从课表页「+」菜单迁回本卡末尾（固定 [AppIcons.Eye]，不随开关切换）。
 * 顶部不再有悬浮「⋯」菜单：登录 / 查看账号都走账号卡，「退出登录」只留在学生账号页。
 * 页面滚动时不再淡入内联顶栏标题（2026-12-28 用户要求去掉）。
 */
@Composable
fun MineScreen(
    vm: ScheduleViewModel,
    /** 打开独立教务登录页（未登录点账号卡 / 离线点下方告警行）。 */
    onOpenLogin: () -> Unit = {},
    /** 打开学生账号页（已登录点账号卡，含离线时查看学生信息）。 */
    onOpenAccount: () -> Unit = {},
    /** 账号状态变化信号（登录成功 / 退出登录 / 从二级页返回时递增，触发重读首卡）。 */
    refreshSignal: Int = 0,
    onOpenSemester: () -> Unit = {},
    onOpenStartDate: () -> Unit = {},
    onOpenWeeks: () -> Unit = {},
    onOpenTimetable: () -> Unit = {},
    /** 进入「设置」二级页（通用偏好集中处，固定入口）。 */
    onOpenSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    /** 进入「备份与恢复」子页（导出 / 恢复两个动作在里面）。 */
    onOpenBackup: () -> Unit = {},
) {
    val settings by vm.settings.collectAsState()
    // 这一页的课表信息跟着「当前课表」走：课表管理 / 开学日期 / 教学周数显示的、改的
    // 都是用户选中的那张。
    val semester = vm.selectedSemester.collectAsState().value
    // 账号真实状态（全 App 唯一一份，与成绩 / 考试 / 空教室 / 学生账号页共享）。
    val accountStatus by vm.accountStatus.collectAsState()
    // 核验时网络 / 服务端不可达：Unknown + 这个标记 = 现在连不上教务，不能显示「在线」。
    val accountCheckUnreachable by vm.accountCheckUnreachable.collectAsState()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    // 账号状态不能在组合里同步读：解密密码 / 票据要碰 Android Keystore。AppRoot 冷启动时
    // 已在后台预热并写好缓存（JwAccountStateCache），这里先拿缓存直接画；缓存还没就绪的窗口
    // 只留占位，读完自动刷新。
    var jwState by remember { mutableStateOf(JwAccountStateCache.snapshot) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { jwState = JwAccountStateCache.refresh(context) }
                // 回到前台重新核验一次：断网 / 恢复网络后「在线 / 离线」当次就能翻过来。
                vm.syncAccountSession(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 进入「我的」也核验一次（切 tab 不触发 Activity 的 ON_RESUME）。
    LaunchedEffect(Unit) { vm.syncAccountSession(context) }
    // 登录成功 / 退出登录 / 从学生账号页返回时重读首卡：姓名、在线状态当次就翻过来。
    LaunchedEffect(refreshSignal) {
        jwState = if (refreshSignal == 0) {
            JwAccountStateCache.warm(context)
        } else {
            JwAccountStateCache.refresh(context)
        }
    }

    // 已登录且在线时，学籍资料缺失 / 过期就在后台补拉一次：登录预热失败、或老版本升级
    // 带着票据上来、还没进过学生账号页的用户，「我的」页也能直接显示姓名而不是学号。
    val signedInUser = jwState?.account?.user.orEmpty()
    LaunchedEffect(signedInUser, accountStatus) {
        if (signedInUser.isBlank() || accountStatus != AccountStatus.Online) return@LaunchedEffect
        val cached = withContext(Dispatchers.IO) { JwProfileStore.load(context, signedInUser) }
        if (cached != null && !cached.isStale() && cached.name.isNotBlank()) return@LaunchedEffect
        val school = JwSchools.all.firstOrNull { it.native != null } ?: JwSchools.all.first()
        val fetched = withContext(Dispatchers.IO) {
            runCatching { JwProfileSync.refresh(context, school, signedInUser, force = false) }.getOrNull()
        }
        if (fetched != null) jwState = JwAccountStateCache.refresh(context)
    }

    // 2026-12-28 用户定稿：行首图标不再上彩色。课表卡此前统一主题蓝、通用卡中性灰，
    // 但苹果设置根页的彩色是有底框的图标 tile；裸描边图标染色后更像装饰。
    // 现在全部走中性次级灰（浅色 #636366 / 深色 #98989D），只负责指路，不与文字和开关抢色。
    val iconNeutral = LocalAppColors.current.muted

    ScrollPage(
        // 不显示内联顶栏标题：大标题滚出后顶栏保持空白，只保留状态栏区域的模糊带。
        contentPadding = PaddingValues(
            top = 0.dp,
            bottom = if (LocalIsLandscape.current) 32.dp else 112.dp,
        ),
        spacing = 0.dp,
        topBarHeight = 0.dp,
    ) {
        // 根页大标题：34sp / 41sp Bold 左对齐（HIG Large Title 34pt；2026-12-28 用户要求统一到苹果标准，
        // 从参考图的 38sp 收敛）；
        // 左缘比卡片多缩进 8dp，上方留白 28dp（用户反馈 64dp 太多后收紧）。
        Text(
            text = "我的",
            color = TextPrimary,
            fontSize = SettingsStyle.LargeTitleSize,
            lineHeight = SettingsStyle.LargeTitleLineHeight,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                // 2026-12-28 用户反馈顶部留白太多，从 64dp 收到 28dp。
                .padding(start = SettingsStyle.ScreenPadding + 8.dp, end = SettingsStyle.ScreenPadding, top = 28.dp, bottom = 16.dp),
        )

        // ------------------------------------------------------------ 卡① 账号卡
        // 副行只陈述状态（在线 / 离线 / 未登录 / 正在读取），不再重复「需重新登录」；
        // 重新登录只由卡内下方的「登录已过期，点此重新登录」告警行承担（2026-12-29 用户定稿）。
        // 点击去向：已登录（在线 / 离线 / 过期）→ 学生账号页看学生信息；未登录 → 登录页。
        val accountState = jwState
        if (accountState == null) {
            // 还在读账号：不可点、不挂箭头（2026-12-28 HIG 审查：空 onClick 像能点却没反应）。
            AccountCard(
                title = "教务账号",
                subtitle = "正在读取…",
                givenName = null,
                onClick = null,
            )
        } else {
            val account = accountState.account
            val name = accountState.name
            val signedIn = account != null
            val online = accountStatus == AccountStatus.Online
            val unreachable = accountStatus == AccountStatus.Unknown && accountCheckUnreachable
            val title = when {
                account == null -> "未登录"
                name.isNotBlank() -> name
                else -> account.user
            }
            val subtitle: String = when {
                // 比「同步课表与成绩」少一字：100% 字号下一行放得下，大字号时折行也不会只掉一个「绩」。
                account == null -> "登录教务账号，同步课表成绩"
                accountStatus == AccountStatus.Offline ||
                    accountStatus == AccountStatus.NotSignedIn -> "教务离线 · 查看学籍信息"
                online -> "教务在线 · 管理教务账号"
                unreachable -> "无法连接教务 · 请检查网络"
                else -> "正在确认…"
            }
            // 告警行只属于「明确的离线 / 会话过期」；Unknown 核验态（网络暂不可达）不算过期。
            // 副行一律次级灰：状态与动作分开，不把「需重新登录」说两遍（2026-12-29 用户定稿）。
            val expired = signedIn && (
                accountStatus == AccountStatus.Offline ||
                    accountStatus == AccountStatus.NotSignedIn
                )
            AccountCard(
                title = title,
                subtitle = subtitle,
                subtitleTone = TextSecondary,
                // 未登录用主题蓝：它是「去登录」的入口，不该像禁用态一样整行发灰。
                titleColor = if (signedIn) TextPrimary else Accent,
                givenName = if (signedIn) givenNameOf(name) else null,
                // 头像 / 姓名这一行始终进学生账号页看学籍信息，离线也一样；
                // 重新登录专属入口是下方告警行（2026-12-29 用户明确要求）。
                onClick = if (signedIn) onOpenAccount else onOpenLogin,
                alertText = if (expired) "登录已过期，点此重新登录" else null,
                onAlertClick = onOpenLogin,
            )
        }

        Spacer(Modifier.height(SettingsStyle.CardGap))

        // ------------------------------------------------------------ 卡② 课表
        // 一张课表都没有时，开学日期 / 教学周数两行无处可改，直接不显示。
        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.Calendars,
                iconTint = iconNeutral,
                title = "课表管理",
                value = semester?.displayName ?: "未创建",
                onClick = { onOpenSemester() },
            )
            SettingsDivider()
            if (semester != null) {
                SettingsNavRow(
                    icon = AppIcons.CalendarOne,
                    iconTint = iconNeutral,
                    title = "开学日期",
                    value = semester.startDate
                        ?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" }
                        ?: "未设置",
                    onClick = { onOpenStartDate() },
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = AppIcons.Numbers,
                    iconTint = iconNeutral,
                    title = "教学周数",
                    value = "共 ${semester.totalWeeks} 周",
                    onClick = { onOpenWeeks() },
                )
                SettingsDivider()
            }
            SettingsNavRow(
                icon = AppIcons.Clock,
                iconTint = iconNeutral,
                title = "上课时间",
                value = "共 ${settings.periodTimes.size} 节",
                onClick = { onOpenTimetable() },
            )
            SettingsDivider()
            // 「显示非本周课程」从课表页「+」菜单迁回这里：只作用于课表页的灰块，
            // 切换后切回课表 tab 立即生效（课表页订阅 settings）；图标固定睁眼，不随开关切换。
            // 整行可点（Role.Switch 语义 + 热区），触感由行负责，开关只是外观。
            SettingsSwitchRow(
                icon = AppIcons.Eye,
                iconTint = iconNeutral,
                title = "显示非本周课程",
                checked = settings.showOtherWeekCourses,
                onCheckedChange = vm::setShowOtherWeekCourses,
            )
        }

        Spacer(Modifier.height(SettingsStyle.CardGap))

        // ------------------------------------------------------------ 卡③ 通用
        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.SlidersHorizontal,
                iconTint = iconNeutral,
                title = "设置",
                onClick = onOpenSettings,
            )
            SettingsDivider()
            SettingsNavRow(
                icon = AppIcons.DatabaseBackup,
                iconTint = iconNeutral,
                title = "备份与恢复",
                onClick = onOpenBackup,
            )
            SettingsDivider()
            SettingsNavRow(
                icon = AppIcons.InfoCircle,
                iconTint = iconNeutral,
                title = "关于",
                onClick = { onOpenAbout() },
            )
        }
    }
}

/** 「我的」页账号区要读的状态：账号本身 + 是否在线（有未过期票据）+ 缓存的姓名。 */
internal data class JwAccountUiState(
    val account: JwAccount?,
    val online: Boolean,
    val name: String = "",
)

/**
 * 账号卡状态的进程内缓存。
 *
 * 读一次要解密码与票据（Android Keystore，首次初始化慢），属于 IO 活：
 * 冷启动后由 AppRoot 在后台预热一次，我的页首帧直接读 [snapshot]，
 * 之后每次刷新（ON_RESUME / login refreshSignal）也走 IO 线程，不占主线程。
 */
internal object JwAccountStateCache {
    @Volatile
    var snapshot: JwAccountUiState? = null
        private set

    // 冷启动预热与我的页首次组合的 warm 可能同时来：串行化，避免并发解密同一份凭据。
    private val mutex = Mutex()

    /** 缓存已有就直接返回；没有或还在预热时等那一次结果，不重复读。 */
    suspend fun warm(context: Context): JwAccountUiState {
        snapshot?.let { return it }
        return mutex.withLock {
            snapshot ?: readLocked(context).also { snapshot = it }
        }
    }

    /** 强制重读（ON_RESUME / 登录退出后刷新在线状态），同样串行。 */
    suspend fun refresh(context: Context): JwAccountUiState = mutex.withLock {
        readLocked(context).also { snapshot = it }
    }

    /** 退出登录时同步清空：刷新完成前不再读到旧姓名 / 旧账号。 */
    fun clear() {
        snapshot = null
    }

    private suspend fun readLocked(context: Context): JwAccountUiState =
        withContext(Dispatchers.IO) {
            readJwAccountState(context.applicationContext)
        }
}

/** 读一次账号、票据与资料缓存：票据走任何一条通道（校内 / 校外）算有，任一有效即在线。 */
private fun readJwAccountState(context: Context): JwAccountUiState {
    val account = JwAccountStore.load(context)
        ?: return JwAccountUiState(account = null, online = false)
    val school = JwSchools.all.firstOrNull { it.native != null } ?: JwSchools.all.first()
    val hasTicket = JwTicketStore.loadBound(context, school, account.user) != null
    return JwAccountUiState(
        account = account,
        online = hasTicket,
        name = JwProfileStore.load(context, account.user)?.name.orEmpty(),
    )
}
