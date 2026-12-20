package com.hischedule.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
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
import java.security.MessageDigest

/**
 * APK 应用内下载与安装。
 *
 * 下载走 HttpURLConnection 流式写入内部缓存（cacheDir/update/），不需要存储权限，
 * 进度按百分比回调给 UI；安装用 FileProvider 的 content:// URI 交给系统安装器。
 * 首次安装会触发「允许安装未知应用」的系统授权页——REQUEST_INSTALL_PACKAGES 已声明，
 * 授权回来后用户再点一次「立即安装」即可，不需要再下载。
 */
object ApkInstaller {

    /**
     * 下完了但「不是我们要的那个包」：大小 / 摘要 / 包名 / 签名对不上。
     *
     * 单独一个类型是为了让上层能说清原因——把校验失败混在「下载失败，请检查网络」里，
     * 用户会一直重试同一个坏包。抛出时文件已经被删掉，不会留个半成品在缓存里。
     */
    class VerificationFailed(message: String) : IllegalStateException(message)

    /**
     * 把 APK 下载到内部缓存目录并返回文件。开下前清掉旧版本残留，
     * [onProgress] 在 IO 线程回调（0..100），Compose 状态写入是线程安全的，直接赋值即可。
     * 协程取消时抛 [CancellationException]（下载循环里的 `ensureActive()` 或 `withContext` 退出时），
     * 半截文件下次开下前会被清掉。
     */
    suspend fun download(
        context: Context,
        url: String,
        versionName: String,
        expectedSha256: String? = null,
        expectedSize: Long? = null,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        // 文件名带本次任务的唯一后缀：取消后旧任务可能还阻塞在 read 上最多一个 readTimeout，
        // 用户马上重下时新旧两个任务会并存；共用固定文件名的话，旧任务收尾时
        // `catch { target.delete() }` 会把新任务正在写的文件删掉，新任务最后必然验包失败。
        // 各写各的文件，收尾时也只会删自己的那一份。
        val target = File(dir, "HiSchedule-$versionName-${System.nanoTime()}.apk")

        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 15_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "HiSchedule-App")
            if (conn.responseCode != 200) {
                throw IllegalStateException("下载失败：HTTP ${conn.responseCode}")
            }
            // 连上了、HTTP 200 才报首帧进度（0）：上层据此才切到「下载中」显示进度条。
            // 连不上在这里之前就抛异常，界面不会先闪一下进度条再消失。
            onProgress(0)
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
            // 落盘之后再验：下载过程的长度比对只覆盖 content-length，代理截断、
            // 中间人换包、CDN 缓存了旧版本这些都拦不住。
            verify(context, target, expectedSha256, expectedSize)
            target
        } catch (e: Throwable) {
            // 半截 / 验不过的包一律不留：留着只会让下次「点击安装」装到一个坏文件。
            target.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 安装前自检四件事：大小、摘要（发布信息带才查）、包名、签名。
     *
     * 系统安装器本来就会拦「同包名不同签名」，但它的报错是一句笼统的「安装失败」，
     * 用户看不出是包坏了还是手机不让装；而且它拦不住「同签名但内容被截断」这种。
     * 自己先比对，失败时能说清楚，也不给系统安装器一次莫名其妙的机会。
     */
    private fun verify(
        context: Context,
        apk: File,
        expectedSha256: String?,
        expectedSize: Long?,
    ) {
        if (expectedSize != null && apk.length() != expectedSize) {
            throw VerificationFailed("更新包不完整（大小对不上），请重新下载")
        }
        if (!expectedSha256.isNullOrBlank()) {
            val actual = sha256(apk)
            if (!actual.equals(expectedSha256, ignoreCase = true)) {
                throw VerificationFailed("更新包摘要对不上，已丢弃，请重新下载")
            }
        }
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: throw VerificationFailed("下载到的不是可安装的 APK，请重新下载")
        if (archive.packageName != context.packageName) {
            throw VerificationFailed("下载到的不是本应用的更新包，已丢弃")
        }
        val ours = runCatching {
            signerDigests(pm, pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES))
        }.getOrDefault(emptySet())
        val theirs = signerDigests(pm, archive)
        // 读不到自己的签名（极少数 ROM）就不拦：系统安装器仍会拒绝不同签名的包。
        if (ours.isNotEmpty() && theirs.isNotEmpty() && ours.intersect(theirs).isEmpty()) {
            throw VerificationFailed("更新包签名与应用不一致，已丢弃")
        }
    }

    /** 签名证书的 SHA-256 集合：多签 / 换过密钥时按「有交集即可」判断。 */
    private fun signerDigests(pm: PackageManager, info: PackageInfo): Set<String> {
        val signing = info.signingInfo ?: return emptySet()
        val signers = if (signing.hasMultipleSigners()) {
            signing.apkContentsSigners
        } else {
            signing.apkContentsSigners + signing.signingCertificateHistory
        }
        return signers.orEmpty()
            .map { digest(it.toByteArray()) }
            .toSet()
    }

    private fun sha256(file: File): String = file.inputStream().use { input ->
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            md.update(buffer, 0, n)
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun digest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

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
