package com.hischedule.app.scraper

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 上次同步到的学期列表（本地缓存，只留最近一份）。
 *
 * 为什么要有它：同步一轮要按学年逐个学期发请求，广海的网关还要转发到校内，
 * 一次完整扫描（含自动往前扩年）要十几秒。每次进导课页都让用户对着「正在获取学期列表…」
 * 等十几秒是不能接受的，而且中途页面一跳转（CAS 302、教务自己的跳转）就会白等一场。
 *
 * 所以：进来先用上次的结果把面板弹出来，用户立刻能勾、能导入；页面在下面慢慢加载，
 * 加载完再静默刷新一遍，把新数据补上（见 ImportScreen 的 `startSync(refresh = true)`）。
 *
 * 只缓存「哪个学期有课」和门数，不缓存课表本身 —— 课表照旧在导入时现取，
 * 免得用户勾了旧数据却不知道。
 */
object JwTermCache {

    private const val PREF = "jw_term_cache"
    private const val KEY_JSON = "json"
    private const val KEY_AT = "at"
    private const val KEY_YEARS = "years"

    /** 缓存内容的「保鲜期」：过了就当作没有，免得学期都过完了还在推旧列表。 */
    private const val FRESH_MS = 12 * 60 * 60 * 1000L

    data class Entry(val found: List<JwTermSync.Found>, val years: Int, val at: Long) {
        val fresh: Boolean get() = System.currentTimeMillis() - at < FRESH_MS
    }

    fun load(context: Context): Entry? {
        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_JSON, null) ?: return null
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        val found = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val xnm = item.optString("xnm")
                val xqm = item.optString("xqm")
                if (xnm.isBlank() || xqm.isBlank()) continue
                add(JwTermSync.Found(JwTerm(xnm, xqm), item.optInt("count", 0)))
            }
        }
        if (found.isEmpty()) return null
        return Entry(
            found = found,
            years = prefs.getInt(KEY_YEARS, 2).coerceIn(1, 8),
            at = prefs.getLong(KEY_AT, 0L),
        )
    }

    fun save(context: Context, found: List<JwTermSync.Found>, years: Int) {
        if (found.isEmpty()) return
        val array = JSONArray()
        found.forEach {
            array.put(
                JSONObject()
                    .put("xnm", it.term.xnm)
                    .put("xqm", it.term.xqm)
                    .put("count", it.courseCount)
            )
        }
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(KEY_JSON, array.toString())
            .putInt(KEY_YEARS, years)
            .putLong(KEY_AT, System.currentTimeMillis())
            .apply()
    }

    /** 切换账号时一并清掉：换了人，旧学期列表没有意义。 */
    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
