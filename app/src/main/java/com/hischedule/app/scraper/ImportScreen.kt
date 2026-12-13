package com.hischedule.app.scraper

import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseMergePreview
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.LiquidActionButton
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.components.RoundBackButton
import com.hischedule.app.ui.components.SuppressGlassRecording
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.MenuOverlayFill
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONTokener
import com.hischedule.app.ui.MessageCenter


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
        MessageCenter.post("没有能打开该链接的应用")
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


/**
 * 常驻的页面修补，与深浅色无关。
 *
 * CAS 登录页把滑块验证码的挂载点写死在 HTML 里：
 * `<div id="sliderCaptchaDiv" style="width:100%;height:100%"></div>`，
 * 平时是空的（只有 `login.js` 的 `createSliderCaptcha()` 在需要时才往里塞内容），
 * 却因为那条 `height:100%` 占满一屏；页面又给 body 设了 `overflow-y:hidden`，
 * 于是整页被顶高 409px 还滚不动（用户反馈「网页无法自由上下滑动」）。
 *
 * `:empty` 让空挂载点不占位，验证码真的塞进来时选择器不再匹配、照常显示，
 * 不动页面结构、也不改页面脚本。
 */
private const val PAGE_FIX_CSS =
    "#sliderCaptchaDiv:empty{display:none !important}"

/**
 * 把 [PAGE_FIX_CSS] 挂到当前文档，同源 iframe 也补一遍。
 *
 * 用 style 标签而不是注入 CSSOM：页面重载后 style 自然消失，配 [WebViewClient.onPageFinished]
 * 再挂一次就够，不用维护清理逻辑；跨域 iframe 读 contentDocument 会抛异常，跳过即可。
 */
private fun WebView.applyPageCss() {
    val js = buildString {
        append("(function(css){")
        append("function put(doc){if(!doc)return;var id='hs-page-fix';")
        append("var e=doc.getElementById(id);")
        append("if(!e){e=doc.createElement('style');e.id=id;")
        append("(doc.head||doc.documentElement).appendChild(e);}")
        append("e.textContent=css;}")
        append("put(document);")
        // 教务系统常把正文塞进同源 iframe：主文档的样式进不去，逐个补一遍。
        append("var fs=document.querySelectorAll('iframe');")
        append("for(var i=0;i<fs.length;i++){try{put(fs[i].contentDocument)}catch(e){}}")
        append("})(")
        append(JSONObject.quote(PAGE_FIX_CSS))
        append(")")
    }
    evaluateJavascript(js, null)
}

/**
 * 手动网页导入：一页真网页，用户在上面自己登录、自己翻到课表页，顶栏「导入」抓的是
 * **当前这一页**（旧版认页面那套）。
 *
 * 它和主路径是两套完全不同的东西：主路径背后是原生 HTTP 会话（`NativeImportScreen`），
 * 这里背后就是 WebView 本身。所以这一页里没有任何「后台自动登录 / 自动同步」——
 * 用户点「手动」就是想自己看着办，后台再替他跑一遍，等于没得选。
 *
 * 入口只有一条：「教务系统页 ⋯ → 手动网页导入」（协议被学校改掉时的后路）。
 */
@Composable
fun ImportScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onImported: () -> Unit,
    /** 学校：两个网页入口、校外路径补丁、顶栏切换都从它取。 */
    school: JwSchool,
) {
    // 本页有一个 WebView（自带 RenderNode、内容由 RenderThread 异步合成）。
    // AppRoot 为了 dock 的玻璃折射会把整屏内容每帧重录进 GraphicsLayer，WebView 被套在
    // 里面时，部分机型 / WebView 版本会合成出撕裂闪烁（用户反馈「别人的手机进入网页
    // 不停闪屏」）。这一页不需要那份录制（顶栏两颗玻璃都用空采样源、dock 收起），
    // 进入时把开关打开，离开自动关掉。
    SuppressGlassRecording()

    val context = LocalContext.current

    // ------------------------------------------------------------ 两个网页入口
    // 学校登记了两份网页入口：校园网（jw 直连）和 WEBVPN（微门户包裹）。**默认 WEBVPN**：
    // 这条后路多半是在校外、协议又出问题时才走，wfw 在校园网里也开得通；反过来校园网地址
    // 一出校门就连不上，默认它等于先让用户撞一次墙。名字沿用原生「教务系统」页那套，
    // 同一个东西在两页叫两个名只会让人以为自己走错了。
    val webEntries = buildList {
        school.altLoginUrl?.let {
            add(WebEntry("wfw", "WEBVPN", it, offCampus = school.altOffCampus))
        }
        add(WebEntry("campus", "校园网", school.loginUrl, offCampus = false))
    }
    var webEntryKey by remember(school) { mutableStateOf(webEntries.first().key) }
    val webEntry = webEntries.firstOrNull { it.key == webEntryKey } ?: webEntries.first()
    // 校外通道（微门户 wfw）：入口不在教务域名上，需要整套包裹路径修正（见 WFW_PATCH_JS）。
    val offCampus = webEntry.offCampus
    val startUrl = webEntry.url

    var webView by remember { mutableStateOf<WebView?>(null) }
    // 网页一律按浅色渲染，不跟应用深浅走：WebView 的算法深色只改文字和原生控件、
    // 不改页面自己写死的背景，暗色下反而变成「白底白字」（用户实测后要求取消）。
    // 页面是什么样就什么样，这里只补那条布局修补。
    LaunchedEffect(webView) {
        webView?.applyPageCss()
    }
    var parsing by remember { mutableStateOf(false) }
    // 顶栏那颗通道菜单开着没有。
    var showWebEntries by remember { mutableStateOf(false) }
    // 导课确认卡：课表已经拿到、还没写库；确认之后才真正落库。
    var pendingJw by remember { mutableStateOf<Pair<Semester, List<Course>>?>(null) }
    var confirmPreview by remember { mutableStateOf<CourseMergePreview?>(null) }
    val confirmScope = rememberCoroutineScope()

    // 教务对「新设备 / 不可信客户端」会强制二次认证：提示一次，别每次加载都弹。
    var mfaHinted by remember { mutableStateOf(false) }

    fun toast(text: String) {
        MessageCenter.post(text)
    }

    /**
     * 换一条网页入口。
     *
     * 换的是**网址本身**（校园网 jw / WEBVPN 的 wfw 包裹地址），不是某个开关：两条入口
     * 域名不同、路径补丁不同、Cookie 也不同域，所以切换等于重开一台 WebView（见下面
     * `key(webEntry.key)`）。Cookie 不清——两边各自留各自的登录态，切回来不用重登。
     *
     * 上一轮的识别不能带过来：那是另一个域上的页面得出的东西，解析中标记复位。
     */
    fun switchWebEntry(key: String) {
        if (key == webEntry.key) return
        webEntryKey = key
        parsing = false
    }

    /**
     * 清除网页登录数据：Cookie、WebStorage、缓存 / localStorage / 表单 / 历史。
     *
     * 只有一个调用点：**这一页离开时**（见下方 `DisposableEffect`）。它是协议出问题时的
     * 临时后路，退出就该清干净——否则下一次进来还顶着上一个人的网页登录态，也可能和
     * 原生那套的票据互相干扰。
     *
     * 不碰 `JwAccountStore`（原生页保存的学号与密码），那是另一套，删了就变成「导一次课
     * 把账号弄丢」。
     */
    fun clearLoginData() {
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
        val cookies = CookieManager.getInstance()
        cookies.removeAllCookies(null)
        cookies.flush()
    }

    /** 识别后直接覆盖对应学期并返回周课表，不再经过识别结果校对页。 */
    fun recognize() {
        if (parsing) return
        val page = webView
        if (page == null) {
            toast("网页还没加载好")
            return
        }
        // 不区分「没登录」还是「停在别的页」：识别只有一个失败口径，免得把登录状态误判成结论甩给用户。
        // 停在登录页时不再单独提示：下面露出的网页本身就是反馈。
        if (looksLikeLoginPage(page.url.orEmpty())) {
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
                    // 不直接写库：先把「新增 / 更新 / 移除」算给用户看。
                    confirmScope.launch {
                        parsing = false
                        confirmPreview = vm.previewJwImport(listOf(semester to courses))
                        pendingJw = semester to courses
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
     * 顶栏那颗「导入」：只认当前这一页。
     *
     * 用户在网页上自己登录、自己翻到课表页，这里就做一件事——[recognize]（旧版那套
     * 「抓整页 DOM + 适配器」）。不按学期去调接口：那一套是主路径的事，用户点「手动」
     * 就是想自己看着办，这里再跑一遍同步只会在面板里冒出他根本没翻到的学期。
     */
    fun importOrRecognize() {
        // 正在取的时候再点直接忽略：按钮本身已经在转，不再另弹一句「正在获取」。
        if (parsing) return
        recognize()
    }


    // 系统返回手势走浏览器直觉：先在网页历史里后退一级，退到底了才退出导课页。
    // 顶栏返回圆钮是「直接退出本页」，两级出口各管一件事，不会误退。
    BackHandler(enabled = true) {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

    // 离开这一页时把网页留下的东西清干净：Cookie、localStorage、表单、历史
    // （见 [clearLoginData]）。这是协议被学校改掉时的临时后路，用完不留痕——否则
    // 下一次进来还顶着上一个人的网页登录态，也可能和原生那套的票据互相干扰。
    DisposableEffect(Unit) {
        onDispose { clearLoginData() }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 顶栏：返回圆钮 + 通道名（点开可切）+ 右上角「导入」胶囊。底栏不要，
            // 网页因此多出 70dp 的可视高度。
            Column(modifier = Modifier.statusBarsPadding()) {
                // 顶栏中间写「现在打开的是哪条入口」，右侧一个竖起来的「<>」
                // （上下双尖角）表示这里可以选。
                //
                // 为什么标题不是校名：这一页只会因为一个原因出错——入口不对（校园网地址
                // 一出校门就连不上、WEBVPN 偶尔抽风），用户第一眼要能看见「它现在连的是哪」。
                // 学校只有一所，校名在这一行是废话。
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
                    val canSwitch = webEntries.size > 1
                    Box(Modifier.align(Alignment.Center)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = pressHighlight(RowPressed),
                                    enabled = canSwitch,
                                    onClick = { showWebEntries = true },
                                )
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = webEntry.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                            )
                            if (canSwitch) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    // 上下两个尖角：点的东西在下面，不是「前进/后退」。
                                    imageVector = AppIcons.Selector,
                                    contentDescription = "切换入口",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        // 菜单锚在这一块上：从文字下沿往下长，不是从屏幕顶上冒出来。
                        // 行高（文字 20 + 上下 7）约 34dp，44dp 让菜单离文字 10dp。
                        if (showWebEntries && canSwitch) {
                            AnimatedPopupMenu(
                                items = webEntries.map { entry ->
                                    PopupMenuItem(
                                        label = entry.label,
                                        checked = entry.key == webEntry.key,
                                        showCheck = true,
                                    ) { switchWebEntry(entry.key) }
                                },
                                onDismiss = { showWebEntries = false },
                                offsetY = 44.dp,
                            )
                        }
                    }
                    ImportButton(
                        parsing = parsing,
                        onClick = { importOrRecognize() },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 14.dp),
                    )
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
            // 通道一换就重开一台 WebView：两条入口域名不同，而要注入的路径补丁
            // （offCampus）在 WebViewClient 创建时就被闭包固化了，重建比让闭包去读状态
            // 更不容易出错。Cookie 是全局共享的，重建不丢另一条的登录态。
            key(webEntry.key) {
            AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { _ ->
                            WebView(context).apply {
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

                                    // 内容第一次可见之前就挂上页面修补，别让空挂载点先把页面
                                    // 顶高再缩回来。onPageFinished 里还会再挂一次兜底。
                                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                                        super.onPageCommitVisible(view, url)
                                        view?.applyPageCss()
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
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
                                        // 页面重载后 style 会跟着文档一起消失，每次加载完再挂一次。
                                        view?.applyPageCss()
                                        // 二次认证页正文基本是空的（要企业微信动态码），不给提示
                                        // 用户只会看到一片空白，以为卡死。动态码只能人看手机。
                                        if (!mfaHinted && url.orEmpty().contains("reAuth", true)) {
                                            mfaHinted = true
                                            toast("教务要求二次认证，请按页面提示完成")
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(                                        view: WebView?,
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
                                        return openExternal(context, target)
                                    }
                                }
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.allowFileAccess = false
                                // WebView 默认 UA 带「; wv」标记，CAS/WebVPN 的风控把它当内嵌客户端，
                                // 登录时容易被弹验证码；抹掉 wv 标记，和普通浏览器同一副面孔。
                                settings.userAgentString =
                                    WebSettings.getDefaultUserAgent(context).replace("; wv)", ")")
                                // 网页固定按浅色渲染（不再跟随应用深浅）。只把 WebView 自己的
                                // 底色钉成白色：首帧、过滚回弹、缩放露出的边都不会闪出别的颜色。
                                setBackgroundColor(0xFFFFFFFF.toInt())
                                CookieManager.getInstance().setAcceptCookie(true)
                                // debug 包开 WebView 远程调试：空白页/风控页这类问题要靠 DevTools 协议看真实 URL 和 DOM。
                                val dbg = (context.applicationInfo.flags and
                                    android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                                if (dbg) WebView.setWebContentsDebuggingEnabled(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                // 不再「进来先清干净」：带着上次留下的 Cookie 直接加载，
                                // 多数时候已经是登录态，页面根本不会落到登录页。
                                if (startUrl.isNotBlank()) loadUrl(startUrl)
                                webView = this
                            }
                        },
                    )
            }


            // ------------------------------------------------------ 导入确认
            // 原来点「导入」直接覆盖写库。现在先把改动量摆出来，确认之后才落。
            confirmPreview?.let { preview ->
                AppConfirmDialog(
                    title = "确认导入",
                    subtitle = if (preview.unchanged) {
                        "课表和教务完全一致，导入不会改动任何课程"
                    } else {
                        "手动添加的课程不会被删除"
                    },
                    primaryLabel = "导入",
                    onPrimary = {
                        val single = pendingJw
                        pendingJw = null
                        confirmPreview = null
                        single?.let { (semester, courses) ->
                            vm.importFromJw(semester, courses) { ok ->
                                if (ok) {
                                    onImported()
                                    // 网页导课也补一次考试 / 成绩：会话不一定还在，
                                    // 拿不到就静默放弃，用户仍可手动刷新。
                                    vm.syncExamGradesQuietly(context)
                                }
                            }
                        }
                    },
                    secondaryLabel = "取消",
                    onDismiss = {
                        pendingJw = null
                        confirmPreview = null
                    },
                    onSecondary = {
                        pendingJw = null
                        confirmPreview = null
                    },
                ) {
                    preview.terms.forEach { term ->
                        Text(
                            text = term.semesterName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        Text(
                            text = buildString {
                                append("新增 ${term.plan.added} 门")
                                append(" · 更新 ${term.plan.updated} 门")
                                if (term.plan.removed > 0) append(" · 移除 ${term.plan.removed} 门")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }

        }
    }
}


/**
 * 右上角的「导入」胶囊：与各页顶栏同一套液态玻璃（[LiquidActionButton]）——
 * vibrancy + blur(2dp) + lens(12dp, 24dp) + 库默认高光/阴影 + 4dp 按压缩放 + 跟手光斑。
 *
 * 唯一与纯玻璃不同的是给了一层偏白的表面：这颗按钮浮在网页上面，
 * 网页底色不可控，完全透明的玻璃配黑字在深色页面上会看不见。
 * 白表面留一点透（0.86），底下的网页仍能隐约透上来，玻璃感还在。
 *
 * 点一下 = 一键同步（[importOrRecognize]）：先按学期主动去要，拿不到再退回「识别当前页」。
 * 处理中按钮压暗并换成「导入中」，避免重复点；不用转圈——胶囊太小，转圈会把文字挤没。
 */
@Composable
private fun ImportButton(
    parsing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidActionButton(
        text = if (parsing) "导入中" else "导入",
        onClick = onClick,
        enabled = !parsing,
        surfaceColor = MenuOverlayFill,
        contentColor = InteractionInk,
        modifier = modifier,
    )
}

/**
 * 手动网页导入的一条入口。
 *
 * `url` 是这一步真正打开的地址：校园网是教务的 CAS 登录页，WEBVPN 是微门户上的那份
 * （外面还包着一层 `wfw.gdou.edu.cn/https://jw...`）。`offCampus` 决定要不要注入
 * WebVPN 的路径补丁——两条入口的补丁不一样，混用会把登录票据的跳转改坏。
 */
private data class WebEntry(
    val key: String,
    val label: String,
    val url: String,
    val offCampus: Boolean,
)

