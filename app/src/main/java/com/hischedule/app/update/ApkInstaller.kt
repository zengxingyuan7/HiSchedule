package com.hischedule.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * APK 应用内下载与安装。
 *
 * 下载走 HttpURLConnection 流式写入内部缓存（cacheDir/update/），不需要存储权限，
 * 进度按百分比回调给 UI；安装用 FileProvider 的 content:// URI 交给系统安装器。
 * 首次安装会触发「允许安装未知应用」的系统授权页——REQUEST_INSTALL_PACKAGES 已声明，
 * 授权回来后用户再点一次「立即安装」即可，不需要再下载。
 */
object ApkInstaller {

    /** 单个下载任务：文件 + 可取消。 */
    class DownloadCancelled : CancellationException("download cancelled")

    /**
     * 把 APK 下载到内部缓存目录并返回文件。开下前清掉旧版本残留，
     * [onProgress] 在 IO 线程回调（0..100），Compose 状态写入是线程安全的，直接赋值即可。
     * 协程取消时立刻中断并抛 [DownloadCancelled]，半截文件下次开下前会被清掉。
     */
    suspend fun download(
        context: Context,
        url: String,
        versionName: String,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "HiSchedule-$versionName.apk")

        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 15_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "HiSchedule-App")
            if (conn.responseCode != 200) {
                throw IllegalStateException("下载失败：HTTP ${conn.responseCode}")
            }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    var lastPct = -1
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        read += n
                        if (total > 0) {
                            val pct = (read * 100 / total).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct.coerceIn(0, 100))
                            }
                        }
                    }
                }
            }
            target
        } finally {
            conn.disconnect()
        }
    }

    /** 未拿到「安装未知应用」授权时返回 false，先去授权页。 */
    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    /** 跳到系统的「允许安装未知应用」授权页，回来后再点安装。 */
    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** 交给系统安装器：弹出标准安装确认框，覆盖安装同签名包。 */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_ACTIVITY_NEW_TASK,
                )
            },
        )
    }
}
