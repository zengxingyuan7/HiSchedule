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
 * **票据与认证通道绑定**（2026-12-20）：一份票只属于认证时用的那条通道（校园网 / 校外
 * WEBVPN），payload 里记下 `k = channel.key`。续期、核验一律用票据绑定的通道，不再拿
 * 自动探测出来的通道去查票——否则自动优先级一改（校外优先）或网络切换后，旧通道的票
 * 会因为「新通道没票」被误判成登录过期。票失效 / 清票后，下次登录再重新绑定。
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

    /** 一张绑定了认证通道的可用票据。 */
    data class Bound(val channel: JwNativeChannel, val cookies: String)

    /**
     * 存一份票据，同时把票据绑定到 [channel]。
     *
     * 一个学号只保留一份票据：换通道登录后旧通道那份一并删掉，避免留下两套绑定。
     */
    fun save(context: Context, channel: JwNativeChannel, user: String, cookies: String) {
        if (user.isBlank() || cookies.isBlank()) return
        val payload = JSONObject().apply {
            put("u", user)
            put("k", channel.key)
            put("t", System.currentTimeMillis())
            put("c", cookies)
        }.toString()
        val enc = JwCredentialStore.encryptSecret(context, payload) ?: return
        val prefs = prefs(context)
        val editor = prefs.edit().putString(key(user), enc)
        // 清掉同一学号下旧格式 / 旧通道的票据键
        prefs.all.keys
            .filter { it != key(user) && it.endsWith("_$user") }
            .forEach { editor.remove(it) }
        editor.apply()
    }

    /**
     * 读这个学号的票据，连同它绑定的通道一起返回。
     *
     * 没有记录、解不开、过期、学号对不上、绑定的通道已不在学校配置里，都返回 null；
     * 票过期或绑定通道缺失时把整份记录清掉，下次登录重新绑定。
     *
     * 兼容旧版本按 `casLoginUrl` 分通道存的票据：没有新格式记录时扫一遍所有通道，
     * 取最新的一份迁移过来，绑定到它当时所在的通道。
     */
    fun loadBound(context: Context, school: JwSchool, user: String): Bound? {
        if (user.isBlank()) return null
        val prefs = prefs(context)
        val raw = prefs.getString(key(user), null)
        if (raw != null) {
            val plain = JwCredentialStore.decryptSecret(context, raw)
            if (plain.isBlank()) return null
            val obj = runCatching { JSONObject(plain) }.getOrNull() ?: return null
            if (obj.optString("u") != user) return null
            if (System.currentTimeMillis() - obj.optLong("t", 0L) > MAX_AGE_MS) {
                clearFor(context, user)
                return null
            }
            val channel = school.routes.firstOrNull { it.key == obj.optString("k") }
            val cookies = obj.optString("c")
            if (channel == null || cookies.isBlank()) {
                clearFor(context, user)
                return null
            }
            return Bound(channel, cookies)
        }
        // 旧格式迁移：优先最新的一份；迁移后绑定到当时认证的通道，不再按自动探测结果找票。
        var best: Triple<JwNativeChannel, String, Long>? = null
        for (route in school.routes) {
            val legacy = legacyLoad(context, route.casLoginUrl, user) ?: continue
            if (best == null || legacy.second > best.third) {
                best = Triple(route, legacy.first, legacy.second)
            }
        }
        val picked = best ?: return null
        save(context, picked.first, user, picked.second)
        return Bound(picked.first, picked.second)
    }

    /**
     * 清掉某条通道上的票据。
     *
     * 只清绑定在这条通道上的那一份：旧请求的失败回调晚到时，不能误删已经换绑到
     * 另一条通道的新票。
     */
    fun clear(context: Context, channel: JwNativeChannel, user: String) {
        if (user.isBlank()) return
        val prefs = prefs(context)
        val k = key(user)
        val raw = prefs.getString(k, null)
        if (raw != null) {
            val obj = runCatching {
                JSONObject(JwCredentialStore.decryptSecret(context, raw))
            }.getOrNull()
            if (obj == null || obj.optString("k") == channel.key) {
                prefs.edit().remove(k).apply()
            }
        }
        prefs.edit().remove(legacyKey(channel.casLoginUrl, user)).apply()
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

    /** 旧格式（`ticket_${casLoginUrl}_$user`）：返回 (cookies, 保存时间)。 */
    private fun legacyLoad(context: Context, channelId: String, user: String): Pair<String, Long>? {
        val raw = prefs(context).getString(legacyKey(channelId, user), null) ?: return null
        val plain = JwCredentialStore.decryptSecret(context, raw)
        if (plain.isBlank()) return null
        val obj = runCatching { JSONObject(plain) }.getOrNull() ?: return null
        if (obj.optString("u") != user) return null
        val at = obj.optLong("t", 0L)
        if (System.currentTimeMillis() - at > MAX_AGE_MS) return null
        val cookies = obj.optString("c")
        return cookies.takeIf { it.isNotBlank() }?.let { it to at }
    }

    private fun key(user: String) = "ticket_$user"

    private fun legacyKey(channelId: String, user: String) = "ticket_${channelId}_$user"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
