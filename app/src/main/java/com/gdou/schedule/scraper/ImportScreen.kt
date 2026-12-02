package com.gdou.schedule.scraper

import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.gdou.schedule.ui.ScheduleViewModel
import com.gdou.schedule.ui.theme.Divider
import com.gdou.schedule.ui.theme.InteractionInk
import com.gdou.schedule.ui.theme.TextPrimary
import com.gdou.schedule.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.json.JSONTokener

/**
 * 导入页初始地址：WebVPN 的统一登录入口。
 * 打开导入页先停在这里让用户自己登录；登录成功后不再自动跳课表，
 * 用户自己在教务里进到课表页，再点底部「识别导课」。
 */
private const val JW_LOGIN_URL = "https://webvpn.gdou.edu.cn/login"

/** 读取登录页当前输入框的内容。 */
private const val JS_READ_CREDENTIALS = """
(function(){
  var u = document.querySelector('#username') ||
          document.querySelector('input[name=username]') ||
          document.querySelector('input[name=userName]') ||
          document.querySelector('input[type=text]');
  var p = document.querySelector('#password') ||
          document.querySelector('input[name=password]') ||
          document.querySelector('input[type=password]');
  return JSON.stringify({u: u ? u.value : '', p: p ? p.value : ''});
})()
"""

/** 把记住的账号密码填进登录页（输入框已有内容时不覆盖）。 */
private fun fillCredentialsJs(user: String, password: String): String = """
(function(){
  var u = ${JSONObject.quote(user)};
  var p = ${JSONObject.quote(password)};
  function set(el, v){
    if (!el || !v || el.value) return false;
    var d = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
    if (d && d.set) d.set.call(el, v); else el.value = v;
    el.dispatchEvent(new Event('input', {bubbles: true}));
    el.dispatchEvent(new Event('change', {bubbles: true}));
    return true;
  }
  var user = document.querySelector('#username') ||
             document.querySelector('input[name=username]') ||
             document.querySelector('input[name=userName]') ||
             document.querySelector('input[type=text]');
  var pass = document.querySelector('#password') ||
             document.querySelector('input[name=password]') ||
             document.querySelector('input[type=password]');
  var n = 0;
  if (set(user, u)) n++;
  if (set(pass, p)) n++;
  return n;
})()
"""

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

/**
 * 学期课表数据探测：在页面内按识别用的同一方式请求学期课表接口（body 仅 xnm&xqm），
 * 拿到 kbList 才置位。提示条以此为准——学期课表数据拿得到，识别就一定能走通。
 * evaluateJavascript 不等 Promise，所以先注入探测、再由 Kotlin 轮询状态。
 */
private const val MOBILE_SEM_PROBE_JS = """
(function(){
  window.__kbSemReady = '';
  var xnmEl = document.getElementById('xnm_hide');
  var xqmEl = document.getElementById('xqm_hide');
  if (!xnmEl || !xqmEl || !xnmEl.value || !xqmEl.value) { window.__kbSemReady = '0'; return; }
  fetch('xskbcxMobile_cxXsKb.html?sf_request_type=ajax', {
    method: 'POST',
    credentials: 'include',
    headers: {'Content-Type': 'application/x-www-form-urlencoded'},
    body: 'xnm=' + encodeURIComponent(xnmEl.value) + '&xqm=' + encodeURIComponent(xqmEl.value)
  }).then(function(r){ return r.text(); }).then(function(t) {
    try { window.__kbSemReady = JSON.parse(t).kbList.length > 0 ? '1' : '0'; }
    catch (e) { window.__kbSemReady = '0'; }
  }).catch(function(){ window.__kbSemReady = '0'; });
})()
"""

/** 学期课表探测状态：'1' 数据可获取 / '0' 拿不到 / '' 请求还在路上。 */
private const val MOBILE_SEM_STATE_JS = "String(window.__kbSemReady || '')"

/** 抓取完成：取回学年学期与 JSON 正文。 */
private const val MOBILE_CAPTURE_RESULT_JS =
    "JSON.stringify({xnm: String(window.__kbXnm || ''), xqm: String(window.__kbXqm || ''), " +
        "body: String(window.__kbBody || '')})"

/**
 * WebVPN 裸路径问题的修复用 JS：页面在 /https/<hash>/... 包裹路径下时，
 * 页面 JS 用 contextPath/serverPrefix（如 /authserver、http://authserver...）拼出的
 * 请求和跳转都会落到网关裸路径上，校外被网关 302 踢回登录。这里把
 * contextPath/serverPrefix 指回包裹地址，并拦下 jQuery.ajax / XMLHttpRequest，
 * 把裸路径改写成包裹路径（POST 带请求体也一起修好）。
 */
private const val WEBVPN_AJAX_PATCH_JS = """
(function(){
  var m = location.pathname.match(/^\/(https?)\/([0-9a-f]{16,})/);
  if (!m) return;
  var base = location.origin + '/' + m[1] + '/' + m[2];
  function fix(u){
    if (typeof u !== 'string') return u;
    if (u.charAt(0) === '/' && u.indexOf('/https') !== 0) return base + u;
    return u.replace(/^https?:\/\/authserver\.gdou\.edu\.cn/, base);
  }
  if (window.jQuery && !window.__ajaxPatched) {
    window.__ajaxPatched = true;
    var orig = jQuery.ajax;
    jQuery.ajax = function(url, settings){
      if (typeof url === 'string') return orig(fix(url), settings);
      if (url && typeof url === 'object' && url.url) url.url = fix(url.url);
      return orig(url, settings);
    };
  }
  if (!window.__xhrPatched) {
    window.__xhrPatched = true;
    var op = XMLHttpRequest.prototype.open;
    XMLHttpRequest.prototype.open = function(){
      if (typeof arguments[1] === 'string') arguments[1] = fix(arguments[1]);
      return op.apply(this, arguments);
    };
  }
  if (window.contextPath) window.contextPath = base + '/authserver';
  if (window.serverPrefix) window.serverPrefix = base + '/authserver';
  // 这套 WebView 里 100vh 会被解析成 0（Chromium 渲染 bug，innerHeight 却正常），
  // 统一认证的多因子认证页整页高度靠 calc(-44px + 100vh) 撑，结果整页塌缩空白。
  // 用 innerHeight 换算成像素值打补丁。
  var box = document.querySelector('.mobile-page-center-box');
  if (box) {
    var vh = Math.max(window.innerHeight - 44, 300);
    var s = document.createElement('style');
    s.textContent = '.mobile-page-center-box{height:' + vh + 'px !important}' +
      '.mobile-page-content-box{max-height:' + vh + 'px !important}';
    document.head.appendChild(s);
  }
  // 部分教务页面（如移动端课表）的 html/body 高度被解析成 0，配 overflow:hidden
  // 直接裁掉全部内容。只在真的塌缩时才用 innerHeight 显式撑起来，别动正常页面。
  var de = document.documentElement;
  var bd = document.body;
  if (de && bd && de.getBoundingClientRect().height < 5 &&
      bd.getBoundingClientRect().height < 5) {
    var full = Math.max(window.innerHeight, 300) + 'px';
    de.style.setProperty('height', full, 'important');
    bd.style.setProperty('height', full, 'important');
  }
})()
"""

/** WebVPN 包裹路径的特征：/http(s)/<60 位左右的 hex>/<应用路径>。 */
private val WEBVPN_WRAPPED_RE = Regex("/(https?)/([0-9a-f]{16,})(/[^?&#]+)?")

/**
 * 把 WebVPN 域名下的裸路径 URL 重写成包裹地址。
 * 例：https://webvpn.gdou.edu.cn/authserver/a.css（网关 302 踢回登录，校外加载不到）
 *  → https://webvpn.gdou.edu.cn/https/<hash>/authserver/a.css（200 正常）。
 * hash 和应用前缀都取自引用页（Referer 或当前页面 URL），前缀对不上（网关自己的
 * /login、/portal 之类）就不动，避免误改坏网关页面。
 */
internal fun fixWebvpnBarePath(refUrl: String, targetUrl: String): String? {
    val ref = WEBVPN_WRAPPED_RE.find(refUrl) ?: return null
    val target = android.net.Uri.parse(targetUrl)
    if (target.host != "webvpn.gdou.edu.cn") return null
    val path = target.path.orEmpty()
    if (path.startsWith("/https/") || path.startsWith("/http/")) return null
    val innerPrefix = "/" + ref.groupValues[3].orEmpty().trimStart('/').substringBefore('/')
    if (innerPrefix == "/" || !path.startsWith(innerPrefix)) return null
    val query = target.encodedQuery
    return "https://webvpn.gdou.edu.cn/${ref.groupValues[1]}/${ref.groupValues[2]}$path" +
        (query?.let { "?$it" } ?: "")
}

/** 无 Content-Type 时的兜底 MIME 推断（按扩展名）。 */
private fun guessWebvpnMime(url: String): String = when {
    url.endsWith(".css") -> "text/css"
    url.endsWith(".js") -> "application/javascript"
    url.endsWith(".json") -> "application/json"
    url.endsWith(".png") -> "image/png"
    url.endsWith(".jpg") || url.endsWith(".jpeg") -> "image/jpeg"
    url.endsWith(".gif") -> "image/gif"
    url.endsWith(".svg") -> "image/svg+xml"
    url.endsWith(".woff") -> "font/woff"
    url.endsWith(".woff2") -> "font/woff2"
    else -> "text/html"
}

/** 还在统一认证 / 登录页。 */
private fun looksLikeLoginPage(url: String): Boolean {
    val u = url.lowercase()
    return u.contains("authserver") || u.contains("login")
}

/**
 * 教务页面里的非 http 链接（weixin://、wxwork://、tel:、mailto: 等）WebView 自己打不开，
 * 交给系统处理；否则点「前往验证 / 联系管理员」会毫无反应。
 */
private fun openExternal(context: android.content.Context, url: String): Boolean {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    val scheme = uri.scheme.orEmpty().lowercase()
    if (scheme.isEmpty() || scheme == "http" || scheme == "https" ||
        scheme == "about" || scheme == "javascript" || scheme == "data"
    ) {
        return false
    }
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure {
        Toast.makeText(context, "没有能打开该链接的应用", Toast.LENGTH_SHORT).show()
    }
    return true // 已消费，避免 WebView 报 ERR_UNKNOWN_URL_SCHEME
}

/** 调试包（可直接 installed 的 debug 构建）才写快照，正式包不留垃圾文件。 */
private fun isDebuggable(context: android.content.Context): Boolean =
    (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

/**
 * 把抓到的页面存成快照，便于对照教务真实结构修正解析规则。
 * 路径：内部存储 files/dump/jw_时间戳.html。
 *
 * 只在调试包里写（见调用处），并且只留最近 5 份：一次课表快照有 170KB 上下，
 * 每次导入都留一份会把手机存储堆满。
 * 用内部存储而不是 Android/data：卸载时随应用数据一起删干净，绝不留快照在机器上。
 */
private fun saveDump(context: android.content.Context, html: String): String? = runCatching {
    val dir = java.io.File(context.filesDir, "dump").apply { mkdirs() }
    val file = java.io.File(dir, "jw_${System.currentTimeMillis()}.html")
    file.writeText(html)
    dir.listFiles()
        ?.filter { it.isFile && it.name.startsWith("jw_") }
        ?.sortedByDescending { it.name }
        ?.drop(5)
        ?.forEach { runCatching { it.delete() } }
    file.absolutePath
}.getOrNull()

/** 解析 JS 返回的 {"u":..,"p":..}。 */
private fun readCredentials(raw: String): Pair<String, String>? = runCatching {
    val json = JSONTokener(raw).nextValue() as String
    val obj = JSONTokener(json).nextValue() as JSONObject
    obj.optString("u") to obj.optString("p")
}.getOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onImported: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var parsing by remember { mutableStateOf(false) }
    // WebView 内部还能不能后退：教务系统里点错链接时，要让用户回得去。
    var webCanGoBack by remember { mutableStateOf(false) }
    // 当前页面是否可识别（已在课表页且页面数据已到位）：顶部据此显示「可识别」提示。
    var pageRecognizable by remember { mutableStateOf(false) }
    // 数据探测轮询的代次：页面一有新加载就 +1，旧轮询自动作废，防止旧页面误亮提示。
    var readyCheckGen by remember { mutableStateOf(0) }
    // 收藏的网址：底部「收藏」按钮增删，地址栏获得焦点时列在它下面，点一下直接打开。
    var favorites by remember { mutableStateOf(JwFavoriteStore.list(context)) }
    // 登录页里读到的最后一次输入；登录成功后才落盘，避免存到半截密码。
    var pendingUser by remember { mutableStateOf("") }
    var pendingPass by remember { mutableStateOf("") }
    // 教务对「新设备 / 不可信客户端」会强制二次认证，提示过一次就不再重复弹。
    var mfaHinted by remember { mutableStateOf(false) }
    // 自动登录只试一次：密码错了不能让它在登录页上反复重试，把账号锁了。
    var autoLoginTried by remember { mutableStateOf(false) }
    // 顶部地址栏：默认显示登录入口，随网页跳转同步；用户正在编辑（有焦点）时不去覆盖他的输入。
    var addressText by remember { mutableStateOf(JW_LOGIN_URL) }
    var addressFocused by remember { mutableStateOf(false) }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    /**
     * 清除数据：Cookie、登录态、记住的账号密码，连同 WebView 的缓存 / localStorage / 表单 / 历史，
     * 相当于把这一页恢复成第一次打开的样子。
     *
     * 收藏的网址不动——那是用户自己挑的入口，不是登录数据，清了还得重新输一遍。
     */
    fun clearData() {
        runCatching {
            WebStorage.getInstance().deleteAllData()
            webView?.apply {
                clearCache(true)
                clearFormData()
                clearHistory()
                clearSslPreferences()
            }
        }
        JwSessionStore.clear(context)
        JwCredentialStore.clear(context)
        pendingUser = ""
        pendingPass = ""
        readyCheckGen++
        pageRecognizable = false
        addressText = JW_LOGIN_URL
        toast("已清除登录数据，收藏保留")
        // Cookie 是异步删的：等回调里再跳登录页，否则可能带着旧 Cookie 请求，清完还是登录态。
        val cookies = CookieManager.getInstance()
        cookies.removeAllCookies {
            cookies.flush()
            webView?.loadUrl(JW_LOGIN_URL)
        }
    }

    /** 学期课表抓取失败：明确告知，不做任何降级抓取。 */
    fun mobileCaptureFailed() {
        parsing = false
        toast("没识别到课表")
    }

    /**
     * 学期课表数据探测：注入探测请求后轮询结果，拿到 kbList 才亮「可识别」提示条。
     * '0'（接口明确返回空/结构不对）直接收手——这页抓不到就是抓不到；
     * ''（请求还在路上）继续等，上限约 14 秒（20 次 × 700ms）。
     * 期间页面一旦有新加载（gen 变了）自动作废。
     */
    fun pollScheduleReady(page: WebView, gen: Int, attempt: Int) {
        if (gen != readyCheckGen) return
        if (attempt == 0) page.evaluateJavascript(MOBILE_SEM_PROBE_JS, null)
        page.evaluateJavascript(MOBILE_SEM_STATE_JS) { r ->
            if (gen != readyCheckGen) return@evaluateJavascript
            val state = runCatching { JSONTokener(r).nextValue() as? String }.getOrNull().orEmpty()
            when (state) {
                "1" -> pageRecognizable = true
                "0" -> { /* 这页拿不到学期课表：提示条保持收起 */ }
                else -> if (attempt < 20) {
                    page.postDelayed({ pollScheduleReady(page, gen, attempt + 1) }, 700)
                }
            }
        }
    }

    /** 移动端 JSON 拿到后的处理：学期与课程都能解析才走导入，否则明确失败。 */
    fun onMobileResult(page: WebView, raw: String) {
        val payload = runCatching { JSONTokener(raw).nextValue() as String }.getOrDefault(raw)
        val obj = runCatching { JSONObject(payload) }.getOrNull()
        val xnm = obj?.optString("xnm").orEmpty()
        val xqm = obj?.optString("xqm").orEmpty()
        val body = obj?.optString("body").orEmpty()
        val term = JwParser.mobileSemester(xnm, xqm)
        val courses = if (term != null) JwParser.parseMobileKbList(body, term) else emptyList()
        if (term == null || courses.isEmpty()) {
            // 学期代码认不出 / 接口没返回课程：明确失败，不拿残缺数据凑数。
            parsing = false
            val info = "bodyLen=${body.length}"
            android.util.Log.w("JWTMP", "mobile parse empty: xnm=$xnm xqm=$xqm $info")
            val path = if (isDebuggable(context)) saveDump(context, body) else null
            toast(
                if (path != null) "学期课表没解析出课程，接口返回已存到 $path"
                else "学期课表没解析出课程，请重新进入课表页后再试"
            )
            return
        }
        // 调试包留一份接口快照：解析规则要对着真实返回改。
        if (isDebuggable(context)) saveDump(context, body)
        vm.importFromJw(term, courses) { ok ->
            parsing = false
            if (ok) onImported()
        }
    }

    /**
     * 移动端通路：注入 JS 在页面内重发学期课表请求（与页面同源、自动带 Cookie），
     * 然后轮询 window.__kbState。evaluateJavascript 不会等 Promise，只能这样分步。
     * 整体上限 12 秒（24 次 × 500ms）。学期课表接口抓不到就直接失败：
     * 周课表数据残缺，退回去抓没有意义。
     */
    fun tryMobileCapture(page: WebView, attempt: Int) {
        if (attempt == 0) page.evaluateJavascript(MOBILE_CAPTURE_START_JS, null)
        page.evaluateJavascript(MOBILE_CAPTURE_STATE_JS) { state ->
            val phase = runCatching { JSONTokener(state).nextValue() as? String }
                .getOrNull().orEmpty()
            when {
                phase == "done" ->
                    page.evaluateJavascript(MOBILE_CAPTURE_RESULT_JS) { raw ->
                        onMobileResult(page, raw)
                    }
                phase == "error" -> mobileCaptureFailed()
                attempt >= 24 -> mobileCaptureFailed()
                else -> page.postDelayed({ tryMobileCapture(page, attempt + 1) }, 500)
            }
        }
    }

    /** 识别后直接覆盖对应学期并返回周课表，不再经过识别结果校对页。 */
    fun recognize() {
        if (parsing) return
        val page = webView
        if (page == null) {
            toast("网页还没加载好，稍等一下再试")
            return
        }
        // 不区分「没登录」还是「停在别的页」：识别只有一个失败口径，免得把登录状态误判成结论甩给用户。
        if (looksLikeLoginPage(page.url.orEmpty())) {
            toast("没识别到课表")
            return
        }
        parsing = true
        // 课表数据在学期课表 JSON 接口里，抓不到就明确失败（周课表数据残缺，不做降级）。
        tryMobileCapture(page, 0)
    }

    /**
     * 掉线回到登录页时，用记住的账号密码自动填表提交。
     * 页面上有验证码/滑块时不自动提交：自动提交只会白送一次失败记录，失败次数越多风控越紧，
     * 让用户填好的人画验证码自己点登录。
     */
    fun autoLoginIfPossible(wv: WebView) {
        if (autoLoginTried) return
        val user = JwCredentialStore.user(context)
        val pass = JwCredentialStore.password(context)
        if (user.isBlank() || pass.isBlank()) return
        autoLoginTried = true
        // 先填值并派发 input/change（fillCredentialsJs 已内置），让登录页自己的校验状态也跟上，
        // 再点提交。登录成功后由用户自己进课表页再点识别，这里不自动跳转。
        val js = """
        (function(){
          ${fillCredentialsJs(user, pass)}
          var cap = document.querySelector(
            '#captchaResponse, input[name=captchaResponse], input[name^=captcha], ' +
            '[id*="captcha"], [class*="captcha"], iframe[src*="captcha"], .geetest, #slider'
          );
          if (cap && cap.offsetParent !== null) return 'captcha';
          var btn = document.querySelector('#idcheckloginbtn') ||
                    document.querySelector('#login_submit') ||
                    document.querySelector('button[type=submit]') ||
                    document.querySelector('input[type=submit]') ||
                    document.querySelector('.login-btn') ||
                    document.querySelector('#submit');
          if (btn) {
            // 稍等一下再提交：页面加载完毫秒级提交是典型机器人特征，会被风控盯上。
            setTimeout(function(){ btn.click(); }, 800);
            return 'clicked';
          }
          var form = document.forms && document.forms[0];
          if (form) { form.submit(); return 'submitted'; }
          return 'none';
        })()
        """
        wv.evaluateJavascript(js) { raw ->
            val r = runCatching { JSONTokener(raw).nextValue() as? String }
                .getOrNull().orEmpty()
            if (r == "captcha") {
                toast("登录页有安全验证，账号密码已帮你填好，请完成验证后自己点登录")
            }
        }
    }


    fun reloadPage() {
        val wv = webView
        if (wv == null) {
            toast("网页还没加载好")
            return
        }
        wv.reload()
    }

    /** 地址栏里输入的网址：没写协议就按 https 补全，再交给当前 WebView 打开。 */
    fun loadFromAddress() {
        val raw = addressText.trim()
        if (raw.isEmpty()) {
            toast("先输入要打开的网址")
            return
        }
        val url = when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            else -> "https://$raw"
        }
        addressText = url
        val page = webView
        if (page == null) {
            toast("网页还没准备好，稍等一下")
            return
        }
        page.loadUrl(url)
    }

    /** 网页后退；没有历史时给个提示，退出导入请用左上角返回。 */
    fun goBackInPage() {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else toast("已经是第一页了")
    }

    /** 收藏 / 取消收藏当前网页地址；只认 http(s) 页面，空白页收藏了也没用。 */
    fun toggleFavorite() {
        val url = webView?.url.orEmpty()
        if (!url.startsWith("http")) {
            toast("网页还没加载好，稍后再收藏")
            return
        }
        // 满了就不硬塞：顶掉哪条都不一定合用户心意，让用户自己取消一个。
        if (!JwFavoriteStore.isFavorite(context, url) &&
            JwFavoriteStore.list(context).size >= JwFavoriteStore.MAX
        ) {
            toast("最多收藏 ${JwFavoriteStore.MAX} 条，先取消一个再收藏")
            return
        }
        val added = JwFavoriteStore.toggle(context, url)
        favorites = JwFavoriteStore.list(context)
        toast(if (added) "已收藏，点地址栏就能直接打开" else "已取消收藏")
    }

    /** 从收藏列表打开某个地址：和手输网址走同一条路径，同样收起键盘。 */
    fun openFavorite(url: String) {
        // 真正清掉输入框焦点：只把 addressFocused 置 false 的话，输入框仍是「编辑中」，
        // 描边一直发黑、键盘也不收。
        focusManager.clearFocus()
        addressText = url
        webView?.loadUrl(url)
    }

    // 系统返回键/返回手势：只在网页历史里后退一级，绝不退出导入页（退出请用左上角返回箭头）；
    // 没有历史时原地不动，弹和底部工具栏一样的提示。
    BackHandler(enabled = true) { goBackInPage() }

    // 登录页停留时持续读取输入框，登录成功那一刻再落盘。
    LaunchedEffect(Unit) {
        while (true) {
            delay(900)
            val wv = webView ?: continue
            if (!looksLikeLoginPage(wv.url.orEmpty())) continue
            wv.evaluateJavascript(JS_READ_CREDENTIALS) { raw ->
                readCredentials(raw)?.let { (user, pass) ->
                    if (user.isNotBlank()) pendingUser = user
                    if (pass.isNotBlank()) pendingPass = pass
                }
            }
        }
    }

    // 离开页面：把 Cookie 落盘，下次进来还在登录态（要清掉用底部「清除数据」）。
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                JwSessionStore.save(context, CookieManager.getInstance())
                CookieManager.getInstance().flush()
                webView?.clearHistory()
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 不再单独占一行标题：返回箭头和地址栏并排，省下的高度全给网页。
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 标题被去掉后返回入口不能跟着消失：系统返回键在网页里是「后退一级」。
                    Box(
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(44.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = InteractionInk,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    // 地址栏：教务站的入口各校区/各年级不一样，允许直接输入或粘贴网址打开。
                    ImportAddressBar(
                        value = addressText,
                        onValueChange = { addressText = it },
                        onGo = { loadFromAddress() },
                        onFocus = { addressFocused = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                // 已在课表页（未停在登录页）时提示可识别，让用户知道现在点「识别导课」就能导入。
                if (pageRecognizable) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "当前页面可识别 · 点底部「识别导课」即可导入学期课表",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            ImportBottomBar(
                parsing = parsing,
                // 收藏钮的实心/空心状态跟着地址栏走（地址栏与网页 URL 双向同步）。
                favorited = addressText.startsWith("http") && favorites.any {
                    it.substringBefore('#').trimEnd('/') ==
                        addressText.substringBefore('#').trimEnd('/')
                },
                canGoBack = webCanGoBack,
                onBack = { goBackInPage() },
                onReload = { reloadPage() },
                onRecognize = { recognize() },
                onToggleFavorite = { toggleFavorite() },
                onClearData = { clearData() },
            )
        },
    ) { innerPadding ->
        // 网页直接铺满顶栏与底栏两条分割线之间的区域，不再套圆角描边卡片留白；
        // 识别成功后直接导入并离开本页，不再叠任何校验页。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding(),
                ),
        ) {
            AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewClient = object : WebViewClient() {
                                    // 每次新的主框架加载先清掉上一次的错误：重试成功就自动收掉提示。
                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: android.graphics.Bitmap?
                                    ) {
                                        // 新页面开始加载：收起提示条，作废旧的数据探测轮询。
                                        readyCheckGen++
                                        pageRecognizable = false
                                    }

                                    override fun doUpdateVisitedHistory(
                                        view: WebView?,
                                        url: String?,
                                        isReload: Boolean
                                    ) {
                                        webCanGoBack = view?.canGoBack() == true
                                        val target = url.orEmpty()
                                        // 地址栏跟着网页走；用户正在输入时不动他的光标和内容。
                                        if (!addressFocused && target.startsWith("http")) {
                                            addressText = target
                                        }
                                        // 回到登录页就收起提示条；其它页面（含用户手动进的课表页）
                                        // 是否点亮完全由 pollScheduleReady 的接口数据决定，不按 URL 猜。
                                        if (looksLikeLoginPage(target)) {
                                            pageRecognizable = false
                                        }
                                        // 登录成功后，把刚才读到的账号密码落盘
                                        if (pendingPass.isNotBlank() &&
                                            !looksLikeLoginPage(target)
                                        ) {
                                            JwCredentialStore.save(ctx, pendingUser, pendingPass)
                                            pendingUser = ""
                                            pendingPass = ""
                                        }
                                    }

                                    // WebVPN 裸路径的 CSS/JS 会被网关 302 踢回登录（校外加载不到，
                                    // 多因子认证页因此整页空白）。这里把 GET 资源重写到包裹地址取回。
                                    // POST 带请求体没法从这里转发（拿不到 body），交给注入的 JS 补丁。
                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): android.webkit.WebResourceResponse? {
                                        val req = request ?: return null
                                        if (req.method != "GET") return null
                                        // 只能用请求自带的 Referer 推断 hash：这个回调在后台线程跑，
                                        // 调 WebView.getUrl() 之类的主线程方法会直接崩溃。
                                        val ref = req.requestHeaders["Referer"] ?: return null
                                        val fixed = fixWebvpnBarePath(ref, req.url.toString())
                                            ?: return null
                                        return try {
                                            val conn = java.net.URL(fixed).openConnection()
                                                as java.net.HttpURLConnection
                                            conn.connectTimeout = 10_000
                                            conn.readTimeout = 15_000
                                            CookieManager.getInstance().getCookie(fixed)?.let {
                                                conn.setRequestProperty("Cookie", it)
                                            }
                                            val code = conn.responseCode
                                            if (code !in 200..299) {
                                                conn.disconnect()
                                                return null
                                            }
                                            val mime = conn.contentType.orEmpty()
                                                .ifBlank { guessWebvpnMime(fixed) }
                                            val charset = mime.substringAfter("charset=", "")
                                                .trim().takeIf { it.isNotEmpty() }
                                            android.webkit.WebResourceResponse(
                                                mime.substringBefore(";").trim(),
                                                charset,
                                                conn.inputStream,
                                            )
                                        } catch (e: Exception) {
                                            null
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        // 地址栏补一次同步：有些重定向只回调 onPageFinished 不更新历史。
                                        if (!addressFocused && url.orEmpty().startsWith("http")) {
                                            addressText = url.orEmpty()
                                        }
                                        // 修 WebVPN 裸路径：页面 JS 拼的请求/跳转地址改回包裹路径。
                                        // 必须在事件触发前（页面加载完）打上，验证码发送/提交才走得通。
                                        view?.evaluateJavascript(WEBVPN_AJAX_PATCH_JS, null)
                                        // 每加载完一页就把 Cookie 落盘，掉线重进还能免登录。
                                        runCatching {
                                            JwSessionStore.save(ctx, CookieManager.getInstance())
                                            CookieManager.getInstance().flush()
                                        }
                                        val target = url.orEmpty()
                                        // 二次认证页正文基本是空的（要企业微信动态码），
                                        // 不给提示的话用户只会看到一片空白，以为卡死。
                                        if (!mfaHinted && target.contains("reAuth", true)) {
                                            mfaHinted = true
                                            toast("教务要求二次认证：请按页面提示用企业微信动态码完成")
                                        }
                                        // 掉回登录页：有记住的账号密码就自动登录，没有才让用户手输。
                                        // 登录成功后落在门户/其它页不再自动跳课表——由用户自己导航。
                                        if (looksLikeLoginPage(target)) {
                                            autoLoginIfPossible(view ?: return)
                                        }
                                        // 探测页面数据是否到位：不看 URL 长什么样（各人的课表地址不同），
                                        // 只要页面能吐出学期课表 kbList 就亮提示条——即「用户手动进了课表页
                                        // 且确实有课表数据传来」。非课表页探测拿不到数据，提示条保持收起。
                                        if (!looksLikeLoginPage(target)) {
                                            pollScheduleReady(view ?: return, readyCheckGen, 0)
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val target = request?.url?.toString().orEmpty()
                                        // 页面 JS 用 contextPath 拼的裸路径跳转（如多因子认证提交后
                                        // 的 /authserver/login）补上包裹前缀，否则网关 302 踢回登录。
                                        view?.url?.orEmpty()?.let { ref ->
                                            fixWebvpnBarePath(ref, target)?.let {
                                                view.loadUrl(it)
                                                return true
                                            }
                                        }
                                        return openExternal(ctx, target)
                                    }
                                }
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.allowFileAccess = false
                                // WebView 默认 UA 带「; wv」标记，CAS/WebVPN 的风控把它当内嵌客户端，
                                // 登录时容易被弹验证码；抹掉 wv 标记，和普通浏览器同一副面孔。
                                settings.userAgentString =
                                    WebSettings.getDefaultUserAgent(context).replace("; wv)", ")")
                                CookieManager.getInstance().setAcceptCookie(true)
                                // debug 包开 WebView 远程调试：空白页/风控页这类问题要靠 DevTools 协议看真实 URL 和 DOM。
                                val dbg = (context.applicationInfo.flags and
                                    android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                                if (dbg) WebView.setWebContentsDebuggingEnabled(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                // 恢复上次落盘的 Cookie：登录态还在就免登录，
                                // 失效则停在 WebVPN 登录页，再用记住的账号密码自动填回。
                                JwSessionStore.restore(ctx, CookieManager.getInstance())
                                loadUrl(JW_LOGIN_URL)
                                webView = this
                            }
                        },
                    )

            // 收藏列表浮在网页上面：它是浮层不是顶栏的一部分，网页不会被挤下去。
            // 地址栏一聚焦就摊开，点任意空白处或选中一条即收起。
            if (addressFocused && favorites.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { focusManager.clearFocus() },
                )
                FavoriteList(
                    urls = favorites,
                    onOpen = { url -> openFavorite(url) },
                    onRemove = { url ->
                        JwFavoriteStore.toggle(context, url)
                        favorites = JwFavoriteStore.list(context)
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .zIndex(2f),
                )
            }
        }
    }
}

/**
 * 导入页顶部的地址栏：白底胶囊 + 细描边，左边地球图标，右边「前往」。
 *
 * 只做一件事——把用户手输/粘贴的网址交给 WebView 打开，
 * 不做搜索、不补全历史；网址与页面双向同步的逻辑在 [ImportScreen] 里。
 */
@Composable
private fun ImportAddressBar(
    value: String,
    onValueChange: (String) -> Unit,
    onGo: () -> Unit,
    onFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // 打开网址后主动收焦点：否则输入框一直「正在编辑」，网页自己跳转时地址栏就不会跟着更新。
    fun go() {
        keyboard?.hide()
        focusManager.clearFocus()
        onGo()
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 12.dp)
            .padding(bottom = 8.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(Color.White)
            .border(
                width = 1.dp,
                color = if (focused) InteractionInk else Divider,
                shape = RoundedCornerShape(percent = 50),
            )
            .padding(start = 13.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Language,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(
                color = TextPrimary,
                fontSize = 12.5.sp,
            ),
            cursorBrush = SolidColor(InteractionInk),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { go() }),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged {
                    focused = it.isFocused
                    onFocus(it.isFocused)
                },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = "输入教务系统网址",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.5.sp,
                            color = TextSecondary.copy(alpha = 0.7f),
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            onClick = { go() },
            shape = RoundedCornerShape(percent = 50),
            color = InteractionInk,
            contentColor = Color.White,
        ) {
            Text(
                text = "前往",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * 地址栏下方摊开的收藏列表：白底圆角卡片，一条一行，最多 [JwFavoriteStore.MAX] 条。
 *
 * 它是浮层（由调用方叠在网页上方），不占布局高度，网页不会被挤下去。
 * 左侧显示去掉协议的地址（完整 URL 挤不下），右侧实心书签点一下取消收藏。
 */
@Composable
private fun FavoriteList(
    urls: List<String>,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Divider),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(top = 2.dp, bottom = 8.dp),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            urls.forEach { url ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpen(url) }
                        .padding(start = 9.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Language,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = url.removePrefix("https://").removePrefix("http://").trimEnd('/'),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 12.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { onRemove(url) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = "取消收藏",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 底部工具栏：返回 / 刷新 / 识别导课（主操作）/ 收藏网址 / 清除数据。 */
@Composable
private fun ImportBottomBar(
    parsing: Boolean,
    favorited: Boolean,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onRecognize: () -> Unit,
    onToggleFavorite: () -> Unit,
    onClearData: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarAction(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                label = "返回",
                enabled = canGoBack,
                onClick = onBack,
            )
            BarAction(
                icon = Icons.Filled.Autorenew,
                label = "刷新",
                onClick = onReload,
            )
            PrimaryAction(parsing = parsing, onClick = onRecognize)
            BarAction(
                icon = if (favorited) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                label = if (favorited) "已收藏" else "收藏",
                active = favorited,
                onClick = onToggleFavorite,
            )
            BarAction(
                icon = Icons.Outlined.DeleteSweep,
                label = "清除数据",
                onClick = onClearData,
            )
        }
    }
}

@Composable
private fun RowScope.BarAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(20.dp),
            tint = tint,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = tint,
            textAlign = TextAlign.Center,
            maxLines = 1,
            lineHeight = 12.sp,
        )
    }
}

@Composable
private fun RowScope.PrimaryAction(
    parsing: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable(enabled = !parsing, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (parsing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.DocumentScanner,
                    contentDescription = "识别导课",
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = "识别导课",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            lineHeight = 12.sp,
        )
    }
}
