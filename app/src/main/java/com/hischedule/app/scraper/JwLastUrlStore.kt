package com.hischedule.app.scraper

import android.content.Context

/**
 * 记住「自定义网址」入口上次手动打开的教务地址。
 *
 * 只存一条：自定义入口本来就是给「学校还没适配」的情况兜底的，一个人通常只有一个教务入口，
 * 做收藏列表属于过度设计。下次进自定义入口时自动填回并加载，省掉重新输入。
 *
 * 已适配学校走固定的 loginUrl，不读这里。清除登录数据也不会动它——地址不是登录凭据；
 * 用户在地址栏点 × 时由页面显式调 [clear] 忘掉它，下次进自定义入口就是空白页。
 */
object JwLastUrlStore {

    private const val PREF = "jw_last_url"
    private const val KEY = "url"

    fun load(context: Context): String? =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY, null)
            ?.takeIf { it.startsWith("http") }

    fun save(context: Context, url: String) {
        if (!url.startsWith("http")) return
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, url)
            .apply()
    }

    /** 忘掉记住的地址：下次进自定义入口不再回填、不自动加载上次那个网页。 */
    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY)
            .apply()
    }
}
