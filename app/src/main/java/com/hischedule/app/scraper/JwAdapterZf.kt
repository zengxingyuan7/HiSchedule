package com.hischedule.app.scraper

import android.util.Log
import android.webkit.WebView
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester
import org.json.JSONObject
import org.json.JSONTokener
import java.time.LocalDate

/**
 * 移动端课表抓取第一步：读页面隐藏域里的学年学期（xnm_hide/xqm_hide），
 * 按页面自己的方式 POST 拿课表 JSON，结果写进 window.__kb* 全局变量。
 * evaluateJavascript 不会等 Promise，所以分两步：先启动，Kotlin 侧再轮询状态。
 * 只抓学期课表接口（cxXsKb，body 仅 xnm&xqm、不带 kblx）——它返回整学期的课
 * （含实验课等）。带 kblx 会退成当前周视图，数据必然偏少，没有导入价值；
 * 抓不到就置 error 直接失败，不拿残缺数据凑数。
 */
private const val MOBILE_CAPTURE_START_JS = """
(function(){
  window.__kbState = 'running';
  var xnmEl = document.getElementById('xnm_hide');
  var xqmEl = document.getElementById('xqm_hide');
  if (!xnmEl || !xqmEl || !xnmEl.value || !xqmEl.value) { window.__kbState = 'error'; return; }
  function kbCount(t) {
    try { var m = JSON.parse(t); return (m.kbList || []).length; } catch (e) { return 0; }
  }
  fetch('xskbcxMobile_cxXsKb.html?sf_request_type=ajax', {
    method: 'POST',
    credentials: 'include',
    headers: {'Content-Type': 'application/x-www-form-urlencoded'},
    body: 'xnm=' + encodeURIComponent(xnmEl.value) + '&xqm=' + encodeURIComponent(xqmEl.value)
  }).then(function(r){ return r.text(); }).then(function(t) {
    if (kbCount(t) <= 0) { window.__kbState = 'error'; return; }
    window.__kbBody = t;
    window.__kbXnm = xnmEl.value;
    window.__kbXqm = xqmEl.value;
    window.__kbState = 'done';
  }).catch(function(){ window.__kbState = 'error'; });
})()
"""

/** 轮询抓取状态：running / done / error / ''。 */
private const val MOBILE_CAPTURE_STATE_JS = "String(window.__kbState || '')"

/** 抓取完成：取回学年学期与 JSON 正文。 */
private const val MOBILE_CAPTURE_RESULT_JS =
    "JSON.stringify({xnm: String(window.__kbXnm || ''), xqm: String(window.__kbXqm || ''), " +
        "body: String(window.__kbBody || '')})"

/**
 * 校历：和课表同一个页面、同一套 Cookie，换个文件名再 POST 一次。
 *
 * 返回的第一段 `rq`（如 `2026-03-02/2026-03-08`）起点就是第 1 周周一，段数就是学期周数。
 * 单学期这条路也必须取：课表接口本身不给日期，以前这里退回「9 月 1 日 / 2 月 1 日」的
 * 占位值，同一个学期从「单学期导入」和「一键同步」进来能差出几周。两条路统一以校历为准，
 * 校历拿不到就把开学日留空（未知），界面不显示「第 X 周」。
 */
private const val CALENDAR_START_JS = """
(function(){
  window.__kbCal = null;
  var body = 'xnm=' + encodeURIComponent(String(window.__kbXnm || '')) +
    '&xqm=' + encodeURIComponent(String(window.__kbXqm || '')) + '&kzlx=ck';
  fetch('xskbcxMobile_cxZc.html', {
    method: 'POST',
    credentials: 'include',
    headers: {'Content-Type': 'application/x-www-form-urlencoded'},
    body: body
  }).then(function(r){ return r.text(); }).then(function(t){
    try {
      var arr = JSON.parse(t);
      if (arr && arr.length) {
        window.__kbCal = {rq: String((arr[0] || {}).rq || ''), weeks: arr.length};
      } else {
        window.__kbCal = {rq: '', weeks: 0};
      }
    } catch (e) { window.__kbCal = null; }
  }).catch(function(){ window.__kbCal = null; });
})()
"""

private const val CALENDAR_STATE_JS = "JSON.stringify(window.__kbCal || null)"

/** 校历最多等 3 秒（10 × 300ms）：等不到就当没拿到，不能把导入卡在这里。 */
private const val CALENDAR_ATTEMPTS = 10
private const val CALENDAR_INTERVAL_MS = 300L

/**
 * 正方移动端适配器：课表数据不在页面 DOM 里，而是页面自己 POST
 * xskbcxMobile_cxXsKb.html（学期课表，数据最全）拿 JSON 后渲染。
 *
 * 页面特征是隐藏域 xnm_hide / xqm_hide（学年学期代码），别的系统没有这两个 id。
 */
object ZfMobileJwAdapter : JwAdapter {

    override val name: String = "正方移动端"

    override fun matches(url: String, html: String): Boolean =
        html.contains("xnm_hide") && html.contains("xqm_hide")

    override fun capture(
        page: WebView,
        pageHtml: String?,
        onResult: (Semester, List<Course>) -> Unit,
        onFail: (String?) -> Unit,
    ) {
        // 课表数据在学期课表 JSON 接口里，pageHtml 用不上；抓不到就明确失败，
        // 周课表数据残缺，退回去抓 DOM 没有意义。
        tryCapture(page, 0, onResult, onFail)
    }

    /**
     * 移动端通路：注入 JS 在页面内重发学期课表请求（与页面同源、自动带 Cookie），
     * 然后轮询 window.__kbState。evaluateJavascript 不会等 Promise，只能这样分步。
     * 整体上限 12 秒（24 次 × 500ms）。
     */
    private fun tryCapture(
        page: WebView,
        attempt: Int,
        onResult: (Semester, List<Course>) -> Unit,
        onFail: (String?) -> Unit,
    ) {
        if (attempt == 0) page.evaluateJavascript(MOBILE_CAPTURE_START_JS, null)
        page.evaluateJavascript(MOBILE_CAPTURE_STATE_JS) { state ->
            val phase = runCatching { JSONTokener(state).nextValue() as? String }
                .getOrNull().orEmpty()
            when {
                phase == "done" ->
                    page.evaluateJavascript(MOBILE_CAPTURE_RESULT_JS) { raw ->
                        deliver(page, raw, onResult, onFail)
                    }
                phase == "error" -> onFail(null)
                attempt >= 24 -> onFail(null)
                else -> page.postDelayed({ tryCapture(page, attempt + 1, onResult, onFail) }, 500)
            }
        }
    }

    /** 移动端 JSON 拿到后的处理：学期与课程都能解析才交付，否则明确失败。 */
    private fun deliver(
        page: WebView,
        raw: String,
        onResult: (Semester, List<Course>) -> Unit,
        onFail: (String?) -> Unit,
    ) {
        val payload = runCatching { JSONTokener(raw).nextValue() as String }.getOrDefault(raw)
        val obj = runCatching { JSONObject(payload) }.getOrNull()
        val xnm = obj?.optString("xnm").orEmpty()
        val xqm = obj?.optString("xqm").orEmpty()
        val body = obj?.optString("body").orEmpty()
        val term = JwParser.mobileSemester(xnm, xqm)
        val courses = if (term != null) JwParser.parseMobileKbList(body, term) else emptyList()
        if (term == null || courses.isEmpty()) {
            // 学期代码认不出 / 接口没返回课程：明确失败，不拿残缺数据凑数。
            Log.w("JWTMP", "mobile parse empty: xnm=$xnm xqm=$xqm bodyLen=${body.length}")
            val context = page.context
            val path = if (isDebuggable(context)) saveDump(context, body) else null
            onFail(
                when {
                    path != null -> "学期课表没解析出课程，接口返回已存到 $path"
                    term == null -> "没识别出学年学期，请重新进入课表页后再试"
                    else -> "学期课表没解析出课程，请重新进入课表页后再试"
                },
            )
            return
        }
        // 调试包留一份接口快照：解析规则要对着真实返回改。
        if (isDebuggable(page.context)) saveDump(page.context, body)
        // 课表拿到了，再取一次校历定开学日：校历才是「第 1 周周一」的唯一来源。
        // 拿不到也照常交付（开学日留空 = 未知），不能因为校历失败就把整次导入废掉。
        page.evaluateJavascript(CALENDAR_START_JS, null)
        pollCalendar(page, term, courses, 0, onResult)
    }

    /** 轮询校历抓取结果；超时按「没拿到」交付，开学日留空。 */
    private fun pollCalendar(
        page: WebView,
        term: Semester,
        courses: List<Course>,
        attempt: Int,
        onResult: (Semester, List<Course>) -> Unit,
    ) {
        page.evaluateJavascript(CALENDAR_STATE_JS) { raw ->
            val payload = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
            val obj = payload?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (obj == null && attempt < CALENDAR_ATTEMPTS) {
                page.postDelayed(
                    { pollCalendar(page, term, courses, attempt + 1, onResult) },
                    CALENDAR_INTERVAL_MS,
                )
                return@evaluateJavascript
            }
            val start = obj?.optString("rq").orEmpty()
                .takeIf { it.length >= 10 }
                ?.let { runCatching { LocalDate.parse(it.substring(0, 10)) }.getOrNull() }
            val weeks = obj?.optInt("weeks") ?: 0
            val semester = if (start != null) {
                term.copy(
                    startDate = start,
                    totalWeeks = weeks.takeIf { it > 0 } ?: term.totalWeeks,
                )
            } else {
                term
            }
            onResult(semester, courses)
        }
    }
}
