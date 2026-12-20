package com.hischedule.app.scraper

import java.net.HttpURLConnection
import java.net.URL

/**
 * 通道选择：进导课页时自己判断现在该走「校园网」还是「WEBVPN」（学校校外入口）。
 *
 * 用户不该为了导课先搞清楚自己连的是校园网还是流量——这件事几百毫秒就能问出来。
 * 判定顺序照抄参考实现（`GDOU-haida-schedule` 的 `probeGdouNetworkRoute`，GPL-3.0，
 * 原项目 © aoligei233666）：本文件是对其行为的 Kotlin 重写，许可同为 GPL-3.0。
 *
 *  1. `GET netcheck.gdou.edu.cn/go.php?code=jw`，**不跟随重定向**：
 *     - `Location` 指向 `wfw.gdou.edu.cn` → 直接判校外（一两百毫秒就出结果，
 *       校园网地址压根不用去试，校外的流量也就不会卡在连不通的 `jw` 上等超时）；
 *     - `Location` 指向 `jw.gdou.edu.cn` → 再验一次直连可达性，连不上照样判校外。
 *  2. `netcheck` 不可用（超时 / 不是 3xx / 域名解析失败）→ 直接探 `jw.gdou.edu.cn`
 *     能不能连上（3.5s 硬上限），连不上就是校外。
 *
 * 结果在进程内缓存一份：同一所学校反复进出导课页不再重新探。
 * 用户手选过通道时以手选为准（见 [resolve] 的 `pref`），自动值只作为「下次默认」。
 *
 * 探针一律**不带 Cookie、独立连接**：它跟业务会话没有任何关系，
 * 共用 Cookie 罐反而会在校内外两条通道之间串状态。
 */
object JwNativeRouter {

    /** 自动（默认）。其余取值是 [JwNativeChannel.key]，表示用户手选。 */
    const val AUTO = "auto"

    private const val NETCHECK_URL = "https://netcheck.gdou.edu.cn/go.php?code=jw"

    /**
     * 探针超时。两个都刻意压得比较短：
     *  - `netcheck` 正常情况下就是个 302，三秒已经是「它挂了」的量级；
     *  - 直连可达性上限 3.5s 与参考实现一致，**校外流量最多等这么久**就会切到微门户。
     */
    private const val NETCHECK_TIMEOUT_MS = 3_000
    private const val DIRECT_TIMEOUT_MS = 3_500

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; PJX110) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0 Mobile Safari/537.36"

    /**
     * 进程内缓存：`routes 的 key 串` → 自动判定出来的通道。
     *
     * 跨线程读写（探测在 IO、[invalidate] 可能来自网络回调线程），所以 `@Volatile`。
     * 网络切换时必须清掉，否则校园网 → 蜂窝后还会向旧通道发请求，直到杀进程才恢复。
     */
    @Volatile
    private var cached: Pair<String, JwNativeChannel>? = null

    /**
     * 失效代数：[invalidate] 递增，[resolve] 探测前记下代数、写缓存前比对。
     * 防止「探测过程中网络已经切走、探测完又把旧结论写回缓存」。
     */
    @Volatile
    private var generation = 0L

    /** 上次自动判定是不是「校外」。UI 拿它显示「自动（校外）」这类小字。 */
    @Volatile
    var lastProbeOffCampus: Boolean? = null
        private set

    /**
     * 选一条通道。[pref] 为 [AUTO] 时自动探（有缓存用缓存），
     * 否则按 key 找用户手选的那条；找不到（配置改过、key 不存在）就退回自动。
     */
    fun resolve(routes: List<JwNativeChannel>, pref: String = AUTO): JwNativeChannel {
        val list = routes.ifEmpty { error("学校没有配置原生登录通道") }
        if (pref != AUTO) {
            list.firstOrNull { it.key == pref }?.let { return it }
        }
        val cacheKey = list.joinToString(",") { it.key }
        cached?.let { if (it.first == cacheKey) return it.second }

        // 探测会阻塞几秒：先记下代数，回来再比对。探测期间网络变了（invalidate 递增）
        // 就不能把这次基于旧网络的结论写回缓存。
        val probeGeneration = generation
        val campus = list.firstOrNull { !it.offCampus }
        val wfw = list.firstOrNull { it.offCampus }
        val picked = when {
            campus == null -> wfw ?: list.first()
            wfw == null -> campus
            isOffCampus(campus) -> wfw
            else -> campus
        }
        if (probeGeneration == generation) {
            cached = cacheKey to picked
        }
        return picked
    }

    /**
     * 只读当前缓存，不触发探测。
     *
     * 给「本进程刚认证过、准备直接复用活会话」的调用方用：缓存为空说明网络刚变过
     * （或还没探过），这时不能凭 [JwNativeSessions.authedUser] 继续走旧通道，
     * 应先重新 [resolve] 一次。
     */
    fun cachedRoute(routes: List<JwNativeChannel>): JwNativeChannel? {
        if (routes.isEmpty()) return null
        val cacheKey = routes.joinToString(",") { it.key }
        return cached?.takeIf { it.first == cacheKey }?.second
    }

    /**
     * 清掉自动判定缓存。
     *
     * 调用点：
     * - [com.hischedule.app.HiScheduleApp] 注册的网络回调（Wi‑Fi ↔ 蜂窝、VPN 开关）；
     * - 续票/登录请求因网络失败收尾时（[com.hischedule.app.scraper.resumeJwSession]）。
     *
     * 只清缓存、不做探测：下一次 [resolve] 会在 IO 线程重新探。
     */
    fun invalidate() {
        cached = null
        lastProbeOffCampus = null
        generation++
    }

    // ---------------------------------------------------------------- 探针

    /**
     * 现在是不是在校外。
     *
     * 判定只依赖「`jw.gdou.edu.cn` 连不连得上」这一个事实：`netcheck` 只是让我们
     * 在校外时**不必**去等那 3.5s——它给不出结论时，结论由直连探针来给。
     */
    private fun isOffCampus(campus: JwNativeChannel): Boolean {
        netcheckLocation()?.let { location ->
            if (location.contains("wfw.gdou.edu.cn")) {
                lastProbeOffCampus = true
                return true
            }
            // 指向教务就直接信它，但还要确认教务真的能连上：
            // 有些网络下 netcheck 仍返回校内入口，实际却连不进去。
        }
        val direct = directReachable(campus)
        lastProbeOffCampus = !direct
        return !direct
    }

    /** `netcheck` 的 302 落地地址；不是重定向（或失败）返回 null。 */
    private fun netcheckLocation(): String? {
        val conn = open(NETCHECK_URL, NETCHECK_TIMEOUT_MS) ?: return null
        return try {
            val code = runCatching { conn.responseCode }.getOrDefault(-1)
            if (code in 300..399) {
                conn.getHeaderField("Location")?.trim()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    /** 教务登录页能不能连上。**只看响应码**，不读 body——body 在校外可能是一整个超时。 */
    private fun directReachable(campus: JwNativeChannel): Boolean {
        val url = campus.apiBase.trimEnd('/') + "/xtgl/login_slogin.html"
        val conn = open(url, DIRECT_TIMEOUT_MS) ?: return false
        return try {
            runCatching { conn.responseCode in 1..499 }.getOrDefault(false)
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun open(url: String, timeoutMs: Int): HttpURLConnection? = runCatching {
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            requestMethod = "GET"
            setRequestProperty("User-Agent", UA)
            setRequestProperty(
                "Accept",
                "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            )
            // 探针不需要 keep-alive：留着连接只会让下一次探针复用一条已经半死的 socket。
            setRequestProperty("Connection", "close")
        }
    }.getOrNull()
}
