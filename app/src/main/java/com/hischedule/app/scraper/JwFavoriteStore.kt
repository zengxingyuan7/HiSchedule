package com.hischedule.app.scraper

import android.content.Context

/**
 * 导课页的网址收藏：把常去的教务地址（各校区 / 各年级入口不同）记下来，
 * 下次在地址栏里点一下就打开，不用重新输入或翻历史。
 *
 * 只存地址字符串，顺序即收藏顺序（最近收藏的在前），最多保留 [MAX] 条。
 * 存在 App 私有目录，卸载随应用数据一起清掉。
 */
object JwFavoriteStore {

    private const val PREF = "jw_favorites"
    private const val KEY_URLS = "urls"

    /** 收藏上限：地址栏下方只摊开三行，再多就得先取消一个。 */
    const val MAX = 3

    fun list(context: Context): List<String> =
        prefs(context).getString(KEY_URLS, "").orEmpty()
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /** 已收藏时返回 true。比较前统一归一化，避免结尾斜杠不同被当成两个地址。 */
    fun isFavorite(context: Context, url: String): Boolean {
        val key = normalize(url)
        return key.isNotEmpty() && list(context).any { normalize(it) == key }
    }

    /** 收藏 / 取消收藏，返回操作后的状态（true = 现在是收藏状态）。 */
    fun toggle(context: Context, url: String): Boolean {
        val key = normalize(url)
        if (key.isEmpty()) return false
        val current = list(context)
        val exists = current.any { normalize(it) == key }
        val next = if (exists) {
            current.filterNot { normalize(it) == key }
        } else {
            (listOf(url.trim()) + current).take(MAX)
        }
        prefs(context).edit().putString(KEY_URLS, next.joinToString("\n")).apply()
        return !exists
    }

    /** 比较用的规范形式：去掉首尾空白、结尾斜杠和 URL 里的锚点。 */
    private fun normalize(url: String): String =
        url.trim().substringBefore('#').trimEnd('/')

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
