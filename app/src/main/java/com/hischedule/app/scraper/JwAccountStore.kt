package com.hischedule.app.scraper

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 教务账号簿：**可以存多个账号，随时切换**。
 *
 * 用户 2026-12-09 的要求：「随时改用别人的账号导课」。所以这里不是「记住上一次登录的
 * 那一个账号」，而是一份列表：这台手机导过谁的课都留着，下次换人只要在账号面板里点一下，
 * 密码已经填好，点登录就行（二次认证的动态码由那个人在企业微信里给）。
 *
 * 密码与 [JwCredentialStore] 同一套：Android Keystore 托管的 AES-256-GCM 加密后落盘，
 * 明文不写磁盘；Keystore 不可用时退回明文键（登录功能优先，App 私有目录本身不可被别的应用读）。
 *
 * 只存「账号 → 密码」，不存 Cookie / 票据：会话留在内存（[JwNativeSessions]），
 * 进程结束即失效，下次进来重新登录一次。
 */
data class JwAccount(
    val user: String,
    val password: String,
    /** 备注名（班主任 / 室友之类），空串就显示学号。 */
    val label: String,
    /** 最近一次使用的时刻，列表按它倒序。 */
    val usedAt: Long,
) {
    val displayName: String get() = label.ifBlank { user }
}

object JwAccountStore {

    private const val PREF = "jw_accounts"
    private const val KEY_LIST = "list"
    private const val KEY_ACTIVE = "active"

    fun list(context: Context): List<JwAccount> {
        val raw = prefs(context).getString(KEY_LIST, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val user = item.optString("u").trim()
                if (user.isBlank()) continue
                add(
                    JwAccount(
                        user = user,
                        password = decrypt(context, item.optString("p")),
                        label = item.optString("l").trim(),
                        usedAt = item.optLong("t", 0L),
                    ),
                )
            }
        }.sortedByDescending { it.usedAt }
    }

    fun activeUser(context: Context): String =
        prefs(context).getString(KEY_ACTIVE, "").orEmpty()

    fun setActive(context: Context, user: String) {
        prefs(context).edit().putString(KEY_ACTIVE, user).apply()
    }

    /** 登录成功后调用：同一个学号只留一条，密码与备注以最新的为准，并把它顶到最前。 */
    fun save(context: Context, user: String, password: String, label: String? = null) {
        val account = user.trim()
        if (account.isBlank()) return
        val existing = list(context).filter { it.user != account }
        val previous = list(context).firstOrNull { it.user == account }
        val merged = JwAccount(
            user = account,
            password = password.ifBlank { previous?.password.orEmpty() },
            label = (label ?: previous?.label).orEmpty(),
            usedAt = System.currentTimeMillis(),
        )
        write(context, listOf(merged) + existing)
        setActive(context, account)
    }

    fun remove(context: Context, user: String) {
        write(context, list(context).filter { it.user != user })
        if (activeUser(context) == user) {
            prefs(context).edit().remove(KEY_ACTIVE).apply()
        }
    }

    fun rename(context: Context, user: String, label: String) {
        write(context, list(context).map { if (it.user == user) it.copy(label = label) else it })
    }

    private fun write(context: Context, accounts: List<JwAccount>) {
        val array = JSONArray()
        accounts.forEach {
            array.put(
                JSONObject()
                    .put("u", it.user)
                    .put("p", encrypt(context, it.password))
                    .put("l", it.label)
                    .put("t", it.usedAt),
            )
        }
        prefs(context).edit().putString(KEY_LIST, array.toString()).apply()
    }

    private fun encrypt(context: Context, plain: String): String {
        if (plain.isBlank()) return ""
        return JwCredentialStore.encryptSecret(context, plain) ?: "plain:$plain"
    }

    private fun decrypt(context: Context, data: String): String {
        if (data.isBlank()) return ""
        // Keystore 不可用时的明文兜底（见 JwCredentialStore 同样的取舍）。
        if (data.startsWith("plain:")) return data.removePrefix("plain:")
        return JwCredentialStore.decryptSecret(context, data)
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
