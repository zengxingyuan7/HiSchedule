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
)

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
        JwSchool(
            id = "gdou",
            name = "广东海洋大学",
            subtitle = "正方 / 金智课表已适配",
            loginUrl = GDOU_URL,
            tags = listOf("本科生", "校园网"),
        ),
        // 校园网卡片的正下方：同一所学校的另一条通道，用流量（无校园网）也能导课。
        JwSchool(
            id = "gdou_wfw",
            name = "广东海洋大学",
            subtitle = "校外入口 · 无需校园网",
            loginUrl = GDOU_WFW_URL,
            tags = listOf("本科生", "校外"),
            offCampus = true,
        ),
    )
}
