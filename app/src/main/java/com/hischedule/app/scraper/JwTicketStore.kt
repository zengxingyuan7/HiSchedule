package com.hischedule.app.scraper

import android.content.Context
import org.json.JSONObject

/**
 * CAS 登录票据（也就是那份 Cookie 罐）的落盘：**认证过一次之后，票据过期前重新打开
 * App 也不用再要一次企业微信验证码**。
 *
 * 为什么要存：学校的二次认证是「每签发一张新登录票据就认证一次」，客户端绕不过去。
 * 票据只活在服务端会话里，进程一结束就没了，所以之前每次冷启动都要重新走一遍密码 +
 * 动态码。把票据留下来，冷启动时先用它换一次教务会话，换得到就直接扫学期。
 *
 * 存的是什么：CAS 域下的 Cookie（`CASTGC` 是登录票据本身，`JSESSIONID` 是握手会话），
 * 加上校外微门户那层 `WFWSESSID`。**没有密码、没有课表数据**——密码本来就在
 * [JwAccountStore] 里单独加密存着。
 *
 * 安全：整段 JSON 用 [JwCredentialStore] 那把 Keystore 密钥（AES-256-GCM，密钥在 TEE
 * 里不可导出）加密后落盘，App 私有目录 + 密文，别的手段拿不到票据明文。
 *
 * 有效期：本地只做一个 12 小时的粗筛（防很老的记录一直被拿去试），**真正是否有效由
 * 服务端说了算**——换票失败就当没有，下次正常登录覆盖即可。
 */
object JwTicketStore {

    private const val PREF = "jw_tickets"

    /** 超过这个时长的记录不再拿去试：金智的 TGT 一般 2 小时，留宽一点只挡很老的记录。 */
    private const val MAX_AGE_MS = 12L * 60 * 60 * 1000

    /**
     * 存一份票据。
     *
     * @param channelId 通道标识（用 `casLoginUrl`），校内 / 校外两个入口各存各的。
     * @param user 这份票据是哪个学号认证出来的：按学号各存一份，绝不给甲的票灌上乙的名字。
     * @param cookies [JwNativeSession.exportCookies] 的 JSON。
     */
    fun save(context: Context, channelId: String, user: String, cookies: String) {
        if (user.isBlank() || cookies.isBlank()) return
        val payload = JSONObject().apply {
            put("u", user)
            put("t", System.currentTimeMillis())
            put("c", cookies)
        }.toString()
        val enc = JwCredentialStore.encryptSecret(context, payload) ?: return
        prefs(context).edit().putString(key(channelId, user), enc).apply()
    }

    /** 取这个学号的票据；没有、解不开、过期、学号对不上都返回 null。 */
    fun load(context: Context, channelId: String, user: String): String? {
        val raw = prefs(context).getString(key(channelId, user), null) ?: return null
        val plain = JwCredentialStore.decryptSecret(context, raw)
        if (plain.isBlank()) return null
        val obj = runCatching { JSONObject(plain) }.getOrNull() ?: return null
        if (obj.optString("u") != user) return null
        if (System.currentTimeMillis() - obj.optLong("t", 0L) > MAX_AGE_MS) {
            clear(context, channelId, user)
            return null
        }
        return obj.optString("c").takeIf { it.isNotBlank() }
    }

    /** 只清某个人；传 null 清整个通道（退出 / 换人时用不到，留着给「移除账号」）。 */
    fun clear(context: Context, channelId: String, user: String) {
        prefs(context).edit().remove(key(channelId, user)).apply()
    }

    /**
     * 清掉这个学号在**所有通道**上的票据。
     *
     * 账号簿下线成单账户时要走一遍：被收掉的那几个人如果票据还留着，服务端那份登录态
     * 就永远没人来作废了，而本机也不再有任何入口能把它们清掉。
     */
    fun clearFor(context: Context, user: String) {
        if (user.isBlank()) return
        val prefs = prefs(context)
        val keys = prefs.all.keys.filter { it.endsWith("_$user") }
        if (keys.isEmpty()) return
        prefs.edit().apply { keys.forEach { remove(it) } }.apply()
    }

    private fun key(channelId: String, user: String) = "ticket_${channelId}_$user"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
