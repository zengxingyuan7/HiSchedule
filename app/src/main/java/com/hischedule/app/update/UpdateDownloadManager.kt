package com.hischedule.app.update

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.hischedule.app.ui.MessageCenter

/**
 * 更新包下载管理：进程级单例，下载不挂在任何一张卡片/页面的生命周期上。
 *
 * 「发现新版本」卡片点下载后即可关掉卡片，下载在后台继续；关于页随时显示进度，
 * 下载完成直接在关于页（或重开的卡片里）点「安装」。进程被杀下载会中断——
 * APK 只有几 MB，重新点一下几秒就能下完，不值得为它养一个前台 Service。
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
    fun start(context: Context, release: Updater.ReleaseInfo) {
        if (job?.isActive == true) return
        val url = release.downloadUrl ?: run {
            // 没挂 APK 资产的 Release：退回网页让用户手动下。
            openUrl(context.applicationContext, release.releasePageUrl)
            return
        }
        val appContext = context.applicationContext
        // 先抹掉落盘记录：[ApkInstaller.download] 第一件事就是清空缓存目录，
        // 中途失败 / 取消时旧记录指向的文件已经不在了，留着只会让下次启动空欢喜。
        clearPersisted(appContext)
        _state.value = State.Downloading(0)
        job = scope.launch {
            try {
                val file = ApkInstaller.download(
                    context = appContext,
                    url = url,
                    versionName = release.versionName,
                    // 发布信息里带的摘要 / 大小：有就校验（GitHub 会给 sha256 摘要）。
                    expectedSha256 = release.apkSha256,
                    expectedSize = release.apkSize,
                ) { progress ->
                    _state.value = State.Downloading(progress)
                }
                _state.value = State.Done(file, release.versionName)
                // 先落盘再提示：进程在提示那一瞬间被杀掉，下次启动仍然能接着装。
                appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_VERSION, release.versionName)
                    .putString(KEY_PATH, file.absolutePath)
                    .apply()
                withContext(Dispatchers.Main) {
                    MessageCenter.post("更新包已下载")
                }
            } catch (e: ApkInstaller.DownloadCancelled) {
                _state.value = State.Idle
            } catch (e: ApkInstaller.VerificationFailed) {
                // 校验失败已经带着具体原因（大小 / 摘要 / 签名），原样给用户看：
                // 混成「请检查网络」只会让人一直重试同一个坏包。
                _state.value = State.Failed(e.message ?: "更新包校验失败，请重新下载")
            } catch (e: Exception) {
                _state.value = State.Failed("下载失败，请检查网络后重试")
            }
        }
    }

    /** 取消下载，回到空闲态（半截文件下次开下前会被清掉）。 */
    fun cancel() {
        job?.cancel()
        job = null
        _state.value = State.Idle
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

    private fun clearPersisted(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
