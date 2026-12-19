package com.hischedule.app.scraper

import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester
import org.json.JSONArray
import java.time.LocalDate

/**
 * 原生「一键同步」：直接用 [JwNativeSession] POST 正方那两个移动端接口。
 *
 * 接口与参数：
 *  - 课表：`POST /kbcx/xskbcxMobile_cxXsKb.html?sf_request_type=ajax`，body `xnm&xqm&kzlx=ck`；
 *  - 校历：`POST /kbcx/xskbcxMobile_cxZc.html`，同一个 body，返回每周一段日期。
 *
 * 判定「地址对了」的标准仍然是**返回合法 JSON**（空学期也返回 `{"kbList":[]}`），
 * 不是「有没有课」。解析直接复用 [JwParser.parseMobileKbList]，字段映射不重写。
 *
 * 原生请求的 base 是我们自己定的
 * （校内 `https://jw.gdou.edu.cn`、校外 `https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn`），
 * 不会出现页面被反代改写、`_path` 跟当前目录不一致的情况。
 */
object JwNativeSync {

    /** 探测到的学期：只留有课的（空学期不列进面板，免得用户勾一个空壳）。 */
    data class Found(val term: JwTerm, val courseCount: Int)

    /**
     * 一个学期的完整数据。
     *
     * [weekOne] 是从校历取到的真实开学日（第 1 周周一）；取不到时为 null，
     * 此时 [semester] 的开学日也是 null（未知），入库时不要拿它覆盖用户已经存过的
     * 真日期，界面也不会显示「第 X 周」。
     */
    data class Bundle(
        val semester: Semester,
        val courses: List<Course>,
        val weekOne: LocalDate? = null,
        /** 导入时被跳过的课程记录（星期 / 节次 / 周次解析失败），确认卡会逐条展示。 */
        val warnings: List<String> = emptyList(),
    )

    private const val TERM_PATH = "/kbcx/xskbcxMobile_cxXsKb.html?sf_request_type=ajax"
    private const val CAL_PATH = "/kbcx/xskbcxMobile_cxZc.html"

    /**
     * 逐学期探测，只要有课的（带门数）。
     *
     * 串行而不是并发：教务对同一会话的并发请求很敏感，串行也才能给出「查到第几个」的进度。
     * 单个学期失败就跳过，不让一次超时把整轮扫描拖死。
     */
    fun scan(
        session: JwNativeSession,
        terms: List<JwTerm>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<JwNativeSync.Found> {
        val found = mutableListOf<JwNativeSync.Found>()
        var lastError: String? = null
        var failed = 0
        terms.forEachIndexed { index, term ->
            val body = runCatching { fetchTermJson(session, term) }
                .onFailure {
                    failed += 1
                    lastError = it.message
                }
                .getOrNull()
            if (body != null) {
                JwNativeSessions.cacheTerm(term.key, body)
                val count = distinctNames(body)
                if (count > 0) found += JwNativeSync.Found(term, count)
            }
            onProgress(index + 1, terms.size)
        }
        // 每个学期都失败、而且一次都没拿到 JSON：这不是「没课」，是会话掉了 / 网络不通，
        // 直接把原因抛上去，别让界面显示「没有找到有课的学期」误导用户。
        if (found.isEmpty() && failed == terms.size && lastError != null) {
            throw java.io.IOException(lastError!!)
        }
        return found
    }

    /**
     * 取一个学期（优先复用本进程扫描时缓存的课表 JSON）。
     *
     * 失败原因**原样抛出**（会话过期 / 网络 / 教务没给课表），不再吞成 null：
     * 「取数失败」和「这个学期没课」是两回事，调用方要能分别提示、该重新登录就去登录。
     */
    fun take(session: JwNativeSession, term: JwTerm): JwNativeSync.Bundle =
        load(session, term, fresh = false)

    /**
     * 「立刻刷新」用：无视本进程扫描留下的课表缓存，强制向教务重新要一次这个学期。
     * 与 [take] 一样失败原因原样抛出，区别只是不复用缓存。
     */
    fun takeFresh(session: JwNativeSession, term: JwTerm): JwNativeSync.Bundle =
        load(session, term, fresh = true)

    /**
     * 取一个学期：先要课表，再要校历（真实开学日 + 学期周数）。
     *
     * 校历失败不影响导入，但开学日留空（未知），界面不显示「第 X 周」——
     * 不再像以前那样退回 9 月 1 日 / 2 月 1 日的占位日期（与 WebView 版同一套取舍）。
     */
    private fun load(session: JwNativeSession, term: JwTerm, fresh: Boolean): JwNativeSync.Bundle {
        val base = term.toSemester() ?: throw java.io.IOException("这个学期暂时无法刷新")
        // fresh：把扫描缓存先丢掉，下面的 fetchTermJson 才会真的发请求。
        if (fresh) JwNativeSessions.evictTerm(term.key)
        val body = JwNativeSessions.cachedTerm(term.key)
            ?: fetchTermJson(session, term)
        JwNativeSessions.cacheTerm(term.key, body)
        val warnings = mutableListOf<String>()
        val courses: List<Course> = JwParser.parseMobileKbList(body, base, warnings)
        val cal = runCatching { fetchCalendar(session, term) }.getOrNull()
        val weekOne = cal?.first
        val weeks = cal?.second ?: 0
        val semester = if (weekOne != null) {
            base.copy(
                startDate = weekOne,
                totalWeeks = weeks.takeIf { it > 0 } ?: base.totalWeeks,
            )
        } else {
            base
        }
        return JwNativeSync.Bundle(
            semester = semester,
            courses = courses,
            weekOne = weekOne,
            warnings = warnings,
        )
    }

    // ---------------------------------------------------------------- 接口

    private fun body(term: JwTerm) = "xnm=${term.xnm}&xqm=${term.xqm}&kzlx=ck"

    private fun fetchTermJson(session: JwNativeSession, term: JwTerm): String {
        // 「继续向前查找」会把已经查过的学期再走一遍，命中缓存就不再打教务。
        JwNativeSessions.cachedTerm(term.key)?.let { return it }
        val text = session.postApi(TERM_PATH, body(term))
        // 会话掉了会返回 CAS 登录页 / 教务登录页，而不是 JSON：明确报出来，
        // 让上层换成「请重新登录」，别把它当成「这个学期没课」。
        if (!text.contains("kbList")) {
            if (session.isCasLoginPage(text) || text.contains("统一身份认证")) {
                throw java.io.IOException("登录已过期，请重新登录")
            }
            throw java.io.IOException("课表接口没有返回课表数据")
        }
        return text
    }

    /** 校历：`[{"rq":"2026-03-02/2026-03-08"}, ...]`，第一段起点 = 第 1 周周一。 */
    private fun fetchCalendar(session: JwNativeSession, term: JwTerm): Pair<LocalDate, Int>? {
        val text = session.postApi(CAL_PATH, body(term))
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return null
        if (array.length() == 0) return null
        val raw = array.optJSONObject(0)?.optString("rq").orEmpty()
        val start = raw.substringBefore('/').trim()
        if (start.length < 10) return null
        val date = runCatching { LocalDate.parse(start.substring(0, 10)) }.getOrNull() ?: return null
        return date to array.length()
    }

    /** 门数按课名去重：连堂课在 JSON 里是多条，直接数条数会翻倍。 */
    private fun distinctNames(json: String): Int = runCatching {
        val root = org.json.JSONTokener(json).nextValue() as? org.json.JSONObject ?: return 0
        val list = root.optJSONArray("kbList") ?: return 0
        buildSet {
            for (i in 0 until list.length()) {
                list.optJSONObject(i)?.optString("kcmc")?.trim()
                    ?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }.size
    }.getOrDefault(0)
}
