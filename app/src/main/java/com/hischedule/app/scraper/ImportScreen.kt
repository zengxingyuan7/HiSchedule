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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.UnfoldMore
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseMergePreview
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.AppDialog
import com.hischedule.app.ui.components.LiquidActionButton
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.components.RoundBackButton
import com.hischedule.app.ui.components.SuppressGlassRecording
import com.hischedule.app.ui.components.TextActionButton
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.MenuOverlayFill
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONTokener
import com.hischedule.app.ui.MessageCenter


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
 * CAS 登录页（统一身份认证 `authserver/login`）的「准备」：显示账密标签页（默认落在扫码）、
 * 填账号 / 密码 / 可选验证码，再触发页面自己的 `checkNeedCaptcha()`——要不要验证码由
 * 页面 JS 询问服务端决定，结果写进 `window.needCaptcha`。
 *
 * 页面有 4 张同 id 表单（fido / 手机动态码 / 账密 / 扫码），`#username`、`#captcha`、
 * `#captchaImg` 全部重名，**选择器必须限定在 `#pwdFromId` 里**，否则填错表单提交空值。
 * 密码加密（AES + 随机 salt）、`lt` / `execution` 等参数全部由页面自己的 login.js 负责，
 * 这里不做任何加密复刻——页面改版换加密方式也不影响。
 */
private fun casPrepareLoginJs(user: String, password: String, captcha: String): String = """
(function(){
  var u = ${JSONObject.quote(user)};
  var p = ${JSONObject.quote(password)};
  var c = ${JSONObject.quote(captcha)};
  var form = document.querySelector('#pwdFromId');
  if (!form) return 'nofill';
  var pwdDiv = document.querySelector('#pwdLoginDiv');
  if (pwdDiv) pwdDiv.style.display = '';
  var qr = document.querySelector('#qrLoginDiv');
  if (qr) qr.style.display = 'none';
  var cllt = form.querySelector('[name=cllt]');
  if (cllt) cllt.value = 'userNameLogin';
  function set(el, v){
    if (!el) return;
    el.removeAttribute('readonly');
    el.value = v;
    el.dispatchEvent(new Event('input', {bubbles: true}));
    el.dispatchEvent(new Event('change', {bubbles: true}));
  }
  set(form.querySelector('#username'), u);
  set(form.querySelector('#password') || form.querySelector('[name=passwordText]'), p);
  if (c) set(form.querySelector('#captcha'), c);
  if (typeof checkNeedCaptcha === 'function') checkNeedCaptcha();
  return 'prepared';
})()
"""

/**
 * 读取登录页当前状态：要不要验证码、验证码图（同源 `<img>` 画进 canvas 转 dataURL，
 * Cookie 随请求带上，和页面自己看到的是同一张）。`checkNeedCaptcha` 是异步 ajax，
 * 调用方要等一小会儿再跑这条。
 */
private const val CAS_LOGIN_STATE_JS = """
(function(){
  var form = document.querySelector('#pwdFromId');
  if (!form) return JSON.stringify({state: 'nofill'});
  var capDiv = form.querySelector('#captchaDiv');
  var shown = !!(capDiv && capDiv.offsetParent !== null && !capDiv.classList.contains('hide'));
  var need = window.needCaptcha === true || shown;
  var img = null;
  if (need) {
    var el = form.querySelector('#captchaImg');
    if (el && el.complete && el.naturalWidth > 0) {
      try {
        var cv = document.createElement('canvas');
        cv.width = el.naturalWidth;
        cv.height = el.naturalHeight;
        cv.getContext('2d').drawImage(el, 0, 0);
        img = cv.toDataURL('image/png');
      } catch (e) { img = null; }
    }
  }
  return JSON.stringify({state: 'ok', need: need, img: img});
})()
"""

/** 提交登录：触发页面自己的 `#login_submit`，加密、校验、表单提交都归页面 JS 管。 */
private const val CAS_LOGIN_SUBMIT_JS = """
(function(){
  var btn = document.querySelector('#login_submit');
  if (!btn) return 'nobtn';
  // 稍等一下再提交：页面加载完毫秒级提交是典型机器人特征，会被风控盯上。
  setTimeout(function(){ btn.click(); }, 600);
  return 'clicked';
})()
"""

/** 换一张验证码：重设 `src`（带时间戳防缓存），图加载完再跑 [CAS_LOGIN_STATE_JS] 重新抓。 */
private const val CAS_CAPTCHA_REFRESH_JS = """
(function(){
  var form = document.querySelector('#pwdFromId');
  var el = form && form.querySelector('#captchaImg');
  if (!el) return 'noimg';
  el.src = '/authserver/getCaptcha.htl?' + new Date().getTime();
  return 'ok';
})()
"""

/** 读 CAS 提交失败后页面显示的错误文案（「密码错误」「验证码错误」等）。 */
private const val CAS_LOGIN_ERROR_JS = """
(function(){
  var tips = document.querySelectorAll('#showErrorTip');
  for (var i = 0; i < tips.length; i++) {
    var t = (tips[i].textContent || '').trim();
    if (t) return t;
  }
  return '';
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

/** 解析 JS 返回的 {"u":..,"p":..}。 */
private fun readCredentials(raw: String): Pair<String, String>? = runCatching {
    val json = JSONTokener(raw).nextValue() as String
    val obj = JSONTokener(json).nextValue() as JSONObject
    obj.optString("u") to obj.optString("p")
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

@Composable
fun ImportScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onImported: () -> Unit,
    /** 选中的已适配学校：直接进入该校教务页，顶栏不显示地址栏；null 表示自定义网址入口。 */
    school: JwSchool? = null,
    /**
     * 手动网页导入：一进来就露出真实网页，用户在网页上自己登录、自己翻到课表页，
     * 顶栏那颗「导入」抓的是**当前这一页**（旧版认页面那套），不再按学期去调接口。
     *
     * 只有「⋯ → 手动网页导入」那条后路会传 true。它和主路径是两套完全不同的东西：
     * 主路径背后是原生 HTTP 会话，这里背后就是 WebView 本身；把两条混在一起，
     * 用户点了「手动」却看到同步在后台跑，等于没得选。
     *
     * 默认 false：学校卡片进来自动静默同步要「全程不露网页」。
     */
    manualWeb: Boolean = false,
) {
    // 本页有一个 WebView（自带 RenderNode、内容由 RenderThread 异步合成）。
    // AppRoot 为了 dock 的玻璃折射会把整屏内容每帧重录进 GraphicsLayer，WebView 被套在
    // 里面时，部分机型 / WebView 版本会合成出撕裂闪烁（用户反馈「别人的手机进入网页
    // 不停闪屏」）。这一页不需要那份录制（顶栏两颗玻璃都用空采样源、dock 收起），
    // 进入时把开关打开，离开自动关掉。
    SuppressGlassRecording()

    // 已适配学校的入口固定，不需要地址栏；自定义入口没有预置网址，必须靠地址栏自己输。
    val showAddressBar = school == null
    val context = LocalContext.current
    // 记住的自定义入口地址：进入时回填并自动加载；用户点地址栏的 × 就忘掉它。
    // 学校入口不读这条记录，固定走该校 loginUrl。
    var rememberedUrl by remember {
        mutableStateOf(if (school == null) JwLastUrlStore.load(context) else null)
    }

    // ------------------------------------------------------------ 手动网页导入的两个入口
    // 学校登记了两份网页入口：校园网（jw 直连）和 WEBVPN（微门户包裹）。**默认 WEBVPN**：
    // 这条后路多半是在校外、协议又出问题时才走，wfw 在校园网里也开得通；反过来校园网地址
    // 一出校门就连不上，默认它等于先让用户撞一次墙。名字沿用原生「教务系统」页那套，
    // 同一个东西在两页叫两个名只会让人以为自己走错了。
    val webEntries = if (manualWeb && school != null) {
        buildList {
            school.altLoginUrl?.let {
                add(WebEntry("wfw", "WEBVPN", it, offCampus = school.altOffCampus))
            }
            add(WebEntry("campus", "校园网", school.loginUrl, offCampus = false))
        }
    } else {
        emptyList()
    }
    var webEntryKey by remember(school) { mutableStateOf(webEntries.firstOrNull()?.key) }
    val webEntry = webEntries.firstOrNull { it.key == webEntryKey }
    // 校外通道（微门户 wfw）：入口不在教务域名上，需要整套包裹路径修正（见 WFW_PATCH_JS）。
    val offCampus = webEntry?.offCampus ?: (school?.offCampus == true)
    // 学校传该校登录页（手动导入时是当前选中那条入口）；自定义入口回填上次手动打开的地址。
    val startUrl = webEntry?.url ?: school?.loginUrl ?: rememberedUrl.orEmpty()
    val focusManager = LocalFocusManager.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    // 网页一律按浅色渲染，不跟应用深浅走：WebView 的算法深色只改文字和原生控件、
    // 不改页面自己写死的背景，暗色下反而变成「白底白字」（用户实测后要求取消）。
    // 页面是什么样就什么样，这里只补那条布局修补。
    LaunchedEffect(webView) {
        webView?.applyPageCss()
    }
    var parsing by remember { mutableStateOf(false) }

    // ---------------------------------------------------------------- 一键同步（多学期）
    // 「识别」和「同步」的差别就在这一组状态里：识别只认当前页面那一个学期，
    // 同步是按 (xnm, xqm) 主动去要，能一次把往期学期一起拉下来（见 JwTermSync）。
    var syncScanning by remember { mutableStateOf(false) }
    var syncProgress by remember { mutableStateOf<String?>(null) }
    var syncFound by remember { mutableStateOf<List<JwTermSync.Found>>(emptyList()) }
    var syncSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var syncSheetOpen by remember { mutableStateOf(false) }
    // 已经查过几个学年：默认 2 年（4 个学期）。探测是逐学期发请求，扫太宽会让点击后的
    // 等待变长，所以先给两年；只要最老那一学年还有课，[startSync] 会自动再往前扩一轮
    // （页面里有缓存，扩一轮只多两次请求），一直扩到这之上出现空学年或碰到 MAX_SCAN_YEARS。
    var scanYears by remember { mutableStateOf(2) }

    // ---------------------------------------------------------------- 免登录（隐藏网页）
    // 学校入口默认把网页藏起来：登录态靠 Cookie 持久化留在本机，进来先静默加载教务，
    // 能同步就直接弹学期面板（用户 2026-12-09 要求「不需要看见跳转进入的教务系统」）。
    // 只有确实需要人工介入时才把网页露出来：没存过账号密码、登录页有验证码、
    // 要求二次认证、或者自动那一轮什么都没拿到。
    // 自定义入口（school == null）没有固定地址，要用户自己输网址、自己点，一进来就露。
    // 「手动网页导入」进来的（[manualWeb]）同理：这一页的全部意义就是那面网页。
    var webReveal by remember { mutableStateOf(manualWeb || school == null) }
    // 网页是用户自己要看的（点了「手动登录 / 切换账号 / 取消面板」）：
    // 这种情况下登录完成后**不要**把网页重新藏起来，他会觉得页面自己消失了。
    var manualReveal by remember { mutableStateOf(manualWeb) }
    // 遮罩上的状态文案；null 时按阶段用默认值。
    var hiddenNote by remember { mutableStateOf<String?>(null) }
    // 静默那一轮结束了却没拿到任何学期：遮罩换成失败态，给「重试 / 手动登录」两个出口。
    var autoFailed by remember { mutableStateOf(false) }
    // 自动同步失败过几次：允许再试一次，但别在网络不通时无限重试。
    var autoRetries by remember { mutableStateOf(0) }
    // 面板已经用上次缓存的结果弹出来了：这一轮同步只做静默刷新，不动遮罩和按钮。
    var cacheShown by remember { mutableStateOf(false) }
    // 用户点了「导入」但网页还没就绪（还停在登录页 / 正在加载）：记下来，等页面好了自动继续。
    var pendingImport by remember { mutableStateOf(false) }
    // 导课确认卡：课表已经拿到、还没写库。单学期走 [pendingJw]，多学期走 [pendingBatch]，
    // 两者共用同一张预览（[confirmPreview]），确认之后才真正落库。
    var pendingJw by remember { mutableStateOf<Pair<Semester, List<Course>>?>(null) }
    var pendingBatch by remember { mutableStateOf<List<JwTermSync.Bundle>?>(null) }
    var confirmPreview by remember { mutableStateOf<CourseMergePreview?>(null) }
    val confirmScope = rememberCoroutineScope()

    /** 面板的默认勾选：最接近现在的那个学期；对不上就取列表里第一个。 */
    fun defaultSelection(found: List<JwTermSync.Found>): Set<String> {
        if (found.isEmpty()) return emptySet()
        val guess = JwTerm.guess().key
        return setOf(found.firstOrNull { it.term.key == guess }?.term?.key ?: found.first().term.key)
    }

    // 上次同步到的学期列表：进来先把面板弹出来，用户不用对着遮罩等十几秒的扫描。
    // 页面在下面照常加载，加载完走静默刷新（见 onPageFinished 里 cacheShown 的分支）。
    // 自定义入口（school == null）不适用：没有固定地址，也就没有对应学校的缓存可言。
    LaunchedEffect(Unit) {
        if (school == null) return@LaunchedEffect
        // 「手动网页导入」进来的：别拿上次缓存的学期面板盖在网页上，用户是来登录的。
        if (manualWeb) return@LaunchedEffect
        val cached = JwTermCache.load(context) ?: return@LaunchedEffect
        if (!cached.fresh) return@LaunchedEffect
        syncFound = cached.found
        scanYears = cached.years
        syncSelected = defaultSelection(cached.found)
        cacheShown = true
        syncSheetOpen = true
    }

    // 登录页里读到的最后一次输入；登录成功后才落盘，避免存到半截密码。
    var pendingUser by remember { mutableStateOf("") }
    var pendingPass by remember { mutableStateOf("") }
    // 教务对「新设备 / 不可信客户端」会强制二次认证，提示过一次就不再重复弹。
    var mfaHinted by remember { mutableStateOf(false) }
    // 自动登录只试一次：密码错了不能让它在登录页上反复重试，把账号锁了。
    var autoLoginTried by remember { mutableStateOf(false) }
    // ---------------------------------------------------------------- 原生登录卡
    // CAS 登录在 App 内完成，全程不露网页：账号 / 密码 / 验证码都填在玻璃卡里，
    // 提交时注入隐藏 WebView，由页面自己的 login.js 加密并表单提交。
    var loginDialogOpen by remember { mutableStateOf(false) }
    var loginDialogUser by remember { mutableStateOf(JwCredentialStore.user(context)) }
    var loginDialogPass by remember { mutableStateOf("") }
    var loginDialogCaptcha by remember { mutableStateOf("") }
    // 验证码图（data:image/png;base64,...）：null = 不需要验证码 / 还没抓到。
    var loginDialogCaptchaImg by remember { mutableStateOf<String?>(null) }
    var loginDialogMsg by remember { mutableStateOf<String?>(null) }
    var loginDialogBusy by remember { mutableStateOf(false) }
    // 点了登录、正在等结果：页面落回登录页 = 失败（读错误文案、换一张验证码），
    // 落到别的页 = 成功（存密码、关卡、接着自动同步）。
    var loginWatchResult by remember { mutableStateOf(false) }
    // ---------------------------------------------------------------- 登录成功后自动同步
    // 只有「本次进来真的见过登录页」才自动同步：冷启动时如果已经登录着，进来就发请求
    // 会显得自作主张（也可能直接探到旧数据把人吓一跳），那种情况留给用户点「导入」。
    var sawLoginPage by remember { mutableStateOf(false) }
    // 一次会话只自动同步一次；失败/页面又跳走时不会连环触发。
    var autoSynced by remember { mutableStateOf(false) }
    // 每次 onPageFinished 自增，用来判断「我等的那 1.5 秒里页面有没有又跳走」。
    var pageSeq by remember { mutableStateOf(0) }
    // 顶部地址栏：默认显示登录入口，随网页跳转同步；用户正在编辑（有焦点）时不去覆盖他的输入。
    var addressText by remember { mutableStateOf(startUrl) }
    var addressFocused by remember { mutableStateOf(false) }
    // 顶栏那颗通道菜单开着没有（只在手动网页导入、且真的有两个入口时才有这颗）。
    var showWebEntries by remember { mutableStateOf(false) }

    fun toast(text: String) {
        MessageCenter.post(text)
    }

    /**
     * 换一条网页入口。
     *
     * 换的是**网址本身**（校园网 jw / WEBVPN 的 wfw 包裹地址），不是某个开关：两条入口
     * 域名不同、路径补丁不同、Cookie 也不同域，所以切换等于重开一台 WebView（见下面
     * `key(webEntry?.key)`）。Cookie 不清——两边各自留各自的登录态，切回来不用重登。
     *
     * 上一轮的识别结果不能带过来：那是另一个域上的页面得出的东西，解析中/失败态/
     * 等待导入的标记全部复位。
     */
    fun switchWebEntry(key: String) {
        if (key == webEntry?.key) return
        webEntryKey = key
        parsing = false
        autoSynced = false
        sawLoginPage = false
        pendingImport = false
        autoFailed = false
        hiddenNote = null
    }

    /**
     * 清除登录数据：Cookie、登录态、记住的账号密码，连同 WebView 的缓存 / localStorage / 表单 / 历史。
     *
     * 两个调用点：用户主动点「切换账号」，以及**「手动网页导入」这一页离开时**（`manualWeb`，
     * 见下方 `DisposableEffect`）——那是一条临时后路，退出就该清干净。
     * 已适配学校的主路径不经过这一页，所以不会再出现「每次进来都要重新登录」。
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
     * 一键同步：先按 `(xnm, xqm)` 逐个学年学期探一遍，把有课的列成面板让用户勾。
     *
     * 拿到候选就开面板；一个都没拿到（页面不在正方、没登录到教务、接口地址不在候选里）
     * **原地退回 [recognize]**——旧通路至少还认当前页，不让用户卡在死路上。
     * 登录成功后自动触发的那次例外（`fallbackToRecognize = false`）：那时候用户什么都
     * 没点，失败了不该再探一遍当前页、更不该弹一堆提示。
     *
     * @param years 往前查几个学年。只要最老那一学年还有课，会自己再往前扩一轮。
     * @param fallbackToRecognize 探不到学期时是否退回「识别当前页」。
     * @param refresh 静默刷新：只在后台把学期列表换新，不碰遮罩、按钮和勾选状态。
     *   面板已经用缓存弹出来了（[cacheShown]）时走这条路。
     */
    fun startSync(years: Int, fallbackToRecognize: Boolean = true, refresh: Boolean = false) {
        val page = webView
        if (page == null) {
            // 静默刷新没有按钮态可言，出错也不用提示。
            return
        }
        if (looksLikeLoginPage(page.url.orEmpty())) {
            // 静默模式下用户根本看不到网页，叫「在下面登录」是句废话：直接把网页露出来。
            // 刷新那一轮什么都不做：登录完成后 onPageFinished 会再触发一次。
            if (refresh) return
            webReveal = true
            hiddenNote = null
            toast("请先登录教务")
            return
        }
        if (!refresh) {
            parsing = true
            syncScanning = true
            syncProgress = null
        }
        scanYears = years
        val terms = JwTerm.recent(years = years)
        JwTermSync.scan(
            page = page,
            terms = terms,
            onProgress = { done, total ->
                if (!refresh) syncProgress = "正在查找学期 $done/$total"
            },
            onDone = { found ->
                // 最老那一学年都还有课，说明再往前还有东西：自动往前扩一轮。
                // 页面里 `__hsCache` 跨轮次保留，这一轮只会真的请求新多出来的两个学期，
                // 扩到「更早的学年一门课都没有」就停 —— 等价于按入学年份扫，但不用先知道入学年份。
                val oldest = terms.minOfOrNull { it.startYear }
                val hasOlder = oldest != null && found.any { it.term.startYear == oldest }
                if (hasOlder && years < MAX_SCAN_YEARS) {
                    startSync(years + 1, fallbackToRecognize, refresh)
                    return@scan
                }
                if (refresh) {
                    // 静默刷新：面板可能已经被用户操作着了，只把列表换成最新的，
                    // 勾选里对得上的保留、对不上的丢掉；空手而归就保留缓存，别把面板清空。
                    if (found.isNotEmpty()) {
                        syncFound = found
                        syncSelected = syncSelected
                            .filter { key -> found.any { it.term.key == key } }
                            .toSet()
                            .ifEmpty { defaultSelection(found) }
                        JwTermCache.save(context, found, years)
                    }
                    return@scan
                }
                parsing = false
                syncScanning = false
                syncProgress = null
                when {
                    found.isEmpty() ->
                        // 一个都没拿到：手动点的那次退回「识别当前页」，不让用户卡在死路上；
                        // 静默自动那次不退回（用户什么都没点，别自作主张弹提示），
                        // 先原地再试一次，还不行才换成遮罩上的失败态。
                        if (fallbackToRecognize) {
                            recognize()
                        } else if (autoRetries < 1) {
                            autoRetries += 1
                            hiddenNote = "没连上，再试一次…"
                            page.postDelayed(
                                { startSync(years, fallbackToRecognize = false) },
                                1200,
                            )
                        } else {
                            autoFailed = true
                        }

                    else -> {
                        autoFailed = false
                        autoRetries = 0
                        // 重扫时保留已经勾上的（可能只是往前扩了一轮），首次给一个默认值：
                        // 最接近现在的那个学期。
                        val kept = syncSelected
                            .filter { key -> found.any { it.term.key == key } }
                            .toSet()
                        syncSelected = kept.ifEmpty { defaultSelection(found) }
                        syncFound = found
                        // 存一份给下次进来用：面板立刻能弹出来，不用再等一轮扫描。
                        JwTermCache.save(context, found, years)
                        cacheShown = true
                        syncSheetOpen = true
                    }
                }
            },
        )
    }

    /** 勾完学期后逐个取课表（优先走扫描时的缓存），凑齐再一次性入库。 */
    fun importSelected() {
        val page = webView ?: return
        val picked = syncFound.filter { it.term.key in syncSelected }
        if (picked.isEmpty()) return
        // 面板可能是用缓存直接弹出来的，而网页还在登录 / 还没加载完：
        // 这时候发请求必然打空。记一笔，等页面真的就绪（onPageFinished）自动接着导入，
        // 不用用户再点一次 —— 否则就是「点了导入没反应」。
        if (page.url.isNullOrBlank() || looksLikeLoginPage(page.url.orEmpty())) {
            // 记一笔，网页就绪后自动接着导入；不再提示「正在登录」——
            // 露出的网页本身就在说这件事。
            pendingImport = true
            return
        }
        syncSheetOpen = false
        parsing = true
        val bundles = mutableListOf<JwTermSync.Bundle>()

        fun deliver() {
            parsing = false
            if (bundles.isEmpty()) {
                toast("没取到课表")
                return
            }
            confirmScope.launch {
                confirmPreview = vm.previewJwImport(bundles.map { it.semester to it.courses })
                pendingBatch = bundles.toList()
            }
        }

        // 串行取：一次只发一个请求，教务不容易掐会话，失败率明显低。
        // 单个学期失败就跳过它，不让一个空学期把整批拖垮。
        fun next(index: Int) {
            if (index >= picked.size) {
                deliver()
                return
            }
            JwTermSync.take(
                page = page,
                term = picked[index].term,
                onResult = { bundle ->
                    bundles += bundle
                    next(index + 1)
                },
                onFail = { reason ->
                    android.util.Log.w("JwTermSync", "take ${picked[index].term.key} failed: $reason")
                    next(index + 1)
                },
            )
        }
        next(0)
    }

    /**
     * 顶栏那颗胶囊按下之后干什么，两条路分开走：
     *
     *  - **手动网页导入**（[manualWeb]）：用户已经在网页上自己登录、自己翻到课表页，
     *    这里只做一件事——认当前这一页（[recognize]，旧版那套）。绝不调 [startSync]：
     *    那套是按学期去要数据的新接口，用户点「手动」就是想自己看着办，后台再跑一遍
     *    同步只会在面板里冒出他根本没翻到的学期。
     *  - 其它情况（学校卡片进来的自动路径）：先试一键同步，失败再退回当前页识别。
     */
    fun importOrRecognize() {
        // 正在取的时候再点直接忽略：按钮本身已经在转，不再另弹一句「正在获取」。
        if (parsing || syncScanning) return
        if (manualWeb) {
            recognize()
            return
        }
        startSync(scanYears)
    }

    /**
     * 填表并判定要不要验证码。`checkNeedCaptcha` 是页面里的异步 ajax：
     * 填完值等 700ms 再读状态（[CAS_LOGIN_STATE_JS]），结果回主线程回调。
     * [found] = 页面还是 CAS 登录页且表单在；false 多半是期间跳走了
     * （可能本来就登录有效），调用方什么都别做，交给页面加载回调重新判断。
     */
    fun loginPrepare(
        page: WebView,
        user: String,
        pass: String,
        captcha: String,
        onState: (found: Boolean, need: Boolean, img: String?) -> Unit,
    ) {
        page.evaluateJavascript(casPrepareLoginJs(user, pass, captcha)) { raw ->
            val ok = runCatching { JSONTokener(raw).nextValue() as? String == "prepared" }
                .getOrDefault(false)
            if (!ok) {
                onState(false, false, null)
                return@evaluateJavascript
            }
            page.postDelayed({
                page.evaluateJavascript(CAS_LOGIN_STATE_JS) { raw2 ->
                    val obj = runCatching { JSONObject(raw2) }.getOrNull()
                    if (obj?.optString("state") != "ok") {
                        onState(false, false, null)
                        return@evaluateJavascript
                    }
                    val need = obj.optBoolean("need")
                    val img = obj.optString("img")
                        .takeIf { it.isNotBlank() && it != "null" }
                    onState(true, need, img)
                }
            }, 700)
        }
    }

    /** 换一张验证码图（CAS 的验证码是一次性的，用错一次就得换），顺带把提示挂到卡里。 */
    fun refreshLoginCaptcha(page: WebView, message: String?) {
        loginDialogMsg = message
        loginDialogCaptcha = ""
        page.evaluateJavascript(CAS_CAPTCHA_REFRESH_JS) { _ ->
            page.postDelayed({
                page.evaluateJavascript(CAS_LOGIN_STATE_JS) { raw2 ->
                    val obj = runCatching { JSONObject(raw2) }.getOrNull()
                    loginDialogCaptchaImg = obj?.optString("img")
                        ?.takeIf { it.isNotBlank() && it != "null" }
                }
            }, 500)
        }
    }

    /**
     * 登录一次：填值 → 判验证码 → 触发页面提交 → 等结果。
     * 结果判定不在函数里：提交后 [loginWatchResult] 置 true，
     * 页面落到非登录页（成功）或登录页（失败）时由 WebViewClient 的回调收尾。
     * [fromDialog] = 用户在原生登录卡里点的「登录」（要验证码时提示语落在卡里），
     * false = 后台静默自动登录（此时已由调用方确认不要验证码）。
     */
    fun casLogin(page: WebView, user: String, pass: String, captcha: String, fromDialog: Boolean) {
        if (fromDialog) loginDialogBusy = true
        loginPrepare(page, user, pass, captcha) { found, need, img ->
            when {
                // 页面在等待期间跳走了（有效会话直接进了系统）：这次登录自动落空。
                !found -> {
                    loginDialogBusy = false
                }
                // 要验证码但还没填：把图放进卡里，让用户输完再点一次登录。
                need && captcha.isBlank() -> {
                    loginDialogBusy = false
                    loginDialogCaptchaImg = img
                    loginDialogMsg = null
                    loginDialogOpen = true
                    if (img != null) {
                        toast("请输入图片验证码")
                    } else {
                        // 验证码图抓不出来（页面改版、跨域限制）：退回露网页的老路。
                        webReveal = true
                        hiddenNote = null
                        toast("请在页面内完成验证码登录")
                    }
                }
                else -> {
                    loginWatchResult = true
                    page.evaluateJavascript(CAS_LOGIN_SUBMIT_JS) { _ -> }
                    // 8 秒还在原地：多半是密码错等页面校验（或 WAF 拦了），
                    // 换一张验证码等用户重来，别让「登录中…」一直挂着。
                    page.postDelayed({
                        if (loginWatchResult) {
                            loginWatchResult = false
                            loginDialogBusy = false
                            loginDialogOpen = true
                            refreshLoginCaptcha(page, "没有登录成功，请检查账号密码后重试")
                        }
                    }, 8000)
                }
            }
        }
    }

    /**
     * 掉线回到登录页时的静默登录入口：有记住的账号密码就后台填表提交（网页全程藏着）；
     * 页面要求验证码就把验证码图抓出来放进原生登录卡，用户在卡里输几位码，依然不露网页；
     * 没存过账号密码才弹原生登录卡让用户填一次（这次输完会记住，之后就全自动）。
     *
     * 加密与提交全部交给页面自己的 login.js（见 [casPrepareLoginJs]）。
     */
    fun autoLoginIfPossible(wv: WebView) {
        // 「手动网页导入」进来的：用户在页面上自己填，别再代填、也别弹登录卡。
        if (manualWeb) return
        if (autoLoginTried) return
        autoLoginTried = true
        val user = JwCredentialStore.user(context)
        val pass = JwCredentialStore.password(context)
        if (user.isBlank() || pass.isBlank()) {
            // 没存过账号密码：弹原生登录卡。学号可能有半截记录（上次只存到一半），先填回去。
            loginDialogOpen = true
            loginDialogMsg = null
            loginPrepare(wv, user, "", captcha = "") { found, need, img ->
                if (found && need) loginDialogCaptchaImg = img
            }
            return
        }
        loginPrepare(wv, user, pass, captcha = "") { found, need, img ->
            when {
                // 期间页面跳走了（可能本来就有有效会话）：交给加载回调重新判断。
                !found -> Unit
                need -> {
                    // 要验证码：图抓到了就放原生卡里让人输；抓不到（页面改版）才退回露网页的老路。
                    if (img != null) {
                        loginDialogCaptchaImg = img
                        loginDialogMsg = null
                        loginDialogOpen = true
                    } else {
                        webReveal = true
                        hiddenNote = null
                    }
                }
                else -> casLogin(wv, user, pass, captcha = "", fromDialog = false)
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
        // 网页还没建好时点了也没处打开，直接忽略（输入框和记录都已经更新，重进即可）。
        if (page == null) return
        page.loadUrl(url)
    }

    // 系统返回手势走浏览器直觉：先在网页历史里后退一级，退到底了才退出导课页。
    // 顶栏返回圆钮是「直接退出本页」，两级出口各管一件事，不会误退。
    // 网页藏着的时候没有「后退网页」这回事，直接退出本页。
    BackHandler(enabled = true) {
        val wv = webView
        if (webReveal && wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

    // 面板开着时，返回手势 = 「这次不导入」：关掉面板并退出导课页（和遮罩、取消同一路）。
    // 不能只把面板关掉：面板一关网页就是藏着的，而这一轮扫描已经结束，遮罩会停在
    // 「正在连接教务…」上再也不动 —— 用户会以为卡死。这一页的唯一目的就是导入，
    // 不想导入就该干净地回课表，而不是被扔进那个要加载一分钟的教务门户。
    // 必须注册在上面那条之后：同一时刻只有一个 BackHandler 生效，后注册的优先。
    BackHandler(enabled = syncSheetOpen) {
        syncSheetOpen = false
        onBack()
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

    // 离开这一页时：
    //  - 「手动网页导入」（[manualWeb]）是协议被学校改掉时的临时后路，用完不留痕——Cookie、
    //    localStorage、表单、历史、记住的账号密码一起清掉（[clearLoginData]），
    //    免得下一次进来还顶着上一个人的网页登录态，也免得这份数据跟原生那套互相干扰。
    //  - 其它情况（理论上现在没有）保持原来的免登录行为，只把 Cookie 强制落盘一次，
    //    进程随后被系统杀掉时最新的会话票也不会丢。
    DisposableEffect(manualWeb) {
        onDispose {
            if (manualWeb) {
                clearLoginData()
            } else {
                runCatching { CookieManager.getInstance().flush() }
            }
        }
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
                                }
                            },
                            // 地址栏被网页 URL 同步填满时靠文字显示；文字空了但记录还在时也要能清。
                            showClear = addressText.isNotEmpty() || rememberedUrl != null,
                            onFocus = { addressFocused = it },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        ImportButton(parsing = parsing, onClick = { importOrRecognize() })
                    }
                } else if (manualWeb) {
                    // 手动网页导入：中间写「现在打开的是哪条入口」，右侧一个竖起来的「<>」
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
                                    text = webEntry?.label ?: "网页导入",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                )
                                if (canSwitch) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        // 上下两个尖角：点的东西在下面，不是「前进/后退」。
                                        imageVector = Icons.Outlined.UnfoldMore,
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
                                            checked = entry.key == webEntry?.key,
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
                        ImportButton(
                            parsing = parsing,
                            onClick = { importOrRecognize() },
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
            // 通道一换就重开一台 WebView：两条入口域名不同，而要注入的路径补丁
            // （offCampus）在 WebViewClient 创建时就被闭包固化了，重建比让闭包去读状态
            // 更不容易出错。Cookie 是全局共享的，重建不丢另一条的登录态。
            key(webEntry?.key) {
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
                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: android.graphics.Bitmap?
                                    ) {
                                        // 新的主文档开始加载：上一次的失败提示不该留到这一次，
                                        // 否则「重试」按下后那行红字会一直挂到下一轮结果出来。
                                        autoFailed = false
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
                                            JwCredentialStore.save(context, pendingUser, pendingPass)
                                            pendingUser = ""
                                            pendingPass = ""
                                        }
                                        // 原生登录卡提交成功（落到非登录页）：存密码、关卡，
                                        // 接着的自动同步由 onPageFinished 的非登录分支接管。
                                        if (loginWatchResult && !looksLikeLoginPage(target)) {
                                            loginWatchResult = false
                                            loginDialogBusy = false
                                            loginDialogOpen = false
                                            loginDialogMsg = null
                                            loginDialogCaptchaImg = null
                                            loginDialogCaptcha = ""
                                            val u = loginDialogUser
                                            val p = loginDialogPass
                                            loginDialogPass = ""
                                            if (u.isNotBlank() && p.isNotBlank()) {
                                                JwCredentialStore.save(context, u, p)
                                            }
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

                                    // 内容第一次可见之前就挂上页面修补，别让空挂载点先把页面
                                    // 顶高再缩回来。onPageFinished 里还会再挂一次兜底。
                                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                                        super.onPageCommitVisible(view, url)
                                        view?.applyPageCss()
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
                                        // 页面重载后 style 会跟着文档一起消失，每次加载完再挂一次。
                                        view?.applyPageCss()
                                        val target = url.orEmpty()
                                        pageSeq += 1
                                        val seq = pageSeq
                                        // 二次认证页正文基本是空的（要企业微信动态码），
                                        // 不给提示的话用户只会看到一片空白，以为卡死。
                                        // 而且动态码只能人来看手机，网页必须露出来。
                                        if (!mfaHinted && target.contains("reAuth", true)) {
                                            mfaHinted = true
                                            webReveal = true
                                            toast("教务要求二次认证，请按页面提示完成")
                                        }
                                        // 掉回登录页：有记住的账号密码就静默填表提交（网页藏着），
                                        // 没有才把网页露出来让用户手输。
                                        val isLogin = looksLikeLoginPage(target)
                                        if (isLogin) {
                                            sawLoginPage = true
                                            hiddenNote = "正在登录教务…"
                                            if (loginWatchResult) {
                                                // 原生登录卡提交后又落回登录页 = 失败：
                                                // 读页面错误文案、换一张验证码，留在卡里让用户改。
                                                loginWatchResult = false
                                                loginDialogBusy = false
                                                loginDialogOpen = true
                                                view?.evaluateJavascript(CAS_LOGIN_ERROR_JS) { raw ->
                                                    val err = runCatching {
                                                        JSONTokener(raw).nextValue() as? String
                                                    }.getOrNull().orEmpty()
                                                    val page = webView
                                                    if (page != null) {
                                                        refreshLoginCaptcha(
                                                            page,
                                                            err.ifBlank { "登录失败，请检查账号密码" },
                                                        )
                                                    }
                                                }
                                                return
                                            }
                                            autoLoginIfPossible(view ?: return)
                                        } else {
                                            // 登录成功：网页是自动打开的（用户没主动要看）就重新藏回去，
                                            // 别把人扔进教务系统里看它几十秒的 AJAX 慢慢填内容。
                                            if (sawLoginPage && !manualReveal) webReveal = false
                                            // 用户点过「导入」但那时网页还没就绪：现在可以真取了。
                                            if (pendingImport) {
                                                pendingImport = false
                                                autoSynced = true
                                                importSelected()
                                                return
                                            }
                                            // 手动网页导入只在用户点「导入」时才动手：
                                            // 这一页进来自动跑一遍同步，会在用户还没翻到课表页时
                                            // 就把学期面板盖到网页上，把「自己登录自己选」变成假的。
                                            if (!manualWeb && !autoSynced &&
                                                !target.contains("reAuth", true) &&
                                                (sawLoginPage || school != null || cacheShown)
                                            ) {
                                                // 拿到非登录页 = 会话有效。几条路都直接拉学期列表：
                                                // 刚登录完（sawLoginPage）、靠旧 Cookie 冷启动
                                                // （school != null）、面板已经用缓存弹出来（cacheShown）。
                                                // 等一会儿再动手：CAS 票据落地后常还有一次 302，立刻发请求
                                                // 会被新导航打断（fetch 随文档一起没了）；期间又跳走就放弃这一轮，
                                                // 让下一个 onPageFinished 重新决定。刚登录完的那条链更长，多等一拍。
                                                val wait = if (sawLoginPage) 1500L else 600L
                                                view?.postDelayed({
                                                    if (pageSeq != seq) return@postDelayed
                                                    val now = view.url.orEmpty()
                                                    if (looksLikeLoginPage(now)) return@postDelayed
                                                    autoSynced = true
                                                    if (cacheShown) {
                                                        // 面板已经弹着了：后台刷新，不打扰用户。
                                                        startSync(scanYears, refresh = true)
                                                    } else {
                                                        hiddenNote = "正在获取学期列表…"
                                                        startSync(scanYears, fallbackToRecognize = false)
                                                    }
                                                }, wait)
                                            }
                                        }
                                    }

                                    // 主文档根本没打开（断网、网关挡了、域名解析失败）时不会走
                                    // onPageFinished，遮罩会一直停在「正在连接教务…」。这里把
                                    // 状态翻成失败态，用户至少能看到「重试 / 手动登录」。
                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: android.webkit.WebResourceError?,
                                    ) {
                                        if (request?.isForMainFrame != true) return
                                        // 只有「真的连不上」才算失败。跳转链里被取消的那一次
                                        // （ERR_ABORTED 之类）也会回调到这里，当成失败会让遮罩
                                        // 在登录途中闪一下红色文案。
                                        val real = setOf(
                                            WebViewClient.ERROR_UNKNOWN,
                                            WebViewClient.ERROR_HOST_LOOKUP,
                                            WebViewClient.ERROR_CONNECT,
                                            WebViewClient.ERROR_IO,
                                            WebViewClient.ERROR_TIMEOUT,
                                        )
                                        if (error?.errorCode !in real) return
                                        hiddenNote = null
                                        autoFailed = true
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
                                settings.databaseEnabled = true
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

            // 静默阶段盖在网页上的一层：WebView 照常满屏加载（视口、布局、脚本全部正常），
            // 只是被这层挡住看不见——用户只看得到一句进度，看不到教务系统。
            // 为什么不是把 WebView 缩成 1dp：视口按真实尺寸算，缩到极小会让靠 100vh 撑高的
            // 页面塌成一条，按容器宽度初始化布局的登录页脚本也会直接报错。
            if (!webReveal) {
                ImportSilentCover(
                    note = syncProgress
                        ?: hiddenNote
                        ?: if (autoFailed) "没能自动获取课表" else "正在连接教务…",
                    failed = autoFailed && !syncScanning,
                    onRetry = {
                        autoFailed = false
                        hiddenNote = "正在连接教务…"
                        autoSynced = false
                        // 自动登录那轮失败过的话允许再来一次。
                        autoLoginTried = false
                        webView?.reload()
                    },
                    // 手动登录：打开原生登录卡（账号/密码/验证码都在 App 里填），
                    // 不再把教务网页露出来——网页只在「切换账号」或验证码图抓不到时才露。
                    onManual = {
                        loginDialogOpen = true
                        loginDialogMsg = null
                    },
                    // 换号：把 Cookie / 记住的密码一起清掉，回登录页重新登。
                    // 只在失败态露出，平时不拿这颗按钮打扰人。
                    onSwitchAccount = {
                        manualReveal = true
                        webReveal = true
                        autoFailed = false
                        hiddenNote = null
                        autoLoginTried = false
                        autoSynced = false
                        JwTermCache.clear(context)
                        clearLoginData { webView?.loadUrl(startUrl) }
                    },
                )
            }

            // 一键同步的「选择学期」面板：与原生「教务系统」页共用同一个外层宿主面板，
            // 两块板的圆角、留白、按钮和玻璃质感完全一致（见 HostedTermSyncSheet）。
            HostedTermSyncSheet(
                open = syncSheetOpen,
                scanning = syncScanning,
                progress = syncProgress,
                found = syncFound,
                selected = syncSelected,
                // 与原生导课页同一条判断（共用 MAX_SCAN_YEARS），两页的面板行为一致。
                canScanMore = !syncScanning && scanYears < MAX_SCAN_YEARS,
                onToggle = { key ->
                    syncSelected =
                        if (key in syncSelected) syncSelected - key else syncSelected + key
                },
                onScanMore = { startSync(scanYears + 1) },
                // 取消 = 这次不导入：关掉面板直接退出导课页，不写库、也不把网页露出来
                // （露出来就是那个要加载几十秒的教务门户）。
                onDismiss = {
                    syncSheetOpen = false
                    onBack()
                },
                onClosed = { syncSheetOpen = false },
                onConfirm = { importSelected() },
                // 这一页平时不录 WebView；面板开着的那一阵临时恢复，才有真采样玻璃。
                forceRecording = true,
            )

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
                        val batch = pendingBatch
                        pendingJw = null
                        pendingBatch = null
                        confirmPreview = null
                        when {
                            single != null -> vm.importFromJw(single.first, single.second) { ok ->
                                if (ok) onImported()
                            }

                            batch != null -> vm.importFromJwBatch(batch) { ok ->
                                if (ok) onImported()
                            }
                        }
                    },
                    secondaryLabel = "取消",
                    onDismiss = {
                        pendingJw = null
                        pendingBatch = null
                        confirmPreview = null
                    },
                    onSecondary = {
                        pendingJw = null
                        pendingBatch = null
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

            // CAS 原生登录卡：账号 / 密码 / 验证码都在 App 里填，提交时注入隐藏 WebView、
            // 由页面自己的 login.js 加密并表单提交——用户全程看不到教务网页。
            if (loginDialogOpen) {
                AppDialog(
                    title = "登录教务",
                    subtitle = "密码经系统安全芯片加密保存在本机，仅用于登录教务",
                    onDismiss = {
                        loginDialogOpen = false
                        loginDialogBusy = false
                        loginWatchResult = false
                        // 取消 = 这次不登了：遮罩转成失败态，留「重试 / 手动登录 / 切换账号」，
                        // 不让人对着「正在登录教务…」的假进度发呆。
                        autoFailed = true
                        hiddenNote = null
                    },
                    buttons = {
                        TextActionButton(
                            text = "取消",
                            onClick = {
                                loginDialogOpen = false
                                loginDialogBusy = false
                            },
                            contentColor = TextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        TextActionButton(
                            text = if (loginDialogBusy) "登录中…" else "登录",
                            enabled = !loginDialogBusy &&
                                loginDialogUser.isNotBlank() &&
                                loginDialogPass.isNotBlank(),
                            onClick = {
                                val page = webView ?: return@TextActionButton
                                casLogin(
                                    page = page,
                                    user = loginDialogUser.trim(),
                                    pass = loginDialogPass,
                                    captcha = loginDialogCaptcha.trim(),
                                    fromDialog = true,
                                )
                            },
                            emphasized = true,
                            modifier = Modifier.weight(1f),
                        )
                    },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LoginField(
                            value = loginDialogUser,
                            onValueChange = { loginDialogUser = it },
                            placeholder = "学号",
                        )
                        LoginField(
                            value = loginDialogPass,
                            onValueChange = { loginDialogPass = it },
                            placeholder = "密码",
                            password = true,
                        )
                        if (loginDialogCaptchaImg != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                LoginField(
                                    value = loginDialogCaptcha,
                                    onValueChange = { loginDialogCaptcha = it },
                                    placeholder = "验证码",
                                    modifier = Modifier.weight(1f),
                                )
                                val captchaBitmap = remember(loginDialogCaptchaImg) {
                                    loginDialogCaptchaImg?.let(::decodeCaptchaBitmap)
                                }
                                if (captchaBitmap != null) {
                                    Image(
                                        bitmap = captchaBitmap,
                                        contentDescription = "验证码，点击更换",
                                        modifier = Modifier
                                            .height(44.dp)
                                            .clickable {
                                                webView?.let { refreshLoginCaptcha(it, null) }
                                            },
                                    )
                                }
                            }
                        }
                        if (loginDialogMsg != null) {
                            Text(
                                text = loginDialogMsg.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 静默阶段盖在 WebView 上的一层：一句进度 + 一个「手动登录」出口。
 *
 * 网页在下面照常满屏加载（视口、布局、脚本都按真实尺寸跑），这层只负责挡住它。
 * 失败态（自动那一轮什么都没拿到）多给一颗「重试」；任何状态下都留「手动登录」，
 * 免得自动路径卡住时用户没有别的路可走。
 *
 * 用 [AppBackground] 实底而不是半透明：这一层的职责就是「别让人看见网页」。
 */
/**
 * 原生登录卡里的输入框：和地址栏同一套中性灰底样式（无描边、12dp 圆角），
 * 高度矮一档（44dp）适配玻璃卡的内边距。
 */
@Composable
private fun LoginField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
        visualTransformation =
            if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else KeyboardType.Ascii,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
        cursorBrush = SolidColor(Accent),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(InteractionPale)
            .padding(horizontal = 12.dp),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                    )
                }
                inner()
            }
        },
    )
}

/** CAS 验证码 dataURL（`data:image/png;base64,...`）→ Compose ImageBitmap；解不出来返回 null。 */
private fun decodeCaptchaBitmap(dataUrl: String): ImageBitmap? {
    val b64 = dataUrl.substringAfter("base64,", "")
    if (b64.isEmpty()) return null
    return runCatching {
        val bytes = android.util.Base64.decode(b64, android.util.Base64.NO_WRAP)
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()
    }.getOrNull()
}

@Composable
private fun ImportSilentCover(
    note: String,
    failed: Boolean,
    onRetry: () -> Unit,
    onManual: () -> Unit,
    onSwitchAccount: () -> Unit,
) {
    val background = AppBackground
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                color = if (failed) TextPrimary else TextSecondary,
            )
            if (failed) {
                Spacer(Modifier.height(20.dp))
                // 与「导入」同一颗玻璃胶囊：这一层已经全是玻璃语言，不再出现黑底实心按钮。
                LiquidActionButton(
                    text = "重试",
                    onClick = onRetry,
                    surfaceColor = MenuOverlayFill,
                    contentColor = InteractionInk,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SilentCoverAction(text = "手动登录", onClick = onManual)
                if (failed) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    SilentCoverAction(text = "切换账号", onClick = onSwitchAccount)
                }
            }
        }
    }
}

/** 遮罩上的次要动作：小灰字，不用胶囊——这一层不该有「主按钮」的气势。 */
@Composable
private fun SilentCoverAction(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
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

