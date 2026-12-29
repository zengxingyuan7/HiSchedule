package com.hischedule.app.update

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hischedule.app.domain.DownloadSource

/**
 * 更新提示的唯一状态源：冷启动自动检查（MainActivity）与关于页手动检查（AboutScreen）共用。
 *
 * 两个入口各记各的弹窗状态时，冷启动 5 秒后的自动检查会拿着同一个新版再弹一次——
 * AppDialogHost 按「后开的替换先开的」重画整张卡片，入场动画重播，看着像窗口闪了一下；
 * 先关掉手动那张也拦不住自动那张再冒出来。现在只认这一份：
 * - [release] 只由 MainActivity 里那一个 `UpdateAvailableDialog` 消费，全 App 同时只有一张卡；
 * - [manualChecked] 标记这次启动已经手动查过：手动检查优先，自动检查不再请求、不再弹窗
 *   （用户主动点过的事，不需要 5 秒后再替他做一遍）；
 * - 手动检查已经给用户看过的新版本号会落盘（[markSeenByManualCheck]）：下次冷启动自动检查
 *   再查到同一版本时只静默核对，不再重复弹窗；更新版本号后才重新提示。
 */
object UpdatePrompt {
    private const val PREFS = "update_prompt"
    private const val KEY_MANUAL_SEEN_VERSION = "manual_seen_version"

    /** 当前的更新卡片内容；null 表示没有可展示的更新。 */
    var release by mutableStateOf<Updater.ReleaseInfo?>(null)
        private set

    /**
     * 卡片此刻是否显示。
     *
     * 点「后台下载」/ 点遮罩 / 返回只把它置 false，不清 [release]：
     * 下载继续在后台跑，关于页「检查更新」行仍能凭 [release] 把同一张进度卡再叫出来，
     * 不用重新联网检查、也不会因为冷启动自动检查没落过 UpdateCheckState 而找不到版本信息。
     */
    var visible by mutableStateOf(false)
        private set

    /** 这次提示对应的下载源：跟着「展示卡片」那一刻的设置走，卡片里点下载直接用它。 */
    var downloadSource by mutableStateOf(DownloadSource.GITEE)
        private set

    /** 本次启动是否已发起过手动检查。只在主线程读写，不需要额外可见性修饰。 */
    var manualChecked: Boolean = false
        private set

    fun show(release: Updater.ReleaseInfo, downloadSource: DownloadSource = DownloadSource.GITEE) {
        this.release = release
        this.downloadSource = downloadSource
        visible = true
    }

    /** 隐藏卡片（不丢 [release]：下载中可从关于页重新打开）。 */
    fun dismiss() {
        visible = false
    }

    /** 关于页发起手动检查时调用：手动检查优先于冷启动的自动检查。 */
    fun markManualChecked() {
        manualChecked = true
    }

    /**
     * 手动检查已经向用户展示过某个新版本：记下版本号。
     * 只影响冷启动自动检查的弹窗，不影响用户在关于页再次手动检查。
     */
    fun markSeenByManualCheck(context: Context, versionName: String) {
        prefs(context).edit().putString(KEY_MANUAL_SEEN_VERSION, versionName).apply()
    }

    /** 该版本号是否已经由手动检查向用户展示过。 */
    fun isSeenByManualCheck(context: Context, versionName: String): Boolean =
        prefs(context).getString(KEY_MANUAL_SEEN_VERSION, null) == versionName

    /** 新一次启动时清空上次留在内存里的状态（MainActivity.onCreate 里冷启动时调用）。 */
    fun resetForLaunch() {
        manualChecked = false
        release = null
        visible = false
        downloadSource = DownloadSource.GITEE
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
