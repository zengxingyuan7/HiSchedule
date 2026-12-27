package com.hischedule.app.update

import android.content.Context
import android.util.Log
import com.hischedule.app.domain.DownloadSource
import com.hischedule.app.domain.UpdateChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.max

/**
 * GitHub 仓库与更新检测。
 *
 * 更新源就是 GitHub Releases：打 `v1.0.0-beta01` 这样的 tag 发一个 Release（附上 APK），
 * App 端拉发布列表比对版本号，弹更新卡片，下载与安装都在应用内完成（[ApkInstaller]）。
 *
 * 两个数据源同时用（2026-12-19 改），**并行请求、谁先成功用谁**：
 * - `api.github.com` 的 releases 接口：直连通常走得通（国内网络对 github.com 常被
 *   超时拦截，对 API 域名反而不一定），还能拿到资产字节数与 SHA-256；但未登录限额
 *   每小时每 IP 60 次，开代理（共享出口 IP）时接口容易回 403。
 * - `github.com/.../releases.atom` 订阅源：挂在站点域名下，开代理时能通，且不受
 *   那个限额约束；但不带 pre-release 标记、资产摘要与大小。
 * 两者互补：开代理时 API 403 秒回、atom 成功；不开代理时 atom 连 github.com 会
 * 超时、API 成功。任一源返回成功就立刻采用，不用等另一个超时。
 *
 * 订阅源没有资产大小与摘要，APK 下载地址按发布约定拼（见 [apkDownloadUrl]）；
 * 下完仍做包名与签名校验，见 [ApkInstaller.verify]。
 *
 * 第三个源是 Gitee 镜像（国内用户直连 GitHub 困难时兜底）：Gitee 的 Releases 页面
 * 在 `Accept: application/json` 下直接返回 JSON（带附件地址、更新说明与预发布标记），
 * 解析失败再退回 Gitee OpenAPI。三个源同样并行请求、谁先成功用谁。
 *
 * 更新日志同样合并 GitHub 与 Gitee 两个来源（2026-12-27 用户确认保持双源）。
 * APK 下载不再测速择优：从「设置 → 下载源」里用户选定的那一个来源直接下载
 * （见 [downloadUrl]、[ApkDownloader]）。
 */
object Updater {

    private const val TAG = "Updater"

    const val REPO_OWNER = "zengxingyuan7"
    const val REPO_NAME = "HiSchedule"
    const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
    const val GITEE_OWNER = "zengxingyuan7"
    const val GITEE_REPO = "HiSchedule"
    const val GITEE_REPO_URL = "https://gitee.com/$GITEE_OWNER/$GITEE_REPO"
    private const val RELEASES_API =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=30"
    private const val RELEASES_ATOM = "https://github.com/$REPO_OWNER/$REPO_NAME/releases.atom"
    private const val GITEE_RELEASES_PAGE = "$GITEE_REPO_URL/releases"
    private const val GITEE_RELEASES_API =
        "https://gitee.com/api/v5/repos/$GITEE_OWNER/$GITEE_REPO/releases?per_page=30"

    /** 网络请求的最大尝试次数（含首次）。 */
    private const val ATTEMPTS = 2

    /** 更新日志多源合并：首个可用源返回后，最多再等其他源一小会儿来补齐列表与原始日期。 */
    private const val CHANGELOG_GRACE_MS = 1_200L

    /** Gitee 页面 JSON 每页 20 条，更新日志最多翻这么多页，防止异常 count 导致死循环。 */
    private const val GITEE_MAX_PAGES = 10

    /**
     * 跑并行请求用的独立作用域：两个源赛跑时，输掉的那个（例如直连 github.com 要等
     * 满 8 秒连接超时）不能拖住已经拿到结果的调用方——阻塞中的 HttpURLConnection
     * 不响应协程取消，若挂在 caller 的结构化并发里，仍要等它超时才能返回。
     */
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 一条最新 Release 的关键信息。[downloadUrl] 为 null 时退回 Release 网页。 */
    data class ReleaseInfo(
        val tagName: String,
        val versionName: String,
        val notes: String,
        val downloadUrl: String?,
        /**
         * 发布时 GitHub 给的 `sha256:…`。API 源有值；Atom 源拿不到摘要与大小
         * （为 null），安装前靠包名 + 签名比对兜底。
         */
        val apkSha256: String? = null,
        /** 资产字节数；同 [apkSha256]，Atom 源下为 null。 */
        val apkSize: Long? = null,
        val releasePageUrl: String,
        /** 发布时间（ISO 8601，如 2026-12-07T06:27:29Z）。只有更新日志页会用到。 */
        val publishedAt: String = "",
        /** GitHub 上勾选的 pre-release 标记。Atom 源没有这个字段，恒为 false（靠版本号后缀判）。 */
        val preRelease: Boolean = false,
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
    ): FetchResult = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        repeat(ATTEMPTS) { attempt ->
            val outcome = runCatching { requestLatestEither(channel) }
            val result = outcome.getOrElse { FetchResult.Failed }
            if (result is FetchResult.Found || result == FetchResult.NoRelease) {
                return@withContext result
            }
            lastError = outcome.exceptionOrNull()
            if (attempt < ATTEMPTS - 1) kotlinx.coroutines.delay(400)
        }
        Log.w(TAG, "release list 请求失败（所有源都失败，已重试 $ATTEMPTS 次）", lastError)
        FetchResult.Failed
    }

    /**
     * 三个源并行赛跑（GitHub API / GitHub Atom / Gitee），优先取第一个真正成功的结果。
     *
     * 注意 `select` 取的是「第一个完成」，不是「第一个成功」：API 源在代理下 403 秒回时，
     * 完成的是 [FetchResult.Failed]（不是 `null`）；若直接把它当结果返回，其它源即使
     * 能用也会被取消，并行等于没生效。所以只有 `Found` 可以立即返回；其它结果
     * 必须继续等剩下的源，最后由 [combineFetchResults] 合并。
     */
    private suspend fun requestLatestEither(channel: UpdateChannel): FetchResult {
        val jobs = listOf(
            ioScope.async { runCatching { requestLatestApi(channel) }.getOrNull() },
            ioScope.async { runCatching { requestLatestAtom(channel) }.getOrNull() },
            ioScope.async { runCatching { requestLatestGitee(channel) }.getOrNull() },
        )
        try {
            val pending = jobs.toMutableList()
            val results = mutableListOf<FetchResult?>()
            while (pending.isNotEmpty()) {
                val done = select<Deferred<FetchResult?>> {
                    pending.forEach { job -> job.onAwait { job } }
                }
                pending.remove(done)
                val result = done.await()
                if (result is FetchResult.Found) return result
                results += result
            }
            return combineFetchResults(results)
        } finally {
            jobs.forEach { it.cancel() }
        }
    }

    /**
     * 合并多个源的结论（纯函数，方便单测）：
     * 任一源拿到发布就用它；所有源都没有发布才 `NoRelease`；其余（失败 / 异常）算 `Failed`。
     * 只有所有源都失败才会让用户看到「检查失败」。
     */
    internal fun combineFetchResults(first: FetchResult?, second: FetchResult?): FetchResult =
        combineFetchResults(listOf(first, second))

    internal fun combineFetchResults(results: List<FetchResult?>): FetchResult {
        results.firstOrNull { it is FetchResult.Found }?.let { return it }
        if (results.any { it == FetchResult.NoRelease }) return FetchResult.NoRelease
        return FetchResult.Failed
    }

    /** API 源：HTTP 非 200 记为失败，列表里没有该通道的发布记为空。 */
    private fun requestLatestApi(channel: UpdateChannel): FetchResult {
        val conn = URL(RELEASES_API).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            // GitHub API 强制要求 User-Agent，缺了直接 403。
            conn.setRequestProperty("User-Agent", "HiSchedule-App")
            if (conn.responseCode != 200) {
                // 开代理时常见 403（未登录限额 60 次/小时/IP）：这里只记日志，
                // 另一个 Atom 源通常会接上，不必打扰用户。
                Log.w(TAG, "releases API HTTP ${conn.responseCode}")
                return FetchResult.Failed
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val array = JSONArray(body)
            val list = buildList<ReleaseInfo> {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    if (obj.optBoolean("draft")) continue
                    add(parseApiRelease(obj))
                }
            }
            val release = pickLatest(list, channel)
            return if (release != null) {
                FetchResult.Found(release)
            } else {
                Log.w(TAG, "releases API 里没有 ${channel.name} 通道的发布")
                FetchResult.NoRelease
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseApiRelease(json: JSONObject): ReleaseInfo {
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
                    // GitHub 从 2023 起给每个资产算摘要（`sha256:<hex>`）。有就拿来校验。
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
            preRelease = json.optBoolean("prerelease"),
        )
    }

    /** Atom 源：HTTP 非 200 记为失败，订阅源里没有该通道的发布记为空。 */
    private fun requestLatestAtom(channel: UpdateChannel): FetchResult {
        val conn = URL(RELEASES_ATOM).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/atom+xml")
            conn.setRequestProperty("User-Agent", "HiSchedule-App")
            if (conn.responseCode != 200) {
                Log.w(TAG, "releases.atom HTTP ${conn.responseCode}")
                return FetchResult.Failed
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val release = pickLatest(parseAtomFeed(body), channel)
            return if (release != null) {
                FetchResult.Found(release)
            } else {
                Log.w(TAG, "releases.atom 里没有 ${channel.name} 通道的发布")
                FetchResult.NoRelease
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Gitee 镜像源：HTTP 非 200 / 解析失败记为失败，该通道没有发布记为空。 */
    private fun requestLatestGitee(channel: UpdateChannel): FetchResult {
        val releases = fetchGiteeReleases() ?: return FetchResult.Failed
        val release = pickLatest(releases, channel)
        return if (release != null) {
            FetchResult.Found(release)
        } else {
            Log.w(TAG, "Gitee releases 里没有 ${channel.name} 通道的发布")
            FetchResult.NoRelease
        }
    }

    /**
     * Gitee Releases 列表：先请求 releases 页面（`Accept: application/json` 时服务端直接返回
     * JSON，含附件地址且不走 OpenAPI 匿名限额），解析失败或非 200 再退回 OpenAPI。
     *
     * [allPages] 为 true（更新日志）时按响应里的 `count` 翻页取全量；检查更新只需要最新一条，
     * 保持单页请求即可。
     */
    private fun fetchGiteeReleases(allPages: Boolean = false): List<ReleaseInfo>? {
        val firstBody = fetchGiteeReleasesPageBody(GITEE_RELEASES_PAGE)
            ?: return fetchGiteeReleasesApi()
        val first = parseGiteeReleasesPage(firstBody)
            ?: return fetchGiteeReleasesApi()
        if (!allPages) return first
        val total = runCatching { JSONObject(firstBody).optInt("count", -1) }.getOrDefault(-1)
        val merged = first.toMutableList()
        var page = 2
        while ((total <= 0 || merged.size < total) && page <= GITEE_MAX_PAGES) {
            val body = fetchGiteeReleasesPageBody("$GITEE_RELEASES_PAGE?page=$page") ?: break
            val more = parseGiteeReleasesPage(body) ?: break
            if (more.isEmpty()) break
            merged += more
            page++
        }
        return merged.distinctBy { it.versionName }
    }

    private fun fetchGiteeReleasesPageBody(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "HiSchedule-App")
            if (conn.responseCode != 200) {
                Log.w(TAG, "gitee releases page HTTP ${conn.responseCode}")
                return null
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseGiteeReleasesPage(body: String): List<ReleaseInfo>? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val array = root.optJSONArray("releases") ?: return null
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                parseGiteePageRelease(obj)?.let(::add)
            }
        }
    }

    private fun parseGiteePageRelease(json: JSONObject): ReleaseInfo? {
        val tagObj = json.optJSONObject("tag") ?: return null
        val rawTag = tagObj.optString("name").trim()
        if (rawTag.isEmpty()) return null
        val version = rawTag.removePrefix("v")
        val rel = json.optJSONObject("release") ?: return null

        var apkUrl: String? = null
        val attaches = rel.optJSONArray("attach_files")
        if (attaches != null) {
            for (i in 0 until attaches.length()) {
                val file = attaches.optJSONObject(i) ?: continue
                if (!file.optString("name").endsWith(".apk")) continue
                val raw = file.optString("cli_download_url")
                    .ifBlank { file.optString("download_url") }
                    .ifBlank { giteeApkDownloadUrl(version) }
                apkUrl = if (raw.startsWith("http")) raw else "https://gitee.com$raw"
                break
            }
        }
        val pagePath = rel.optString("path")
        val pageUrl = when {
            pagePath.startsWith("http") -> pagePath
            pagePath.isNotEmpty() -> "https://gitee.com$pagePath"
            else -> "$GITEE_REPO_URL/releases/tag/$rawTag"
        }
        // `release.created_at` 是镜像同步在 Gitee 上创建发行版的时间，批量补同步的历史版本
        // 会全部落在同一天，不能当作发布日期；tag 指向的 commit 时间与 GitHub 发布时刻基本一致。
        val commitDate = tagObj.optJSONObject("commit")?.let { c ->
            c.optString("committed_date").ifBlank { c.optString("authored_date") }
        }.orEmpty()
        return ReleaseInfo(
            tagName = version,
            versionName = version,
            notes = stripVersionHeading(rel.optString("description").trim(), version),
            // 附件还没同步完的发行版也给出约定地址：下载时若 404 会自动回退 GitHub。
            downloadUrl = apkUrl ?: giteeApkDownloadUrl(version),
            releasePageUrl = pageUrl,
            publishedAt = commitDate.ifBlank { rel.optString("created_at") },
            preRelease = rel.optBoolean("is_prerelease"),
        )
    }

    private fun fetchGiteeReleasesApi(): List<ReleaseInfo>? {
        val conn = URL(GITEE_RELEASES_API).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "HiSchedule-App")
            if (conn.responseCode != 200) {
                Log.w(TAG, "gitee releases API HTTP ${conn.responseCode}")
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parseGiteeApiReleases(body)
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseGiteeApiReleases(body: String): List<ReleaseInfo>? {
        val array = runCatching { JSONArray(body) }.getOrNull() ?: return null
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val rawTag = obj.optString("tag_name").trim()
                if (rawTag.isEmpty()) continue
                val version = rawTag.removePrefix("v")
                add(
                    ReleaseInfo(
                        tagName = version,
                        versionName = version,
                        notes = stripVersionHeading(obj.optString("body").trim(), version),
                        downloadUrl = giteeApkDownloadUrl(version),
                        releasePageUrl = "$GITEE_REPO_URL/releases/tag/$rawTag",
                        publishedAt = obj.optString("created_at"),
                        preRelease = obj.optBoolean("prerelease"),
                    ),
                )
            }
        }
    }

    /**
     * 拉取更新日志（订阅源按发布时间倒序，GitHub 每页最多给最近 10 条）。
     *
     * 返回 `null` 表示网络失败 —— 更新日志页要区分「一条都没发过」和「没连上」，
     * 用空列表兜底会让人以为项目从没发过版。**不按通道过滤**，因为日志是历史记录，
     * 正式版用户也该看见自己将来会升到的那版改了什么。
     *
     * 三个源（GitHub API / Atom / Gitee）并行请求并合并结果：单独任何一个都不完整
     * （Atom 只有最近 10 条；Gitee 页面 JSON 单页 20 条，要靠翻页取全），且日期以
     * GitHub API 的原始 `published_at` 为准、次选 Atom，Gitee 的创建时间只作最后兜底。
     * GitHub API 一旦返回就用它的完整列表收工；否则首个可用源到达后再等一小段宽限期
     * 收集其余源，避免在 GitHub 被墙时还要等满 8 秒超时。这里不重试 —— 页面本身有
     * 「重试」按钮，再叠一层自动重试只会让点击到失败之间的等待变长。
     */
    suspend fun fetchReleases(): List<ReleaseInfo>? =
        withContext(Dispatchers.IO) {
            val jobs = listOf(
                ioScope.async { runCatching { fetchReleasesApi() }.getOrNull() },
                ioScope.async { runCatching { fetchReleasesAtom() }.getOrNull() },
                ioScope.async { runCatching { fetchGiteeReleases(allPages = true) }.getOrNull() },
            )
            try {
                val pending = jobs.toMutableList()
                val results = arrayOfNulls<List<ReleaseInfo>>(jobs.size)
                var deadlineNanos = 0L
                var anySuccess = false
                while (pending.isNotEmpty()) {
                    val done = if (deadlineNanos == 0L) {
                        select<Deferred<List<ReleaseInfo>?>> {
                            pending.forEach { job -> job.onAwait { job } }
                        }
                    } else {
                        val remainMs = (deadlineNanos - System.nanoTime() + 999_999) / 1_000_000
                        if (remainMs <= 0) break
                        withTimeoutOrNull(remainMs) {
                            select<Deferred<List<ReleaseInfo>?>> {
                                pending.forEach { job -> job.onAwait { job } }
                            }
                        } ?: break
                    }
                    pending.remove(done)
                    val list = done.await()
                    if (list != null) {
                        results[jobs.indexOf(done)] = list
                        anySuccess = true
                        // GitHub API 的列表完整且带真实发布时间，拿到就可以直接合并返回。
                        if (done === jobs[0] && list.isNotEmpty()) break
                        if (deadlineNanos == 0L) {
                            deadlineNanos = System.nanoTime() + CHANGELOG_GRACE_MS * 1_000_000
                        }
                    }
                }
                val merged = mergeReleases(results.filterNotNull())
                if (merged.isNotEmpty()) return@withContext merged
                // 所有源都成功返回但没有条目才算「没有发布记录」；全失败返回 null 让页面提示重试。
                if (anySuccess) emptyList() else null
            } finally {
                jobs.forEach { it.cancel() }
            }
        }

    /**
     * 按源优先级（调用方按 GitHub API → Atom → Gitee 传入）合并发布列表并按版本号去重：
     * 先到的源定版本顺序与字段值，后面的源只补空缺字段，不会用镜像时间覆盖原始发布日期。
     */
    internal fun mergeReleases(sources: List<List<ReleaseInfo>>): List<ReleaseInfo> {
        val byVersion = LinkedHashMap<String, ReleaseInfo>()
        for (list in sources) {
            for (info in list) {
                val existing = byVersion[info.versionName]
                byVersion[info.versionName] = if (existing == null) {
                    info
                } else {
                    existing.copy(
                        tagName = existing.tagName.ifEmpty { info.tagName },
                        notes = existing.notes.ifEmpty { info.notes },
                        downloadUrl = existing.downloadUrl?.takeIf { it.isNotBlank() }
                            ?: info.downloadUrl,
                        apkSha256 = existing.apkSha256 ?: info.apkSha256,
                        apkSize = existing.apkSize ?: info.apkSize,
                        releasePageUrl = existing.releasePageUrl.ifEmpty { info.releasePageUrl },
                        publishedAt = existing.publishedAt.ifEmpty { info.publishedAt },
                        preRelease = existing.preRelease || info.preRelease,
                    )
                }
            }
        }
        return byVersion.values.toList()
    }

    private fun fetchReleasesApi(): List<ReleaseInfo>? {
        val conn = URL(RELEASES_API).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "HiSchedule-App")
            if (conn.responseCode != 200) {
                Log.w(TAG, "changelog API HTTP ${conn.responseCode}")
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val array = JSONArray(body)
            return buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    if (obj.optBoolean("draft")) continue
                    add(parseApiRelease(obj))
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchReleasesAtom(): List<ReleaseInfo>? {
        val conn = URL(RELEASES_ATOM).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/atom+xml")
            conn.setRequestProperty("User-Agent", "HiSchedule-App")
            if (conn.responseCode != 200) {
                Log.w(TAG, "changelog atom HTTP ${conn.responseCode}")
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parseAtomFeed(body)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 从发布列表里挑出该通道最新的一个：按版本号比较而不是取第一个——
     * 列表是按发布时间倒序的，补发一个旧 tag 的 Release 就会把第一项挤成旧版本。
     *
     * 通道过滤：
     * - [UpdateChannel.STABLE] 只留正式版（版本号不带 alpha/beta/rc 后缀）；
     * - [UpdateChannel.PRE_RELEASE] 预发布与正式版都要——正式版比同基号的 beta 新，
     *   Beta 用户应当能一路升到正式版，不然发正式版那天反而收不到通知。
     *
     * 订阅源不带 GitHub 上勾选的 pre-release 标记，只按版本号后缀判断；项里那个版本号
     * 写不出后缀（如 v1.0.0 却勾了 pre-release）的极端情况不再区分——本项目的预发布
     * 一律带 alpha/beta/rc 后缀。
     */
    internal fun pickLatest(releases: List<ReleaseInfo>, channel: UpdateChannel): ReleaseInfo? {
        var best: ReleaseInfo? = null
        for (info in releases) {
            // GitHub 上勾了 pre-release 也算预发布（API 源能读到，Atom 源恒 false）。
            if (channel == UpdateChannel.STABLE &&
                (info.preRelease || !isStableVersion(info.versionName))
            ) continue
            if (best == null || isNewer(info.versionName, best.versionName)) {
                best = info
            }
        }
        return best
    }

    /**
     * 解析 `releases.atom`：每个 `<entry>` 一条发布。
     *
     * 条目里的 `<link href=".../releases/tag/vX.Y.Z">` 给出 tag，`<updated>` 是发布时间，
     * `<content type="html">` 是正文渲染后的 HTML —— 转回 [ReleaseNotes] 认识的行格式
     * （`## 标题` / `- 条目` / 段落）。
     */
    internal fun parseAtomFeed(xml: String): List<ReleaseInfo> {
        val factory = DocumentBuilderFactory.newInstance()
        // 订阅源是外部内容：不解析 DOCTYPE 与外部实体，防 XXE。
        runCatching {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val entries = doc.getElementsByTagName("entry")
        val out = mutableListOf<ReleaseInfo>()
        for (i in 0 until entries.length) {
            val entry = entries.item(i) as? Element ?: continue
            val links = entry.getElementsByTagName("link")
            var pageUrl: String? = null
            for (j in 0 until links.length) {
                val href = (links.item(j) as? Element)?.getAttribute("href").orEmpty()
                if (href.contains("/releases/tag/")) {
                    pageUrl = href
                    break
                }
            }
            val href = pageUrl ?: continue
            val rawTag = href.substringAfter("/releases/tag/").substringBefore('?').substringBefore('#')
            val version = runCatching { URLDecoder.decode(rawTag, "UTF-8") }.getOrDefault(rawTag)
                .removePrefix("v")
            if (version.isEmpty()) continue
            val updated = entry.getElementsByTagName("updated").item(0)?.textContent.orEmpty().trim()
            val html = entry.getElementsByTagName("content").item(0)?.textContent.orEmpty()
            out += ReleaseInfo(
                tagName = version,
                versionName = version,
                notes = stripVersionHeading(htmlToNotes(html), version),
                downloadUrl = apkDownloadUrl(version),
                releasePageUrl = href,
                publishedAt = updated,
            )
        }
        return out
    }

    /**
     * 按发布约定拼 APK 下载地址：资产固定叫 `HiSchedule-v<版本>.apk`，挂在 tag `v<版本>` 下。
     * 订阅源不给资产列表，拿不到摘要与大小；下完仍有包名 + 签名校验兜底。
     */
    private fun apkDownloadUrl(version: String): String =
        "https://github.com/$REPO_OWNER/$REPO_NAME/releases/download/v$version/HiSchedule-v$version.apk"

    private fun giteeApkDownloadUrl(version: String): String =
        "$GITEE_REPO_URL/releases/download/v$version/HiSchedule-v$version.apk"

    /**
     * 按用户选定的 [source] 给出唯一 APK 下载地址，不再返回多源候选、也不再测速。
     *
     * - Gitee：优先用发布信息里 Gitee 的附件地址（可能是 `attach_files/...` 或发布附件地址），
     *   否则按约定拼 Gitee 镜像地址；
     * - GitHub：按发布约定拼 GitHub Releases 地址（`HiSchedule-v<版本>.apk`）。
     * 发布信息没有 APK 资产（[ReleaseInfo.downloadUrl] 为 null）时返回 null，调用方退回 Release 网页。
     */
    internal fun downloadUrl(release: ReleaseInfo, source: DownloadSource): String? {
        if (release.downloadUrl == null) return null
        return when (source) {
            DownloadSource.GITEE -> release.downloadUrl?.takeIf { it.startsWith("https://gitee.com/") }
                ?: giteeApkDownloadUrl(release.versionName)
            DownloadSource.GITHUB -> apkDownloadUrl(release.versionName)
        }
    }

    /**
     * GitHub 发布正文的 HTML → [ReleaseNotes] 认识的行格式：
     * `h1..h6` → `## 标题`，`li` → `- 条目`，`p` / `br` 换行，`strong/b` → `**`，
     * `code` → 反引号，其它标签（链接 / em / span…）只留文字；最后还原 `&amp;` 这类实体。
     *
     * 只覆盖 GitHub 渲染 Markdown 会产出的那几种标签——发布说明是自己写的，
     * 不值得为此引一个完整 HTML 解析器。
     */
    internal fun htmlToNotes(html: String): String {
        var s = html
        s = s.replace(Regex("(?i)<br\\s*/?>"), "\n")
        s = s.replace(Regex("(?i)<h[1-6][^>]*>"), "\n## ")
        s = s.replace(Regex("(?i)</h[1-6]>"), "\n")
        s = s.replace(Regex("(?i)<li[^>]*>"), "\n- ")
        s = s.replace(Regex("(?i)</?(?:ul|ol)[^>]*>"), "\n")
        s = s.replace(Regex("(?i)</?p[^>]*>"), "\n")
        s = s.replace(Regex("(?i)<(?:strong|b)(?:\\s[^>]*)?>"), "**")
        s = s.replace(Regex("(?i)</(?:strong|b)>"), "**")
        s = s.replace(Regex("(?i)<code[^>]*>"), "`")
        s = s.replace(Regex("(?i)</code>"), "`")
        s = s.replace(Regex("<[^>]+>"), "")
        s = decodeHtmlEntities(s)
        return s.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private val HTML_ENTITY = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")

    private fun decodeHtmlEntities(text: String): String = HTML_ENTITY.replace(text) { m ->
        when (val ent = m.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> {
                val codePoint = when {
                    ent.startsWith("#x", ignoreCase = true) -> ent.drop(2).toIntOrNull(16)
                    ent.startsWith("#") -> ent.drop(1).toIntOrNull()
                    else -> null
                }
                codePoint
                    ?.let { cp -> runCatching { String(Character.toChars(cp)) }.getOrNull() }
                    ?: m.value
            }
        }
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
