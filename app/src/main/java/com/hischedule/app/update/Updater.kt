package com.hischedule.app.update

import android.content.Context
import android.util.Log
import com.hischedule.app.domain.UpdateChannel
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max

/**
 * GitHub 仓库与更新检测。
 *
 * 更新源就是 GitHub Releases：打 `v1.0.0-beta01` 这样的 tag 发一个 Release（附上 APK），
 * App 端拉 Release 列表比对版本号，弹更新卡片；下载交给系统浏览器/下载管理器，
 * App 内不做安装器——省掉下载存储权限和 APK 完整性校验的两摊子事。
 *
 * 注意别用 `/releases/latest`：那个接口**只返回正式版**，标了 pre-release 的
 * （beta/rc 全都属于此列）一律被排除。项目后续仍会发 Beta，请求 latest 会漏掉
 * 预览通道的版本，所以走列表接口按用户选择的渠道自己挑。
 */
object Updater {

    private const val TAG = "Updater"

    const val REPO_OWNER = "zengxingyuan7"
    const val REPO_NAME = "HiSchedule"
    const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
    private const val RELEASES_API =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=30"

    /** 网络请求的最大尝试次数（含首次）。 */
    private const val ATTEMPTS = 2

    /** 一条最新 Release 的关键信息。[downloadUrl] 为 null 时退回 Release 网页。 */
    data class ReleaseInfo(
        val tagName: String,
        val versionName: String,
        val notes: String,
        val downloadUrl: String?,
        /** 发布时 GitHub 给的 `sha256:…`（有才校验，没有就只靠签名与包名比对）。 */
        val apkSha256: String? = null,
        /** 资产字节数，用来先拦「下到一半」的包。 */
        val apkSize: Long? = null,
        val releasePageUrl: String,
        /** 发布时间（ISO 8601，如 2026-12-07T06:27:29Z）。只有更新日志页会用到。 */
        val publishedAt: String = "",
    )

    /**
     * 一次检查的结果。必须把「没有发布」和「网络失败」分开：
     * 选了正式版但仓库还没发过正式版时，提示「检查失败，请检查网络」会把人带偏。
     */
    sealed interface FetchResult {
        data class Found(val release: ReleaseInfo) : FetchResult

        /** 请求成功，但该通道一条可用发布都没有。 */
        data object NoRelease : FetchResult

        /** 网络异常 / HTTP 非 200 / 解析失败。 */
        data object Failed : FetchResult
    }

    /** 当前安装包的 versionName，读不到就退回 "0.0.0"（永远视为可更新）。 */
    fun currentVersionName(context: Context): String =
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifEmpty { "0.0.0" }

    /**
     * 拉取指定通道的最新 Release。网络失败、请求被拒返回 [FetchResult.Failed]，
     * 请求成功但该通道没有发布返回 [FetchResult.NoRelease]，由调用方决定给用户看什么
     * ——自动检测要静默，手动检查要提示。
     *
     * 会重试一次：手机侧的代理/VPN 常出现瞬时的 DNS 或 TLS 抖动（fake-ip 隧道建立前
     * 的首个连接最容易失败），一次失败就报错太脆。只有真失败才重试，空列表不重试。
     */
    suspend fun fetchLatestRelease(
        channel: UpdateChannel = UpdateChannel.STABLE,
    ): FetchResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        var lastError: Throwable? = null
        repeat(ATTEMPTS) { attempt ->
            val outcome = runCatching { requestLatest(channel) }
            val result = outcome.getOrElse { FetchResult.Failed }
            if (result is FetchResult.Found || result == FetchResult.NoRelease) {
                return@withContext result
            }
            lastError = outcome.exceptionOrNull()
            if (attempt < ATTEMPTS - 1) kotlinx.coroutines.delay(400)
        }
        Log.w(TAG, "release list 请求失败（已重试 $ATTEMPTS 次）", lastError)
        FetchResult.Failed
    }

    /** 单次请求：HTTP 非 200 记为失败，列表里没有该通道的发布记为空。 */
    private fun requestLatest(channel: UpdateChannel): FetchResult {
        val conn = URL(RELEASES_API).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            // GitHub API 强制要求 User-Agent，缺了直接 403。
            conn.setRequestProperty("User-Agent", "HiSchedule-App")
            if (conn.responseCode != 200) {
                Log.w(TAG, "release list HTTP ${conn.responseCode}")
                return FetchResult.Failed
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val release = pickLatest(JSONArray(body), channel)
            return if (release != null) {
                FetchResult.Found(release)
            } else {
                Log.w(TAG, "release list 里没有 ${channel.name} 通道的发布")
                FetchResult.NoRelease
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 拉取完整更新日志（GitHub 返回的顺序：发布时间倒序，最多 30 条）。
     *
     * 返回 `null` 表示网络失败 —— 更新日志页要区分「一条都没发过」和「没连上」，
     * 用空列表兜底会让人以为项目从没发过版。草稿排除，其余全给：
     * **不按通道过滤**，因为日志是历史记录，正式版用户也该看见自己将来会升到的那版改了什么。
     *
     * 复用 [RELEASES_API] 同一个地址；这里不重试 —— 页面本身有「重试」按钮，
     * 再叠一层 400ms 的自动重试只会让点击到失败之间的等待变长。
     */
    suspend fun fetchReleases(): List<ReleaseInfo>? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val conn = URL(RELEASES_API).openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 8_000
                    conn.readTimeout = 8_000
                    conn.setRequestProperty("Accept", "application/vnd.github+json")
                    conn.setRequestProperty("User-Agent", "HiSchedule-App")
                    if (conn.responseCode != 200) {
                        Log.w(TAG, "changelog HTTP ${conn.responseCode}")
                        return@runCatching null
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val array = JSONArray(body)
                    val list = buildList<ReleaseInfo> {
                        for (i in 0 until array.length()) {
                            val obj = array.optJSONObject(i) ?: continue
                            if (obj.optBoolean("draft")) continue
                            add(parseRelease(obj))
                        }
                    }
                    list
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

    /**
     * 从 Release 列表里挑出该通道最新的一个：跳过草稿，按版本号比较而不是取第一个——
     * 列表是按创建时间倒序的，补发一个旧 tag 的 Release 就会把第一项挤成旧版本。
     *
     * 通道过滤：
     * - [UpdateChannel.STABLE] 只留正式版（tag 不带 alpha/beta/rc 后缀）；
     * - [UpdateChannel.PRE_RELEASE] 预发布与正式版都要——正式版比同基号的 beta 新，
     *   Beta 用户应当能一路升到正式版，不然发正式版那天反而收不到通知。
     */
    private fun pickLatest(releases: JSONArray, channel: UpdateChannel): ReleaseInfo? {
        var best: ReleaseInfo? = null
        for (i in 0 until releases.length()) {
            val obj = releases.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft")) continue
            val info = parseRelease(obj)
            // GitHub 上的 pre-release 勾选与 tag 后缀任一成立即视为预发布：
            // 有人可能发 tag=v1.0.0 却勾了 pre-release，这种不该进正式通道。
            val preRelease = obj.optBoolean("prerelease") || !isStableVersion(info.versionName)
            if (channel == UpdateChannel.STABLE && preRelease) continue
            if (best == null || isNewer(info.versionName, best.versionName)) {
                best = info
            }
        }
        return best
    }

    private fun parseRelease(json: JSONObject): ReleaseInfo {
        val tag = json.optString("tag_name").removePrefix("v")
        val assets = json.optJSONArray("assets")
        var downloadUrl: String? = null
        var apkSha256: String? = null
        var apkSize: Long? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (name.endsWith(".apk")) {
                    downloadUrl = asset.optString("browser_download_url")
                    // GitHub 从 2023 起给每个资产算摘要（`sha256:<hex>`）。有就拿来校验，
                    // 没有（老接口 / 镜像）留空，安装前还有签名比对那一道。
                    apkSha256 = asset.optString("digest")
                        .removePrefix("sha256:")
                        .takeIf { it.length == 64 }?.lowercase()
                    apkSize = asset.optLong("size").takeIf { it > 0 }
                    break
                }
            }
        }
        return ReleaseInfo(
            tagName = tag,
            versionName = tag,
            notes = stripVersionHeading(json.optString("body").trim(), tag),
            downloadUrl = downloadUrl,
            apkSha256 = apkSha256,
            apkSize = apkSize,
            releasePageUrl = json.optString("html_url").ifEmpty { "$REPO_URL/releases" },
            publishedAt = json.optString("published_at"),
        )
    }

    /**
     * 去掉正文开头那行「只写了版本号」的标题。
     *
     * 发版时习惯把 body 写成 `## 1.1.0-beta3` 起头，而弹窗副标题、更新日志卡片顶部
     * 本来就已经显示版本号了 —— 正文再来一遍就是「两个一模一样的版本号」。
     * 只删首个标题且它确实是版本号（`1.1.0-beta3` / `v1.1.0-beta3` / `1.1.0 Beta3` 都认）；
     * `## 材质` 这种真正的分组标题、以及首行就是正文的说明，一概不动。
     */
    private fun stripVersionHeading(body: String, version: String): String {
        val lines = body.lines()
        val first = lines.indexOfFirst { it.isNotBlank() }
        if (first < 0) return body
        val line = lines[first].trim()
        if (!line.startsWith("#")) return body
        val heading = normalizeVersionText(line.trimStart('#').trim())
        val target = normalizeVersionText(version)
        if (target.isEmpty() || !heading.startsWith(target)) return body
        // 版本号后面还跟了真正的标题文字（`1.1.0-beta4 · 新增 XX`）就保留这一行，
        // 那是有信息量的分组标题；只有「纯版本号」（最多带个 · | ：分隔符）才删。
        val rest = heading.removePrefix(target)
        if (rest.any { it.isLetterOrDigit() }) return body
        return lines.drop(first + 1).joinToString("\n").trim()
    }

    /** 比较版本号文字时忽略大小写、`v` 前缀和分隔符：`1.1.0 Beta3` == `v1.1.0-beta3`。 */
    private fun normalizeVersionText(raw: String): String =
        raw.trim().lowercase().removePrefix("v").filter { it.isLetterOrDigit() || it == '.' }

    /**
     * 远端版本是否比本地新。语义化比较，认这种写法：
     * 基本号 `1.2.3` + 可选预发布后缀 `alpha01 / beta2 / rc1`（无后缀 = 正式版）。
     * 规则：基本号按数字逐段比；相同则正式版 > rc > beta > alpha，同渠道比序号。
     * 解析不了的写法一律返回 false（宁可漏报一次更新，不误报打扰）。
     */
    fun isNewer(remote: String, current: String): Boolean {
        val r = parseVersion(remote) ?: return false
        val c = parseVersion(current) ?: return false
        for (i in 0 until max(r.size, c.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /**
     * 展开成可比的数字数组：`[major, minor, patch, 渠道权重, 渠道序号]`。
     * 渠道权重：alpha=0、beta=1、rc=2、正式版=3。
     */
    /**
     * 是否正式版：tag 里没有 alpha/beta/rc 后缀，也没有别的解析不了的怪后缀。
     * 解析不了的一律不算正式版——宁可漏进正式通道，也不要把 beta 推给只想要稳定版的用户。
     */
    fun isStableVersion(raw: String): Boolean =
        parseVersion(raw)?.let { it[it.size - 2] == STABLE_CHANNEL_RANK } ?: false

    private fun parseVersion(raw: String): List<Int>? {
        val v = raw.trim().removePrefix("v").lowercase()
        // 基本号与后缀分家：`1.0.0-beta01` → ("1.0.0", "beta01")
        val dash = v.indexOfFirst { it == '-' || it == '+' }
        val base = if (dash >= 0) v.substring(0, dash) else v
        val suffix = if (dash >= 0) v.substring(dash + 1) else ""

        val numbers = base.split('.').map { it.toIntOrNull() ?: return null }
        if (numbers.isEmpty()) return null

        val (channelRank, channelNum) = when {
            suffix.isEmpty() -> STABLE_CHANNEL_RANK to 0
            suffix.startsWith("alpha") -> 0 to trailingNum(suffix, "alpha")
            suffix.startsWith("beta") -> 1 to trailingNum(suffix, "beta")
            suffix.startsWith("rc") -> 2 to trailingNum(suffix, "rc")
            else -> return null
        }
        return numbers + listOf(channelRank, channelNum)
    }

    private fun trailingNum(suffix: String, channel: String): Int =
        suffix.removePrefix(channel).trimStart('0', '.', '-', '_').takeWhile { it.isDigit() }
            .ifEmpty { "0" }.toInt()

    /** 渠道权重的最高档：无后缀 = 正式版。 */
    private const val STABLE_CHANNEL_RANK = 3
}
