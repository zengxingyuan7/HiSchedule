package com.hischedule.app.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.ConfirmDialog
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.components.RoundButtonIconSize
import com.hischedule.app.ui.components.RoundIconButton
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hischedule.app.ui.AccountStatus
import com.hischedule.app.domain.displayName
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.scraper.JwAccount
import com.hischedule.app.scraper.JwAccountStore
import com.hischedule.app.scraper.JwProfileStore
import com.hischedule.app.scraper.JwSchools
import com.hischedule.app.scraper.JwTicketStore
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.givenNameOf
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.LocalIsLandscape
import com.hischedule.app.ui.components.settings.AccountHero
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsNavRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.WarningInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 「我的」页：顶部居中账号区 + 圆角卡片分组。
 *
 * 页顶第一眼是头像与姓名（[AccountHero]），**不再有「我的」大标题**（2026-12-18 用户指定：
 * 「中间是头像、下面是名字那种账号系统」，并把「我的」两个字删掉）。账号区不是卡片，
 * 直接坐在页面灰底上，与下面的设置卡形成「身份区 / 设置区」两段。
 *
 * 每一块是独立的圆角白卡（[SettingsCard]），卡片内每两项之间插一条两端都缩进的细线
 * （[SettingsDivider]），卡片之间露出页面浅灰底，形成「一块一块」的观感。
 * 行本身（图标 + 标题 + 右侧灰字/开关 + 箭头）全部来自公共组件，新页面照抄即可。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MineScreen(
    vm: ScheduleViewModel,
    /** 打开独立教务登录页（未登录时点账号卡）。 */
    onOpenLogin: () -> Unit = {},
    /** 打开学生账号页（已登录时点账号卡）。 */
    onOpenAccount: () -> Unit = {},
    /** 账号状态变化信号（登录成功 / 退出登录 / 从二级页返回时递增，触发重读首卡）。 */
    refreshSignal: Int = 0,
    onOpenSemester: () -> Unit = {},
    onOpenStartDate: () -> Unit = {},
    onOpenWeeks: () -> Unit = {},
    onOpenTimetable: () -> Unit = {},
    /** 进入「设置」二级页（通用偏好集中处，固定入口，不藏进右上角菜单）。 */
    onOpenSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    /** 进入「备份与恢复」子页（导出 / 恢复两个动作在里面）。 */
    onOpenBackup: () -> Unit = {},
    /** 右上角「更多」菜单（已登录时为「登出」）：经居中二次确认后清本机登录态并刷新账号区。 */
    onLogout: () -> Unit = {},
) {
    val settings by vm.settings.collectAsState()
    // 这一页的课表信息跟着「当前课表」走：上面三行（课表管理、开学日期、教学周数）
    // 显示的就是用户选中的那张，改也改在那张上。
    val semester = vm.selectedSemester.collectAsState().value
    // 账号真实状态（全 App 唯一一份，与成绩 / 考试 / 空教室 / 学生账号页共享）。
    val accountStatus by vm.accountStatus.collectAsState()
    // 核验时网络 / 服务端不可达：Unknown + 这个标记 = 现在连不上教务，不能显示「在线」。
    val accountCheckUnreachable by vm.accountCheckUnreachable.collectAsState()

    // 教务账号状态：本机存没存账号、有没有未过期的登录票据（决定「在线 / 离线」）。
    // 每次回到本页（ON_RESUME）重读一次：从登录页登进来 / 清掉登录缓存后回来，
    // 在线状态当次就翻过来，不用等页面重建或冷启动。
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    // 账号状态不能在组合里同步读：解密密码 / 票据要碰 Android Keystore，首次初始化
    // 在部分机型上要几十到上百毫秒，第一次切到「我的」会被它拖住一整帧。
    // AppRoot 冷启动时已在后台预热并写好缓存（JwAccountStateCache），这里先拿缓存
    // 直接画；缓存还没就绪的窗口（恢复进来直接落在「我的」）只留占位，读完自动刷新。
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
    // 首次组合（refreshSignal == 0）走 warm：缓存已由冷启动预热写好就直接用，不再解密一遍；
    // 预热还在路上时排队等同一次结果，不重复解密。
    LaunchedEffect(refreshSignal) {
        jwState = if (refreshSignal == 0) {
            JwAccountStateCache.warm(context)
        } else {
            JwAccountStateCache.refresh(context)
        }
    }

    // 右上角「更多」菜单的开合。玻璃面板由 AnimatedPopupMenu 画在宿主层，这里只管状态。
    var moreMenuExpanded by remember { mutableStateOf(false) }
    // 右上角菜单在屏幕顶部，点「登出」弹居中的 ConfirmDialog（不倒手去屏底）。
    // 菜单收起动画播完才回调这里，所以卡片不会和菜单挤在同一帧。
    var pendingLogout by remember { mutableStateOf(false) }

    // 「我的」大标题已删（2026-12-18）：页顶由账号区自己当门面，不再需要标题跟着滚动淡出。
    val scrollState = rememberScrollState()
    // 右上角「更多」菜单：已登录（在线 / 离线且本机仍存有账号）里是「登出」；
    // 未登录时也保留这颗按钮，菜单项换成「登录」，点一下去登录页。
    // 只有核验中且账号缓存还没就绪的那一拍不显示，避免闪出错误的入口。
    val showLogin = accountStatus == AccountStatus.NotSignedIn
    val showLogout = accountStatus != AccountStatus.NotSignedIn && jwState?.account != null
    val showAccountMenu = showLogin || showLogout
    ScrollPage(
        scrollState = scrollState,
        // 横屏 dock 竖排在左侧，底部不再为 dock 留 112dp；竖屏保持原口径。
        contentPadding = PaddingValues(
            top = 24.dp,
            bottom = if (LocalIsLandscape.current) 32.dp else 112.dp,
        ),
        spacing = SettingsStyle.CardGap,
        // 右上角「更多」圆钮占一个悬浮顶栏槽：topBarHeight 传 0，账号区仍从状态栏下
        // 24dp 起（页面本来没有标题栏，不为一颗按钮把整页往下推）。传了 topBar 也顺带
        // 让 ScrollPage 挂上录制层并下发玻璃采样源，圆钮材质和课表页那颗一致。
        topBarHeight = 0.dp,
        topBar = {
            if (showAccountMenu) {
                // 和课表页「+」那颗同一个位置：状态栏下 64dp 高的行、右缘 16dp、垂直居中。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(64.dp) // fixed-size-ok: 仅含图标圆钮的悬浮顶栏槽，无文字
                        .padding(end = 16.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        RoundIconButton(onClick = { moreMenuExpanded = true }) {
                            Icon(
                                imageVector = AppIcons.MoreVertical,
                                contentDescription = "更多操作",
                                modifier = Modifier.size(RoundButtonIconSize),
                            )
                        }
                        if (moreMenuExpanded) {
                            // 和课表页「+」那颗共用同一套玻璃弹出菜单：点扩散展开、拖动跟随、
                            // 收起动画播完才执行动作。只有一项：未登录「登录」、已登录「登出」。
                            // 「登出」只置状态，由下面这张居中卡片二次确认后才清登录态。
                            AnimatedPopupMenu(
                                items = listOf(
                                    if (showLogin) {
                                        PopupMenuItem(
                                            label = "登录",
                                            icon = AppIcons.Login,
                                            // 图标与文字同色（黑色墨色），不沿用菜单默认的次级灰。
                                            iconTint = TextPrimary,
                                        ) { onOpenLogin() }
                                    } else {
                                        PopupMenuItem(
                                            label = "登出",
                                            icon = AppIcons.LogOut,
                                            iconTint = TextPrimary,
                                        ) { pendingLogout = true }
                                    },
                                ),
                                onDismiss = { moreMenuExpanded = false },
                            )
                        }
                    }
                }
            }
            // 顶部选项按钮触发的确认用居中卡片：AppDialogHost 画在录制层外，
            // 贴底面板留给底部触发的删除 / 退出登录（见 ConfirmSheet.kt 的分工）。
            if (pendingLogout) {
                ConfirmDialog(
                    title = "退出登录",
                    onDismiss = { pendingLogout = false },
                    onConfirm = {
                        pendingLogout = false
                        onLogout()
                    },
                    note = "退出后本机不再保留学号和密码，下次需重新登录并完成企业微信验证。已导入的课表、成绩和考试不受影响。",
                    confirmText = "退出登录",
                    destructive = true,
                )
            }
        },
    ) {
        // 居中账号区：头像 + 姓名 + 至多一行副行，整块可点。
        // 副行三态：在线「在线」；离线「离线 · 需重新登录」；未登录不渲染（只留头像 + 姓名）。
        // 学号挪进学生账号页的「学籍信息」最后一行；头像上的在线绿点 / 离线灰点已删掉。
        // 点击去向：在线 → 学生账号页；离线 / 未登录 → 登录页（整块点就是动作，不另放按钮）。
        val accountState = jwState
        if (accountState == null) {
            // 缓存还没就绪：同规格占位，避免账号区晚一拍出现把下面的卡片顶一下。
            AccountHero(
                title = "教务账号",
                subtitle = "正在读取…",
                givenName = null,
                signedIn = false,
                onClick = {},
            )
        } else {
            val account = accountState.account
            val name = accountState.name
            val signedIn = account != null
            // 严格以共享账号状态为准：只有真实请求教务成功过（Online）才写「在线」；
            // 断网 / 教务不可达（Unknown + Unreachable）不再拿本机票据兜底成「在线」，
            // 明确写成离线并说明是网络问题；核验中的短暂过渡写「正在确认…」。
            val online = accountStatus == AccountStatus.Online
            val unreachable = accountStatus == AccountStatus.Unknown && accountCheckUnreachable
            val title = when {
                account == null -> "未登录"
                name.isNotBlank() -> name
                else -> account.user
            }
            val subtitle: String? = when {
                account == null -> null // 未登录：删掉引导语小字，只留头像 + 姓名
                accountStatus == AccountStatus.Offline ||
                    accountStatus == AccountStatus.NotSignedIn -> "离线 · 需重新登录"
                online -> "在线"
                unreachable -> "离线 · 请检查网络"
                else -> "正在确认…"
            }
            AccountHero(
                title = title,
                subtitle = subtitle,
                // 离线提示要能被看见：正常态走次级灰，异常态走语义色。
                subtitleTone = if (signedIn && !online && subtitle != null) WarningInk else TextSecondary,
                givenName = if (signedIn) givenNameOf(name) else null,
                signedIn = signedIn,
                onClick = {
                    // 会话明确过期才去登录；在线 / 核验中 / 断网时本机仍有账号可看学生账号页。
                    if (signedIn && accountStatus != AccountStatus.Offline &&
                        accountStatus != AccountStatus.NotSignedIn
                    ) {
                        onOpenAccount()
                    } else {
                        onOpenLogin()
                    }
                },
            )
        }

        // 课表与它的几个参数：决定「今天第几周、上哪些课」的一组，放在第一块。
        // 每行一枚裸描边图标：不套底框、不按设置项分色相（2026-12-17 图标块已撤）。
        SettingsCard {
            SettingsNavRow(
                // 多张日历（Lucide calendars）：这一行管的是多张课表，比单张日历贴切；
                // 也和下面「开学日期」的日历+1、「今日」tab 的日历+勾分开，不至于读成同一件事。
                icon = AppIcons.Calendars,
                // 入口名与课表页顶栏保持一字不差：外面叫什么，进去还是什么。
                title = "课表管理",
                // 还没有课表时右侧给个灰色「未创建」，和下面「未设置」一个待遇。
                // 与课表页顶栏同一写法「2026-2027 第1学期」，不再用紧凑的 2026-2027-1。
                value = semester?.displayName ?: "未创建",
                onClick = { onOpenSemester() },
            )
            SettingsDivider()
            // 开学日与教学周数都挂在某一节课表上：一张课表都没有时这两行无处可改，
            // 直接不显示（以前是点进去再弹一句「还没有课表」，属于看得见结果的提示）。
            if (semester != null) {
                // 开学日从「课表管理」里独立出来：它决定整个课表是哪一周，
                // 属于跨课表都要看一眼的设置项，放在这一页一步可达。
                SettingsNavRow(
                    // 日历 + 数字 1（Lucide calendar-1）：仍是日历，一眼知道是日期；
                    // 中间的数字 1 读作「开学的第一天」，把这一行和上面「课表管理」的纯日历分开。
                    icon = AppIcons.CalendarOne,
                    title = "开学日期",
                    // 显示用中文年月日（2026年9月1日），不暴露 LocalDate 的 2026-09-01 横杠写法。
                    value = semester.startDate
                        ?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" }
                        ?: "未设置",
                    onClick = { onOpenStartDate() },
                )
                SettingsDivider()
                // 周数和开学日一起决定「今天是第几周」：一个定起点，一个定全长。
                // 挨着放，改完日期顺手就能调周数，不用绕去学期管理的弹窗里。
                SettingsNavRow(
                    // 纯数字：这一行讲的就是一个数（共 20 周），数字几何和右侧读数一致。
                    // 不用周视图——dock 上的「本周」tab 已经是日历周视图，同一屏两枚会读成同一件事。
                    icon = AppIcons.Numbers,
                    title = "教学周数",
                    value = "共 ${semester.totalWeeks} 周",
                    onClick = { onOpenWeeks() },
                )
                SettingsDivider()
            }
            SettingsNavRow(
                icon = AppIcons.Clock,
                title = "上课时间",
                // 只有一套作息，没有名字可显示；这里报节数，和「教学周数 共 20 周」同一种读法。
                value = "共 ${settings.periodTimes.size} 节",
                onClick = { onOpenTimetable() },
            )
            // 「显示非本周课程」已移到「课表」tab 右上角「+」菜单：
            // 该开关只影响这一页的灰块，就地切换所见即所得，不在这里双份露出。
        }

        // 通用入口：设置 / 备份与恢复 / 关于合成一张卡——三行都是「离开本页去做独立的事」，
        // 不再各占一张单行卡（2026-12-27 按苹果 HIG 重排）。
        // 「设置」是固定入口，不藏进右上角「⋯」菜单：通用设置应该是可预期的入口；
        // 备份的导出 / 恢复在 [BackupScreen] 子页里，关于页只回答「这是哪个 App」。
        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.SlidersHorizontal,
                title = "设置",
                onClick = onOpenSettings,
            )
            SettingsDivider()
            SettingsNavRow(
                // 整库圆柱 + 回转箭头：一看就是「整份数据的备份与恢复」，比收纳盒贴切。
                icon = AppIcons.DatabaseBackup,
                title = "备份与恢复",
                onClick = onOpenBackup,
            )
            SettingsDivider()
            SettingsNavRow(
                icon = AppIcons.InfoCircle,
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


