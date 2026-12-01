package com.gdou.schedule.update

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max

/**
 * GitHub 仓库与更新检测。
 *
 * 更新源就是 GitHub Releases：打 `v1.0.0-beta01` 这样的 tag 发一个 Release（附上 APK），
 * App 端拉 `releases/latest` 比对版本号，弹更新卡片；下载交给系统浏览器/下载管理器，
 * App 内不做安装器——省掉下载存储权限和 APK 完整性校验的两摊子事。
 */
object Updater {

    const val REPO_OWNER = "zengxingyuan7"
    const val REPO_NAME = "GdouSchedule"
    const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
    private const val LATEST_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    /** 一条最新 Release 的关键信息。[downloadUrl] 为 null 时退回 Release 网页。 */
    data class ReleaseInfo(
        val tagName: String,
        val versionName: String,
        val notes: String,
        val downloadUrl: String?,
        val releasePageUrl: String,
    )

    /** 当前安装包的 versionName，读不到就退回 "0.0.0"（永远视为可更新）。 */
    fun currentVersionName(context: Context): String =
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifEmpty { "0.0.0" }

    /**
     * 拉取最新 Release。网络失败、仓库无 Release（404）都返回 null，
     * 由调用方决定给用户看什么——自动检测要静默，手动检查要提示。
     */
    suspend fun fetchLatestRelease(): ReleaseInfo? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val conn = URL(LATEST_API).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                // GitHub API 强制要求 User-Agent，缺了直接 403。
                conn.setRequestProperty("User-Agent", "HiSchedule-App")
                if (conn.responseCode != 200) return@withContext null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseRelease(JSONObject(body))
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun parseRelease(json: JSONObject): ReleaseInfo {
        val tag = json.optString("tag_name").removePrefix("v")
        val assets = json.optJSONArray("assets")
        var downloadUrl: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (name.endsWith(".apk")) {
                    downloadUrl = asset.optString("browser_download_url")
                    break
                }
            }
        }
        return ReleaseInfo(
            tagName = tag,
            versionName = tag,
            notes = json.optString("body").trim(),
            downloadUrl = downloadUrl,
            releasePageUrl = json.optString("html_url").ifEmpty { "$REPO_URL/releases" },
        )
    }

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
    private fun parseVersion(raw: String): List<Int>? {
        val v = raw.trim().removePrefix("v").lowercase()
        // 基本号与后缀分家：`1.0.0-beta01` → ("1.0.0", "beta01")
        val dash = v.indexOfFirst { it == '-' || it == '+' }
        val base = if (dash >= 0) v.substring(0, dash) else v
        val suffix = if (dash >= 0) v.substring(dash + 1) else ""

        val numbers = base.split('.').map { it.toIntOrNull() ?: return null }
        if (numbers.isEmpty()) return null

        val (channelRank, channelNum) = when {
            suffix.isEmpty() -> 3 to 0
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
}
