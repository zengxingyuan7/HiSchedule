package com.gdou.schedule.scraper

import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.WifiOff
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gdou.schedule.ui.ScheduleViewModel
import com.gdou.schedule.ui.components.PageTopBar
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.json.JSONTokener

/**
 * 教务系统课表页地址（已是最终地址）。
 * 未登录时打开会被教务重定向到登录页，登录后再点一次即可。
 */
private const val JW_SCHEDULE_URL =
    "https://jw.gdou.edu.cn/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151&layout=default"

/** 教务入口，未登录会被 CAS 重定向到这里登录。 */
private const val JW_LOGIN_URL = "https://jw.gdou.edu.cn"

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

/** 已进入课表页的粗略判断，避免重复跳转。 */
private fun looksLikeSchedulePage(url: String): Boolean {
    val u = url.lowercase()
    return u.contains("xskbcx") || u.contains("kbcx") || u.contains("kbxx")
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

/**
 * 课表是否已经真正渲染出来（不是「结构存在」）。
 *
 * 教务页面进来时只有表格框架，课程块要点「查询」才异步拉下来，
 * 所以只看 `kbcontent` 会拿到一张空表。这里要求能看到真实课程块或列表视图单元格。
 */
private fun appearsSchedulePage(html: String): Boolean =
    html.contains("timetable_con", ignoreCase = true) ||
        html.contains("id=\"jc_", ignoreCase = true)

/** 页面是课表页，但课程还没被拉下来。 */
private fun scheduleNotEmpty(html: String): Boolean =
    html.contains("class=\"timetable_con", ignoreCase = true) ||
        html.contains("u class=\"title", ignoreCase = true)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onImported: () -> Unit,
) {
    val context = LocalContext.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    var parsing by remember { mutableStateOf(false) }
    // WebView 内部还能不能后退：教务系统里点错链接时，要让用户回得去。
    var webCanGoBack by remember { mutableStateOf(false) }
    // 「保持登录」开关：开了才持久化登录 Cookie，掉线时还会用记住的账号密码自动填回；默认关。
    var keepLoginEnabled by remember { mutableStateOf(JwCredentialStore.isEnabled(context)) }
    // 主框架加载失败时的提示文案；非空即认为「网页没打开」，盖一层检查网络的卡片。
    var loadError by remember { mutableStateOf<String?>(null) }
    // 登录页里读到的最后一次输入；登录成功后才落盘，避免存到半截密码。
    var pendingUser by remember { mutableStateOf("") }
    var pendingPass by remember { mutableStateOf("") }
    // 教务对「新设备 / 不可信客户端」会强制二次认证，提示过一次就不再重复弹。
    var mfaHinted by remember { mutableStateOf(false) }
    // 自动登录只试一次：密码错了不能让它在登录页上反复重试，把账号锁了。
    var autoLoginTried by remember { mutableStateOf(false) }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    fun clearSession() {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            webView?.clearCache(true)
        }
    }

    /** 退出登录：清 Cookie 与本地登录态，但保留「记住的账号密码」。 */
    fun logout() {
        clearSession()
        JwSessionStore.clear(context)
        pendingUser = ""
        pendingPass = ""
        webView?.loadUrl(JW_LOGIN_URL)
        toast("已退出登录")
    }

    /** 识别后直接覆盖对应学期并返回周课表，不再经过识别结果校对页。 */
    fun recognize() {
        if (parsing) return
        val page = webView
        if (page == null) {
            toast("网页还没加载好，稍等一下再试")
            return
        }
        if (!looksLikeSchedulePage(page.url.orEmpty()) && looksLikeLoginPage(page.url.orEmpty())) {
            toast("还没登录：请先登录教务系统")
            return
        }
        parsing = true
        page.evaluateJavascript(JwParser.CAPTURE_JS) { raw ->
            val html = runCatching { JSONTokener(raw).nextValue() as String }.getOrDefault(raw)
            // 课表还没把课程拉下来：把选择权交给用户，不替他点「查询」。
            // 他要哪一学期、要不要点查询，都在教务页面上自己定。
            if (!scheduleNotEmpty(html)) {
                parsing = false
                if (appearsSchedulePage(html)) {
                    toast("课表还是空的：请在上方点「查询」把课程加载出来，再识别")
                } else {
                    toast("还没进入课表页，请先登录教务系统")
                }
                return@evaluateJavascript
            }
            val term = JwParser.parseSemester(html)
            if (term == null) {
                parsing = false
                toast("没识别到学年学期，请在教务页面选好学期")
                return@evaluateJavascript
            }
            val result = JwParser.parse(html, term)
            // 调试包在成功识别时也留一份快照：解析规则要对着真实页面改，没有样本改不动。
            if (isDebuggable(context)) saveDump(context, html)
            if (result.isEmpty()) {
                parsing = false
                val info = runCatching { JwParser.describe(html) }.getOrDefault("")
                android.util.Log.w("JWTMP", "parse empty: $info")
                val path = saveDump(context, html)
                toast(
                    if (path != null) "没识别到课程，页面快照已存到 $path"
                    else "没有识别到课程，请确认教务页面已显示课表"
                )
                return@evaluateJavascript
            }
            vm.importFromJw(term, result) { ok ->
                parsing = false
                if (ok) onImported()
            }
        }
    }

    /** 掉线回到登录页时，用记住的账号密码自动填表提交（只在开着「保持登录」时生效）。 */
    fun autoLoginIfPossible(wv: WebView) {
        if (autoLoginTried) return
        if (!keepLoginEnabled) return
        val user = JwCredentialStore.user(context)
        val pass = JwCredentialStore.password(context)
        if (user.isBlank() || pass.isBlank()) return
        autoLoginTried = true
        // 先填值并派发 input/change（fillCredentialsJs 已内置），让登录页自己的校验状态也跟上，
        // 再点提交。表单提交后 onPageFinished 会落到课表页，那里再接力自动识别。
        val js = """
        (function(){
          ${fillCredentialsJs(user, pass)}
          var btn = document.querySelector('#login_submit') ||
                    document.querySelector('button[type=submit]') ||
                    document.querySelector('input[type=submit]') ||
                    document.querySelector('.login-btn') ||
                    document.querySelector('#submit');
          if (btn) { btn.click(); return 'clicked'; }
          var form = document.forms && document.forms[0];
          if (form) { form.submit(); return 'submitted'; }
          return 'none';
        })()
        """
        wv.evaluateJavascript(js, null)
    }


    fun reloadPage() {
        val wv = webView
        if (wv == null) {
            toast("网页还没加载好")
            return
        }
        wv.reload()
    }

    /** 网页后退；没有历史时给个提示，退出导入请用左上角返回。 */
    fun goBackInPage() {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else toast("已经是第一页了")
    }

    fun toggleRemember() {
        val next = !keepLoginEnabled
        keepLoginEnabled = next
        JwCredentialStore.setEnabled(context, next)
        if (!next) {
            // 关掉就不保持：清掉落盘的 Cookie 和账号密码，下次进来要重新登录；
            // 当前页面不动，不把正在看的人硬踢下线。
            runCatching { JwSessionStore.clear(context) }
            toast("已关闭，登录状态与账号密码已清除")
            return
        }
        // 打开开关时如果输入框里已经填好了，立刻记下来
        webView?.evaluateJavascript(JS_READ_CREDENTIALS) { raw ->
            val creds = readCredentials(raw)
            if (creds != null && creds.first.isNotBlank() && creds.second.isNotBlank()) {
                JwCredentialStore.save(context, creds.first, creds.second)
                toast("已开启，登录后会保持；掉线时自动填回账号密码")
            } else {
                toast("已开启，登录一次后生效")
            }
        }
    }

    // 系统返回键/返回手势：只在网页历史里后退一级，绝不退出导入页（退出请用左上角返回箭头）；
    // 没有历史时原地不动，弹和底部工具栏一样的提示。
    BackHandler(enabled = true) { goBackInPage() }

    // 登录页停留时持续读取输入框，登录成功那一刻再落盘。
    LaunchedEffect(Unit) {
        while (true) {
            delay(900)
            val wv = webView ?: continue
            if (!keepLoginEnabled) continue
            if (!looksLikeLoginPage(wv.url.orEmpty())) continue
            wv.evaluateJavascript(JS_READ_CREDENTIALS) { raw ->
                readCredentials(raw)?.let { (user, pass) ->
                    if (user.isNotBlank()) pendingUser = user
                    if (pass.isNotBlank()) pendingPass = pass
                }
            }
        }
    }

    // 离开页面：开着「保持登录」才把 Cookie 落盘，关着就什么都不留。
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                if (keepLoginEnabled) {
                    JwSessionStore.save(context, CookieManager.getInstance())
                    CookieManager.getInstance().flush()
                }
                webView?.clearHistory()
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // app 统一的二级页顶栏：左返回、居中标题，不再用 Material TopAppBar。
            PageTopBar(title = "导入课表", onBack = onBack)
        },
        bottomBar = {
            ImportBottomBar(
                parsing = parsing,
                keepLoginEnabled = keepLoginEnabled,
                canGoBack = webCanGoBack,
                onBack = { goBackInPage() },
                onReload = { reloadPage() },
                onRecognize = { recognize() },
                onToggleKeepLogin = { toggleRemember() },
                onLogout = { logout() },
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
                                        loadError = null
                                    }

                                    // 连不上、DNS 解析失败、证书问题等都走这里。只认主框架，
                                    // 页面里某张图挂了不该让整个导入页弹「打不开」。
                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: android.webkit.WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame != true) return
                                        // 被下一次跳转打断的加载（CAS 重定向、自动登录提交）也会回调这里，
                                        // 那种情况不该弹「打不开」，只留真正的连接类错误。
                                        if (error?.errorCode == ERROR_UNKNOWN) return
                                        loadError = error?.description?.toString().orEmpty()
                                    }

                                    // 5xx 这类「连上了但服务端挂了」不会触发 onReceivedError，单独兜一下。
                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: android.webkit.WebResourceResponse?
                                    ) {
                                        if (request?.isForMainFrame != true) return
                                        val code = errorResponse?.statusCode ?: 0
                                        if (code >= 500) loadError = "服务器返回 $code"
                                    }

                                    override fun doUpdateVisitedHistory(
                                        view: WebView?,
                                        url: String?,
                                        isReload: Boolean
                                    ) {
                                        webCanGoBack = view?.canGoBack() == true
                                        val target = url.orEmpty()
                                        // 登录成功后，把刚才读到的账号密码落盘（仅开着「保持登录」时）
                                        if (keepLoginEnabled && pendingPass.isNotBlank() &&
                                            !looksLikeLoginPage(target)
                                        ) {
                                            JwCredentialStore.save(ctx, pendingUser, pendingPass)
                                            pendingUser = ""
                                            pendingPass = ""
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        // 只有开着「保持登录」才落盘 Cookie，否则登录态只活在本页。
                                        if (keepLoginEnabled) {
                                            runCatching {
                                                JwSessionStore.save(ctx, CookieManager.getInstance())
                                                CookieManager.getInstance().flush()
                                            }
                                        }
                                        val target = url.orEmpty()
                                        // 二次认证页正文基本是空的（要企业微信动态码），
                                        // 不给提示的话用户只会看到一片空白，以为卡死。
                                        if (!mfaHinted && target.contains("reAuth", true)) {
                                            mfaHinted = true
                                            toast("教务要求二次认证：请按页面提示用企业微信动态码完成")
                                        }
                                        when {
                                            // 掉回登录页：有记住的账号密码就自动登录，没有才让用户手输。
                                            looksLikeLoginPage(target) -> {
                                                autoLoginIfPossible(view ?: return)
                                            }
                                            // 到这里不再自动识别：教务页面上要先手动选好学期
                                            // （包括以前学期的课表），自动识别会把当前显示的那个学期直接写库，
                                            // 用户就没机会选了。识别一律由用户点底部按钮触发。
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val target = request?.url?.toString().orEmpty()
                                        return openExternal(ctx, target)
                                    }
                                }
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.allowFileAccess = false
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                if (keepLoginEnabled) {
                                    // 开着「保持登录」才恢复上次落盘的 Cookie：登录态还在就直接进课表页，
                                    // 失效会被 CAS 重定向到登录页，那里再用记住的账号密码自动填回。
                                    JwSessionStore.restore(ctx, CookieManager.getInstance())
                                } else {
                                    // 关着就保证干净：以前存过的 Cookie 一并清掉，从登录页开始。
                                    JwSessionStore.clear(ctx)
                                }
                                loadUrl(JW_SCHEDULE_URL)
                                webView = this
                            }
                        },
                    )

            // 网页打不开：盖一张卡片说清楚原因和下一步，别让人对着一张空白页反复点识别。
            loadError?.let { error ->
                LoadErrorCard(
                    detail = error,
                    onReload = { reloadPage() },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

/**
 * 主框架加载失败时的浮层卡片：一句人话 + 一个「重新加载」。
 *
 * 教务站在校外经常要靠 WebVPN / 校园网才能访问，用户看到白屏第一反应是「App 坏了」，
 * 所以这里把「检查网络环境」写在最显眼的位置，并把系统给的原始原因放在最下面一行小字，
 * 需要排查时也能看到具体是 DNS、超时还是证书。
 */
@Composable
private fun LoadErrorCard(
    detail: String,
    onReload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.padding(horizontal = 8.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.WifiOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "网页没能打开",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "请检查网络环境（校园网 / VPN / 代理）是否正常，确认后重新加载",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (detail.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // 重新加载：黑底白字胶囊，与全 app 的主操作按钮同一语言，不再用 Material Button。
                Surface(
                    onClick = onReload,
                    shape = RoundedCornerShape(percent = 50),
                    color = com.gdou.schedule.ui.theme.InteractionInk,
                    contentColor = Color.White,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Autorenew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("重新加载", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** 底部工具栏：返回 / 刷新 / 识别导课（主操作）/ 保持登录 / 退出登录。 */
@Composable
private fun ImportBottomBar(
    parsing: Boolean,
    keepLoginEnabled: Boolean,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onRecognize: () -> Unit,
    onToggleKeepLogin: () -> Unit,
    onLogout: () -> Unit,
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
                icon = if (keepLoginEnabled) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                label = "保持登录",
                active = keepLoginEnabled,
                onClick = onToggleKeepLogin,
            )
            BarAction(
                icon = Icons.AutoMirrored.Filled.Logout,
                label = "退出登录",
                onClick = onLogout,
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
