package com.hischedule.app.scraper

import android.content.Context

/**
 * 旧版「记住登录」落盘 Cookie 的清理入口。
 *
 * 早期版本会把教务的 JSESSIONID 存在本地（把会话 Cookie 升级成持久 Cookie），
 * 让用户下次进导课页免登录。后来改成「退出即清空」，这一版又改回**长期保留登录态**
 * （2026-12-09，用户要求免登录），但靠的是 WebView 自己那套 Cookie 持久化 ——
 * 不再往这里写任何东西。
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
