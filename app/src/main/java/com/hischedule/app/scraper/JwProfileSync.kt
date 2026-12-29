package com.hischedule.app.scraper

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener

/**
 * 学生资料同步：登录 / 续票成功后从教务拉一次姓名、学院、专业、班级、年级并缓存。
 *
 * 接口：正方「学生信息查询」`GET /xsxxxggl/xsxxwh_cxCkDgxsxx.html?gnmkdm=N100801`，
 * 返回 JSON（实名：`xm`、`xh`、`jg_id`、`zyh_id`、`bh_id`、`njdm_id`、`rxrq` 等；接口里
 * `jg_id`/`zyh_id` 实际给的是学院全称与专业名）。走 [JwNativeSession.getPage]，
 * 会话失效时由它自己用 CAS 票据重握手。
 *
 * 注：教务页面 `ckXsxx.js` 是 `POST` 同一路径、body 带 `xh_id/xh_id_code/fromXh_id/xnm/xqm`；
 * 实测 App 的 GET 无参也会返回当前登录学生自己的学籍 JSON，所以保持 GET，不额外传参。
 *
 * 取舍：
 * - 资料拉不到**不报错、不挡登录 / 导课**，资料页按学号兜底显示，并可手动重试；
 * - 只解析展示白名单字段，其余（身份证、手机号、照片、住址…）一律丢弃，不落盘；
 * - 同一时刻只跑一次请求（[mutex]），登录成功后的预热与资料页进入时的补拉不会互相踩。
 */
object JwProfileSync {

    private const val PROFILE_PATH = "/xsxxxggl/xsxxwh_cxCkDgxsxx.html?gnmkdm=N100801"

    private val mutex = Mutex()

    /** 独立于页面组合的作用域：登录成功页面立刻退出，协程不能跟着页面一起被取消。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * 登录 / 续票成功后异步预热一次（不阻塞回跳）。
     * 缓存还新鲜（或已经拿到了姓名）就不重复打教务；过期 / 没资料才补拉。
     */
    fun prefetch(context: Context, school: JwSchool, account: String) {
        if (account.isBlank() || school.native == null) return
        val app = context.applicationContext
        scope.launch {
            runCatching { refresh(app, school, account, force = false) }
        }
    }

    /**
     * 拉取并写缓存。返回最新资料；网络 / 解析失败返回 null（保留原缓存不动）。
     *
     * @param force true = 不管缓存新旧都重新拉（资料页的「重新获取」）；
     *              false = 缓存新鲜且已有姓名时直接返回缓存（登录后预热 / 进页自动补拉）。
     */
    suspend fun refresh(
        context: Context,
        school: JwSchool,
        account: String,
        force: Boolean = true,
    ): JwStudentProfile? = mutex.withLock {
        if (account.isBlank()) return@withLock null
        val cached = JwProfileStore.load(context, account)
        if (!force && cached != null && !cached.isStale() && cached.name.isNotBlank()) {
            return@withLock cached
        }
        val session = activeSession(context, school, account) ?: return@withLock null
        val text = withContext(Dispatchers.IO) {
            runCatching { session.getPage(PROFILE_PATH) }.getOrNull()
        } ?: return@withLock null
        val json = runCatching { JSONTokener(text).nextValue() as? JSONObject }.getOrNull()
            ?: return@withLock null
        val profile = parse(json, account) ?: return@withLock null
        // 拉取途中退出登录 / 换人了：这份资料不能再写回已清空的存储。
        if (JwAccountStore.currentUser(context) != account) return@withLock null
        JwProfileStore.save(context, profile)
        profile
    }

    /** 在当前进程里找同一人的已认证会话；没有就先用本地票据静默续一次（与登录页同一套）。 */
    private suspend fun activeSession(
        context: Context,
        school: JwSchool,
        account: String,
    ): JwNativeSession? {
        // 本进程已经完整认证过这个人：直接用活会话。
        // 不能再用 hasTicket()（CASTGC）判断——广海 CAS 不会下发这个名字的票，
        // 之前因此每个请求都掉进下面的续票分支，刚登录完也再被要求一次企业微信验证码。
        school.routes.firstOrNull { JwNativeSessions.authedUser(it) == account }?.let {
            return JwNativeSessions.of(it)
        }

        // 票据绑定了认证通道：按它绑定的那条通道续期，不按自动探测结果找票。
        val bound = JwTicketStore.loadBound(context, school, account) ?: return null
        val route = bound.channel
        val session = JwNativeSessions.of(route)
        session.importCookies(bound.cookies)
        // CAS 对「会话票据换 service 票据」偶尔第一次会先弹二次认证页（顺带刷新指纹），
        // 紧接着再换一次就 302 回教务，所以最多试两次，别一次放弃。
        for (attempt in 0 until 2) {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { session.completeService() }.getOrNull()
            }
            when (outcome) {
                is JwNativeSession.LoginOutcome.Ok -> {
                    // 续期途中退出登录 / 换人了：不能把票据重新写回已清空的存储。
                    if (JwAccountStore.currentUser(context) != account) {
                        session.clearCookies()
                        JwNativeSessions.reset(route)
                        return null
                    }
                    JwNativeSessions.setAuthedUser(route, account)
                    // 换票过程会刷新 Cookie，回写一份保持本地票据最新。
                    JwTicketStore.save(context, route, account, session.exportCookies())
                    return session
                }

                is JwNativeSession.LoginOutcome.Failed -> {
                    if (outcome.ticketInvalid) {
                        JwTicketStore.clear(context, route, account)
                        session.clearCookies()
                        JwNativeSessions.reset(route)
                    }
                    if (outcome.ticketInvalid || attempt == 1) break
                }

                is JwNativeSession.LoginOutcome.NeedReauth -> {
                    // 第一次被弹二次认证页：再换一次；仍然要二次认证就是票真的需要重登。
                    if (attempt == 1) break
                }

                else -> break
            }
        }
        return null
    }

    /** 只取展示白名单字段；其它字段（哪怕接口给了）一律不读。 */
    internal fun parse(json: JSONObject, account: String): JwStudentProfile? {
        fun pick(vararg keys: String): String = keys.firstNotNullOfOrNull { key ->
            json.optString(key).trim().takeIf { it.isNotBlank() && !it.equals("null", true) }
        }.orEmpty()

        val name = pick("xm", "XM")
        // 广海实测：`jg_id` 给的是学院全称（如「数学与计算机学院（软件学院）」），
        // `zyh_id` 给的是专业名（如「软件工程」），`njdm_id` 是年级（2024）；
        // 页面里的 `*_id` 字段其实是名称，别按名字当代码丢掉。
        val college = pick("jg_id", "zsjg_id", "zsjgmc", "yxmc", "xy")
        val major = pick("zyh_id", "zszyh_id", "zszymc", "zymc", "zy")
        val className = pick("bh_id", "bjmc", "bj")
        val grade = pick("njdm_id", "nj").ifBlank {
            val year = pick("rxrq").take(4).toIntOrNull()?.takeIf { it in 1990..2100 }
                ?: account.take(4).toIntOrNull()?.takeIf { it in 1990..2100 }
            year?.let { "${it}级" }.orEmpty()
        }.let { if (it.isBlank() || it.endsWith("级")) it else "${it}级" }
        if (listOf(name, college, major, className, grade).all { it.isBlank() }) return null
        return JwStudentProfile(
            studentId = account,
            name = name,
            college = college,
            major = major,
            className = className,
            grade = grade,
            fetchedAt = System.currentTimeMillis(),
        )
    }
}

/**
 * 退出登录：把本机这份「登录态」彻底清掉。
 *
 * 清：账号（学号 + 密码）、所有通道的票据、会话 Cookie 与内存缓存、学期缓存、学籍资料缓存。
 * 留：课表 / 课程 / 考试 / 成绩 / 设置 / 备份 / 桌面挂件（它们读的都是本地库）。
 */
object JwAccountLogout {

    /** 清掉登录排障日志（含服务端返回原文），退出 / 换人后不该继续留在本机。 */
    fun clearLog(context: Context) {
        runCatching { java.io.File(context.filesDir, "jw-login.log").delete() }
    }

    fun perform(context: Context, school: JwSchool) {
        clearLog(context)
        val user = JwAccountStore.currentUser(context).orEmpty()
        if (user.isNotBlank()) {
            JwTicketStore.clearFor(context, user)
            // 课表 / 成绩 / 考试按约定保留：记下它们属于谁，换人登录时据此清掉上一个学生的成绩 / 考试。
            JwAccountStore.setResultsOwner(context, user)
        }
        school.routes.forEach { route ->
            JwNativeSessions.of(route).clearCookies()
            JwNativeSessions.reset(route)
        }
        JwNativeSessions.clearCache()
        JwTermCache.clear(context)
        JwProfileStore.clear(context)
        JwAccountStore.clear(context)
    }
}
