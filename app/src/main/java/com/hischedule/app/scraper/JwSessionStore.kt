package com.hischedule.app.scraper

import android.content.Context

/**
 * 旧版「记住登录」落盘 Cookie 的清理入口。
 *
 * 早期版本会把教务的 JSESSIONID 存在本地（把会话 Cookie 升级成持久 Cookie），
 * 让用户下次进导课页免登录。现在的策略反过来了：**退出导课页就清空所有登录数据**
 * （见 ImportScreen 的 clearLoginData / DisposableEffect），不再保存、也不再恢复。
 *
 * 这个类因此只剩一个职责：把旧版本可能已经写在本地的那份 Cookie 抹掉。
 * 留着它只是为了不给老用户留残余数据，不要在这里重新加保存/恢复逻辑。
 */
object JwSessionStore {

    private const val PREF = "jw_session"

    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
