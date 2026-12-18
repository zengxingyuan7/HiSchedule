package com.hischedule.app.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.scraper.JwAccount
import com.hischedule.app.scraper.JwAccountStore
import com.hischedule.app.scraper.JwProfileStore
import com.hischedule.app.scraper.JwSchools
import com.hischedule.app.scraper.JwTicketStore
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.givenNameOf
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.components.settings.AccountHero
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsNavRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.settings.SettingsSwitchRow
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
    onOpenAbout: () -> Unit = {},
    /** 进入「备份与恢复」子页（导出 / 恢复两个动作在里面）。 */
    onOpenBackup: () -> Unit = {},
) {
    val settings by vm.settings.collectAsState()
    // 这一页的课表信息跟着「当前课表」走：上面三行（课表管理、开学日期、教学周数）
    // 显示的就是用户选中的那张，改也改在那张上。
    val semester = vm.selectedSemester.collectAsState().value
    val lastBackupAt = vm.lastBackupAt.collectAsState().value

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
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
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

    // 开关用乐观更新：先本地翻转、写盘在后台追上。
    // 原来 checked 直接绑 settings，要等 DataStore 写完回流几十毫秒开关才动，
    // 手感就是「卡」；本地先行后开关当帧就翻，写盘完成后自动对齐（多半同值）。
    var showOtherOptimistic by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(settings.showOtherWeekCourses) { showOtherOptimistic = null }
    val showOtherChecked = showOtherOptimistic ?: settings.showOtherWeekCourses
    val toggleShowOther = {
        val next = !(showOtherOptimistic ?: settings.showOtherWeekCourses)
        showOtherOptimistic = next
        vm.setShowOtherWeekCourses(next)
        Unit
    }

    // 「我的」大标题已删（2026-12-18）：页顶由账号区自己当门面，不再需要标题跟着滚动淡出。
    val scrollState = rememberScrollState()
    ScrollPage(
        scrollState = scrollState,
        contentPadding = PaddingValues(top = 24.dp, bottom = 112.dp),
        spacing = SettingsStyle.CardGap,
    ) {
        // 居中账号区：头像 + 姓名 + 一行副行，整块可点。
        // 副行是状态位：在线写 @学号，离线/未登录换成提示，始终只有两行。
        // 三态与点击去向：在线 → 学生账号页；离线 / 未登录 → 登录页（整块点就是动作，不另放按钮）。
        val accountState = jwState
        if (accountState == null) {
            // 缓存还没就绪：同规格占位，避免账号区晚一拍出现把下面的卡片顶一下。
            AccountHero(
                title = "教务账号",
                subtitle = "正在读取…",
                givenName = null,
                online = false,
                signedIn = false,
                onClick = {},
            )
        } else {
            val account = accountState.account
            val name = accountState.name
            val signedIn = account != null
            val title = when {
                account == null -> "未登录"
                name.isNotBlank() -> name
                else -> account.user
            }
            val subtitle = when {
                account == null -> "登录后可自动导入课表、查看成绩"
                !accountState.online -> "离线 · 需重新登录"
                else -> "@${account.user}"
            }
            AccountHero(
                title = title,
                subtitle = subtitle,
                // 离线提示要能被看见：正常态走次级灰，异常态走语义色。
                subtitleTone = if (signedIn && !accountState.online) WarningInk else TextSecondary,
                givenName = if (signedIn) givenNameOf(name) else null,
                online = accountState.online,
                signedIn = signedIn,
                onClick = {
                    if (signedIn && accountState.online) onOpenAccount() else onOpenLogin()
                },
            )
        }

        // 课表与它的几个参数：决定「今天第几周、上哪些课」的一组，放在第一块。
        // 每行一枚裸描边图标：不套底框、不按设置项分色相（2026-12-17 图标块已撤）。
        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.Calendar,
                // 入口名与课表页顶栏保持一字不差：外面叫什么，进去还是什么。
                title = "课表管理",
                // 还没有课表时右侧给个灰色「未创建」，和下面「未设置」一个待遇。
                value = semester?.name ?: "未创建",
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
            SettingsDivider()
            // 课表显示：开关本身说明一切，右侧就放一枚开关，不再挂箭头。
            // 只有点开关才切换：行本身不挂 onClick，点文字不会误触。
            SettingsSwitchRow(
                // 睁眼=显示、闭眼=不看，图标跟着开关状态走，和右侧开关读成同一件事。
                icon = if (showOtherChecked) AppIcons.Eye else AppIcons.EyeClosed,
                title = "显示非本周课程",
                checked = showOtherChecked,
                onCheckedChange = { toggleShowOther() },
            )
        }

        // 数据：整库搬家用。它比设置项重，但又不属于「关于这个 App」的自我描述。
        //
        // 2026-12-18 用户要求：两行合成一行「备份与恢复」，点进去是**子页**
        // （[BackupScreen]），子页里仍是「导出备份 / 从备份恢复」两行原样。
        // 不用弹出菜单：这两个动作会调起系统文件选择器，属于「换个地方做事」，
        // 不是就地切换一个值；在子页里各占一行、各带说明比塞进菜单清楚。
        // 这里只报「上次导出是哪天」——它是这组唯一有时间属性的信息。
        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.Archive,
                title = "备份与恢复",
                value = lastBackupAt?.let(::formatBackupDate),
                onClick = onOpenBackup,
            )
        }

        SettingsCard {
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
    val hasTicket = school.routes.any { route ->
        JwTicketStore.load(context, route.casLoginUrl, account.user) != null
    }
    return JwAccountUiState(
        account = account,
        online = hasTicket,
        name = JwProfileStore.load(context, account.user)?.name.orEmpty(),
    )
}


