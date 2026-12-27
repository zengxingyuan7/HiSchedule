package com.hischedule.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * APK 应用内下载与安装。
 *
 * 传输在 [ApkDownloader]：只从用户选定的单一来源直接下载（不再测速），GitHub 4 连接分片
 * （同任务重试 / 进程重建可续传，取消后重下从头开始），Gitee 单线程整包；文件落在内部缓存（cacheDir/update/），不需要存储权限。
 * 本文件负责验包与安装：进度按百分比回调给 UI，安装用 FileProvider 的 content:// URI 交给系统
 * 安装器。首次安装会触发「允许安装未知应用」的系统授权页——REQUEST_INSTALL_PACKAGES 已声明，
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
     * 下载更新包到内部缓存并返回验过包的文件。
     *
     * [url] 是用户选定下载源（设置里的 GitHub / Gitee）给出的唯一地址；[allowRanged] 为 true
     * （GitHub）时走 Range 分片，否则单线程整包（Gitee）。下载前不测速，不换源；用户取消会
     * 丢弃半截分片，下次开下从头开始。
     * 校验不过的文件删掉再抛 [VerificationFailed]，绝不留坏包。
     *
     * [onProgress] 在 IO 线程回调（0..100），多分片并发下由 [ApkDownloader] 保证单调去重，
     * Compose 状态写入是线程安全的，直接赋值即可。
     */
    suspend fun download(
        context: Context,
        url: String,
        allowRanged: Boolean,
        versionName: String,
        expectedSha256: String? = null,
        expectedSize: Long? = null,
        onProgress: (Int) -> Unit,
    ): File {
        require(url.isNotBlank()) { "没有可用的下载地址" }
        val dir = File(context.cacheDir, "update")
        val file = ApkDownloader.download(dir, url, versionName, expectedSize, allowRanged, onProgress)
        withContext(Dispatchers.IO) {
            try {
                verify(context, file, expectedSha256, expectedSize)
            } catch (e: Throwable) {
                // 大小 / 摘要 / 包名 / 签名对不上：文件不能留，重下比装到坏包强。
                file.delete()
                throw e
            }
        }
        return file
    }

    /** 立刻断开在途下载连接（[UpdateDownloadManager.cancel] 调用），见 [ApkDownloader.cancelAll]。 */
    fun cancelAll() = ApkDownloader.cancelAll()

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
