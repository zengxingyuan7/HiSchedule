package com.hischedule.app

import android.os.Bundle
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
import com.hischedule.app.notification.CourseReminder
import com.hischedule.app.update.UpdateAvailableDialog
import com.hischedule.app.update.UpdateDownloadManager
import com.hischedule.app.update.Updater
import com.hischedule.app.ui.AppRoot
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.widget.WidgetRefresh
import com.hischedule.app.ui.theme.HiScheduleTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    /**
     * 当前是否深色。
     *
     * 为什么不直接用 `isSystemInDarkTheme()`：那个读的是 LocalConfiguration，而
     * LocalConfiguration 来自本 Activity 的 resources —— 见下面 attachBaseContext，
     * 这里的 resources 是 `createConfigurationContext` 造出来的**独立一份**，
     * 系统更新全局配置时带不上它。声明了 `configChanges="uiMode"`（切暗色不重建 Activity，
     * 才不会把导入页的 WebView、当前 tab、导航栈一起打回出生点）之后，
     * 那份 resources 里的 uiMode 就永远停在启动那一刻，Compose 也就永远看不到变化。
     * 所以深浅改由 [onConfigurationChanged] 从系统真实配置里接过来，再喂给 HiScheduleTheme。
     */
    private var systemDark by mutableStateOf(false)

    /**
     * App 文案全部为中文，这里把应用内语言固定为简体中文，
     * 让 Material 3 官方组件（日期/时间选择器等）的系统文案与界面保持一致。
     *
     * 副作用：这份 context 的 Resources 不参与系统配置的全局更新，uiMode 之类的变化
     * 只能靠 [onConfigurationChanged] 自己接（见 [systemDark] 的注释）。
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
        if (isFinishing) NavStateStore.clear(applicationContext)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CourseReminder.createChannel(this)
        // 上次下好的更新包要接回来：下载状态是进程级内存状态，划掉 App 就忘了，
        // 缓存里的 APK 会变成孤儿文件、下次还得重下（见 UpdateDownloadManager.restore）。
        // 放在 setContent 之前：关于页一进来读到的就是恢复后的状态。
        UpdateDownloadManager.restore(applicationContext)
        // 冷启动时的那一次不会经过 onConfigurationChanged。
        systemDark = resources.configuration.isNightMode()

        setContent {
            HiScheduleTheme(dark = systemDark) {
                val context = LocalContext.current
                val vm: ScheduleViewModel = viewModel {
                    ScheduleViewModel(ScheduleRepository.get(context.applicationContext))
                }

                // 通知权限不再开机就申请：默认关闭课前提醒，等用户在「课程提醒」里
                // 手动打开开关时再申请，没权限就不排闹钟（见 CourseReminder.schedule）。

                AppRoot(vm, coldStart = savedInstanceState == null)
                // 重排闹钟的订阅必须隔离在这个小 composable 里：
                // 周课表每翻一周都会写「上次浏览的周次」，settings 会跟着重新发射；
                // 如果在顶层读 settings，AppRoot(vm) 因为 vm 非 stable 无法跳过，
                // 每次翻周都会把整棵 UI 树重录一遍（真机实测单帧 50–80ms 的尖峰）。
                ReminderRescheduleEffect(context.applicationContext, vm)
                // 自动检测更新（开启应用时检查一次）：只在「有新版本」时弹卡片，
                // 已最新 / 网络失败都保持安静——启动时不该被无意义的打扰。
                AutoUpdateCheckEffect(context.applicationContext)
            }
        }
    }
}

/**
 * 开启应用时自动检测更新：开关打开后每次冷启动检查一次 GitHub Releases。
 * 只在有新版本时弹卡片；检测失败、已是最新都静默。只重组自己，不波及 AppRoot。
 */
@Composable
private fun AutoUpdateCheckEffect(appContext: android.content.Context) {
    var pendingRelease by remember { mutableStateOf<Updater.ReleaseInfo?>(null) }
    // 上一次看到开关时的状态：只在「关 → 开」的翻转后检查一次，settings 的其他
    // 变化（翻周写盘等）不会引发重复请求。
    var lastCheckedState by remember { mutableStateOf<Boolean?>(null) }
    val repo = remember(appContext) { ScheduleRepository.get(appContext) }

    LaunchedEffect(repo) {
        // 必须直接收 DataStore 的流：ViewModel.settings 是 stateIn(initialValue = UserSettings())，
        // 首帧会先发一个默认值（autoCheckUpdate = true），用户明明关了开关也会被它
        // 当成「开着」触发一次检查并弹更新卡片；DataStore 流只发真正落盘的设置。
        repo.userSettings.collect { settings ->
            if (settings.autoCheckUpdate && lastCheckedState != true) {
                val current = Updater.currentVersionName(appContext)
                // 走用户在关于页选的通道：只想要正式版的人不该被 beta 弹窗打扰。
                val latest = Updater.fetchLatestRelease(settings.releaseChannel)
                if (latest is Updater.FetchResult.Found &&
                    Updater.isNewer(latest.release.versionName, current)
                ) {
                    pendingRelease = latest.release
                }
            }
            lastCheckedState = settings.autoCheckUpdate
        }
    }

    pendingRelease?.let { release ->
        UpdateAvailableDialog(release = release, onDismiss = { pendingRelease = null })
    }
}

/** settings / 课程 / 学期任一变化后重排课前闹钟。只重组自己，不波及 AppRoot。 */
@Composable
private fun ReminderRescheduleEffect(appContext: android.content.Context, vm: ScheduleViewModel) {
    // 跟「提醒该跟着的那张课表」：选中的那张今天还在学期范围内就用它，否则用今天
    // 正在上的那张（见 ScheduleViewModel.reminderSemester）。所以换一张旧课表时
    // 这里算出来的还是同一张、同一批课，闹钟不会被清掉再排一遍。
    val courses by vm.reminderCourses.collectAsState()
    val semester by vm.reminderSemester.collectAsState()
    LaunchedEffect(vm, courses, semester) {
        var last: UserSettings? = null
        vm.settings.collect { settings ->
            // 只有影响闹钟的字段变了才重排：周课表每翻一周都会写「上次浏览的周次」，
            // 不挡的话每次翻周都会取消并重排几十个闹钟（主线程几十 ms 的尖峰）。
            val prev = last
            if (prev != null &&
                prev.notificationsEnabled == settings.notificationsEnabled &&
                prev.classReminderMinutes == settings.classReminderMinutes &&
                prev.dailyReminderEnabled == settings.dailyReminderEnabled &&
                prev.dailyReminderTime == settings.dailyReminderTime &&
                prev.periodTimes == settings.periodTimes
            ) {
                return@collect
            }
            last = settings
            // 取消/重排是几十次 binder 往返 + 逐课解析周次表达式，别占主线程。
            withContext(Dispatchers.Default) {
                CourseReminder.schedule(appContext, semester, settings, courses)
                // 同一批数据变更也要重画挂件：改课表/导课/改作息后回到桌面，
                // 不该还看到上一版内容。挂件自己读库算边界，不依赖这里算出的 semester。
                WidgetRefresh.refresh(appContext)
            }
        }
    }
}
