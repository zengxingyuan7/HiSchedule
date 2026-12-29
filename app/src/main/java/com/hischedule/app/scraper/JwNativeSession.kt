package com.hischedule.app.scraper

import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 校外通道「第二步换票」用的 service：票据交给 wfw 隧道地址，wfw 才会给教务建立子会话。
 * 注意它只能用在**要票**的时候；登录参数里的 service 必须是裸
 * `https://jw.gdou.edu.cn/sso/jziotlogin`，因为教务校验票据只认裸地址。
 */
private const val WFW_JW_SSO_SERVICE =
    "https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn/sso/jziotlogin"

/**
 * 教务**原生登录**：不再借隐藏 WebView 跑页面 JS，而是直接按 CAS 的 HTTP 协议走一遍。
 *
 * 为什么值得这么做（用户 2026-12-09 的要求）：
 *  - 登录界面完全在 App 内（学号 / 密码 / 图片验证码 / 二次认证动态码），不用露网页，
 *    也就没有 WebView 渲染那堆问题（100vh 塌缩、撕裂闪屏、白屏）；
 *  - 换别人的账号导课只是换一组账号密码（本机只记一个账号，改学号密码即可），
 *    不用等页面跳转；
 *  - 密码加密、表单提交、票据换取都是本机算出来的，页面改样式不影响登录。
 *
 * 协议要点（2026-12-09 实抓 `wfw.gdou.edu.cn/authserver/login` + 实测假账号验证）：
 *  - 页面有多张同 id 表单（fido / 手机动态码 / 账密 / 扫码）。账密表单里可见密码框叫
 *    `userPassword`（提交前被页面 JS disabled，不随表单发出），真正提交的是隐藏域
 *    `saltPassword`（`name=password`），值由 `encrypt.js` 用 `#pwdEncryptSalt` 加密。
 *    这里不硬编码字段名：直接照抄**账密表单里现有隐藏域**，只覆盖 username / password
 *    / captcha，页面改字段名也能跟上。
 *  - 密码加密 = AES-128-CBC / PKCS7，key 是 salt（16 字节），iv 是 16 位随机串，
 *    明文是「64 位随机串 + 密码」，输出 Base64。用 openssl 对齐验证过。
 *  - 是否需要图片验证码由 `/authserver/checkNeedCaptcha.htl?username=` 决定；
 *    验证码图在 `/authserver/getCaptcha.htl`（同源、带 Cookie 取）。
 *  - 密码登录成功后，学校会对「非常用环境」弹二次认证：服务端 302 到
 *    `reAuthCheck/reAuthLoginView.do?isMultifactor=true`，页面里渲染 `var reAuthParams={...}`
 *    与若干 `reauth-tab-item`（企业微信 / 短信 等）。提交走
 *    `reAuthCheck/reAuthSubmit.do`（10 个字段，没用的留空）；切换方式走
 *    `reAuthCheck/changeReAuthType.do`（code=1 为成功）；发码走
 *    `dynamicCode/getDynamicCodeByReauth.do`（userName + authCodeTypeName）。
 *    这套是金智 CAS 的统一实现，字段名来自 uestc-client 的协议记录，与本机抓到的页面
 *    结构（reAuthParams / reauth-tab-item）一致。
 *  - 校内 / 校外两条通道：校外走深信服微门户 `wfw.gdou.edu.cn/https://jw.gdou.edu.cn/...`。
 *    CAS 票据回跳的 Location 是**裸教务地址**（校外连不到），这里在跳转链里把它包回微门户，
 *    与 WebView 那条通路的 `fixWfwBarePath` 是同一件事，只是这次由 OkHttp 式的重定向
 *    自己接管（见 [JwNativeChannel.wrap]）。
 */
class JwNativeSession(private val channel: JwNativeChannel) {

    // ---------------------------------------------------------------- 公开结果类型

    sealed class LoginOutcome {
        data object Ok : LoginOutcome()

        /** 服务端要求图片验证码：把 [image] 画到登录卡里，让用户填完再登录一次。 */
        data class NeedCaptcha(val image: ByteArray?) : LoginOutcome()

        /** 服务端要求二次认证（企业微信 / 短信动态码等）。 */
        data class NeedReauth(val state: JwReauthState) : LoginOutcome()

        /** 明确的失败，[message] 已经是可以直接显示的中文。 */
        data class Failed(
            val message: String,
            /**
             * 这张登录票据已经被服务端否掉（换票被弹回 CAS 登录页）。
             *
             * 只有这种情况才值得删掉本地存的票——网络抖动、HTTP 5xx 都该把票留着下次再试。
             */
            val ticketInvalid: Boolean = false,
        ) : LoginOutcome()
    }

    /** 登录页账密表单的现状：动作地址、隐藏域快照、密码盐。 */
    data class LoginForm(
        val action: String,
        val fields: Map<String, String>,
        val salt: String,
    )

    /**
     * 二次认证现场。
     *
     * [params] 原样回传服务端渲染的参数，[methods] 是页面上渲染出来的可用方式
     * （**未渲染 = 没开通**，不要自己编一个方式去提交，服务端会直接拒）。
     */
    data class JwReauthState(
        val service: String,
        val reAuthType: String,
        val isMultifactor: String,
        val userId: String,
        val salt: String?,
        val methods: List<JwReauthMethod>,
        val hint: String?,
    )

    data class JwReauthMethod(val id: String, val name: String)

    sealed class CodeOutcome {
        data object Sent : CodeOutcome()
        data class Failed(val message: String) : CodeOutcome()
    }

    /**
     * 服务端「当前生效的认证方式」。切过一次之后 `reAuthParams` 里的 `reAuthType` 就不作数了
     * （它只是页面渲染时的那一个），再切回来必须重新调一次切换接口，否则提交会被拒。
     */
    private var activeReauthType: String? = null

    // ---------------------------------------------------------------- Cookie

    /** 极简 Cookie 罐：只按 host 存键值，够 CAS + 教务用（不区分 Path，教务就一个根路径）。 */
    private val cookies = LinkedHashMap<String, LinkedHashMap<String, String>>()

    /**
     * 设备指纹：CAS 登录页的 common-header.js 会生成一个并上报 `/authserver/bfp/info?bfp=…`，
     * 服务端据此下发 `MULTIFACTOR_BROWSER_FINGERPRINT` Cookie（二次认证要用）。
     *
     * 不报这个指纹的话：假账号仍能正常回「密码错误」（401），但**真实账号密码通过后**
     * 服务端进二次认证时拿不到指纹，直接抛 HTTP 500 空响应——2026-12-17 那次
     * 「登录失败（HTTP 500）」就是这么来的。这里按页面脚本的行为补上这一跳。
     *
     * 指纹由 [JwFingerprintStore] 持久化复用（模拟浏览器长期保留同一指纹），
     * 清 Cookie / 重启进程都不换，避免服务端每次都把 App 当陌生设备弹二次认证。
     */
    private val browserFingerprint: String get() = JwFingerprintStore.current()

    /** 本轮 Cookie 罐里是否已经绑过指纹。清 Cookie 时要一起复位。 */
    private var fingerprintBound = false

    /**
     * 预准备的登录表单缓存（照抄参考实现 `preparedAtMs` 的 90 秒窗口）：
     * 同一份 Cookie 罐下，盐 / execution / lt 在 90 秒内可复用，提交时不必重新 GET 登录页。
     * 之前每次点登录（包括填完图片验证码后那次）都整页重拉，等于白多两个串行往返。
     */
    private var cachedForm: LoginForm? = null
    private var cachedFormAt: Long = 0L

    /** 上报设备指纹（等价于登录页脚本 load 时做的 `setBFP`）。成功一次后不再重复。 */
    private fun bindFingerprint(force: Boolean = false) {
        if (fingerprintBound && !force) return
        val r = raw(
            channel.casBase + "/bfp/info?bfp=" + browserFingerprint,
            referer = channel.casLoginUrl,
            extra = mapOf("Accept" to "application/json,*/*;q=0.8"),
        )
        if (r.code in 200..299) fingerprintBound = true
    }

    private fun cookieHeader(url: String): String? {
        val host = runCatching { URL(url).host }.getOrNull() ?: return null
        val jar = cookies[host] ?: return null
        if (jar.isEmpty()) return null
        return jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun absorbCookies(url: String, setCookies: List<String>?) {
        val host = runCatching { URL(url).host }.getOrNull() ?: return
        setCookies.orEmpty().forEach { raw ->
            val pair = raw.substringBefore(';').trim()
            val eq = pair.indexOf('=')
            if (eq <= 0) return@forEach
            val name = pair.substring(0, eq).trim()
            val value = pair.substring(eq + 1).trim()
            val jar = cookies.getOrPut(host) { LinkedHashMap() }
            if (value.isEmpty() || value.equals("deleteMe", true)) jar.remove(name) else jar[name] = value
        }
    }

    fun hasSession(host: String = channel.apiHost): Boolean =
        cookies[host]?.get("JSESSIONID") != null

    /**
     * 有没有 CAS 的登录票据（TGT，Cookie 名 `CASTGC`）。
     *
     * 有票就说明这个进程里已经完整认证过（密码 + 二次认证都过了）：可以直接拿它去
     * 换教务票据，**不必再让用户输一次企业微信验证码**。教务侧会话（JSESSIONID）
     * 过期得很快，但 CAS 的 TGT 还在，重新换一次票就能继续用。
     */
    fun hasTicket(): Boolean = cookies.values.any { it["CASTGC"] != null }

    /** 把整个 Cookie 罐导成 JSON，交给 [JwTicketStore] 加密落盘。 */
    fun exportCookies(): String {
        val root = JSONObject()
        cookies.forEach { (host, jar) ->
            if (jar.isEmpty()) return@forEach
            val node = JSONObject()
            jar.forEach { (name, value) -> node.put(name, value) }
            root.put(host, node)
        }
        return root.toString()
    }

    /**
     * 把落盘的 Cookie 罐灌回来（冷启动免验证码）。
     *
     * 只补不覆盖：如果这一轮已经握有更新的 Cookie（比如刚登录过），以内存里的为准。
     */
    fun importCookies(json: String) {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return
        // 换了 Cookie 罐来源，之前准备好的表单不一定还作数。
        cachedForm = null
        cachedFormAt = 0L
        root.keys().forEach { host ->
            val node = root.optJSONObject(host) ?: return@forEach
            val jar = cookies.getOrPut(host) { LinkedHashMap() }
            node.keys().forEach { name ->
                if (jar[name] == null) jar[name] = node.optString(name)
            }
        }
    }

    /** 换账号 / 退出时清干净：调用方保证这是同一份 [JwNativeSession]。 */
    fun clearCookies() {
        cookies.clear()
        fingerprintBound = false
        cachedForm = null
        cachedFormAt = 0L
        // 排障痕迹里可能有服务端返回的页面原文（含姓名 / 学号），退出 / 换人后一并清掉。
        lastHtml = ""
        trace.setLength(0)
    }

    /** 让预准备的表单作废（提交失败后下一次重新拉登录页），Cookie / 指纹保留。 */
    fun invalidateLoginForm() {
        cachedForm = null
        cachedFormAt = 0L
    }

    // ---------------------------------------------------------------- 网络

    private class Raw(
        val code: Int,
        val body: ByteArray,
        val location: String?,
        val contentType: String?,
    ) {
        val text: String get() = String(body, Charsets.UTF_8)
    }

    private fun raw(
        url: String,
        method: String = "GET",
        form: String? = null,
        referer: String? = null,
        extra: Map<String, String> = emptyMap(),
    ): Raw {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20_000
        conn.readTimeout = 25_000
        conn.instanceFollowRedirects = false
        conn.requestMethod = method
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept", "text/html,application/json,image/*,*/*;q=0.8")
        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
        conn.setRequestProperty("Accept-Encoding", "gzip")
        if (referer != null) conn.setRequestProperty("Referer", referer)
        cookieHeader(url)?.let { conn.setRequestProperty("Cookie", it) }
        extra.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        if (form != null) {
            conn.doOutput = true
            conn.setRequestProperty(
                "Content-Type",
                "application/x-www-form-urlencoded; charset=UTF-8",
            )
            conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
        }
        val code = runCatching { conn.responseCode }.getOrElse { error ->
            conn.disconnect()
            throw java.io.IOException("连不上教务（${error.message ?: "网络异常"}）", error)
        }
        absorbCookies(url, conn.headerFields["Set-Cookie"])
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = runCatching {
            stream?.use { input ->
                val source = if (conn.contentEncoding.orEmpty().contains("gzip", true)) {
                    GZIPInputStream(input)
                } else {
                    input
                }
                val out = ByteArrayOutputStream()
                source.copyTo(out)
                out.toByteArray()
            } ?: ByteArray(0)
        }.getOrDefault(ByteArray(0))
        val location = conn.getHeaderField("Location")
        val type = conn.contentType
        conn.disconnect()
        note(
            "$method ${maskUrl(url)} -> $code" +
                (location?.let { "  →  ${maskUrl(it)}" } ?: ""),
        )
        return Raw(code, body, location, type)
    }

    /**
     * 自己接管重定向：需要把校外票据的**裸教务地址**包回微门户，也要把 CAS 给的
     * `http://` 升级成 `https://`，交给系统自动跳转会漏掉这两件事。
     */
    /**
     * 登录排障用的链路记录：只记 URL / 状态码 / 跳转 / 服务端提示原文，
     * **不记密码、不记 Cookie、不记票据**。登录失败时由页面写到应用私有目录，
     * 方便直接 adb 拉下来看是哪一步被服务端挡住的。
     */
    val trace = StringBuilder()

    /** 排障时用来判断走的是哪条通道（校内 / 校外）。 */
    val traceChannel: String
        get() = "cas=${channel.casLoginUrl} service=${channel.serviceUrl} api=${channel.apiBase}"

    /** 最近一次失败响应的正文（只留开头一段，够看出是哪个页面的错误）。 */
    var lastHtml: String = ""
        private set

    private fun note(line: String) {
        if (trace.length > 12_000) return
        trace.append(line).append('\n')
    }

    /** trace 里出现的 URL 只要路径，query 里的 ticket 之类打码。 */
    private fun maskUrl(url: String): String = runCatching {
        val u = URL(url)
        val q = u.query?.let { if (it.length > 60) it.take(60) + "…" else it }
        buildString {
            append(u.host)
            append(u.path)
            if (!q.isNullOrBlank()) append("?").append(q)
        }
    }.getOrDefault(url.take(120))

    private fun follow(url: String, referer: String? = null, max: Int = 12): Raw {
        var current = channel.wrap(url)
        var ref = referer
        var last: Raw? = null
        repeat(max) {
            val r = raw(current, referer = ref)
            last = r
            val location = r.location
            if (r.code in 300..399 && !location.isNullOrBlank()) {
                current = channel.wrap(runCatching { URL(URL(current), location).toString() }
                    .getOrElse { location })
                ref = current
                return@repeat
            }
            return r
        }
        return last ?: Raw(0, ByteArray(0), null, null)
    }

    // ---------------------------------------------------------------- 登录页

    /**
     * 这一份 Cookie 是不是已经是登录态。
     *
     * CAS 在手握有效票据时**不再渲染账密表单**，而是把 `/authserver/login?service=...`
     * 直接 302 去业务页面（教务首页 / 微门户首页）。识别出来当「已登录」处理，
     * 别当成「连不上」——参考实现同样把这种落点归成 `alreadyLoggedIn`。
     */
    var loginPageAlreadyAuthed: Boolean = false
        private set

    /** 最近一次拉登录页的 HTTP 状态（403 / 429 要给出能动手的人话）。 */
    private var loginPageStatus: Int = 0

    /** 拉登录页失败时该给用户的提示（没有具体原因就返回 null，交给上层用通用文案）。 */
    fun loginPageFailureMessage(): String? = when (loginPageStatus) {
        403 -> "认证中心返回 403，请关闭 VPN / 代理后再试"
        429 -> "认证请求过于频繁，请等 30 秒后再试"
        else -> null
    }

    /** 拉登录页，解析账密表单（顺带把 Cookie 拿全：JSESSIONID / route / WFWSESSID）。 */
    fun openLoginForm(): LoginForm? {
        // 90 秒内且指纹已绑：直接复用上次拉到的表单，提交时省掉「GET 登录页 + 上报指纹」。
        cachedForm?.let { form ->
            if (fingerprintBound && System.currentTimeMillis() - cachedFormAt < PREPARED_FORM_TTL_MS) {
                return form
            }
        }
        val page = follow(channel.casLoginUrl)
        loginPageStatus = page.code
        loginPageAlreadyAuthed = looksLoggedIn(page.text)
        if (page.code !in 200..299) return null
        val doc = Jsoup.parse(page.text)
        // 账密表单的判定：有 `name=password` 的隐藏域（saltPassword）或密码盐隐藏域。
        // 手机端 / PC 端字段名不同，但这两个特征都在。
        val form = doc.select("form").firstOrNull { f ->
            f.selectFirst("input[name=password]") != null ||
                f.selectFirst("#pwdEncryptSalt") != null ||
                f.selectFirst("#saltPassword") != null
        } ?: return null
        val salt = (form.selectFirst("#pwdEncryptSalt")
            ?: doc.selectFirst("#pwdEncryptSalt"))
            ?.attr("value").orEmpty()
        // 照抄表单里所有带 name 的隐藏域：lt / execution / cllt / dllt / captcha_input 等
        // 全由页面给，未来加字段也不用改这里。
        val fields = LinkedHashMap<String, String>()
        form.select("input[name]").forEach { input ->
            val name = input.attr("name")
            if (name.isNotBlank()) fields[name] = input.attr("value")
        }
        // 可见密码框（name=userPassword）页面提交前会 disable，这里直接丢掉，
        // 否则会跟加密后的 password 一起发过去，服务端可能认错那个空值。
        fields.remove("userPassword")
        fields.remove("passwordText")
        fields.remove("username-fido")
        fields.remove("responseJson-fido")
        // 提交地址**自己拼**，不信表单的 action：参考实现（`gdouAuth.ts` 里
        // `const loginAction = \`${authOrigin}/authserver/login?service=...\``）就是这么干的。
        // 原因有两个：
        //  1. action 是相对路径，Jsoup 不传 baseUri 时 `absUrl` 直接返回空；照它兜底拼出来
        //     的是 `/authserver/login/login`（校内 casBase 一度就是登录页地址），POST 回 405；
        //  2. `?service=` 丢了，CAS 发不出票据，会原地弹回登录页报「应用未注册」。
        // 指纹要在拿到登录页 Cookie（JSESSIONID / route）之后、提交账密之前上报，
        // 和页面脚本的时序一致；失败不拦登录，后面 login() 还会再试一次。
        runCatching { bindFingerprint(force = true) }
        val action = loginAction()
        return LoginForm(action, fields, salt).also {
            cachedForm = it
            cachedFormAt = System.currentTimeMillis()
        }
    }

    /** `{casBase}/login?service={serviceUrl}`；校内校外两条通道 casBase 各自不同，这里只拼一次。 */
    private fun loginAction(): String =
        channel.casBase.trimEnd('/') + "/login?service=" +
            URLEncoder.encode(channel.serviceUrl, "UTF-8")

    /** 问服务端这个账号要不要图片验证码（页面自己也是这么问的）。 */
    fun needCaptcha(user: String): Boolean {
        val url = channel.casBase + "/checkNeedCaptcha.htl?username=" +
            URLEncoder.encode(user, "UTF-8") + "&_=" + System.currentTimeMillis()
        val r = raw(url, referer = channel.casLoginUrl)
        val json = runCatching { JSONObject(r.text) }.getOrNull() ?: return false
        return json.optBoolean("isNeed", false)
    }

    /** 取一张验证码图（PNG）。 */
    fun captcha(): ByteArray? {
        val url = channel.casBase + "/getCaptcha.htl?" + System.currentTimeMillis()
        val r = raw(url, referer = channel.casLoginUrl)
        return r.body.takeIf { it.isNotEmpty() && r.code in 200..299 }
    }

    // ---------------------------------------------------------------- 登录

    /**
     * 提交账号密码。
     *
     * 返回 [LoginOutcome.Ok] 表示**已经拿到教务会话**（票据换完了），可以直接发课表请求；
     * [LoginOutcome.NeedReauth] 表示密码对了但卡在二次认证，继续走 [sendCode] / [submitCode]。
     */
    fun login(form: LoginForm, user: String, password: String, captcha: String): LoginOutcome {
        if (form.salt.isBlank()) return LoginOutcome.Failed("登录页没有取到密码盐，请稍后重试")
        // 兜底：表单不是刚由 openLoginForm() 现拉的（或上一跳上报失败）时，确保指纹 Cookie 在。
        runCatching { bindFingerprint() }
        val fields = LinkedHashMap(form.fields)
        fields["username"] = user
        fields["password"] = encryptPassword(password, form.salt)
        fields["captcha"] = captcha
        val body = fields.entries
            .filter { it.key.isNotBlank() }
            .joinToString("&") {
                URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
            }
        val r = raw(
            form.action,
            method = "POST",
            form = body,
            referer = channel.casLoginUrl,
            extra = mapOf("Origin" to channel.casOrigin),
        )
        note("POST 字段: " + fields.keys.joinToString(","))
        return afterAuthResponse(r, referer = form.action)
    }

    /**
     * 认证接口的响应统一在这里收口：可能是 302（票据）、可能是二次认证页、也可能是
     * 带错误文案的登录页。
     */
    private fun afterAuthResponse(r: Raw, referer: String?): LoginOutcome {
        if (r.code in 300..399) {
            val location = r.location
            if (location.isNullOrBlank()) return LoginOutcome.Failed("登录时服务端没有给出跳转地址")
            val next = follow(
                channel.wrap(runCatching { URL(URL(referer ?: channel.casLoginUrl), location).toString() }
                    .getOrElse { location }),
            )
            return finish(next)
        }
        val text = r.text
        // 限流和锁定要先判：一个是「等一会儿再试」、一个是「别再试了」，
        // 混进「账号或密码不正确」里会让人一直重试，把锁定期拖得更长。
        if (r.code == 429 || isTooFrequent(text)) {
            return LoginOutcome.Failed("认证请求过于频繁，请等 30 秒后再试")
        }
        if (isLockedText(text)) {
            return LoginOutcome.Failed("账号已被临时锁定（密码错误次数过多），请等 15–30 分钟再试")
        }
        if (text.contains("reAuthParams")) {
            return parseReauth(text)?.let { LoginOutcome.NeedReauth(it) }
                ?: LoginOutcome.Failed("教务要求二次认证，但认不出认证页")
        }
        errorText(text)?.let { return LoginOutcome.Failed(it) }
        if (isCasLoginPage(text)) return LoginOutcome.Failed("账号或密码不正确")
        return finish(r)
    }

    /** 已经不在登录页了：把 service 的票据换完，确认教务会话真的拿到了。 */
    private fun finish(r: Raw): LoginOutcome {
        if (r.code !in 200..299) {
            if (r.code == 403) {
                return LoginOutcome.Failed("认证中心返回 403，请关闭 VPN / 代理后再试")
            }
            errorText(r.text)?.let { return LoginOutcome.Failed(it) }
            return LoginOutcome.Failed("登录失败（HTTP ${r.code}）")
        }
        // 页面自己写了错误文案（「该账号非常用账号或用户名密码有误」这类）就照抄，
        // 比统一回一句「账号或密码不正确」有用。
        errorText(r.text)?.let { return LoginOutcome.Failed(it) }
        if (isLockedText(r.text)) {
            return LoginOutcome.Failed("账号已被临时锁定（密码错误次数过多），请等 15–30 分钟再试")
        }
        if (isCasLoginPage(r.text) || r.text.contains("reAuthParams")) {
            // 密码对了但 TGT 还在待二次认证状态：再走一次 service 只会回到认证页。
            return parseReauth(r.text)?.let { LoginOutcome.NeedReauth(it) }
                ?: LoginOutcome.Failed("账号或密码不正确")
        }
        // 已经跟着 302 落到教务门户了：票据在跳转里已经换完，教务会话也已经建立。
        // 再调 completeService() 等于额外再向 CAS 要一张票、再多走几跳——参考实现同样在这里短路。
        if (looksLoggedIn(r.text)) return LoginOutcome.Ok
        return completeService()
    }
    /** 用现有的 TGT / 二次认证结果去换 service 票据，落到教务就说明能用了。 */
    fun completeService(): LoginOutcome {
        // 票据**必须**是为裸 `https://jw.gdou.edu.cn/sso/jziotlogin` 要的。
        // 这一条是参考实现明确写死的（`completeCasToJwHandoff` / `recoverJwSessionViaCas`
        // 里都只发裸地址）：裸地址是教务校验票据的入口；而 `wfw/https://jw.../sso/jziotlogin`
        // 在 wfw 眼里是「子服务激活」，它会直接 302 去微门户首页
        // （`xtgl/index_initMenu.html`），教务会话根本没建立——这正是 2026-12-10 那次
        // 「连不上教务登录页」背后的原因。
        // **包裹只发生在跟随 Location 的时候**（[JwNativeChannel.wrap]）：CAS 给的
        // Location 永远是裸地址，校外连不到，必须包回微门户才能把票据递进去。
        val primary = handoff(channel.serviceUrl)
        if (primary is LoginOutcome.Ok) return primary
        if (primary is LoginOutcome.NeedReauth) return primary
        // 兜底：老做法（把包裹地址当 service）。少数网络 / 学校侧改动下它能通，
        // 只在主路径失败时试一次，别把两次请求都变成常态。
        if (channel.offCampus) {
            val fallback = handoff(WFW_JW_SSO_SERVICE)
            if (fallback is LoginOutcome.Ok) return fallback
            if (fallback is LoginOutcome.NeedReauth) return fallback
        }
        return primary
    }

    /**
     * 一次握手：向 CAS 要一张给 [service] 的 ST 票据，然后跟着 Location 落到教务。
     *
     * 不检查落点是不是「课表页」——参考实现同样只看「有没有被弹回登录页 / 认证页」，
     * 真正的可用性由第一次教务接口请求验证（[postApi] 撞 901 会自动再握手一次）。
     */
    private fun handoff(service: String): LoginOutcome {
        val entry = channel.casBase + "/login?service=" + URLEncoder.encode(service, "UTF-8")
        note("换票: $service")
        val r = follow(entry, referer = channel.casLoginUrl)
        val text = r.text
        // 二次认证还没做完时，CAS 会把 service 请求弹回 reAuth 页（而不是登录页）。
        if (text.contains("reAuthParams")) {
            parseReauth(text)?.let { return LoginOutcome.NeedReauth(it) }
            return LoginOutcome.Failed("教务要求二次认证，但认不出认证页")
        }
        errorText(text)?.let { return LoginOutcome.Failed(it) }
        if (isCasLoginPage(text)) {
            // 拿着票去换，结果被弹回登录页 = 这张票服务端不认了。
            return LoginOutcome.Failed("登录票据已失效，请重新登录", ticketInvalid = true)
        }
        if (r.code !in 200..299) {
            return LoginOutcome.Failed(
                if (channel.offCampus) {
                    "校外入口没换到教务会话（HTTP ${r.code}），可换个网络或改用校内入口"
                } else {
                    "票据没有换到教务，可能账号被限制，请稍后再试"
                },
            )
        }
        return LoginOutcome.Ok
    }

    // ---------------------------------------------------------------- 二次认证

    private fun parseReauth(html: String): JwReauthState? {
        val block = reauthBlock(html) ?: run {
            note("二次认证: 页面里没找到 reAuthParams 块")
            lastHtml = html.take(6000)
            return null
        }
        // service 为空时二次认证提交就废了：CAS 发票据时不知道给哪个应用，
        // 会原地弹回登录页报「应用未注册」。页面上没给就退回本通道登记的 service。
        val service = param(block, "service").orEmpty().ifBlank { channel.serviceUrl }
        note("二次认证: service=$service 参数键=" + block.length)
        val type = param(block, "reAuthType")
            ?: param(block, "reAuthTypeId")
            ?: return null
        val multifactor = param(block, "isMultifactor") ?: "true"
        val userId = param(block, "reAuthUserId") ?: return null
        val salt = param(block, "pwdEncryptSalt")
        val doc = Jsoup.parse(html)
        val methods = LinkedHashMap<String, JwReauthMethod>()
        doc.select(".reauth-tab-item").forEach { el ->
            val id = el.attr("data-type").ifBlank { el.attr("data-id") }
            val name = el.attr("data-name").ifBlank { el.text().trim() }
            if (id.isNotBlank()) methods[id] = JwReauthMethod(id, name.ifBlank { "验证码" })
        }
        doc.select(".reauth-tab-more-item").forEach { el ->
            val id = el.attr("id").ifBlank { el.attr("data-type") }
            val name = el.attr("data-name").ifBlank { el.text().trim() }
            if (id.isNotBlank()) methods.putIfAbsent(id, JwReauthMethod(id, name.ifBlank { "验证码" }))
        }
        val hint = doc.selectFirst("#showErrorTip, .reAuth-error, #formErrorTip2")
            ?.text()?.trim()?.takeIf { it.isNotBlank() }
        activeReauthType = type
        // 页面没渲染出 tab 结构时不能就此卡死：按「当前方式就是企业微信」给一条兜底，
        // 发码时直接试企业微信那几个枚举名（广海实测就是企业微信发码）。
        // 二次认证页出来之后页面脚本还会再报一次指纹（参考实现同样在 MFA 挑战后重报），
        // 这里跟着补一次，确保发码 / 提交验证码时服务端认得出这台设备。
        runCatching { bindFingerprint(force = true) }
        val usable = if (methods.isEmpty()) {
            listOf(JwReauthMethod(type, "企业微信"))
        } else {
            methods.values.toList()
        }
        return JwReauthState(
            service = service,
            reAuthType = type,
            isMultifactor = multifactor,
            userId = userId,
            salt = salt,
            methods = usable,
            hint = hint,
        )
    }

    /**
     * 页面里可能有**多段** `var reAuthParams = {...}`（提示块在前、真块在后），
     * 取「命中目标键最多」的那段，不能只取第一个。
     */
    /**
     * 取出 `var reAuthParams = { ... }` 这一整块。
     *
     * 不能用非贪婪正则 `\{.*?\}`：参数对象里一旦有嵌套对象（有的学校带
     * `reAuthParams.account: {...}`），会在内层的 `}` 处被截断，service / reAuthUserId
     * 就取不到了。这里按括号配对扫，字符串内部的括号跳过。
     */
    private fun reauthBlock(html: String): String? {
        val head = Regex("(?s)reAuthParams\\s*=\\s*\\{").find(html) ?: return null
        val start = html.indexOf('{', head.range.first)
        if (start < 0) return null
        var depth = 0
        var quote: Char? = null
        var escaped = false
        for (i in start until html.length) {
            val c = html[i]
            if (quote != null) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == quote -> quote = null
                }
                continue
            }
            when (c) {
                '"', '\'' -> quote = c
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return html.substring(start, i + 1)
                }
            }
        }
        return null
    }

    private fun param(block: String, key: String): String? {
        val re = Regex("[\"']?" + Regex.escape(key) + "[\"']?\\s*:\\s*(\"([^\"]*)\"|'([^']*)'|([^,}\\s]+))")
        val m = re.find(block) ?: return null
        val value = m.groupValues[2].ifBlank { m.groupValues[3].ifBlank { m.groupValues[4] } }
        // reAuthParams 是 JS 字面量，字符串里的 `/` 写成 `\/`（`https:\/\/jw...`）。
        // 原样拿去提交，CAS 拼出来的 service 带反斜杠，就会判「应用未注册」。
        return unescapeJs(value.trim())
            .takeIf { it.isNotEmpty() && it != "null" && it != "undefined" }
    }

    /** 把 JS / JSON 字符串字面量里的转义还原成真实字符（主要就是 `\/`）。 */
    private fun unescapeJs(value: String): String {
        if ('\\' !in value) return value
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c != '\\' || i + 1 >= value.length) {
                out.append(c)
                i++
                continue
            }
            when (val next = value[i + 1]) {
                '/', '\\', '"', '\'' -> {
                    out.append(next)
                    i += 2
                }
                'n' -> { out.append('\n'); i += 2 }
                'r' -> { out.append('\r'); i += 2 }
                't' -> { out.append('\t'); i += 2 }
                'u' -> {
                    val hex = value.substring(i + 2, minOf(i + 6, value.length))
                    if (hex.length == 4 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                        out.append(hex.toInt(16).toChar())
                        i += 6
                    } else {
                        out.append(c)
                        i++
                    }
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    /**
     * 发动态码。先切到目标方式（服务端只认当前 `reAuthType` 的发码请求），再发。
     *
     * `authCodeTypeName` 是金智的枚举串，页面不直接给，只能按方式编号 / 文字推；
     * 推错时服务端会回错误而不是崩，所以按候选表逐个试，成功为止。
     */
    fun sendCode(state: JwReauthState, method: JwReauthMethod): CodeOutcome {
        if (method.id != activeReauthType) {
            val switched = reauthJson("reAuthCheck/changeReAuthType.do", mapOf(
                "isMultifactor" to state.isMultifactor,
                "reAuthType" to method.id,
                "service" to state.service,
            ))
            val code = switched?.optString("code").orEmpty()
            if (code != "1") {
                val msg = switched?.optString("msg").orEmpty()
                return CodeOutcome.Failed(
                    msg.ifBlank { "教务没有开通「${method.name}」这种认证方式" },
                )
            }
            activeReauthType = method.id
        }
        var last = "验证码发送失败"
        codeTypeNames(method).forEach { typeName ->
            val json = reauthJson("dynamicCode/getDynamicCodeByReauth.do", mapOf(
                "userName" to state.userId,
                "authCodeTypeName" to typeName,
            ))
            val res = json?.optString("res").orEmpty()
            if (res in OK_CODE_RES) return CodeOutcome.Sent
            last = json?.optString("returnMessage").orEmpty().ifBlank { last }
        }
        return CodeOutcome.Failed(last)
    }

    /** 提交动态码。成功后会自己把 service 票据换完。 */
    fun submitCode(state: JwReauthState, method: JwReauthMethod, code: String): LoginOutcome {
        val json = reauthJson("reAuthCheck/reAuthSubmit.do", mapOf(
            "service" to state.service,
            "reAuthType" to method.id.ifBlank { state.reAuthType },
            "isMultifactor" to state.isMultifactor,
            "password" to "",
            "dynamicCode" to code,
            "uuid" to "",
            "answer1" to "",
            "answer2" to "",
            "otpCode" to "",
            "skipTmpReAuth" to "false",
        ))
        if (json == null) {
            // 有的实现直接 302 回业务系统，没有 JSON：当作成功，用 service 验证一次。
            return completeService()
        }
        val resultCode = json.optString("code")
        if (resultCode == "reAuth_failed" || resultCode == "reAuth_unauthorized") {
            return LoginOutcome.Failed(
                json.optString("msg").ifBlank { "验证码不正确，请重新获取" },
            )
        }
        return completeService()
    }

    private fun reauthJson(path: String, fields: Map<String, String>): JSONObject? {
        val body = fields.entries.joinToString("&") {
            URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
        }
        // 三个接口不在同一个前缀下：提交 / 切换在 reAuthCheck/ 里，发码在 dynamicCode/ 里，
        // 所以这里传完整相对路径，别统一加前缀。
        val r = raw(
            channel.casBase + "/" + path,
            method = "POST",
            form = body,
            referer = channel.casLoginUrl,
            extra = mapOf(
                "X-Requested-With" to "XMLHttpRequest",
                "Origin" to channel.casOrigin,
            ),
        )
        if (r.code !in 200..299) return null
        note("$path 返回 ${r.code}: " + r.text.replace(Regex("\\s+"), " ").take(300))
        return runCatching { JSONObject(r.text) }.getOrNull()
    }

    /** 方式编号 → 金智的 `authCodeTypeName`；企业微信这类没在表里的按名字猜。 */
    private fun codeTypeNames(method: JwReauthMethod): List<String> {
        val byId = when (method.id) {
            "3" -> "reAuthDynamicCodeType"
            "4" -> "reAuthWChatDynamicCodeType"
            "5" -> "reAuthCpdailyDynamicCodeType"
            "11" -> "reAuthEmailDynamicCodeType"
            "12" -> "reAuthDingTalkDynamicCodeType"
            "13" -> "reAuthWeLinkDynamicCodeType"
            "15" -> "reAuthWeChatServiceDynamicCodeType"
            else -> null
        }
        if (byId != null) return listOf(byId)
        val name = method.name
        return when {
            name.contains("企业微信") || name.contains("企微") -> listOf(
                "reAuthWorkWeChatDynamicCodeType",
                "reAuthWChatDynamicCodeType",
                "reAuthWeChatServiceDynamicCodeType",
            )
            name.contains("微信") -> listOf(
                "reAuthWChatDynamicCodeType",
                "reAuthWeChatServiceDynamicCodeType",
            )
            name.contains("短信") -> listOf("reAuthDynamicCodeType")
            name.contains("钉钉") -> listOf("reAuthDingTalkDynamicCodeType")
            name.contains("邮箱") || name.contains("邮件") -> listOf("reAuthEmailDynamicCodeType")
            name.contains("WeLink", true) -> listOf("reAuthWeLinkDynamicCodeType")
            else -> listOf(
                "reAuthDynamicCodeType",
                "reAuthWChatDynamicCodeType",
                "reAuthDingTalkDynamicCodeType",
            )
        }
    }

    // ---------------------------------------------------------------- 教务接口

    /**
     * 在已登录的会话里 POST 教务接口（课表 / 校历 / 空教室都走这里）。
     *
     * [path] 以 `/` 开头，会拼到 [JwNativeChannel.apiBase] 后面；校外通道的 base 已经带着
     * `https://wfw.gdou.edu.cn/https://jw.gdou.edu.cn` 这一串包裹前缀。
     *
     * [refererPath] 换掉默认的课表页 Referer：空教室这类「查询页 + 查询接口」成对的功能，
     * 接口那边认的是它自己的页面地址。默认值保持不变，老调用处不用动。
     */
    fun postApi(path: String, body: String, refererPath: String? = null): String =
        apiCall(path, body, refererPath)

    /**
     * GET 一个教务页面并返回 HTML：空教室的校区 / 楼栋 / 教室类别是从查询页的
     * `<select>` 里读出来的，接口本身不提供这份清单。
     */
    fun getPage(path: String, refererPath: String? = null): String =
        apiCall(path, null, refererPath)

    private fun apiCall(path: String, form: String?, refererPath: String?): String {
        val url = channel.apiBase.trimEnd('/') + path
        val referer = channel.apiBase.trimEnd('/') +
            (refererPath ?: "/kbcx/xskbcxMobile_cxXskbcxIndex.html")
        repeat(2) { attempt ->
            val r = raw(
                url,
                method = if (form == null) "GET" else "POST",
                form = form,
                referer = referer,
                extra = mapOf("X-Requested-With" to "XMLHttpRequest"),
            )
            if (r.code in 200..299) return r.text
            // 正方会话失效不给正文，只回 901（实测；WebView 里也是同一个表现）；
            // 401/403 同理；有时干脆 302 踢回 CAS 登录页。这些都不是「请求写错了」，
            // 而是「教务那一侧的会话没了」。
            val sessionLost = r.code == 901 || r.code == 401 || r.code == 403 ||
                r.code in 300..399
            if (!sessionLost) throw java.io.IOException("教务接口返回 HTTP ${r.code}")
            // 只要 CAS 票据还在（进程内认证过 / 从本地票据续上的），就自己重要一张
            // 教务票据再试一次——**不用让用户重新输密码、重新等企业微信验证码**。
            // 参考实现 `recoverJwSessionViaCas` 就是这一招。
            if (attempt == 0 && hasTicket()) {
                note("教务会话失效（HTTP ${r.code}），用票据重新握手")
                val renewed = handoff(channel.serviceUrl)
                if (renewed is LoginOutcome.Ok) return@repeat
            }
            throw JwSessionExpiredException("登录已过期，请重新登录")
        }
        throw JwSessionExpiredException("登录已过期，请重新登录")
    }

    // ---------------------------------------------------------------- 工具

    fun isCasLoginPage(html: String): Boolean =
        html.contains("统一身份认证平台") &&
            (html.contains("loginFromId") || html.contains("pwdFromId") || html.contains("login_submit"))

    /** 这个页面是「已经登录」的业务页（教务 / 微门户首页），不是账密表单。 */
    private fun looksLoggedIn(html: String): Boolean {
        if (html.isBlank()) return false
        if (html.contains("pwdEncryptSalt") || html.contains("reAuthParams")) return false
        if (isCasLoginPage(html)) return false
        return html.contains("index_initMenu") || html.contains("/xtgl/") ||
            html.contains("教学管理信息服务平台") || html.contains("教务管理系统") ||
            html.contains("xskbcx")
    }

    /** 账号被临时锁定 / 冻结：这种要**立刻停止重试**，越试锁得越久。 */
    private fun isLockedText(html: String): Boolean = Regex(
        "冻结|锁定|已被锁|密码错误次数过多|账号异常|account\\s*locked|temporarily\\s*locked",
        RegexOption.IGNORE_CASE,
    ).containsMatchIn(html)

    private fun isTooFrequent(html: String): Boolean =
        html.contains("频繁") || html.contains("Too Many Requests")

    private fun errorText(html: String): String? {
        val doc = Jsoup.parse(html)
        val node = doc.selectFirst("#showErrorTip")
            ?: doc.selectFirst("#formErrorTip2")
            ?: doc.selectFirst("#formErrorTip")
            ?: doc.selectFirst(".formErrorTip")
        val text = node?.text()?.trim().orEmpty()
        return text.takeIf { it.isNotBlank() }?.also {
            lastHtml = html.take(6000)
            note("服务端提示: $it")
        }
    }

    private fun encryptPassword(password: String, salt: String): String {
        val random = SecureRandom()
        fun randomString(length: Int) = buildString {
            repeat(length) { append(AES_CHARS[random.nextInt(AES_CHARS.length)]) }
        }
        // CryptoJS 的 encryptPassword：AES-CBC/Pkcs7，key = salt，iv = 16 位随机串，
        // 明文 = 64 位随机串 + 密码，最后 Base64（OpenSSL 格式即纯正文 Base64）。
        val keyBytes = salt.padEnd(16, '0').toByteArray(Charsets.UTF_8).copyOf(16)
        val ivBytes = randomString(16).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            IvParameterSpec(ivBytes),
        )
        val plain = (randomString(64) + password).toByteArray(Charsets.UTF_8)
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain))
    }

    private companion object {
        /** 预准备登录表单的有效期，与参考实现一致（90 秒）。 */
        const val PREPARED_FORM_TTL_MS = 90_000L

        const val UA =
            "Mozilla/5.0 (Linux; Android 14; PJX110) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0 Mobile Safari/537.36"

        /** CryptoJS 里那套去掉易混淆字符的随机串字母表。 */
        const val AES_CHARS = "ABCDEFGHJKMNPQRSTWXYZabcdefhijkmnprstwxyz2345678"

        val OK_CODE_RES = setOf("success", "wechat_success", "cpdaily_success", "other_success")
    }
}

/**
 * 一所学校走原生登录需要的四个地址。
 *
 * 校内 / 校外只差在「CAS 在谁家」和「教务接口从谁家进」：
 *  - 校内：CAS 在 `authserver.gdou.edu.cn`，票据直接落到 `jw.gdou.edu.cn`；
 *  - 校外：CAS 在微门户 `wfw.gdou.edu.cn`，教务也要从微门户包一层进
 *    （`wfw.gdou.edu.cn/https://jw.gdou.edu.cn/...`），否则票据回跳会落到连不到的裸地址。
 */
data class JwNativeChannel(
    /**
     * 通道标识，同时是「用户手选通道」的存值（见 [JwNativeRouter.resolve] 的 `pref`）。
     * 只有两个取值：`campus` / `wfw`——和参考实现的 `GdouRoutePref` 对齐。
     */
    val key: String,
    /** 界面上显示的名字（通道状态行、手动选择列表都用它）。 */
    val label: String,
    val casLoginUrl: String,
    val serviceUrl: String,
    val apiBase: String,
    val casBase: String,
    val offCampus: Boolean,
) {
    val casOrigin: String get() = runCatching { URL(casBase).let { "${it.protocol}://${it.authority}" } }
        .getOrDefault(casBase.substringBefore("/authserver"))

    val apiHost: String get() = runCatching { URL(apiBase).host }.getOrDefault("")

    /**
     * 跳转地址修正。**这一支的每条规则都是从参考实现（`GDOU-haida-schedule` 的
     * `gdouEndpoints.ts`，GPL-3.0，原项目 © aoligei233666）逐条搬过来的**，
     * 本文件与其许可同为 GPL-3.0；改动处见各条注释。别再凭直觉简化：
     *
     * 1. `http://` 一律升 https：CAS 有时给 http 的 Location，校外反代的 http 回跳会直接失败。
     * 2. 校外通道把**裸教务地址**包回微门户：CAS 票据的 Location 永远是裸
     *    `jw.gdou.edu.cn`，校外连不到，只能走 `wfw.gdou.edu.cn/https://jw...`。
     * 3. **裸 authserver 的认证接口也留在微门户里**（`wfw/authserver/...`）：wfw 发的
     *    `JSESSIONID` / `route` 都带 `Path=/authserver`，一旦走成
     *    `wfw/https://authserver.gdou.edu.cn/authserver/...`，浏览器就不再带这两个 Cookie，
     *    图片验证码、短信码、二次认证会莫名其妙退回登录页。参考实现的 `normalizeWfwAuthUrl`
     *    和 `keepAuthInsideWfw` 就是治这个的。
     * 4. wfw 上挂错的 SSO 路径要修：`wfw/sso/jziotlogin`、
     *    `wfw/https://authserver.gdou.edu.cn/sso/jziotlogin` 都会 404/500，
     *    只有 `wfw/https://jw.gdou.edu.cn/sso/jziotlogin` 是对的（`healWfwWrongSsoUrl`）。
     */
    fun wrap(url: String): String {
        val upgraded = upgradeToHttps(url.trim())
        if (!offCampus) return upgraded
        val host = runCatching { URL(upgraded).host.lowercase() }.getOrNull() ?: return upgraded
        return when (host) {
            "jw.gdou.edu.cn" -> WFW_ROOT + "/" + upgraded
            "authserver.gdou.edu.cn" -> {
                val parsed = runCatching { URL(upgraded) }.getOrNull()
                val path = parsed?.path.orEmpty()
                if (path.startsWith("/authserver/")) {
                    WFW_ROOT + path + (parsed?.query?.let { "?$it" } ?: "")
                } else {
                    upgraded
                }
            }
            "wfw.gdou.edu.cn" -> healWfwUrl(upgraded)
            else -> upgraded
        }
    }

    /** 只在 *.gdou.edu.cn 上升级成 https，别把第三方地址的 http 也改了。 */
    private fun upgradeToHttps(url: String): String {
        if (!url.startsWith("http://")) return url
        val host = runCatching { URL(url).host.lowercase() }.getOrNull() ?: return url
        if (host != "gdou.edu.cn" && !host.endsWith(".gdou.edu.cn")) return url
        return "https://" + url.removePrefix("http://")
    }

    /** 修 wfw 上的错误 SSO 形态（见 [wrap] 第 4 条）。 */
    private fun healWfwUrl(url: String): String {
        // wfw/sso/jziotlogin、wfw/https://authserver.../sso/jziotlogin → 归到 jw 的 SSO
        Regex(
            "^https?://wfw\\.gdou\\.edu\\.cn" +
                "(?:/https?://authserver\\.gdou\\.edu\\.cn)?/sso/jziotlogin([?#].*)?$",
            RegexOption.IGNORE_CASE,
        ).find(url)?.let { m -> return WFW_JW_SSO_SERVICE + m.groupValues[1] }

        // wfw/https://<authserver|jw>/authserver/... → wfw/authserver/...（保住 Path=/authserver 的 Cookie）
        Regex(
            "^https?://wfw\\.gdou\\.edu\\.cn/https?://(?:authserver|jw)\\.gdou\\.edu\\.cn" +
                "(/authserver/.*)$",
            RegexOption.IGNORE_CASE,
        ).find(url)?.let { m -> return WFW_ROOT + m.groupValues[1] }
        return url
    }
}

private const val WFW_ROOT = "https://wfw.gdou.edu.cn"

/**
 * 同一份会话在页面之间复用：Cookie 和「扫描时抓到的课表 JSON」都留在内存里，
 * 用户从登录卡走进学期面板、再点导入，不用重打一遍教务（也不会因为多打几次被限流）。
 *
 * 进程结束就没了 —— 学号密码存在本地，下次进来重新登录一次。
 */
object JwNativeSessions {

    private val sessions = LinkedHashMap<String, JwNativeSession>()

    fun of(channel: JwNativeChannel): JwNativeSession =
        sessions.getOrPut(channel.casLoginUrl) { JwNativeSession(channel) }

    /**
     * 这份会话是**哪个学号**认证出来的（只有完整走完密码 + 二次认证才记）。
     *
     * 记在进程级而不是页面级：导课页退出再进来（remember 全丢）时，只要还是同一个人，
     * 就能直接复用他那张还没过期的 CAS 票据，不用再要一次企业微信验证码。
     */
    private val authed = LinkedHashMap<String, String>()

    fun authedUser(channel: JwNativeChannel): String? = authed[channel.casLoginUrl]

    fun setAuthedUser(channel: JwNativeChannel, user: String) {
        authed[channel.casLoginUrl] = user
    }

    /**
     * 切换账号 / 撞上会话失效时清掉，下一次重新登录。
     *
     * 只清 Cookie，**不把实例从表里摘掉**：导课页手里攥着 `of()` 拿到的那个实例，
     * 摘掉之后再 `of()` 会造出第二个实例，两边 Cookie 各走各的——换人之后旧实例
     * 还带着上一个人的票，很容易把两个人的会话串起来。
     */
    fun reset(channel: JwNativeChannel) {
        sessions[channel.casLoginUrl]?.clearCookies()
        authed.remove(channel.casLoginUrl)
    }

    /** 扫描到的课表 JSON，按学期缓存（导入时直接复用，不再请求一遍）。 */
    private val termJson = LinkedHashMap<String, String>()

    fun cacheTerm(key: String, json: String) {
        termJson[key] = json
    }

    fun cachedTerm(key: String): String? = termJson[key]

    /** 丢掉某一学期的课表缓存：「立刻刷新」要绕过扫描留下的旧结果，真的再问一次教务。 */
    fun evictTerm(key: String) {
        termJson.remove(key)
    }

    fun clearCache() = termJson.clear()
}
