package com.hischedule.app.update

import android.content.Context
import android.widget.Toast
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

/**
 * 更新包下载管理：进程级单例，下载不挂在任何一张卡片/页面的生命周期上。
 *
 * 「发现新版本」卡片点下载后即可关掉卡片，下载在后台继续；关于页随时显示进度，
 * 下载完成直接在关于页（或重开的卡片里）点「安装」。进程被杀下载会中断——
 * APK 只有几 MB，重新点一下几秒就能下完，不值得为它养一个前台 Service。
 */
object UpdateDownloadManager {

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

    /** 开下（已在下载中则忽略）。完成后 Toast 一句，不在关于页也能知道下完了。 */
    fun start(context: Context, release: Updater.ReleaseInfo) {
        if (job?.isActive == true) return
        val url = release.downloadUrl ?: run {
            // 没挂 APK 资产的 Release：退回网页让用户手动下。
            openUrl(context.applicationContext, release.releasePageUrl)
            return
        }
        val appContext = context.applicationContext
        _state.value = State.Downloading(0)
        job = scope.launch {
            try {
                val file = ApkInstaller.download(
                    context = appContext,
                    url = url,
                    versionName = release.versionName,
                ) { progress ->
                    _state.value = State.Downloading(progress)
                }
                _state.value = State.Done(file, release.versionName)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        appContext,
                        "更新包下载完成，到「关于 Hi 课表」页安装",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } catch (e: ApkInstaller.DownloadCancelled) {
                _state.value = State.Idle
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

    /** 丢弃已下载未安装的更新包：删文件、回到空闲态。不想装的时候省得占着缓存。 */
    fun discard() {
        val current = _state.value
        job?.cancel()
        job = null
        _state.value = State.Idle
        if (current is State.Done) {
            scope.launch(Dispatchers.IO) {
                current.file.delete()
                // 顺手清掉目录里可能残留的其他文件（半截下载等）。
                current.file.parentFile?.listFiles()?.forEach { it.delete() }
            }
        }
    }

    /** 安装已下载的更新包；未授权「安装未知应用」时先引导去授权页。 */
    fun install(context: Context) {
        val current = _state.value
        if (current !is State.Done) return
        if (ApkInstaller.canInstall(context)) {
            ApkInstaller.install(context, current.file)
        } else {
            Toast.makeText(
                context,
                "请先允许「安装未知应用」，回来再点安装",
                Toast.LENGTH_LONG,
            ).show()
            ApkInstaller.openInstallPermissionSettings(context)
        }
    }
}
