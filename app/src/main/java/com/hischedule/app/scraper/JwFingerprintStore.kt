package com.hischedule.app.scraper

import android.content.Context
import java.security.SecureRandom

/**
 * CAS 设备指纹（bfp）的持久化：让 App 每次启动都向学校报**同一个**指纹。
 *
 * 为什么需要：教务登录页的 `common-header.js` 会生成浏览器指纹并上报
 * `/authserver/bfp/info?bfp=…`，服务端据此下发 `MULTIFACTOR_BROWSER_FINGERPRINT` Cookie
 * 识别「常用环境」。浏览器把指纹长期留在本地，所以首次企业微信验证通过之后，
 * 再输密码登录不会再被当成新设备；而之前 [JwNativeSession] 的指纹是进程内随机生成，
 * 每次冷启动 / 换账号都是一台「陌生设备」，服务端于是反复弹二次认证。
 *
 * 存明文即可：bfp 本身就是登录页脚本用 URL query 明文上报的值，不是密码或票据。
 * 指纹属于设备级身份，不随账号切换重置（同一台手机上换号仍是同一台设备）。
 */
object JwFingerprintStore {

    private const val PREF = "jw_browser_fingerprint"
    private const val KEY = "bfp"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cached: String? = null

    /** 在 [android.app.Application.onCreate] 调一次，之后无 Context 的协议层也能取到持久指纹。 */
    fun initialize(context: Context) {
        appContext = context.applicationContext
        cached = loadOrCreate(appContext!!)
    }

    /**
     * 当前设备指纹。正常启动路径下恒为持久值；
     * 若调用早于 [initialize]（如隔离的单元测试），退化为进程内随机值，不影响协议可用性。
     */
    fun current(): String {
        cached?.let { return it }
        return synchronized(this) {
            cached?.let { return it }
            val ctx = appContext
            val value = if (ctx != null) loadOrCreate(ctx) else randomFingerprint()
            cached = value
            value
        }
    }

    private fun loadOrCreate(context: Context): String {
        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        prefs.getString(KEY, null)?.let { return it }
        val fresh = randomFingerprint()
        // commit：首次生成的指纹必须落盘后再上报，避免进程被立刻杀掉导致下次又换指纹。
        prefs.edit().putString(KEY, fresh).commit()
        return fresh
    }

    private fun randomFingerprint(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
