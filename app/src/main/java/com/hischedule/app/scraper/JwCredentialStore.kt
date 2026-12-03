package com.hischedule.app.scraper

import android.content.Context

/**
 * 教务账号的本地副本：登录态意外失效掉回登录页时自动填回，省得每次重输。
 *
 * 落盘时机是「登录成功」那一刻（见 ImportScreen），不做任何开关。
 * 清除走底部「清除数据」（收藏的网址不受影响）。
 *
 * 说明：这里是明文保存在 App 私有目录（其他应用读不到，但 root / 备份可见），
 * 对个人课表工具来说够用；如果以后要上架商店，需要换成加密存储。
 */
object JwCredentialStore {

    private const val PREF = "jw_credentials"
    private const val KEY_USER = "user"
    private const val KEY_PASSWORD = "password"

    fun user(context: Context): String = prefs(context).getString(KEY_USER, "").orEmpty()

    fun password(context: Context): String =
        prefs(context).getString(KEY_PASSWORD, "").orEmpty()

    fun save(context: Context, user: String, password: String) {
        if (user.isBlank() && password.isBlank()) return
        val editor = prefs(context).edit()
        if (user.isNotBlank()) editor.putString(KEY_USER, user)
        if (password.isNotBlank()) editor.putString(KEY_PASSWORD, password)
        editor.apply()
    }

    private fun clearValues(context: Context) {
        prefs(context).edit().remove(KEY_USER).remove(KEY_PASSWORD).apply()
    }

    /** 清除记住的账号密码（底部「清除数据」时调用）。 */
    fun clear(context: Context) = clearValues(context)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
