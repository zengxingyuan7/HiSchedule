package com.hischedule.app.scraper

import android.webkit.WebView
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.LocalDate

/**
 * 一键同步：在已登录的 WebView 里按 `(xnm, xqm)` 逐学期请求正方「学期课表」接口。
 *
 * 为什么能这样干：[JwAdapterZf] 早就证明了这个接口
 * （`xskbcxMobile_cxXsKb.html?sf_request_type=ajax`）返回整学期的 `kbList` JSON，
 * 而且学期只是两个请求参数。所以「同步全部学期」不需要新接口、不需要加密登录，
 * 只要换参数多请求几次 —— 登录态、同源、Cookie 全都由页面自己带着。
 *
 * 与旧通路（[JwAdapterZf]）的关系：那条要求用户**手动进课表页**，因为 `xnm/xqm`
 * 是从课表页的隐藏域里读的。这里不再读隐藏域，学期由我们自己传，
 * 于是用户在登录后的任意教务页面点一下就能同步，还能顺带把往期学期一起拉下来。
 *
 * 实现约束：`evaluateJavascript` 不会等 Promise，所以一律「启动 → 轮询状态」两步走
 * （和 [JwAdapterZf] 同一套做法），不要在 Kotlin 侧等 async 结果。
 *
 * 2026-12-09 在广海真机上抓到的实况（改逻辑前先读这段）：
 *  - 学校走**深信服 WAF 反代**，页面地址被改写成
 *    `https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn//kbcx/xxx.html`，
 *    也就是说 `location.pathname` 里塞了目标 URL。接口要按 `_path` 拼，
 *    `_path` 是页面自己声明的全局变量（广海的值是
 *    `https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn`），比猜前缀可靠。
 *  - `xnm` 只有 3 / 12 两个学期代码有效（16 = 第 3 学期，返回的 JSON 里
 *    `xsxx` 没有 `XQMMC`，等于「没这个学期」）。
 *  - 空学期**也返回合法 JSON**（`kbList: []`），所以「有课」不能用「请求成功」
 *    来判断，得看课时条数；反过来，返回了合法 `kbList` 就说明地址选对了，
 *    不该再往下试别的候选前缀。
 *  - 校历接口 `xskbcxMobile_cxZc.html`（同样是 POST `xnm`/`xqm`）返回每周的
 *    `rq`（如 `2026-03-02/2026-03-08`），第 1 周那条的起点就是真实开学日。
 *    实测 2025-2026 第 2 学期是 2026-03-02，比原来写死的「2 月 1 日」差了一个月，
 *    不给真日期的话历史学期的周次会整体错位。
 */
object JwTermSync {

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

    // ---------------------------------------------------------------- 公共 JS

    /**
     * 页面内工具：定位接口地址并带 Cookie 请求。
     *
     * 候选顺序按可靠性排：
     *  1. 上一次成功过的地址（`window.__hsUrls` 按文件名缓存）；
     *  2. `window._path` + `/kbcx/` —— 正方页面自己声明的根路径，
     *     反代部署时它已经带着反代前缀，最可靠；
     *  3. 当前目录 + 文件名 —— 用户正好站在课表页时最直接；
     *  4. 反代根目录（`location.pathname` 里被塞进去的 `https://jw.xxx.edu.cn`）；
     *  5. `/jwglxt` + 当前目录、`/kbcx/` —— 普通部署（根目录 / jwglxt）的兜底。
     *
     * 判定「地址对了」的标准是**返回合法 JSON**（课表看 `kbList` 字段、校历看数组），
     * 不看有没有课：空学期同样会返回 `kbList: []`，那不是地址错。
     */
    private const val HS_JS_COMMON = """
var __hsUrls = window.__hsUrls || (window.__hsUrls = {});
var __hsDirs = function(file){
  var path = location.pathname;
  var dir = path.substring(0, path.lastIndexOf('/') + 1);
  var m = path.match(/^\/(https?:\/\/[^\/]+)\/*/);
  var proxy = m ? (location.origin + '/' + m[1]) : '';
  var list = [];
  var push = function(p){ if (p && list.indexOf(p) < 0) list.push(p); };
  push(__hsUrls[file]);
  if (typeof window._path === 'string' && window._path) push(window._path + '/kbcx/' + file);
  push(dir + file);
  if (proxy) { push(proxy + '/kbcx/' + file); push(proxy + '/jwglxt/kbcx/' + file); }
  if (dir.indexOf('/jwglxt/') < 0) push('/jwglxt' + dir + file);
  push('/kbcx/' + file);
  return list;
};
var __hsPost = function(file, body, isOk, done, fail){
  var urls = __hsDirs(file);
  var i = 0;
  var step = function(){
    if (i >= urls.length) { if (fail) fail(); return; }
    var url = urls[i];
    i = i + 1;
    fetch(url, {
      method: 'POST',
      credentials: 'include',
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8',
        'X-Requested-With': 'XMLHttpRequest'
      },
      body: body
    }).then(function(r){ return r.text(); }).then(function(text){
      var data = null;
      try { data = JSON.parse(text); } catch (e) { data = null; }
      if (data === null || !isOk(data)) { step(); return; }
      __hsUrls[file] = url;
      done(data, text);
    }).catch(function(){ step(); });
  };
  step();
};
var __hsBody = function(term){
  return 'xnm=' + encodeURIComponent(term.xnm) + '&xqm=' + encodeURIComponent(term.xqm) + '&kzlx=ck';
};
var __hsIsTermJson = function(data){
  return data && typeof data === 'object' && !(data instanceof Array) && data.kbList !== undefined;
};
var __hsIsWeekJson = function(data){ return data instanceof Array; };
var __hsNames = function(data){
  var seen = {};
  var n = 0;
  var list = data.kbList || [];
  for (var i = 0; i < list.length; i++) {
    var name = list[i] && list[i].kcmc;
    if (name && !seen[name]) { seen[name] = 1; n = n + 1; }
  }
  return n;
};
var __hsFetchTerm = function(term, onOk, onFail){
  __hsPost('xskbcxMobile_cxXsKb.html?sf_request_type=ajax', __hsBody(term), __hsIsTermJson, function(data, text){
    onOk(__hsNames(data), text);
  }, onFail);
};
"""

    // ---------------------------------------------------------------- 扫描

    /** 扫描状态靠轮询读：`{'state','done','total','found'}`。 */
    private const val SCAN_STATE_JS = "JSON.stringify(window.__hsScan || null)"

    private fun scanStartJs(terms: List<JwTerm>): String {
        val json = JSONArray().apply {
            terms.forEach {
                put(JSONObject().put("key", it.key).put("xnm", it.xnm).put("xqm", it.xqm))
            }
        }.toString()
        return """
(function(){
  $HS_JS_COMMON
  var terms = $json;
  var scan = {state: 'running', done: 0, total: terms.length, found: {}};
  window.__hsScan = scan;
  var cache = window.__hsCache || (window.__hsCache = {});
  var one = function(i){
    if (i >= terms.length) { scan.state = 'done'; return; }
    var term = terms[i];
    // 缓存在页面里跨轮次保留：用户点「继续向前查找」时，多扩出来的只有两个学期，
    // 前面几轮的结果直接计数复用，不再打一遍教务。
    var hit = cache[term.key];
    if (hit !== undefined) {
      var n = 0;
      if (hit) { try { n = __hsNames(JSON.parse(hit)); } catch (e) { n = 0; } }
      scan.found[term.key] = n;
      scan.done = i + 1;
      one(i + 1);
      return;
    }
    __hsFetchTerm(term, function(n, text){
      cache[term.key] = text;
      scan.found[term.key] = n;
      scan.done = i + 1;
      one(i + 1);
    }, function(){
      cache[term.key] = '';
      scan.done = i + 1;
      one(i + 1);
    });
  };
  one(0);
})()
"""
    }

    /**
     * 逐学期探测，把**有课**的学期交回来（带课程门数），同时把 JSON 正文缓存在页面里，
     * 用户勾完直接取缓存，不再重复请求。
     *
     * 串行而不是并发：同一个 WebView 里同时打十几个请求，教务容易直接掐会话；
     * 而且串行才能给出「查找到第几个」的进度。
     *
     * @param onProgress 已完成的学期数 / 总数，用来在按钮上显示进度。
     * @param onDone 无论如何都会被调用一次（超时也会），调用方据此决定「没有结果就退回旧通路」。
     */
    fun scan(
        page: WebView,
        terms: List<JwTerm>,
        onProgress: (done: Int, total: Int) -> Unit,
        onDone: (List<Found>) -> Unit,
    ) {
        if (terms.isEmpty()) {
            onDone(emptyList())
            return
        }
        page.evaluateJavascript(scanStartJs(terms), null)
        pollScan(page, terms, 0, -1, onProgress, onDone)
    }

    /**
     * 轮询扫描状态。上限按「每学期最多 8 秒」算，超时就交回已经找到的部分，
     * 而不是一直转圈。
     */
    private fun pollScan(
        page: WebView,
        terms: List<JwTerm>,
        attempt: Int,
        lastDone: Int,
        onProgress: (Int, Int) -> Unit,
        onDone: (List<Found>) -> Unit,
    ) {
        val maxAttempts = terms.size * 16
        page.evaluateJavascript(SCAN_STATE_JS) { raw ->
            val obj = readObject(raw)
            val phase = obj?.optString("state").orEmpty()
            val done = obj?.optInt("done") ?: 0
            if (phase == "done" || attempt >= maxAttempts) {
                onDone(collectFound(obj, terms))
                return@evaluateJavascript
            }
            // 只在进度真的变了的时候回调，避免每 500ms 重画一次状态。
            if (done != lastDone) onProgress(done, terms.size)
            page.postDelayed(
                { pollScan(page, terms, attempt + 1, done, onProgress, onDone) },
                500,
            )
        }
    }

    private fun collectFound(obj: JSONObject?, terms: List<JwTerm>): List<Found> {
        val found = obj?.optJSONObject("found") ?: return emptyList()
        return terms.mapNotNull { term ->
            val count = found.optInt(term.key, 0)
            if (count > 0) Found(term, count) else null
        }
    }

    // ---------------------------------------------------------------- 取单个学期

    private const val ONE_STATE_JS = "JSON.stringify(window.__hsOne || null)"

    /**
     * 取一个学期：先要课表，再要校历（拿真实开学日与学期周数）。
     *
     * 校历失败不影响导入 —— 开学日留空（未知）而已，界面不显示「第 X 周」，
     * 总比整批失败强。
     */
    private fun takeJs(term: JwTerm): String = """
(function(){
  $HS_JS_COMMON
  var term = {key: ${JSONObject.quote(term.key)}, xnm: ${JSONObject.quote(term.xnm)}, xqm: ${JSONObject.quote(term.xqm)}};
  var cache = window.__hsCache || (window.__hsCache = {});
  window.__hsOne = {state: 'running', body: '', cal: '', weeks: 0};
  var withBody = function(text){
    window.__hsOne.body = text;
    __hsPost('xskbcxMobile_cxZc.html', __hsBody(term), __hsIsWeekJson, function(arr){
      var one = window.__hsOne;
      if (arr.length) {
        var first = arr[0] || {};
        var rq = String(first.rq || '').split('/')[0];
        if (rq) one.cal = rq;
        one.weeks = arr.length;
      }
      one.state = 'done';
    }, function(){
      window.__hsOne.state = 'done';
    });
  };
  var hit = cache[term.key];
  if (hit) { withBody(hit); return; }
  __hsFetchTerm(term, function(n, text){
    cache[term.key] = text;
    withBody(text);
  }, function(){
    window.__hsOne = {state: 'error', body: '', cal: '', weeks: 0};
  });
})()
"""

    /**
     * 取一个学期的课程。优先用 [scan] 留下的缓存，没有才真的再发一次请求。
     *
     * 解析直接复用 [JwParser.mobileSemester] + [JwParser.parseMobileKbList]：
     * 字段映射（kcmc / xqj / jc / zcd / xm / cdmc）在那边已经跑通过，不用重写。
     */
    fun take(
        page: WebView,
        term: JwTerm,
        onResult: (Bundle) -> Unit,
        onFail: (String?) -> Unit,
    ) {
        page.evaluateJavascript(takeJs(term), null)
        pollTake(page, term, 0, onResult, onFail)
    }

    private fun pollTake(
        page: WebView,
        term: JwTerm,
        attempt: Int,
        onResult: (Bundle) -> Unit,
        onFail: (String?) -> Unit,
    ) {
        page.evaluateJavascript(ONE_STATE_JS) { raw ->
            val obj = readObject(raw)
            when (obj?.optString("state").orEmpty()) {
                "done" -> deliver(obj, term, onResult, onFail)
                "error" -> onFail("这个学期的课表没取到，可能是教务限流，稍后再试")
                else ->
                    if (attempt >= 24) {
                        onFail("还是没取到课表，稍后再试")
                    } else {
                        page.postDelayed(
                            { pollTake(page, term, attempt + 1, onResult, onFail) },
                            500,
                        )
                    }
            }
        }
    }

    private fun deliver(
        one: JSONObject?,
        term: JwTerm,
        onResult: (Bundle) -> Unit,
        onFail: (String?) -> Unit,
    ) {
        val base = term.toSemester()
        if (base == null) {
            onFail("认不出 ${term.label} 是第几学期")
            return
        }
        val body = one?.optString("body").orEmpty()
        val warnings = mutableListOf<String>()
        val courses = JwParser.parseMobileKbList(body, base, warnings)
        if (courses.isEmpty()) {
            onFail(warnings.firstOrNull() ?: "${term.label} 没解析出课程")
            return
        }
        // 校历给的是第 1 周的周一，直接拿来当开学日；顺带把学期真实周数（19/20 周）一起收下，
        // 比按课程排到的最晚周去推要准。
        val weekOne = parseDate(one?.optString("cal").orEmpty())
        val weeks = one?.optInt("weeks", 0) ?: 0
        val semester = if (weekOne != null) {
            base.copy(
                startDate = weekOne,
                totalWeeks = weeks.takeIf { it > 0 } ?: base.totalWeeks,
            )
        } else {
            base
        }
        onResult(Bundle(semester = semester, courses = courses, weekOne = weekOne, warnings = warnings))
    }

    /** `2024-09-02` → LocalDate；空串或格式不对返回 null。 */
    private fun parseDate(raw: String): LocalDate? {
        val text = raw.trim()
        if (text.length < 10) return null
        return runCatching { LocalDate.parse(text.substring(0, 10)) }.getOrNull()
    }

    /** `evaluateJavascript` 的回调给的是 JSON 编码过的值，先解一层再当对象读。 */
    private fun readObject(raw: String): JSONObject? {
        val payload = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
            ?: return null
        return runCatching { JSONObject(payload) }.getOrNull()
    }
}
