package com.hischedule.app.update

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hischedule.app.domain.DownloadSource
import com.hischedule.app.domain.UpdateChannel
import com.hischedule.app.ui.MessageCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 关于页「检查更新」的会话内状态：检查中 / 已是最新 / 暂无发布 / 发现新版本。
 *
 * 2026-12-29 从 [AboutScreen] 的 `remember` 提出来：关于页是 NavHost 的子页，跳去更新日志
 * 会离开组合、回来整页重建，原来那三个 `remember` 布尔/对象全被重置，用户刚查出来的
 * 「已是最新版本」看眼日志就没了，行右侧空白，像没查过；「发现新版本」被冲掉还会失去
 * 重新打开更新卡片的入口。
 *
 * 生命周期与 [UpdateDownloadManager] 同档——只在内存里活一个进程，不落盘：
 * - 同一进程内离开「关于」再回来仍记得上次结果（跟随渠道，[syncChannel] 不匹配即失效）；
 * - 切换「版本类型」立即作废并取消进行中的请求，旧渠道的结论不能挂在新渠道上；
 * - App 重启后清空，重新由用户或冷启动自动检查决定，避免把几小时前的「已是最新」当事实。
 */
object UpdateCheckState {

    sealed interface Result {
        data object UpToDate : Result
        data object NoRelease : Result
        data class Found(val release: Updater.ReleaseInfo) : Result
    }

    /** 结果只在检查发起的那个渠道下有效；别的渠道读到的恒为 null。 */
    private var channel by mutableStateOf<UpdateChannel?>(null)
    private var result by mutableStateOf<Result?>(null)
    private var checking by mutableStateOf(false)
    private var job: Job? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 当前渠道的检查结果；渠道不匹配或还没查过时为 null。 */
    fun resultFor(channel: UpdateChannel): Result? =
        if (this.channel == channel) result else null

    /** 当前渠道是否正在检查。 */
    fun isChecking(channel: UpdateChannel): Boolean =
        this.channel == channel && checking

    /**
     * 设置页改了「版本类型」：旧结果不再成立，进行中的请求也一起取消。
     * 首次进入时只是记下当前渠道，不做多余清空。
     */
    fun syncChannel(channel: UpdateChannel) {
        if (this.channel == channel) return
        this.channel = channel
        result = null
        job?.cancel()
        job = null
        checking = false
    }

    /**
     * 手动检查更新。请求挂在对象自己的 scope 上而不是页面：查的过程中切去更新日志，
     * 回来仍能看到「检查中…」或最终结果，不会半路被页面销毁掐断。
     *
     * 失败只走 [MessageCenter] 提示，不在行右侧留状态；成功结果写回 [result]。
     */
    fun check(
        context: Context,
        channel: UpdateChannel,
        currentVersion: String,
        downloadSource: DownloadSource,
    ) {
        if (this.channel == channel && checking) return
        job?.cancel()
        this.channel = channel
        result = null
        checking = true
        val appContext = context.applicationContext
        // 手动检查优先：通知冷启动的自动检查别再查、别再弹（避免同一张更新卡片被替换、闪一下）。
        UpdatePrompt.markManualChecked()
        job = scope.launch {
            val fetch = Updater.fetchLatestRelease(channel)
            // 请求期间渠道被切换：这次结果属于旧渠道，直接丢弃，别盖到新渠道的状态上。
            if (this@UpdateCheckState.channel != channel) return@launch
            checking = false
            when (fetch) {
                is Updater.FetchResult.Found ->
                    if (Updater.isNewer(fetch.release.versionName, currentVersion)) {
                        // 卡片由 MainActivity 里的唯一入口渲染（见 UpdatePrompt）。
                        // 同时记下「这个版本用户已经手动看过了」：之后冷启动的自动检查
                        // 再查到同一版本只静默核对，不再重复弹窗。
                        UpdatePrompt.markSeenByManualCheck(appContext, fetch.release.versionName)
                        result = Result.Found(fetch.release)
                        UpdatePrompt.show(fetch.release, downloadSource)
                    } else {
                        result = Result.UpToDate
                    }
                // 选了正式版但仓库还没发过正式版：这是通道为空，不是网络挂了。
                Updater.FetchResult.NoRelease -> result = Result.NoRelease
                Updater.FetchResult.Failed ->
                    MessageCenter.post("检查失败，请检查网络后重试")
            }
        }
    }
}
