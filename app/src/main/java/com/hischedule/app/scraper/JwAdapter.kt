package com.hischedule.app.scraper

import android.webkit.WebView
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester

/**
 * 教务课表识别适配器：学校有多套课表系统，每套一个实现。
 *
 * 导入页在「识别导课」时先抓一遍整页 DOM，交给 [JwAdapters.find] 按页面特征
 * 挑出对应的适配器，再由适配器自己完成「抓数据 → 解析学期与课程」的全过程。
 * 新增课表系统时只需加一个实现并注册进 [JwAdapters]，导入页不用改。
 */
interface JwAdapter {
    /** 系统名：调试日志与失败提示里用来区分通路。 */
    val name: String

    /** 页面是否属于本系统：url 与整页 DOM（含注入抓到的 iframe 内容）都是特征来源。 */
    fun matches(url: String, html: String): Boolean

    /**
     * 抓取并解析当前页面的课表。
     *
     * [pageHtml] 是导入页识别适配器时已经抓好的整页 DOM，直接复用省一次抓取；
     * 适配器拿不到或不够用时可以自己再从 [page] 里抓（可为 null）。
     * 成功经 [onResult] 交付学期与课程；失败经 [onFail] 交付给用户看的失败原因（可空）。
     */
    fun capture(
        page: WebView,
        pageHtml: String?,
        onResult: (semester: Semester, courses: List<Course>) -> Unit,
        onFail: (reason: String?) -> Unit,
    )
}

/** 适配器注册表：匹配按列表顺序生效，特征更具体的排前面。 */
object JwAdapters {

    private val all: List<JwAdapter> = listOf(ZfMobileJwAdapter, JinZhiJwAdapter)

    /** 按页面特征挑适配器；都不匹配时返回 null，由调用方决定兜底通路。 */
    fun find(url: String, html: String): JwAdapter? =
        all.firstOrNull {
            runCatching { it.matches(url, html) }.getOrDefault(false)
        }
}
