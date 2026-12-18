package com.hischedule.app.scraper

import android.content.Context
import org.json.JSONObject

/**
 * 登录学生的展示资料（学生账号页用）。
 *
 * 只放「给人看」的白名单字段：姓名、学院、专业、班级、年级。教务接口就算返回了
 * 身份证号、手机号、照片、家庭住址等，也**一律不往这里写**，更不落盘。
 *
 * @param studentId 学号（资料归属的主键：对不上当前账号的缓存一律不认）
 * @param fetchedAt 上次从教务拉取成功的时间戳（毫秒），用来判断缓存是否过期
 */
data class JwStudentProfile(
    val studentId: String,
    val name: String = "",
    val college: String = "",
    val major: String = "",
    val className: String = "",
    val grade: String = "",
    val fetchedAt: Long = 0L,
) {
    /** 超过 [MAX_AGE_MS] 视为过期：在线时进资料页会静默补拉一次。 */
    fun isStale(now: Long = System.currentTimeMillis()): Boolean =
        fetchedAt <= 0L || now - fetchedAt > MAX_AGE_MS

    companion object {
        /** 资料展示字段，一周内基本不会变（学籍异动除外）；过期只在在线时后台补拉。 */
        const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    }
}

/**
 * 学生资料的本地缓存：**只属于当前登录的那一个人**，按学号绑定。
 *
 * - 不进完整备份（`BackupJson` 不读这里）：换机备份只带课表 / 成绩 / 设置，不带学籍资料。
 * - 退出登录 / 换账号时由 [JwAccountLogout] 一并清掉。
 * - 明文 SharedPreferences：姓名、学院这些是展示型资料，不是密码 / 票据那种凭据。
 */
object JwProfileStore {

    private const val PREF = "jw_profile"
    private const val KEY = "profile"

    /** 读缓存：没有、解析失败、或者存的不是这个学号，都返回 null。 */
    fun load(context: Context, account: String): JwStudentProfile? {
        if (account.isBlank()) return null
        val raw = prefs(context).getString(KEY, null) ?: return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (obj.optString("studentId") != account) return null
        return JwStudentProfile(
            studentId = account,
            name = obj.optString("name"),
            college = obj.optString("college"),
            major = obj.optString("major"),
            className = obj.optString("className"),
            grade = obj.optString("grade"),
            fetchedAt = obj.optLong("fetchedAt", 0L),
        )
    }

    fun save(context: Context, profile: JwStudentProfile) {
        if (profile.studentId.isBlank()) return
        val json = JSONObject().apply {
            put("studentId", profile.studentId)
            put("name", profile.name)
            put("college", profile.college)
            put("major", profile.major)
            put("className", profile.className)
            put("grade", profile.grade)
            put("fetchedAt", profile.fetchedAt)
        }.toString()
        prefs(context).edit().putString(KEY, json).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
