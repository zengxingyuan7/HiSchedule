package com.hischedule.app.scraper

import android.util.Log
import android.webkit.WebView
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester
import org.json.JSONTokener

/**
 * 金智教务适配器：jw.gdou.edu.cn 这类「个人课表查询」页
 * （kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151，常经 WebVPN 网关包裹访问）。
 *
 * 它没有正方那种学期课表 JSON 接口可走，课表数据直接渲染在页面 DOM 里：
 * - kbgrid_table_*（timetable1）：网格视图，单元格 id「周几-第几节」，
 *   课程块里写「(1-2节)5-7周(单),8-13周」；
 * - kblist_table（timetable）：列表视图，星期/节次/课表信息三列，
 *   字段带「周数：」「校区:」「上课地点：」「教师 ：」标签。
 *
 * 两张表的 id 约定与字段标签恰好和 JwParser 已有的网格/列表解析路径一致，
 * 解析直接复用 [JwParser.parse]，学期识别复用 [JwParser.parseSemester]。
 */
object JinZhiJwAdapter : JwAdapter {

    override val name: String = "金智教务"

    /** 页面特征：两张课表 table 的固定 id（网格带 _0 等序号后缀）与 timetable1 样式类。 */
    override fun matches(url: String, html: String): Boolean =
        html.contains("kbgrid_table") || html.contains("kblist_table") ||
            html.contains("timetable1") || url.contains("gnmkdm=N2151")

    override fun capture(
        page: WebView,
        pageHtml: String?,
        onResult: (Semester, List<Course>) -> Unit,
        onFail: (String?) -> Unit,
    ) {
        // 识别适配器时已经抓过整页 DOM，直接用；没抓到（如从别处进入）就自己再抓一次。
        if (!pageHtml.isNullOrBlank()) {
            parseDom(pageHtml, page, onResult, onFail)
            return
        }
        page.evaluateJavascript(JwParser.CAPTURE_JS) { raw ->
            val html = runCatching { JSONTokener(raw.orEmpty()).nextValue() as? String }
                .getOrNull().orEmpty()
            if (html.isBlank()) {
                onFail(null)
            } else {
                parseDom(html, page, onResult, onFail)
            }
        }
    }

    private fun parseDom(
        html: String,
        page: WebView,
        onResult: (Semester, List<Course>) -> Unit,
        onFail: (String?) -> Unit,
    ) {
        val semester = JwParser.parseSemester(html)
        val courses = semester?.let { JwParser.parse(html, it) }.orEmpty()
        if (semester == null || courses.isEmpty()) {
            Log.w("JwAdapter", "jinzhi parse empty: sem=${semester?.name}, ${JwParser.describe(html)}")
            // 调试包留一份页面快照，解析规则要对着真实页面改。
            val path = if (isDebuggable(page.context)) saveDump(page.context, html) else null
            onFail(
                when {
                    path != null -> "页面没解析出课表，页面快照已存到 $path"
                    semester == null -> "没识别出学年学期，请确认已进到课表页"
                    else -> "学期课表没解析出课程，请重新进入课表页后再试"
                },
            )
            return
        }
        onResult(semester, courses)
    }
}
