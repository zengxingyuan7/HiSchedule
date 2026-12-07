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
)

object JwSchools {
    /** 广东海洋大学教务登录页：进入后由用户自己导航到课表页，再点右上角「识别」。 */
    const val GDOU_URL = "https://jw.gdou.edu.cn/xtgl/login_slogin.html"

    val all = listOf(
        JwSchool(
            id = "gdou",
            name = "广东海洋大学",
            subtitle = "正方 / 金智课表已适配",
            loginUrl = GDOU_URL,
            tags = listOf("本科生", "校园网"),
        ),
    )
}
