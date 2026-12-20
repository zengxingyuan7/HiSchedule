package com.hischedule.app.scraper

import java.net.HttpURLConnection
import java.net.URL

/**
 * 通道选择：进导课页时自己判断现在该走「校园网」还是「WEBVPN」（学校校外入口）。
 *
 * 用户不该为了导课先搞清楚自己连的是校园网还是流量——这件事几百毫秒就能问出来。
 * 自动判定**校外通道（WEBVPN）优先，校园网其次**：WEBVPN 是公网可达的反代，校内校外都能用，
 * 所以先探它能不能连上；连不上（微门户故障 / 网络受限）再回退探校园网直连。
 * 探针超时 3.5s：校外流量探的是 WEBVPN，不会卡在连不通的校内地址上等超时。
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

    /** 可达性探针超时：3.5s 硬上限，避免网络异常时在登录页干等。 */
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

    /** 上次自动判定选中的是不是校外通道。UI 拿它显示「自动（校外）」这类小字。 */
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
        val offCampus = list.firstOrNull { it.offCampus }
        val campus = list.firstOrNull { !it.offCampus }
        val picked = when {
            offCampus == null -> campus ?: list.first()
            campus == null -> offCampus
            // 校外通道优先：WEBVPN 校内外都可达；只有探不通时才回退校园网直连。
            reachable(offCampus) -> offCampus
            reachable(campus) -> campus
            else -> offCampus
        }
        if (probeGeneration == generation) {
            cached = cacheKey to picked
        }
        lastProbeOffCampus = picked.offCampus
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

    /** 这条通道的教务登录页能不能连上。**只看响应码**，不读 body——不可达时 body 可能是一整个超时。 */
    private fun reachable(channel: JwNativeChannel): Boolean {
        val url = channel.apiBase.trimEnd('/') + "/xtgl/login_slogin.html"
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
