package com.hischedule.app.scraper

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 教务账号：**只保留一个** —— 上一次登录成功的那一个。
 *
 * 早先这里是「账号簿」，可以存多个账号随时切换（2026-12-09「随时改用别人的账号导课」）。
 * 2026-12-13 用户改为**不再支持多账户**：一台设备只记一个人。要换人就把学号、密码
 * 直接改成对方的，登录成功后覆盖这一份。少了一层「点一下换人」的便利，换来的是
 * 设备上不会攒着别人（室友 / 班主任 / 家长）的密码。
 *
 * 密码与 [JwCredentialStore] 同一套：Android Keystore 托管的 AES-256-GCM 加密后落盘，
 * 明文不写磁盘；Keystore 不可用时退回明文键（登录功能优先，App 私有目录本身不可被别的应用读）。
 *
 * 只存「学号 → 密码」，不存 Cookie / 票据：会话留在内存（[JwNativeSessions]），
 * 进程结束即失效，下次进来重新登录一次。
 */
data class JwAccount(
    val user: String,
    val password: String,
)

object JwAccountStore {

    private const val PREF = "jw_accounts"

    // 键沿用旧版：老版本把「账号数组 + 当前选中的学号」写在这两个位置，
    // 读同一个地方才能把用户原来那个账号带过来，不用另做一次数据搬家。
    private const val KEY_LIST = "list"
    private const val KEY_ACTIVE = "active"

    /** 本机缓存的成绩 / 考试属于哪个学号：退出登录后保留，用来在换人登录时清掉上一个学生的数据。 */
    private const val KEY_RESULTS_OWNER = "results_owner"

    /**
     * 只读当前学号（不解密密码）：给在途请求判断「是否已经退出 / 换人」用，
     * 也避免退出登录时为了拿学号在主线程触发 Keystore 解密。
     */
    fun currentUser(context: Context): String? {
        val raw = prefs(context).getString(KEY_LIST, null) ?: return null
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        val users = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val user = item.optString("u").trim()
                if (user.isNotBlank()) add(user)
            }
        }
        if (users.isEmpty()) return null
        val active = prefs(context).getString(KEY_ACTIVE, "").orEmpty()
        return users.firstOrNull { it == active } ?: users.first()
    }

    /** 本机成绩 / 考试缓存归属的学号（见 [KEY_RESULTS_OWNER]）。 */
    fun resultsOwner(context: Context): String? =
        prefs(context).getString(KEY_RESULTS_OWNER, null)?.trim()?.takeIf { it.isNotBlank() }

    fun setResultsOwner(context: Context, user: String) {
        val u = user.trim()
        if (u.isBlank()) return
        prefs(context).edit().putString(KEY_RESULTS_OWNER, u).apply()
    }

    /**
     * 读出保存的账号；没有（或者解不出来）返回 null。
     *
     * 老版本的账号簿里可能躺着好几个人。这里只留**当时选中的那个**——没有选中记录
     * （理论上不会，旧版登录成功一定会写）就留最近用过的第一个——其余当场删掉，
     * 连同他们在各通道上的票据。多账户支持已经下线，替用户留着别人的密码没有道理。
     */
    fun load(context: Context): JwAccount? {
        val raw = prefs(context).getString(KEY_LIST, null) ?: return null
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        val accounts = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val user = item.optString("u").trim()
                if (user.isBlank()) continue
                add(JwAccount(user = user, password = decrypt(context, item.optString("p"))))
            }
        }
        if (accounts.isEmpty()) {
            clear(context)
            return null
        }
        val active = prefs(context).getString(KEY_ACTIVE, "").orEmpty()
        val keep = accounts.firstOrNull { it.user == active } ?: accounts.first()
        if (accounts.size > 1) {
            // 一次性收口：只写回留下的这一个，并把被丢掉那几个的票据一并清掉。
            accounts.filter { it.user != keep.user }.forEach {
                JwTicketStore.clearFor(context, it.user)
            }
            write(context, keep)
        }
        return keep
    }

    /**
     * 登录成功后调用：**覆盖**这一份账号（不管换没换人）。
     *
     * 只存「试过并且成功了」的密码，失败的那次不会写进来 —— 用户敲错的密码不该被记住。
     */
    fun save(context: Context, user: String, password: String) {
        val account = user.trim()
        if (account.isBlank()) return
        // 换了人：上一个人的票据一并作废。留着它，设备上就还有一份别人的登录态，
        // 而单账户之后本机再也没有入口能把那份清掉。
        load(context)?.takeIf { it.user != account }?.let {
            JwTicketStore.clearFor(context, it.user)
        }
        write(context, JwAccount(user = account, password = password))
    }

    /** 连账号一起忘掉（学号、密码都清）。只在用户明确表示要清时调用。 */
    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_LIST).remove(KEY_ACTIVE).apply()
    }

    private fun write(context: Context, account: JwAccount) {
        // 仍然按数组写：格式和旧版一致，降级回旧版本也读得出来（旧版会读到只有一条的账号簿）。
        val array = JSONArray().put(
            JSONObject()
                .put("u", account.user)
                .put("p", encrypt(context, account.password)),
        )
        prefs(context).edit()
            .putString(KEY_LIST, array.toString())
            // 「当前账号」这个概念没有了：唯一的这个就是当前的。
            .remove(KEY_ACTIVE)
            .apply()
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
