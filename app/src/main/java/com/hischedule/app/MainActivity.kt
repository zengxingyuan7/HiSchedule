package com.hischedule.app

import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hischedule.app.data.NavStateStore
import com.hischedule.app.data.ScheduleRepository
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.update.UpdateAvailableDialog
import com.hischedule.app.update.UpdateDownloadManager
import com.hischedule.app.update.UpdatePrompt
import com.hischedule.app.update.Updater
import com.hischedule.app.ui.AppRoot
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.widget.WidgetRefresh
import com.hischedule.app.ui.theme.HiScheduleTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    /**
     * 热启动的快捷方式落点：App 活着时点快捷方式，系统给已有实例派发 [onNewIntent]，
     * 这里记下事件交给 AppRoot 导航。带 [ShortcutTarget.seq] 序号，同一落点连点两次
     * 也能各自触发一次。冷启动不走它（走 AppRoot 的 initialShortcut 参数）。
     */
    private var hotShortcut by mutableStateOf<ShortcutTarget?>(null)

    private var shortcutSeq = 0

    /**
     * 首屏是否已经完整就绪（由 AppRoot 的 onFirstScreenReady 置位）。
     * 系统 splash 会保持到这一下才撤：库读完 + 今日页的议程卡 / 小注组合并布局完，
     * 第一眼露出来的就是完整页面，而不是先露页头、过一会儿再补卡片。
     */
    private var firstScreenReady = false

    /** 挂在 content 上的 preDraw 闸门：返回 false 阻止绘制，系统 splash 就会继续盖着。 */
    private var splashHoldListener: ViewTreeObserver.OnPreDrawListener? = null

    /**
     * 当前是否深色。
     * LocalConfiguration 来自本 Activity 的 resources —— 见下面 attachBaseContext，
     * 这里的 resources 是 `createConfigurationContext` 造出来的**独立一份**，
     * 系统更新全局配置时带不上它。声明了 `configChanges="uiMode|orientation|screenSize|
     * screenLayout|smallestScreenSize"`（切暗色、旋转、改窗口大小都不重建 Activity，
     * 才不会把当前 tab、导航栈、进行中的导课 / 刷新一起打回出生点）之后，
     * 那份 resources 里的 uiMode / 屏幕尺寸就永远停在启动那一刻，Compose 也就永远看不到变化。
     * 所以深浅改由 [onConfigurationChanged] 从系统真实配置里接过来，再喂给 HiScheduleTheme；
     * 横竖屏与窗口尺寸不从这里取——由 AppRoot 根的 BoxWithConstraints 实测约束驱动
     * （见 LocalAppWindowWidth / LocalIsLandscape），旋转后自动更新。
     */
    private var systemDark by mutableStateOf(false)

    /**
     * 系统「高对比度文字」开关（Android 14+ `Settings.Secure.HIGH_TEXT_CONTRAST_ENABLED`）。
     * 只影响深色：开启时切到高对比度深色档（见 Theme 的 highContrast 参数）。设置页里改完
     * 不会走 onConfigurationChanged，用 ContentObserver 监听，改完立刻生效。
     */
    private var systemHighContrast by mutableStateOf(false)

    private var highContrastObserver: android.database.ContentObserver? = null

    /**
     * App 文案全部为中文，这里把应用内语言固定为简体中文，
     * 让 Material 3 官方组件（日期/时间选择器等）的系统文案与界面保持一致。
     *
     * 副作用：这份 context 的 Resources 不参与系统配置的全局更新，uiMode 之类的变化
     * 只能靠 [onConfigurationChanged] 自己接（见 [systemDark] 的注释）；屏幕尺寸同理，
     * 宽高一律从根布局的实测约束取，不读这里的 configuration。
     */
    override fun attachBaseContext(newBase: android.content.Context) {
        val config = android.content.res.Configuration(newBase.resources.configuration)
        config.setLocale(java.util.Locale.SIMPLIFIED_CHINESE)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // 这里的 newConfig 是系统真实配置（不是上面那份固定 locale 的副本），uiMode 可信。
        systemDark = newConfig.isNightMode()
    }

    private fun android.content.res.Configuration.isNightMode(): Boolean =
        (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /**
     * 用户连按返回退到底时补一刀，清掉「上次停在哪」，下次打开从今日页开始。
     *
     * 划掉最近任务这条更常见的路径收不到这个回调（系统直接杀进程，真机实测不走
     * onDestroy），那一路由 NavStateStore 里的 taskId 比对负责认出来——任务没了
     * 就是新任务，不恢复。
     */
    override fun onDestroy() {
        highContrastObserver?.let { runCatching { contentResolver.unregisterContentObserver(it) } }
        highContrastObserver = null
        if (isFinishing) NavStateStore.clear(applicationContext)
        super.onDestroy()
    }

    /** 读系统「高对比度文字」开关；Android 14 以下没有这个设置，恒为 false。 */
    private fun readHighContrastText(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return runCatching {
            android.provider.Settings.Secure.getInt(
                contentResolver,
                HIGH_TEXT_CONTRAST_KEY,
                0,
            ) == 1
        }.getOrDefault(false)
    }

    private fun registerHighContrastObserver() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val uri = android.provider.Settings.Secure.getUriFor(HIGH_TEXT_CONTRAST_KEY)
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemHighContrast = readHighContrastText()
            }
        }
        runCatching {
            contentResolver.registerContentObserver(uri, false, observer)
            highContrastObserver = observer
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 课程提醒功能已整体删除：清掉旧版本建过的通知渠道，
        // 否则系统通知设置里还会留着一个点进去是空的「课程提醒」入口。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            listOf("course_reminder", "course_reminder_v2", "course_reminder_v3", "course_reminder_v4")
                .forEach { nm.deleteNotificationChannel(it) }
        }
        // 上次下好的更新包要接回来：下载状态是进程级内存状态，划掉 App 就忘了，
        // 缓存里的 APK 会变成孤儿文件、下次还得重下（见 UpdateDownloadManager.restore）。
        // 放在 setContent 之前：关于页一进来读到的就是恢复后的状态。
        UpdateDownloadManager.restore(applicationContext)
        // 更新提示状态是进程级的：新一次冷启动清掉上次留下的「手动已查 / 待弹卡片」。
        // 配置变化重建（savedInstanceState != null）不清，免得自动检查再跑一遍。
        if (savedInstanceState == null) UpdatePrompt.resetForLaunch()
        // 冷启动时的那一次不会经过 onConfigurationChanged。
        systemDark = resources.configuration.isNightMode()
        systemHighContrast = readHighContrastText()
        registerHighContrastObserver()

        setContent {
            HiScheduleTheme(dark = systemDark, highContrast = systemHighContrast) {
                val context = LocalContext.current
                val vm: ScheduleViewModel = viewModel {
                    ScheduleViewModel(ScheduleRepository.get(context.applicationContext))
                }

                AppRoot(
                    vm,
                    coldStart = savedInstanceState == null,
                    // 冷启动直达：快捷方式落点作为初值传入，第一帧就落在目标页。
                    // （热启动那一路走 hotShortcut 的 onNewIntent effect。）
                    initialShortcut = shortcutTargetOf(intent),
                    hotShortcut = hotShortcut,
                    onFirstScreenReady = ::markFirstScreenReady,
                )
                // 挂件刷新的订阅必须隔离在这个小 composable 里：
                // 周课表每翻一周都会写「上次浏览的周次」，settings 会跟着重新发射；
                // 如果在顶层读 settings，AppRoot(vm) 因为 vm 非 stable 无法跳过，
                // 每次翻周都会把整棵 UI 树重录一遍（真机实测单帧 50–80ms 的尖峰）。
                WidgetRefreshEffect(context.applicationContext, vm)
                // 自动检测更新（开启应用时冷启动检查一次，推后 5 秒）：只在「有新版本」时弹卡片，
                // 已最新 / 网络失败都保持安静——启动时不该被无意义的打扰。
                AutoUpdateCheckEffect(context.applicationContext)
            }
        }
        // 首帧绘制前挂上闸门：此刻还在 onCreate 主线程，首次 traversal 尚未发生。
        holdSplashUntilFirstScreen()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 只在确实是快捷方式时记事件；普通图标 / 最近任务回到 App 的 action 是 MAIN，
        // 解析为 null，不覆盖旧事件（effect 只在实例变化时跑，留着也无副作用）。
        shortcutTargetOf(intent)?.let { hotShortcut = it.copy(seq = ++shortcutSeq) }
    }

    /**
     * 让系统 splash 保持到首屏完整就绪。
     *
     * 在 content 的 preDraw 上拦：标志没置位就返回 false，这一帧不绘制，系统 splash
     * （API 31+ 的 SplashScreen，低版本是主题 windowBackground）就一直盖着；等
     * [markFirstScreenReady] 放行，下一帧直接把已经布局好的完整首屏画出来。
     *
     * 兜底：数据异常时最多多停 [SplashMaxHoldMs]，绝不让开屏常驻。
     */
    private fun holdSplashUntilFirstScreen() {
        val content = findViewById<ViewGroup>(android.R.id.content) ?: return
        val listener = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!firstScreenReady) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                splashHoldListener = null
                return true
            }
        }
        splashHoldListener = listener
        content.viewTreeObserver.addOnPreDrawListener(listener)
        content.postDelayed({ markFirstScreenReady() }, SplashMaxHoldMs)
    }

    /** 放行首屏：摘掉 preDraw 闸门，并主动唤醒一次遍历把完整首屏画出来。 */
    private fun markFirstScreenReady() {
        if (firstScreenReady) return
        firstScreenReady = true
        val content = findViewById<ViewGroup>(android.R.id.content) ?: return
        splashHoldListener?.let { content.viewTreeObserver.removeOnPreDrawListener(it) }
        splashHoldListener = null
        content.postInvalidate()
    }
}

/**
 * 系统「高对比度文字」开关的 Settings.Secure key（Android 14+）。SDK 没有导出同名常量，写字符串。
 */
private const val HIGH_TEXT_CONTRAST_KEY = "high_text_contrast_enabled"

/** splash 最多多停多久：兜底上限，正常路径是数据读完 + 四帧就放行（约百毫秒内）。 */
private const val SplashMaxHoldMs = 1_500L

/**
 * 快捷方式落点：tab 序号 + 可选二级页路由。
 *
 * [seq] 是 MainActivity 里自增的事件序号：AppRoot 的 effect 以整个对象为 key，
 * 两次内容相同的快捷方式点击（比如连着两次点「查成绩」）靠 seq 区分开，
 * 各自触发一次导航，不会因为 data class 相等而被 LaunchedEffect 判成「没变」。
 */
data class ShortcutTarget(val tab: Int, val route: String? = null, val seq: Int = 0)

/** 快捷方式 action 前缀，与 res/xml/shortcuts.xml 里的 android:action 一致。 */
private const val ACTION_SHORTCUT = "com.hischedule.app.action.SHORTCUT"

/**
 * 快捷方式落点的二级页路由，与 AppRoot 的路由常量保持一致（字符串硬编码，改路由要两头对）。
 * 三个入口对齐今日页入口行：空教室 / 考试 / 成绩。
 */
private const val ROUTE_EXAMS = "exams"
private const val ROUTE_GRADES = "grades"
private const val ROUTE_EMPTY_ROOMS = "emptyRooms"

/**
 * 从启动 Intent 解析快捷方式落点。
 *
 * shortcuts.xml 里每个 shortcut 的 action 就是「前缀 + 落点后缀」（targetPackage/targetClass
 * 直达 MainActivity），后缀区分：空教室页 / 考试页 / 成绩页。
 * 普通图标启动的 action 是 MAIN，解析为 null，不影响正常启动。
 */
private fun shortcutTargetOf(intent: android.content.Intent?): ShortcutTarget? =
    when (intent?.action) {
        "$ACTION_SHORTCUT.EMPTY_ROOMS" -> ShortcutTarget(tab = 0, route = ROUTE_EMPTY_ROOMS)
        "$ACTION_SHORTCUT.EXAMS" -> ShortcutTarget(tab = 0, route = ROUTE_EXAMS)
        "$ACTION_SHORTCUT.GRADES" -> ShortcutTarget(tab = 0, route = ROUTE_GRADES)
        else -> null
    }

/** 冷启动后多久才做更新检查与弹窗：第一屏已站稳、用户已开始看课，弹窗不再抢首帧注意力。 */
private const val UpdateCheckDelayMs = 5_000L

/**
 * 开启应用时自动检测更新：开关打开后每次冷启动检查一次 GitHub Releases。
 * 只在有新版本时弹卡片；检测失败、已是最新都静默。只重组自己，不波及 AppRoot。
 *
 * 检查与弹窗都推后 [UpdateCheckDelayMs]（2026-12-21 流程审查）：用户打开 App 是来看课的，
 * 更新卡片不该抢第一眼——HIG Launching「Launch instantly」的口径；顺带把那次网络请求
 * 也挪出了首帧窗口。推后放在 collect 之前而不是检查分支里：延迟窗口内不做收集，
 * 不会出现「settings 在等待期间再发射 → 重复进入检查分支」的竞态。
 *
 * 与关于页手动检查共用 [UpdatePrompt]：这 5 秒内（或自动请求还没回来时）用户已经手动
 * 点过「检查更新」，就由手动那次负责请示与弹窗，这里不再查、不再弹，避免同一张卡被
 * 后开的那次替换、入场动画重播闪一下。手动检查已经展示过的版本号会落盘记录，之后
 * 冷启动自动检查再遇到同一版本也静默跳过。卡片只在这里画一张。
 */
@Composable
private fun AutoUpdateCheckEffect(appContext: android.content.Context) {
    // 上一次看到开关时的状态：只在「关 → 开」的翻转后检查一次，settings 的其他
    // 变化（翻周写盘等）不会引发重复请求。
    var lastCheckedState by remember { mutableStateOf<Boolean?>(null) }
    val repo = remember(appContext) { ScheduleRepository.get(appContext) }

    LaunchedEffect(repo) {
        // 冷启动先让第一屏站稳（见函数 KDoc）：延迟结束才开始收集，
        // 期间 settings 无论怎么变，收集启动后都只读到当前值一次。
        delay(UpdateCheckDelayMs)
        // 等待期间用户已经手动查过：手动优先，整个自动检查不再启动。
        if (UpdatePrompt.manualChecked) return@LaunchedEffect
        // 必须直接收 DataStore 的流：ViewModel.settings 是 stateIn(initialValue = UserSettings())，
        // 首帧会先发一个默认值（autoCheckUpdate = true），用户明明关了开关也会被它
        // 当成「开着」触发一次检查并弹更新卡片；DataStore 流只发真正落盘的设置。
        repo.userSettings.collect { settings ->
            if (settings.autoCheckUpdate && lastCheckedState != true && !UpdatePrompt.manualChecked) {
                val current = Updater.currentVersionName(appContext)
                // 走用户在关于页选的通道：只想要正式版的人不该被 beta 弹窗打扰。
                val latest = Updater.fetchLatestRelease(settings.releaseChannel)
                // 请求期间用户可能刚点了手动检查：结果若相同，写同一个 release 不会重播
                // 弹窗动画；但手动那次若已给出结论（如已最新 / 失败），这里就别再弹了。
                // 这个版本此前已经由手动检查展示过（哪怕是在上一次启动里）也不再重复弹。
                if (!UpdatePrompt.manualChecked &&
                    latest is Updater.FetchResult.Found &&
                    Updater.isNewer(latest.release.versionName, current) &&
                    !UpdatePrompt.isSeenByManualCheck(appContext, latest.release.versionName)
                ) {
                    UpdatePrompt.show(latest.release, settings.downloadSource)
                }
            }
            lastCheckedState = settings.autoCheckUpdate
        }
    }

    val pendingRelease = UpdatePrompt.release
    if (pendingRelease != null && UpdatePrompt.visible) {
        UpdateAvailableDialog(release = pendingRelease, onDismiss = { UpdatePrompt.dismiss() })
    }
}

/**
 * settings（作息）/ 课程 / 课表任一变化后重画桌面挂件并重排边界闹钟。
 * 只重组自己，不波及 AppRoot。
 */
@Composable
private fun WidgetRefreshEffect(appContext: android.content.Context, vm: ScheduleViewModel) {
    // 跟今日页同一口径：选中的那张今天还在学期范围内就用它，否则用今天正在上的那张
    // （见 ScheduleViewModel.activeSemester）。换一张旧课表时算出来的还是同一张、同一批课。
    val courses by vm.activeCourses.collectAsState()
    val semester by vm.activeSemester.collectAsState()
    LaunchedEffect(vm, courses, semester) {
        var last: UserSettings? = null
        vm.settings.collect { settings ->
            // 只有影响挂件的字段变了才刷新：周课表每翻一周都会写「上次浏览的周次」，
            // 不挡的话每次翻周都会重排一批闹钟（主线程几十 ms 的尖峰）。
            val prev = last
            if (prev != null && prev.periodTimes == settings.periodTimes) {
                return@collect
            }
            last = settings
            // 读库 + 几十次 binder 往返，别占主线程。
            withContext(Dispatchers.Default) {
                // 改课表/导课/改作息后回到桌面，不该还看到上一版内容。
                // 挂件自己读库算边界，不依赖这里算出的 semester。
                WidgetRefresh.refresh(appContext)
            }
        }
    }
}
