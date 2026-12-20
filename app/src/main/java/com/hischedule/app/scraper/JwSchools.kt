package com.hischedule.app.scraper

/**
 * 教务系统入口学校：学校名与原生通道的登记处。
 *
 * 新增学校时在这里加一项；登录与导课只走原生 HTTP 通道（[JwNativeChannel]），
 * 不再有手动网页登录 / 网页导入入口。
 */
data class JwSchool(
    val id: String,
    val name: String,
    /** 卡片副标题：说明这套入口已适配哪些课表系统。 */
    val subtitle: String,
    /** 学校名后面的小标签（如「本科生」「校园网」），只用于展示，不参与搜索。 */
    val tags: List<String> = emptyList(),
    /**
     * 原生登录的候选通道，**顺序即默认优先级**（第一条是校外 WEBVPN，其次校园网）。
     * 进登录 / 导课页后由 [JwNativeRouter] 自动选一条（校外优先，探不通再回退校园网）。
     */
    val routes: List<JwNativeChannel> = emptyList(),
) {
    /** 默认通道。判空用：非 null 表示这所学校已适配原生登录。 */
    val native: JwNativeChannel? get() = routes.firstOrNull()
}

object JwSchools {
    /**
     * 广东海洋大学校外一步直通入口（参考开源项目 GDOU-haida-schedule 的做法）：
     * 登录页放在公网可达的校外微门户上，service 直接指向教务系统的 CAS SSO 地址——
     * 一次登录同时拿到微门户会话和教务票据，落在微门户包裹的教务页面
     * （wfw.gdou.edu.cn/https://jw.gdou.edu.cn/...）里，无需校园网、无需二次登录。
     */
    const val GDOU_WFW_URL =
        "https://wfw.gdou.edu.cn/authserver/login?service=https%3A%2F%2Fjw.gdou.edu.cn%2Fsso%2Fjziotlogin"

    val all = listOf(
        // 一所学校**只有一张卡**：进页面自动判校园网 / 校外，用户不用先想自己在哪个网。
        // 原来校内外拆成两张卡（「校园网」「校外入口」），本质上把探测器的活推给了用户。
        JwSchool(
            id = "gdou",
            name = "广东海洋大学",
            subtitle = "正方 / 金智已适配 · 自动选通道",
            tags = listOf("本科生"),
            routes = listOf(
                // 校外：走学校的 WebVPN（深信服微门户 `wfw`），排第一 = 自动选择的优先通道。
                // CAS 也在微门户里，教务接口要从微门户包一层进（票据的 Location 永远是裸地址，
                // 由 JwNativeChannel.wrap 包回来）。公网可达，校内校外都能用。
                // 界面叫「WEBVPN」而不是「微门户」：学生认这个名，也一眼知道「在校外要靠它」。
                JwNativeChannel(
                    key = "wfw",
                    label = "WEBVPN",
                    casLoginUrl = GDOU_WFW_URL,
                    serviceUrl = GDOU_SERVICE,
                    apiBase = "https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn",
                    casBase = "https://wfw.gdou.edu.cn/authserver",
                    offCampus = true,
                ),
                // 校内：CAS 在 authserver，票据直接落到 jw，接口也直接打 jw。WEBVPN 探不通时的回退。
                // 名字里不写「直连」：那是相对 WebVPN 的技术说法，两项并排时对比已经够了，
                // 多一个词只会多一个要理解的概念（用户 2026-12-10：「还算直连吗」）。
                JwNativeChannel(
                    key = "campus",
                    label = "校园网",
                    casLoginUrl = CAS_GDOU_BASE + "/login?service=" + encodeService(GDOU_SERVICE),
                    serviceUrl = GDOU_SERVICE,
                    apiBase = "https://jw.gdou.edu.cn",
                    // casBase 是 **CAS 根**（`/authserver`），不是登录页。它的下游全是
                    // `casBase + "/xxx"`：换票 `/login`、图片验证码 `/getCaptcha.htl`、
                    // 是否要验证码 `/checkNeedCaptcha.htl`。填成登录页地址就会拼出
                    // `/authserver/login/login`（POST 回 405，校内直连登不上）。
                    casBase = CAS_GDOU_BASE,
                    offCampus = false,
                ),
            ),
        ),
    )

    /**
     * 校内统一身份认证：**根地址**与**登录页地址**必须分开写。
     * 参考实现里对应 `GDOU_AUTH_ORIGIN` + `GDOU_AUTH_PATHS.login` 两段
     * （`checkNeedCaptcha` / `getCaptcha` / 换票都以根为准，只有拉登录页才带 `/login`）。
     */
    private const val CAS_GDOU_ORIGIN = "https://authserver.gdou.edu.cn"
    private const val CAS_GDOU_BASE = CAS_GDOU_ORIGIN + "/authserver"

    /** 教务的 CAS service：登录成功后票据换到这里，教务才会发自己的 JSESSIONID。 */
    private const val GDOU_SERVICE = "https://jw.gdou.edu.cn/sso/jziotlogin"

    private fun encodeService(service: String) =
        java.net.URLEncoder.encode(service, "UTF-8")
}
