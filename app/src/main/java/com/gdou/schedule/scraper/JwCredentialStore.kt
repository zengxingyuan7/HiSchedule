package com.gdou.schedule.scraper

import android.content.Context

/**
 * 「保持登录」的账号部分：本地存一份教务账号，登录态意外失效掉回登录页时自动填回。
 *
 * 与 JwSessionStore 的 Cookie 持久化同受「保持登录」开关控制：关掉开关时两样都清，
 * 登录一次后生效；默认关闭。
 *
 * 说明：这里是明文保存在 App 私有目录（其他应用读不到，但 root / 备份可见），
 * 对个人课表工具来说够用；如果以后要上架商店，需要换成加密存储。
 */
object JwCredentialStore {

    private const val PREF = "jw_credentials"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_USER = "user"
    private const val KEY_PASSWORD = "password"

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) clearValues(context)
    }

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

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
