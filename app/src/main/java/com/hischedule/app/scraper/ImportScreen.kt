package com.hischedule.app.scraper

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.LiquidActionButton
import com.hischedule.app.ui.components.RoundBackButton
import com.hischedule.app.ui.components.SuppressGlassRecording
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.LocalDarkTheme
import com.hischedule.app.ui.theme.MenuOverlayFill
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.json.JSONTokener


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
 * WebVPN 裸路径问题的修复用 JS：页面在 /https/<hash>/... 包裹路径下时，
 * 页面 JS 用 contextPath/serverPrefix（如 /authserver、http://authserver...）拼出的
 * 请求和跳转都会落到网关裸路径上，校外被网关 302 踢回登录。这里把
 * contextPath/serverPrefix 指回包裹地址，并拦下 jQuery.ajax / XMLHttpRequest，
 * 把裸路径改写成包裹路径（POST 带请求体也一起修好）。
 */
private const val WEBVPN_AJAX_PATCH_JS = """
(function(){
  // —— WebVPN URL 修正：只在包裹路径（/https/<hash>/...）页面生效 ——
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
})()
"""

/** WebVPN 包裹路径的特征：/http(s)/<60 位左右的 hex>/<应用路径>。 */
private val WEBVPN_WRAPPED_RE = Regex("/(https?)/([0-9a-f]{16,})(/[^?&#]+)?")

/** 微门户包裹的教务页路径特征：/http(s)://jw.gdou.edu.cn/...（明文域名，不是 hash）。 */
private val WFW_WRAPPED_JW_RE = Regex("^/https?://jw\\.gdou\\.edu\\.cn(/[^?#]*)?")

/**
 * 校外微门户（wfw）通道的页面补丁：微门户把教务页面包在 /https://jw.gdou.edu.cn/...
 * 路径下，页面 JS 自己拼的地址不会跟着包——裸教务域名、根相对路径都会落到微门户
 * 网关自己的路径上，校外请求被 302 踢回登录。这里拦下 XHR / fetch / jQuery.ajax /
 * 表单提交 / 链接点击，把地址包回微门户包裹前缀；统一认证的 /authserver/ 路径保持
 * 微门户裸路径不变，Path=/authserver 的会话 Cookie 才会跟着请求走（验证码、二次认证
 * 都依赖它）。只在 offCampus 通道注入；页面不在 wfw 域名下时整段直接退出。
 */
private const val WFW_PATCH_JS = """
(function(){
  if ((location.hostname || '').toLowerCase() !== 'wfw.gdou.edu.cn') return;
  var pathname = location.pathname || '';
  function fix(u){
    if (typeof u !== 'string' || !u) return u;
    var out = u;
    // 海大官方域名的 http 链接原地升级 https（微门户外的明文跳转校外加载不到）
    if (/^http:\/\/[a-z0-9.-]*gdou\.edu\.cn(?::\d+)?([\/?#]|$)/i.test(out)) {
      out = 'https://' + out.slice(7);
    }
    // SSO 落错位置：裸 /sso/jziotlogin 或 authserver 包裹的 SSO → 包回教务的 SSO 地址
    var wrongSso = out.match(/^(?:https?:\/\/wfw\.gdou\.edu\.cn)?(?:\/https?:\/\/authserver\.gdou\.edu\.cn)?\/sso\/jziotlogin([?#].*)?$/i);
    if (wrongSso) {
      return 'https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn/sso/jziotlogin' + (wrongSso[1] || '');
    }
    // 裸教务地址 → 包进微门户
    var bareJw = out.match(/^https?:\/\/jw\.gdou\.edu\.cn(?::(?:80|443))?([\/?#].*)?$/i);
    if (bareJw) {
      var rest = bareJw[1] || '';
      if (rest && rest.charAt(0) !== '/') rest = '/' + rest;
      return 'https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn' + rest;
    }
    // 统一认证保持微门户裸路径（Cookie 按 Path=/authserver 挂）：
    // 只在统一认证页或教务包裹页上生效，service=wfw 的票据回跳不动
    if (pathname.indexOf('/authserver/') === 0 || pathname.indexOf('/https://jw.gdou.edu.cn') === 0) {
      var wrappedAuth = out.match(/^(?:https?:\/\/wfw\.gdou\.edu\.cn)?\/https?:\/\/(?:jw|authserver)\.gdou\.edu\.cn(\/authserver\/.*)$/i);
      if (wrappedAuth) return wrappedAuth[1];
      var bareAuth = out.match(/^https?:\/\/authserver\.gdou\.edu\.cn(?::(?:80|443))?(\/authserver\/.*)$/i);
      if (bareAuth &&
          !/(?:[?&])service=https?(?::\/\/|%3a%2f%2f)wfw\.gdou\.edu\.cn(?:\/|%2f|$|&|#)/i.test(out)) {
        return bareAuth[1];
      }
    }
    // 教务包裹页里的根相对路径（/xtgl/...、/kbcx/...）→ 包回教务包裹前缀
    if (pathname.indexOf('/https://jw.gdou.edu.cn') === 0 &&
        u.charAt(0) === '/' &&
        u.indexOf('/https:') !== 0 && u.indexOf('/http:') !== 0 &&
        u.indexOf('/authserver') !== 0) {
      return 'https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn' + u;
    }
    return out;
  }
  if (window.jQuery && !window.__wfwAjaxPatched) {
    window.__wfwAjaxPatched = true;
    var origAjax = jQuery.ajax;
    jQuery.ajax = function(url, settings){
      if (typeof url === 'string') return origAjax(fix(url), settings);
      if (url && typeof url === 'object' && url.url) url.url = fix(url.url);
      return origAjax(url, settings);
    };
  }
  if (!window.__wfwXhrPatched) {
    window.__wfwXhrPatched = true;
    var origOpen = XMLHttpRequest.prototype.open;
    XMLHttpRequest.prototype.open = function(){
      if (typeof arguments[1] === 'string') arguments[1] = fix(arguments[1]);
      return origOpen.apply(this, arguments);
    };
  }
  if (window.fetch && !window.__wfwFetchPatched) {
    window.__wfwFetchPatched = true;
    var origFetch = window.fetch;
    window.fetch = function(input, init){
      if (typeof input === 'string') return origFetch.call(window, fix(input), init);
      return origFetch.call(window, input, init);
    };
  }
  if (!window.__wfwDomPatched) {
    window.__wfwDomPatched = true;
    // 链接点击与表单提交在捕获阶段改好属性再放行，与 XHR 通道同一套规则
    document.addEventListener('click', function(ev){
      var el = ev.target;
      while (el && el.tagName !== 'A') el = el.parentElement;
      if (!el || !el.getAttribute) return;
      var href = el.getAttribute('href') || '';
      var fixed = fix(href);
      if (fixed && fixed !== href) el.setAttribute('href', fixed);
    }, true);
    document.addEventListener('submit', function(ev){
      var form = ev.target;
      if (!form || !form.getAttribute) return;
      var act = form.getAttribute('action') || '';
      var fixed = fix(act);
      if (fixed && fixed !== act) form.setAttribute('action', fixed);
    }, true);
  }
})()
"""

/**
 * 样式表自愈：某一张 CSS 没取回来（网关偶发断流 / 请求被中途打断）时，页面不会报错，
 * 只是**悄悄少掉那一份样式**——教务首页的轮播就是这么坏掉的：`swiper.min.css` 的
 * 规则数变成 0，`.swiper-wrapper` 退回 `display: block`，三张 banner 竖排堆着、再被
 * JS 整体左移一屏，最终只剩标题栏下面一整块灰白空白（2026-12-09 用户反馈
 * 「进入教务系统后网页有些显示异常」，刷新一次即恢复）。
 *
 * 这里在页面加载完 1.5s 后查一遍 `link[rel=stylesheet]`：规则数为 0 的（跨域读不到
 * 规则的会抛异常，直接跳过）重新取一次，按**原来 link 的位置**插一份内联样式，
 * 保持层叠顺序不变。不重载页面，登录态、表单、滚动位置都不动。
 *
 * 每份文档只跑一次（`__hsCssHealed`），并且只在拿到像样的内容（>20 字节）时才插入，
 * 避免把登录页 HTML 当成 CSS 注进去、也避免反复重试。
 */
private const val CSS_SELF_HEAL_JS = """
(function () {
  if (window.__hsCssHealed) return;
  window.__hsCssHealed = true;
  setTimeout(function () {
    var links = document.querySelectorAll('link[rel="stylesheet"]');
    for (var i = 0; i < links.length; i++) {
      (function (node) {
        var sheet = node.sheet;
        if (!sheet) return;
        var rules = 0;
        try { rules = sheet.cssRules.length; } catch (e) { return; }
        if (rules > 0) return;
        var href = node.href;
        if (!href) return;
        fetch(href, { cache: 'reload', credentials: 'include' }).then(function (r) {
          return r.ok ? r.text() : '';
        }).then(function (css) {
          if (!css || css.length < 20) return;
          var style = document.createElement('style');
          style.setAttribute('data-hs-css-heal', '1');
          style.textContent = css;
          if (node.parentNode) node.parentNode.insertBefore(style, node.nextSibling);
        }).catch(function () {});
      })(links[i]);
    }
  }, 1500);
})()
"""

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

/**
 * 校外微门户（wfw）通道的地址修正（明文域名包裹，与上面 hash 型 WebVPN 各一套）：
 * - CAS 登录完成后，统一认证会把浏览器 302 到**裸教务地址**（jw.gdou.edu.cn/sso/jziotlogin?ticket=...），
 *   校外直连不到，必须包回微门户（wfw/https://jw...）让票据在微门户会话里兑换——这是
 *   校外「一次登录直通教务」能不能走通的关键一步；
 * - 裸统一认证地址包成微门户的 /authserver/ 路径，让 Path=/authserver 的 Cookie 跟着走；
 * - 微门户自己的裸路径：只有引用页是包裹教务页、且一级路径与教务页一致时才包回，
 *   /portal、/login 这些网关页面不动。
 *
 * 生效范围刻意收窄：offCampus = true（校外入口）整程都修；校园网入口只有引用页
 * 已经在微门户上才修——免得校内把直连地址改坏。
 */
internal fun fixWfwBarePath(refUrl: String, targetUrl: String, offCampus: Boolean): String? {
    if (!offCampus && !refUrl.contains("wfw.gdou.edu.cn")) return null
    val target = android.net.Uri.parse(targetUrl)
    val host = target.host?.lowercase() ?: return null
    val path = target.path.orEmpty()
    val query = target.encodedQuery?.let { "?$it" }.orEmpty()
    return when {
        // 裸教务 → 包进微门户（根路径交给微门户首页自己处理）
        host == "jw.gdou.edu.cn" && path.length > 1 ->
            "https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn$path$query"

        // 裸统一认证 → 微门户的 /authserver/ 路径
        host == "authserver.gdou.edu.cn" && path.startsWith("/authserver/") ->
            "https://wfw.gdou.edu.cn$path$query"

        // 微门户自己的裸路径：按引用页的教务包裹前缀包回（一级路径对不上就不动）
        host == "wfw.gdou.edu.cn" &&
            path.length > 1 &&
            !path.startsWith("/https:") &&
            !path.startsWith("/http:") &&
            !path.startsWith("/authserver/") -> {
            val inner = WFW_WRAPPED_JW_RE.find(refUrl)?.groupValues?.get(1) ?: return null
            val innerPrefix = "/" + inner.trimStart('/').substringBefore('/')
            if (innerPrefix == "/" || !path.startsWith(innerPrefix)) null
            else "https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn$path$query"
        }

        else -> null
    }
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
internal fun isDebuggable(context: android.content.Context): Boolean =
    (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

/**
 * 把抓到的页面存成快照，便于对照教务真实结构修正解析规则。
 * 路径：内部存储 files/dump/jw_时间戳.html。
 *
 * 只在调试包里写（见调用处），并且只留最近 5 份：一次课表快照有 170KB 上下，
 * 每次导入都留一份会把手机存储堆满。
 * 用内部存储而不是 Android/data：卸载时随应用数据一起删干净，绝不留快照在机器上。
 */
internal fun saveDump(context: android.content.Context, html: String): String? = runCatching {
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

/**
 * 把「当前是不是深色」显式告诉网页。
 *
 * 原来靠 WebView 自己判断（`FORCE_DARK_AUTO`：跟随应用 resources 里的 uiMode）。但本 Activity
 * 为了让系统控件文案保持中文，在 attachBaseContext 里用 createConfigurationContext 造了
 * 一份**独立的** resources —— 它不参与系统配置的全局更新。切暗色改成不重建 Activity
 *（重建会毁掉这里的 WebView：当前网址、登录态、正在填的表单全丢）之后，那份 resources 里的
 * uiMode 永远停在启动那一刻，WebView 便一直以为自己是浅色，网页纹丝不动。
 *
 * 所以改成由 Compose 把深浅值直接下发给它：
 * - Android 13（API 33）起用 setAlgorithmicDarkeningAllowed，这是官方的新入口，
 *   同时管住算法深色和页面的 prefers-color-scheme；
 * - 更早的版本退回 setForceDark（API 29 起可用，API 33 起已废弃但仍是老 provider 的通道）。
 * 算法深色只在网页自身没做深色适配时才生效，教务系统这类浅色老页面正好适用。
 */
@Suppress("DEPRECATION")
private fun WebView.applyNightMode(dark: Boolean) {
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        runCatching { settings.isAlgorithmicDarkeningAllowed = dark }.isSuccess
    // provider 太老时会抛 UnsupportedOperationException，退回旧的 forceDark 通道。
    if (!modern) {
        runCatching {
            settings.forceDark =
                if (dark) WebSettings.FORCE_DARK_ON else WebSettings.FORCE_DARK_OFF
        }
    }
    // 配色是渲染时读的：主动排一次重绘，免得切换后停在上一帧的旧配色。
    postInvalidateOnAnimation()
}

@Composable
fun ImportScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onImported: () -> Unit,
    /** 选中的已适配学校：直接进入该校教务页，顶栏不显示地址栏；null 表示自定义网址入口。 */
    school: JwSchool? = null,
) {
    // 本页有一个 WebView（自带 RenderNode、内容由 RenderThread 异步合成）。
    // AppRoot 为了 dock 的玻璃折射会把整屏内容每帧重录进 GraphicsLayer，WebView 被套在
    // 里面时，部分机型 / WebView 版本会合成出撕裂闪烁（用户反馈「别人的手机进入网页
    // 不停闪屏」）。这一页不需要那份录制（顶栏两颗玻璃都用空采样源、dock 收起），
    // 进入时把开关打开，离开自动关掉。
    SuppressGlassRecording()

    // 已适配学校的入口固定，不需要地址栏；自定义入口没有预置网址，必须靠地址栏自己输。
    val showAddressBar = school == null
    // 校外通道（微门户 wfw）：入口不在教务域名上，需要整套包裹路径修正（见 WFW_PATCH_JS）。
    val offCampus = school?.offCampus == true
    val context = LocalContext.current
    // 记住的自定义入口地址：进入时回填并自动加载；用户点地址栏的 × 就忘掉它。
    // 学校入口不读这条记录，固定走该校 loginUrl。
    var rememberedUrl by remember {
        mutableStateOf(if (school == null) JwLastUrlStore.load(context) else null)
    }
    // 学校传该校登录页；自定义入口回填上次手动打开的地址，没有就留空等用户输。
    val startUrl = school?.loginUrl ?: rememberedUrl.orEmpty()
    val focusManager = LocalFocusManager.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    // 深浅要显式下发给网页：WebView 读不到本 Activity 的 uiMode（原因见 applyNightMode）。
    val dark = LocalDarkTheme.current
    LaunchedEffect(dark, webView) {
        webView?.applyNightMode(dark)
    }
    var parsing by remember { mutableStateOf(false) }
    // 登录页里读到的最后一次输入；登录成功后才落盘，避免存到半截密码。
    var pendingUser by remember { mutableStateOf("") }
    var pendingPass by remember { mutableStateOf("") }
    // 教务对「新设备 / 不可信客户端」会强制二次认证，提示过一次就不再重复弹。
    var mfaHinted by remember { mutableStateOf(false) }
    // 自动登录只试一次：密码错了不能让它在登录页上反复重试，把账号锁了。
    var autoLoginTried by remember { mutableStateOf(false) }
    // 顶部地址栏：默认显示登录入口，随网页跳转同步；用户正在编辑（有焦点）时不去覆盖他的输入。
    var addressText by remember { mutableStateOf(startUrl) }
    var addressFocused by remember { mutableStateOf(false) }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    /**
     * 清除登录数据：Cookie、登录态、记住的账号密码，连同 WebView 的缓存 / localStorage / 表单 / 历史。
     *
     * 退出导课页时自动执行（见下方 DisposableEffect），进入时再兜一次底：
     * 上次进程被杀、没走到 onDispose 的情况下，也不会带着旧登录态进来。
     */
    fun clearLoginData(then: (() -> Unit)? = null) {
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
        // Cookie 是异步删的：退出时页面已经在滑走，不用等；进入时要等清完再加载，
        // 否则第一次请求可能带着旧 Cookie 发出，进来还是登录态。
        val cookies = CookieManager.getInstance()
        if (then == null) {
            cookies.removeAllCookies(null)
            cookies.flush()
        } else {
            cookies.removeAllCookies {
                cookies.flush()
                then.invoke()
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
        // 抓一遍整页 DOM，判定当前页面属于哪套课表系统，交给对应适配器走各自的通路；
        // 都不认识时退回正方移动端通路——与接口化之前的唯一识别路径保持一致。
        page.evaluateJavascript(JwParser.CAPTURE_JS) { raw ->
            val html = runCatching { JSONTokener(raw.orEmpty()).nextValue() as? String }
                .getOrNull().orEmpty()
            val adapter = JwAdapters.find(page.url.orEmpty(), html) ?: ZfMobileJwAdapter
            android.util.Log.d("JwAdapter", "recognize via ${adapter.name}, html=${html.length}")
            adapter.capture(
                page = page,
                pageHtml = html,
                onResult = { semester, courses ->
                    vm.importFromJw(semester, courses) { ok ->
                        parsing = false
                        if (ok) onImported()
                    }
                },
                onFail = { reason ->
                    parsing = false
                    toast(reason ?: "没识别到课表")
                },
            )
        }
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
        // 记住这次手动输入的入口，下次进自定义网址自动填回（只存一条，不做收藏列表）。
        JwLastUrlStore.save(context, url)
        rememberedUrl = url
        val page = webView
        if (page == null) {
            toast("网页还没准备好，稍等一下")
            return
        }
        page.loadUrl(url)
    }

    // 系统返回手势走浏览器直觉：先在网页历史里后退一级，退到底了才退出导课页。
    // 顶栏返回圆钮是「直接退出本页」，两级出口各管一件事，不会误退。
    BackHandler(enabled = true) {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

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

    // 离开页面即清：Cookie、账号密码、缓存、localStorage 全部抹掉，下次进来是干净的登录页。
    // 这是产品选择——导课是低频操作，隐私优先，不为「免登录」保留任何登录数据。
    DisposableEffect(Unit) {
        onDispose { clearLoginData() }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 顶栏：返回圆钮 + 地址栏（或居中的校名）+ 右上角白色「识别」胶囊。
            // 「识别」从整条底栏搬到这里之后，页面只剩网页本身，网页可视高度多出 70dp。
            Column(modifier = Modifier.statusBarsPadding()) {
                if (showAddressBar) {
                    // 自定义入口：地址栏要吃掉横向空间，用 Row 排——左返回、中间地址、右侧识别。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RoundBackButton(onBack = onBack)
                        Spacer(Modifier.width(12.dp))
                        ImportAddressBar(
                            value = addressText,
                            onValueChange = { addressText = it },
                            onGo = { loadFromAddress() },
                            // × 是「清空并忘掉」：清输入框，同时删掉记住的地址，
                            // 下次进自定义入口就是空白页，不再自动回到上次那个网页。
                            // 只清记录不动网页——用户可能正在登录或已经翻到课表页。
                            onClear = {
                                addressText = ""
                                if (rememberedUrl != null) {
                                    JwLastUrlStore.clear(context)
                                    rememberedUrl = null
                                    toast("已清空，下次进入为空白页")
                                }
                            },
                            // 地址栏被网页 URL 同步填满时靠文字显示；文字空了但记录还在时也要能清。
                            showClear = addressText.isNotEmpty() || rememberedUrl != null,
                            onFocus = { addressFocused = it },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        RecognizeButton(parsing = parsing, onClick = { recognize() })
                    }
                } else {
                    // 学校入口：校名要真居中，用 Box 绝对居中（同 PageTopBar），
                    // 否则右侧胶囊一变宽，标题就被挤偏。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                    ) {
                        RoundBackButton(
                            onBack = onBack,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 14.dp),
                        )
                        Text(
                            text = school.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            // 左右各留出按钮的宽度，长校名不会钻到胶囊底下。
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 88.dp),
                        )
                        RecognizeButton(
                            parsing = parsing,
                            onClick = { recognize() },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 14.dp),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        // 网页铺满顶栏以下的全部区域：底栏没了，网页可视高度多出 70dp，也就不存在
        // 「底栏两条分割线」这回事了。Android 的导航条由 WebView 自己画在下面（浏览器习惯），
        // 不再单独留一条白边。识别成功后直接导入并离开本页，不叠任何校验页。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                // 关键：必须显式 MATCH_PARENT。Compose 的 AndroidView 用自己的
                                // measure 给 WebView 尺寸，但 WebView 内部（Blink 主框架）的初始
                                // 视口计算依赖 View 体系的 LayoutParams——缺省时高度方向按 0 处理，
                                // 表现为 innerHeight 正常、100vh 恒为 0（宽度却正常），靠 100vh
                                // 撑高的教务页面（二次认证页、移动端课表）整页塌缩白屏。
                                // Via 等浏览器把 WebView 放进普通 View 树（match_parent），
                                // 天然没这个问题。
                                layoutParams = android.view.ViewGroup.LayoutParams(
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: android.graphics.Bitmap?
                                    ) {
                                    }

                                    override fun doUpdateVisitedHistory(
                                        view: WebView?,
                                        url: String?,
                                        isReload: Boolean
                                    ) {
                                        val target = url.orEmpty()
                                        // 地址栏跟着网页走；用户正在输入时不动他的光标和内容。
                                        if (!addressFocused && target.startsWith("http")) {
                                            addressText = target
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
                                        // 只能用请求自带的 Referer 推断上下文：这个回调在后台线程跑，
                                        // 调 WebView.getUrl() 之类的主线程方法会直接崩溃。
                                        val ref = req.requestHeaders["Referer"] ?: return null
                                        val fixed = fixWebvpnBarePath(ref, req.url.toString())
                                            ?: fixWfwBarePath(ref, req.url.toString(), offCampus)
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
                                        // 校外微门户通道：同一思路的另一套补丁（明文域名包裹）。
                                        if (offCampus) {
                                            view?.evaluateJavascript(WFW_PATCH_JS, null)
                                        }
                                        // 某张 CSS 没取回来时页面不会报错，只是悄悄少一份样式
                                        // （教务首页轮播就是这样塌成一块空白的）。这里补一份。
                                        view?.evaluateJavascript(CSS_SELF_HEAL_JS, null)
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
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val target = request?.url?.toString().orEmpty()
                                        // 校外微门户：CAS 登录完的票据重定向落在裸教务地址上（校外连不到），
                                        // 这里把它包回微门户包裹路径——一次登录直通教务的关键一步。
                                        fixWfwBarePath(view?.url.orEmpty(), target, offCampus)?.let {
                                            view?.loadUrl(it)
                                            return true
                                        }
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
                                // 首屏就按当前深浅渲染：若等 LaunchedEffect 下发，登录页会先闪一帧浅色。
                                // 之后深浅变化由那个 effect 跟上（见 applyNightMode）。
                                applyNightMode(dark)
                                CookieManager.getInstance().setAcceptCookie(true)
                                // debug 包开 WebView 远程调试：空白页/风控页这类问题要靠 DevTools 协议看真实 URL 和 DOM。
                                val dbg = (context.applicationInfo.flags and
                                    android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                                if (dbg) WebView.setWebContentsDebuggingEnabled(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                // 进入时先把登录数据清干净再加载：上次进程被杀、onDispose 没走到，
                                // 也不会带着旧 Cookie / 旧账号进来，一律从干净的登录页开始。
                                clearLoginData {
                                    // 自定义入口：有上次手动输入的地址就直接回填加载，没有则空页。
                                    if (startUrl.isNotBlank()) loadUrl(startUrl)
                                }
                                webView = this
                            }
                        },
                    )
        }
    }
}

/**
 * 导入页顶部的地址栏：和学校搜索页的搜索框同一套样式——中性浅灰底 46dp 圆角矩形（12dp），不加描边。
 *
 * 只做一件事——把用户手输/粘贴的网址交给 WebView 打开，
 * 不做搜索、不补全历史；网址与页面双向同步的逻辑在 [ImportScreen] 里。
 * 右侧的「前往」只在有内容时出现；清空钮在 [showClear] 为 true 时出现（有文字或有记录）。
 */
@Composable
private fun ImportAddressBar(
    value: String,
    onValueChange: (String) -> Unit,
    onGo: () -> Unit,
    onClear: () -> Unit,
    showClear: Boolean,
    onFocus: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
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
            // 左右留白由外面的顶栏 Row 统一给，这里不再自带边距。
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            // 灰底代替白底 + 描边：边界交给底色，页面上少一层线。
            .background(InteractionPale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = Icons.Outlined.Language,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
            // 光标用 App 的区别色蓝，和其它输入框一致。
            cursorBrush = SolidColor(Accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { go() }),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { onFocus(it.isFocused) },
            decorationBox = { inner ->
                // 占位符要和内层输入框一起画，否则空值时连光标都没了。
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = "输入教务系统网址",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        // 清空钮的显示条件放宽成「有文字 或有记住的地址」：后者保证在地址栏已经空掉、
        // 但记录还在的情况下（比如上次的页面没加载成功），仍然有入口把记录清掉。
        if (showClear) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable { onClear() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "清空网址",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable { go() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = "前往",
                    tint = Accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
    }
}

/**
 * 右上角的「识别」胶囊：与各页顶栏同一套液态玻璃（[LiquidActionButton]）——
 * vibrancy + blur(2dp) + lens(12dp, 24dp) + 库默认高光/阴影 + 4dp 按压缩放 + 跟手光斑。
 *
 * 唯一与纯玻璃不同的是给了一层偏白的表面：这颗按钮浮在网页上面，
 * 网页底色不可控，完全透明的玻璃配黑字在深色页面上会看不见。
 * 白表面留一点透（0.86），底下的网页仍能隐约透上来，玻璃感还在。
 *
 * 识别中按钮压暗并换成「识别中」，避免重复点；不用转圈——胶囊太小，转圈会把文字挤没。
 */
@Composable
private fun RecognizeButton(
    parsing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidActionButton(
        text = if (parsing) "识别中" else "识别",
        onClick = onClick,
        enabled = !parsing,
        surfaceColor = MenuOverlayFill,
        contentColor = InteractionInk,
        modifier = modifier,
    )
}

