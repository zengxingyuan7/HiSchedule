package com.hischedule.app.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import com.hischedule.app.domain.DownloadSource
import com.hischedule.app.ui.MessageCenter

/**
 * 更新包下载管理：进程级单例，下载不挂在任何一张卡片/页面的生命周期上。
 *
 * 「发现新版本」卡片点下载后即可关掉卡片，下载在后台继续；关于页随时显示进度，
 * 下载完成直接在关于页（或重开的卡片里）点「安装」。下载只走用户在「设置 → 下载源」里选的来源，
 * 不再在开下前测速。进程被杀下载会中断，但不值得为它养一个前台 Service：选 GitHub 时
 * Range 分片留在缓存里，下次点下载从断点续上；用户主动点「取消下载」则视为放弃这次下载，
 * 半截分片与临时包全部丢弃，再次点下载从 0 开始。选 Gitee 时附件不支持 Range，只能整包重下
 * ——APK 只有几 MB，重下也就几秒。
 */
object UpdateDownloadManager {

    /** 落盘用的偏好文件名。只存「下好的包在哪、是哪个版本」，没有敏感信息。 */
    private const val PREFS = "update"
    private const val KEY_VERSION = "downloaded_version"
    private const val KEY_PATH = "downloaded_path"

    sealed interface State {
        data object Idle : State

        /** [progress] 为 0..100。 */
        data class Downloading(val progress: Int) : State

        data class Done(val file: File, val versionName: String) : State

        data class Failed(val message: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private var job: Job? = null

    /**
     * 下载状态机的互斥锁。
     *
     * 进度回调、Done/Failed/Idle 写入、`downloadSeq` 的递增必须原子完成：
     * 只校验 `seq == downloadSeq` 再写状态的话，`cancel()` 可以恰好插在这两步之间
     * （自增序号 + 写 Idle），旧回调随后又把 Idle 覆盖回 `Downloading`；此时
     * `job == null`，界面会永远停在假「下载中 N%」，既不能取消也不能重试。
     */
    private val stateLock = Any()

    /**
     * 下载任务的序号。取消后立刻重下时，旧任务可能还有迟到的进度回调 / 收尾写入：
     * 状态只认当前序号的写入，旧任务不能把新任务的状态盖回 Idle、Downloading 或 Failed。
     * 只在 [stateLock] 内读写。
     */
    private var downloadSeq = 0

    /**
     * 冷启动时把上次下好的包接回来。
     *
     * [state] 本身是纯内存的：下完不装、把 App 划掉，状态跟着进程一起没了，
     * 缓存里的 APK 就成了谁也认不出的孤儿文件——下次点「下载更新」还会先把它清掉重下一遍。
     * 所以下载成功时把「版本 + 路径」写进 SharedPreferences，进程起来先读它：
     * 文件还在就直接回到 [State.Done]，关于页照旧写「点击安装」，不用重下。
     *
     * 记录和文件都会过期，读的时候顺手清掉，别把过期状态递给 UI：
     * - 文件没了（缓存被系统回收，或用户在设置里清过缓存）→ 记录作废；
     * - 记的版本不比当前装的新（更新装完、缓存里的包还留着）→ 文件删掉、记录作废，
     *   否则关于页会一直挂着「点击安装」，点的却是自己正在跑的版本。
     */
    fun restore(context: Context) {
        if (_state.value !is State.Idle) return
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val version = prefs.getString(KEY_VERSION, null) ?: return
        val path = prefs.getString(KEY_PATH, null)
        if (path == null) {
            clearPersisted(appContext)
            return
        }
        val file = File(path)
        if (!file.isFile || file.length() == 0L) {
            clearPersisted(appContext)
            return
        }
        if (!Updater.isNewer(version, Updater.currentVersionName(appContext))) {
            file.delete()
            clearPersisted(appContext)
            return
        }
        _state.value = State.Done(file, version)
    }

    /** 开下（已在下载中则忽略）。完成后给一条轻提示，不在关于页也能知道下完了。 */
    fun start(
        context: Context,
        release: Updater.ReleaseInfo,
        source: DownloadSource = DownloadSource.GITEE,
    ) {
        val appContext = context.applicationContext
        synchronized(stateLock) {
            if (job?.isActive == true) return
            val url = Updater.downloadUrl(release, source)
            if (url == null) {
                // 没挂 APK 资产的 Release：退回网页让用户手动下。
                openUrl(appContext, release.releasePageUrl)
                return
            }
            // 断网时直接给失败态，不发起必败的请求：否则用户点「重试」后界面会先短暂地
            // 亮一下进度条再消失，像闪了一下。
            if (!hasInternet(appContext)) {
                _state.value = State.Failed("当前网络不可用，请检查网络后重试")
                return
            }
            // 先抹掉落盘记录：开下后旧的「已下载」包会被清掉（可续传的 Range 分片保留），
            // 中途失败 / 取消时旧记录指向的文件已经不在了，留着只会让下次启动空欢喜。
            clearPersisted(appContext)
            val seq = ++downloadSeq
            // 立即切到 Downloading(0)，进度条 / 关于页行底细条当场出现。
            // 以前等首次进度回调（连上源、拿到响应）才切状态，用户会对着没反应的卡片干等 DNS 与首包。
            // 断网与「没有 APK 资产」在上面已同步拦掉，不会出现「进度条亮一下又消失」；
            // 连不上时落到 Failed 覆盖，卡片直接出失败原因。
            _state.value = State.Downloading(0)
            job = scope.launch {
                try {
                    // 直接把用户选定的下载源交给 [ApkDownloader]，下载前不再测速；
                    // GitHub 走 Range 4 分片并可断点续传，Gitee 单线程整包。
                    val file = ApkInstaller.download(
                        context = appContext,
                        url = url,
                        allowRanged = source == DownloadSource.GITHUB,
                        versionName = release.versionName,
                        // 发布信息里带的摘要 / 大小：有就校验（GitHub 会给 sha256 摘要）。
                        expectedSha256 = release.apkSha256,
                        expectedSize = release.apkSize,
                    ) { progress ->
                        // 只认可当前任务：取消后可能还有一次迟到的进度回调，别把已经置回的
                        // Idle 或紧接着开下的新任务覆盖掉。校验和写入在锁内一次完成。
                        synchronized(stateLock) {
                            if (seq == downloadSeq) {
                                _state.value = State.Downloading(progress)
                            }
                        }
                    }
                    // 取消恰好发生在下完、验包阶段时，withContext 退出前不一定已经抛；再兜一层，
                    // 别让用户点了取消、界面却变成「点击安装」。
                    ensureActive()
                    val accepted = synchronized(stateLock) {
                        if (seq != downloadSeq) {
                            false
                        } else {
                            _state.value = State.Done(file, release.versionName)
                            // 先落盘再提示：进程在提示那一瞬间被杀掉，下次启动仍然能接着装。
                            appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                                .putString(KEY_VERSION, release.versionName)
                                .putString(KEY_PATH, file.absolutePath)
                                .apply()
                            true
                        }
                    }
                    if (!accepted) {
                        // 已被取消 / 被新任务顶掉：自己的文件自己删，别留孤儿缓存。
                        file.delete()
                        return@launch
                    }
                    // 成功不弹提示（2026-12-19 删轻提示）：状态变成 Done 后按钮直接写「点击安装」。
                } catch (e: CancellationException) {
                    // 取消是正常路径：cancel() 已同步把状态置回 Idle，这里不再写状态，
                    // 免得盖掉紧接着开下的新任务；原样抛出保持取消语义。
                    throw e
                } catch (e: ApkInstaller.VerificationFailed) {
                    // 校验失败已经带着具体原因（大小 / 摘要 / 签名），原样给用户看：
                    // 混成「请检查网络」只会让人一直重试同一个坏包。
                    synchronized(stateLock) {
                        if (seq == downloadSeq) {
                            _state.value = State.Failed(e.message ?: "更新包校验失败，请重新下载")
                        }
                    }
                } catch (e: Exception) {
                    synchronized(stateLock) {
                        if (seq == downloadSeq) {
                            _state.value = State.Failed("下载失败，请检查网络后重试")
                        }
                    }
                }
            }
        }
    }

    /** 取消下载，回到空闲态（半截分片与临时包立刻丢弃，下次点下载从头开始）。 */
    fun cancel() {
        var toCancel: Job? = null
        synchronized(stateLock) {
            toCancel = job
            job = null
            // 让旧任务的所有收尾写入都失效：只 cancel() 的话，旧任务若恰好以 IO 异常 / 验包失败
            // 收尾（而不是 CancellationException），seq 仍等于 downloadSeq，会把刚置回的 Idle 改成 Failed。
            downloadSeq++
            _state.value = State.Idle
        }
        // 在锁外取消：job.cancel() 会触发协程的取消处理，别让它在锁里重入。
        // 再主动断开在途连接：[ApkDownloader] 的 read 阻塞不响应协程取消，不断开要等满
        // 15 秒 readTimeout 才让出下载锁，用户点取消后马上重下会被卡住。
        toCancel?.cancel()
        ApkInstaller.cancelAll()
    }

    /** 安装已下载的更新包；未授权「安装未知应用」时先引导去授权页。 */
    fun install(context: Context) {
        val current = _state.value
        if (current !is State.Done) return
        // 状态在内存里，文件却可能已经被系统回收——cacheDir 本身就是「随时可清」的。
        // 不查就把不存在的路径交给系统安装器，用户看到的是「解析包时出现问题」，
        // 还以为是 APK 坏了。这里先自己发现、自己说清，再退回可重下的状态。
        if (!current.file.isFile || current.file.length() == 0L) {
            clearPersisted(context.applicationContext)
            _state.value = State.Idle
            MessageCenter.post("安装包已失效，请重新下载")
            return
        }
        if (ApkInstaller.canInstall(context)) {
            ApkInstaller.install(context, current.file)
        } else {
            // 已经跳到系统授权页，页面本身就是反馈，不再另弹一句。
            ApkInstaller.openInstallPermissionSettings(context)
        }
    }

    /**
     * 当前是否有可用网络（VPN / 代理同样带 INTERNET 能力，不会被误判成断网）。
     * 拿不到系统服务时按「有网」处理，让后续请求自己给结论。
     */
    private fun hasInternet(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun clearPersisted(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
