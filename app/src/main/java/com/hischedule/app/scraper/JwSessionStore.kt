package com.hischedule.app.scraper

import android.content.Context
import android.webkit.CookieManager

/**
 * 保存 / 恢复教务登录 Cookie（「保持登录」开关的 Cookie 部分）。
 *
 * WebView 里教务的 JSESSIONID 属于「会话 Cookie」（数据库里 is_persistent=0），
 * 进程一退出就被系统丢掉，所以「退出页面时别清 Cookie」并不足以保住登录。
 * 这里额外把 Cookie 存在本地，下次进页面时带上 Max-Age 写回，
 * 相当于把会话 Cookie 升级成持久 Cookie，用户就不用每次重新输账号。
 *
 * 存/取的时机全部由 ImportScreen 里的「保持登录」开关把关：默认关闭时不存不取，
 * 开关关闭时还会清掉历史落盘，保证登录态不被偷偷保留。
 */
object JwSessionStore {

    private const val PREF = "jw_session"
    private const val KEY_PREFIX = "cookies:"
    private const val MAX_AGE = 60 * 60 * 24 * 14 // 两周

    /**
     * 每个域要探测的子路径：CookieManager 是按 URL 匹配 path 的，
     * 统一认证的 JSESSIONID 作用域是 /authserver，只查根路径会拿不到。
     */
    private val HOSTS = listOf(
        "https://authserver.gdou.edu.cn" to listOf("/", "/authserver/"),
        "https://jw.gdou.edu.cn" to listOf("/", "/kbcx/"),
    )

    fun save(context: Context, manager: CookieManager) {
        val editor = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
        HOSTS.forEach { (host, paths) ->
            val pairs = LinkedHashMap<String, String>()
            paths.forEach { path ->
                val raw = runCatching { manager.getCookie(host + path) }.getOrNull().orEmpty()
                raw.split(';')
                    .map { it.trim() }
                    .filter { it.contains('=') }
                    .forEach { pair ->
                        pairs[pair.substringBefore('=')] = pair.substringAfter('=')
                    }
            }
            if (pairs.isEmpty()) {
                editor.remove(KEY_PREFIX + host)
            } else {
                editor.putString(
                    KEY_PREFIX + host,
                    pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
                )
            }
        }
        editor.apply()
    }

    fun restore(context: Context, manager: CookieManager) {
        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        HOSTS.forEach { (host, _) ->
            val raw = prefs.getString(KEY_PREFIX + host, null).orEmpty()
            if (raw.isBlank()) return@forEach
            // 拆成单条后补上 max-age 再写回，否则写回去仍是会话 Cookie，重启又没了。
            // 不写 domain=，避免和服务器自己下发的同 Cookie 形成两份（domain 版 + host-only 版）。
            raw.split(';')
                .map { it.trim() }
                .filter { it.contains('=') }
                .forEach { pair ->
                    val name = pair.substringBefore('=')
                    val value = pair.substringAfter('=')
                    runCatching {
                        manager.setCookie(
                            host,
                            "$name=$value; path=/; max-age=$MAX_AGE"
                        )
                    }
                }
        }
        runCatching { manager.flush() }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
