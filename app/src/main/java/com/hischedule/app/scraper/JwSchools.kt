package com.hischedule.app.scraper

/**
 * 教务系统入口学校：学校选择页的卡片数据来源。
 *
 * 这里只登记**入口地址**——真正用哪套解析器识别课表，仍由 [JwAdapters] 按进入后
 * 页面的 DOM 特征自动判断（同一所学校可能同时存在正方、金智两套课表页）。
 * 新增学校时在这里加一项，选择页会自动多一张卡；解析规则要另配适配器。
 */
data class JwSchool(
    val id: String,
    val name: String,
    /** 卡片副标题：说明这套入口已适配哪些课表系统。 */
    val subtitle: String,
    /** 打开导入页时 WebView 直接加载的登录地址。 */
    val loginUrl: String,
    /** 学校名后面的小标签（如「本科生」「校园网」），只用于展示，不参与搜索。 */
    val tags: List<String> = emptyList(),
    /**
     * 校外通道：入口不在教务域名上，而在公网可达的校外微门户（wfw）上。
     * 导入页要为它注入 wfw 包裹路径修正（见 ImportScreen 的 WFW_PATCH_JS / fixWfwBarePath），
     * 否则 CAS 登录完的票据重定向会落到裸教务地址上，校外根本连不到。
     */
    val offCampus: Boolean = false,
    /**
     * 网页登录通路在校外用的地址（微门户上那份登录页）。为 null 表示这条学校
     * 没有校外网页入口，网页通路只能走 [loginUrl]。
     * 只有「原生协议被学校改掉、退回网页登录」时才会用到，见 [webTarget]。
     */
    val altLoginUrl: String? = null,
    val altOffCampus: Boolean = false,
    /**
     * 原生登录的候选通道，**顺序即默认优先级**（第一条是校内直连）。
     * 进导课页后由 [JwNativeRouter] 自动选一条；用户也可以手选。
     * 空表示这所学校只能走网页登录（[loginUrl] 那条 WebView 通路）。
     */
    val routes: List<JwNativeChannel> = emptyList(),
) {
    /** 默认通道。判空用：非 null 表示这所学校已适配原生登录。 */
    val native: JwNativeChannel? get() = routes.firstOrNull()

    /**
     * 网页登录通路要用的那份配置。
     *
     * 校内 / 校外两条通道在网页上的入口地址不同（`jw` 直连地址校外连不上，
     * 微门户地址校内校外都能开），所以退回网页登录时要按当前判定的通道换一份。
     */
    fun webTarget(offCampus: Boolean): JwSchool =
        if (offCampus && altLoginUrl != null) {
            copy(loginUrl = altLoginUrl, offCampus = true)
        } else {
            this
        }
}

object JwSchools {
    /** 广东海洋大学教务登录页（校内直连）：进入后由用户自己导航到课表页，再点右上角「识别」。 */
    const val GDOU_URL = "https://jw.gdou.edu.cn/xtgl/login_slogin.html"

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
            loginUrl = GDOU_URL,
            tags = listOf("本科生"),
            offCampus = false,
            altLoginUrl = GDOU_WFW_URL,
            altOffCampus = true,
            routes = listOf(
                // 校内：CAS 在 authserver，票据直接落到 jw，接口也直接打 jw。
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
                // 校外：走学校的 WebVPN（深信服微门户 `wfw`）。CAS 也在微门户里，教务接口
                // 要从微门户包一层进（票据的 Location 永远是裸地址，由 JwNativeChannel.wrap 包回来）。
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
