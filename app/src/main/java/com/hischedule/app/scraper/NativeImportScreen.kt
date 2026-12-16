package com.hischedule.app.scraper

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.domain.CourseMergePreview
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.ConfirmDialog
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.components.DockPillWidth
import com.hischedule.app.ui.components.GlassDock
import com.hischedule.app.ui.components.GlassDockSlot
import com.hischedule.app.ui.components.FormRow
import com.hischedule.app.ui.components.InlineTextField
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.RoundButtonSize
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.TextActionButton
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 原生导课页：登录、选学期、导入全在 App 内完成，**这一页没有 WebView**。
 *
 * 入口只有一条（学校列表里的一张卡），页面里再由 [JwNativeRouter] 自动判通道：
 * 校园网还是 WEBVPN（学校校外入口），用户不用自己想。判错了点「教务账号」卡第一行「通道」，
 * 弹菜单手选一条——那一行是**结论**，不是让用户在入口处先做选择；「自动」时也只写
 * 「自动」，不把这次探测到的通道名写出来。
 *
 * 和旧导入页（[ImportScreen]）的关系：
 *  - 已适配学校（[JwSchool.routes] 非空）走这一页 —— 登录是纯 HTTP
 *    （[JwNativeSession]），课表是纯 HTTP（[JwNativeSync]），不会有网页渲染的任何问题；
 *  - 旧网页页只剩「⋯ → 手动网页导入」这一条后路，协议被学校改掉时才用得到，
 *    不再常驻在顶栏上（那个位置看着像「导课必须先选一种登录方式」）。
 *
 * 二次认证（企业微信 / 短信动态码）在 App 内输入：登录卡提交密码后如果落到 reAuth 页，
 * 直接把服务端渲染的可用方式列出来，选一个发码，收到码填进来提交即可。
 * 账号**只记一个**（[JwAccountStore]）：就是上一次登录成功的那个，下次进来学号密码已经填好。
 * 要换人就直接把学号改成对方的、密码重填，登录成功后覆盖原来那份——不再有账号列表、
 * 也不再有「切换账号」这一步（2026-12-13 用户要求下线多账户）。
 * 顶栏「⋯」里那两项（网页登录 / 清除登录缓存）都是协议出问题时才用的后路，不放主操作位。
 */
@Composable
fun NativeImportScreen(
    vm: ScheduleViewModel,
    school: JwSchool,
    onBack: () -> Unit,
    onImported: () -> Unit,
    /**
     * 跳去手动网页导入：一页真网页，用户自己登录、自己翻到课表页，顶栏「导入」认
     * **当前那一页**（旧版那套）。和这一页的原生同步是两条完全独立的路。
     *
     * 传原始 school 即可：网页页自己有两个入口（校园网 / WEBVPN），默认 WEBVPN，
     * 顶栏可切。在这里按原生通道先换一次地址，等于替用户定死了一个他不一定需要的选择。
     */
    onOpenWeb: (JwSchool) -> Unit,
) {
    if (school.routes.isEmpty()) {
        // 没有原生通道的学校（理论上不会走到这里）：直接交给网页页。
        LaunchedEffect(Unit) { onOpenWeb(school) }
        return
    }

    val context = LocalContext.current
    val focus = LocalFocusManager.current
    // 弹窗/菜单出现前要收一次键盘：输入框还挂着焦点时，软键盘会盖在弹窗下面，
    // 而且弹窗自己会被顶高（弹窗用的是窗口坐标，键盘不跟着走）。
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    /** 关输入法 + 放开焦点；打开任何覆盖层之前都先走它。 */
    fun dismissKeyboard() {
        keyboard?.hide()
        focus.clearFocus()
    }

    // 通道：进页面先自动判一次（校园网还是流量，探一下就知道了，不该让用户自己选）。
    // 判错了用户也能手选；手选值**只活在这一次进页面里**，不落盘——
    // 人可能刚从校园网走到流量，下次进来重新判一次比记住上次的错更靠谱。
    var routePref by remember(school) { mutableStateOf(JwNativeRouter.AUTO) }
    // 探测完成前先用校内那条打底：它只是「还没判出来」的占位，探测一结束就会被替换。
    var channel by remember(school) { mutableStateOf(school.routes.first()) }
    var probing by remember(school) { mutableStateOf(true) }
    var showRoutes by remember { mutableStateOf(false) }
    val session = remember(channel) { JwNativeSessions.of(channel) }

    // 本机只记一个账号：进页面直接把学号、密码填好，用户点一下「登录」就行。
    // 换人不再有专门的入口——改这两栏、登录成功后覆盖即可（见 [JwAccountStore]）。
    val savedAccount = remember { JwAccountStore.load(context) }
    var user by remember { mutableStateOf(savedAccount?.user.orEmpty()) }
    var password by remember { mutableStateOf(savedAccount?.password.orEmpty()) }
    // 这次进来时是否已经从本地票据「续上」了会话：续上的话底部胶囊是「获取课表」，
    // 不用再走登录 / 企业微信验证码。
    var resumed by remember { mutableStateOf(false) }
    // 静默续期正在进行：这期间把底部胶囊锁住，否则用户在这几百毫秒里点一下「登录」，
    // 会和续期抢同一份 Cookie 罐（一个在换票、一个在拉登录页），两边互相把对方的状态搞坏。
    var restoring by remember { mutableStateOf(false) }

    /**
     * 用本地存下的票据静默续一次会话（免密码、免企业微信验证码）。
     *
     * 成功 → [resumed] 变 true，胶囊变成「获取课表」；失败分两种：
     *  - 服务端明确说票不作数（[JwNativeSession.LoginOutcome.Failed]）：**票和 Cookie 一起删**。
     *    留着它们再去拉登录页，CAS 会把登录页 302 去微门户首页（`xtgl/index_initMenu.html`），
     *    页面里没有账密表单，用户看到的就是「连不上教务登录页」（2026-12-10 报的正是这个）。
     *  - 网络异常 / 还要二次认证：票留着，下一次点「登录」还能再试一次，别白删。
     */
    suspend fun resumeWithTicket(account: String, ch: JwNativeChannel): Boolean {
        if (account.isBlank()) return false
        val session = JwNativeSessions.of(ch)
        if (JwNativeSessions.authedUser(ch) == account && session.hasTicket()) {
            resumed = true
            return true
        }
        val saved = JwTicketStore.load(context, ch.casLoginUrl, account) ?: return false
        restoring = true
        session.importCookies(saved)
        val outcome = withContext(Dispatchers.IO) {
            runCatching { session.completeService() }.getOrNull()
        }
        restoring = false
        return when (outcome) {
            is JwNativeSession.LoginOutcome.Ok -> {
                JwNativeSessions.setAuthedUser(ch, account)
                resumed = true
                true
            }

            is JwNativeSession.LoginOutcome.Failed -> {
                writeJwLog(context, session, "续期", outcome.message)
                // 只有「票被服务端否掉」才删票 + 清 Cookie；网络抖动 / HTTP 5xx 留着下次再试，
                // 别因为一次超时就让人重新收一遍企业微信验证码。
                if (outcome.ticketInvalid) {
                    JwTicketStore.clear(context, ch.casLoginUrl, account)
                    session.clearCookies()
                    JwNativeSessions.reset(ch)
                    resumed = false
                }
                false
            }

            else -> false
        }
    }

    /**
     * 进页面（以及用户手选通道之后）第一件事：定通道 → 用本地票据静默续一次。
     *
     * 顺序固定「先探后取票」：票据是按通道分开存的，不知道走哪条通道就没法取出对的那张。
     * 探测会快路径返回（`netcheck` 一两百毫秒就给出 302），只有校外流量才会花到 3.5s。
     */
    LaunchedEffect(school, routePref) {
        probing = true
        val picked = withContext(Dispatchers.IO) {
            JwNativeRouter.resolve(school.routes, routePref)
        }
        channel = picked
        probing = false
        val account = JwAccountStore.load(context)?.user.orEmpty()
        if (account.isNotBlank()) resumeWithTicket(account, picked)
    }

    var captchaInput by remember { mutableStateOf("") }
    var captchaBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    var reauth by remember { mutableStateOf<JwNativeSession.JwReauthState?>(null) }
    var reauthMethodId by remember { mutableStateOf("") }
    var reauthCode by remember { mutableStateOf("") }
    var reauthSent by remember { mutableStateOf(false) }
    var reauthSending by remember { mutableStateOf(false) }
    var reauthMessage by remember { mutableStateOf<String?>(null) }
    // 码发出去以后直接把光标放进验证码输入框：用户不用再点一下、再等键盘弹出来。
    val codeFocus = remember { FocusRequester() }
    LaunchedEffect(reauthSent) {
        if (reauthSent) runCatching { codeFocus.requestFocus() }
    }

    var found by remember { mutableStateOf<List<JwTermSync.Found>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var years by remember { mutableStateOf(2) }
    var scanning by remember { mutableStateOf(false) }
    var sheetOpen by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    // 导课确认卡待确认的数据：拿到课表后先停在这儿，用户点「导入」才落库。
    var pendingImport by remember {
        mutableStateOf<Pair<List<JwTermSync.Bundle>, CourseMergePreview>?>(null)
    }
    var showMore by remember { mutableStateOf(false) }
    // 「清除登录缓存」要不要真清：菜单里点一下不等于同意，先问一句再动手。
    var confirmClearTicket by remember { mutableStateOf(false) }

    fun defaultSelection(list: List<JwTermSync.Found>): Set<String> {
        if (list.isEmpty()) return emptySet()
        val guess = JwTerm.guess().key
        val pick = list.firstOrNull { it.term.key == guess }?.term?.key ?: list.first().term.key
        return setOf(pick)
    }

    fun selectReauthMethod(state: JwNativeSession.JwReauthState) {
        val wecom = state.methods.firstOrNull {
            it.name.contains("企业微信") || it.name.contains("企微")
        }
        val current = state.methods.firstOrNull { it.id == state.reAuthType }
        reauthMethodId = (wecom ?: current ?: state.methods.firstOrNull())?.id.orEmpty()
    }

    /** 扫描学期（有网就多往前探一学年，最多 [MAX_SCAN_YEARS] 年）。 */
    suspend fun scanTerms(startYears: Int) {
        if (scanning) return
        scanning = true
        error = null
        note = "正在登录教务并查找学期…"
        var scanYears = startYears.coerceIn(1, MAX_SCAN_YEARS)
        var result: List<JwTermSync.Found> = emptyList()
        var failure: String? = null
        while (true) {
            val terms = JwTerm.recent(years = scanYears)
            val scanned = withContext(Dispatchers.IO) {
                runCatching {
                    JwNativeSync.scan(session, terms) { done, total ->
                        scope.launch { note = "正在查找学期 $done/$total" }
                    }
                }.onFailure { failure = it.message }.getOrDefault(emptyList())
            }
            // 扩年那一轮失败时保留上一轮的结果：别因为「再往前查」失败，把已经查到的学期丢掉。
            if (scanned.isEmpty() && failure != null) break
            result = scanned
            val oldest = terms.minOfOrNull { it.startYear }
            val hasOlder = oldest != null && scanned.any { it.term.startYear == oldest }
            if (!hasOlder || scanYears >= MAX_SCAN_YEARS) break
            scanYears += 1
        }
        years = scanYears
        scanning = false
        note = null
        if (result.isEmpty()) {
            val base = failure ?: "没有找到有课的学期，可能这个账号没有课表权限"
            // 校园网通道在校园网外连不到教务：给一句人话，引导换通道
            // （原来引导「返回改用校外入口」，那是两张卡时代的说法）。
            error = if (!channel.offCampus &&
                (base.contains("连不上") || base.contains("过期") || base.contains("HTTP"))
            ) {
                "$base（如果在校外，请点上面「通道」换「WEBVPN」）"
            } else {
                base
            }
            // 会话掉了就把 Cookie 丢掉，下次点登录会重新走一遍（二次认证也重来）。
            // 底部胶囊也要退回「登录」，否则一直显示「获取课表」、点了还是同一个错。
            if (failure?.contains("过期") == true) {
                session.clearCookies()
                JwNativeSessions.reset(channel)
                resumed = false
            }
            return
        }
        found = result
        selected = defaultSelection(result)
        JwTermCache.save(context, result, scanYears)
        sheetOpen = true
    }

    /** 登录一次（含图片验证码、二次认证的判定）。 */
    suspend fun doLogin() {
        if (busy) return
        val account = user.trim()
        val secret = password
        if (account.isBlank() || secret.isBlank()) {
            error = "请输入学号和密码"
            return
        }
        focus.clearFocus()
        busy = true
        error = null
        // 链路记录从这一轮的第一步开始记：原来是等「打开登录页」才清空，票据直通那几下
        // 的痕迹会被上一条日志盖掉，排障时看不出到底卡在哪一跳。
        session.trace.setLength(0)
        // 这个进程里已经完整认证过同一个人（密码 + 企业微信码都过了）：先拿 CAS 的票据
        // 去换一次教务会话。换到了就直接扫学期——**不再要一次验证码**，也不用重输密码。
        // 教务会话过期得比 CAS 票据快，所以「有票」不等于「能用」，一定要先试。
        if (account == JwNativeSessions.authedUser(channel) && session.hasTicket()) {
            note = "正在连接教务…"
            val renewed = withContext(Dispatchers.IO) {
                runCatching { session.completeService() }.getOrNull()
            }
            when (renewed) {
                is JwNativeSession.LoginOutcome.Ok -> {
                    busy = false
                    note = null
                    captchaBitmap = null
                    captchaInput = ""
                    reauth = null
                    resumed = true
                    scanTerms(years)
                    return
                }

                is JwNativeSession.LoginOutcome.NeedReauth -> {
                    busy = false
                    note = null
                    val state = renewed.state
                    reauth = state
                    reauthCode = ""
                    reauthSent = false
                    reauthMessage = state.hint
                    selectReauthMethod(state)
                    return
                }

                else -> {
                    // 换不到：这张票在 CAS 那边已经不作数了。**必须立刻把整罐 Cookie 丢掉**——
                    // 留着它继续走下面的账密登录，拉登录页时 CAS 会直接把它 302 去微门户首页
                    // （xtgl/index_initMenu.html），页面里没有账密表单，表现出来就是
                    // 「连不上教务登录页」。这就是 2026-12-10 用户遇到的那个错。
                    val why = (renewed as? JwNativeSession.LoginOutcome.Failed)?.message
                        ?: "换票没有返回结果"
                    writeJwLog(context, session, "续期", why)
                    session.clearCookies()
                    JwNativeSessions.reset(channel)
                    resumed = false
                }
            }
        } else if (account != JwNativeSessions.authedUser(channel)) {
            // 换人了：上一个人的 Cookie / 课表缓存都不能再用。
            session.clearCookies()
            JwNativeSessions.clearCache()
        }
        note = "正在登录…"
        val captcha = captchaInput
        val outcome = withContext(Dispatchers.IO) {
            runCatching {
                var form = session.openLoginForm()
                // 拉到的不是账密表单、而是业务页：说明这份 Cookie 还是登录态（CAS 在手握
                // 有效票据时会把 /authserver/login 直接 302 去教务 / 微门户首页）。
                // 这种情况先拿票换一次教务会话——换到就直接用，别清 Cookie 逼用户重新认证。
                if (form == null && session.loginPageAlreadyAuthed && session.hasTicket()) {
                    val renewed = session.completeService()
                    if (renewed is JwNativeSession.LoginOutcome.Ok) {
                        return@runCatching renewed
                    }
                    session.clearCookies()
                    JwNativeSessions.reset(channel)
                    form = session.openLoginForm()
                } else if (form == null && session.hasTicket()) {
                    // 纯失败：票据残留会把登录页顶走，清一次再拉，拿到的才是能填的表单。
                    session.clearCookies()
                    JwNativeSessions.reset(channel)
                    form = session.openLoginForm()
                }
                if (form == null) {
                    return@runCatching JwNativeSession.LoginOutcome.Failed(
                        session.loginPageFailureMessage()
                            ?: "教务没有返回登录页，稍后再试，或用右上角「网页」登录",
                    )
                }
                if (captcha.isBlank() && session.needCaptcha(account)) {
                    return@runCatching JwNativeSession.LoginOutcome.NeedCaptcha(session.captcha())
                }
                session.login(form, account, secret, captcha)
            }.getOrElse { e ->
                JwNativeSession.LoginOutcome.Failed(
                    (e.message ?: "").ifBlank { "网络异常，稍后再试" },
                )
            }
        }
        busy = false
        note = null
        when (outcome) {
            is JwNativeSession.LoginOutcome.Ok -> {
                captchaBitmap = null
                captchaInput = ""
                reauth = null
                JwNativeSessions.setAuthedUser(channel, account)
                JwTicketStore.save(context, channel.casLoginUrl, account, session.exportCookies())
                resumed = true
                JwAccountStore.save(context, account, secret)
                scanTerms(years)
            }

            is JwNativeSession.LoginOutcome.NeedCaptcha -> {
                captchaBitmap = outcome.image?.let {
                    runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
                }
                error = if (captchaBitmap == null) {
                    "教务要求图片验证码，但没取到验证码图，请用右上角「手动网页导入」"
                } else {
                    "请输入图片验证码"
                }
            }

            is JwNativeSession.LoginOutcome.NeedReauth -> {
                val state = outcome.state
                reauth = state
                reauthCode = ""
                reauthSent = false
                reauthMessage = state.hint
                selectReauthMethod(state)
                error = null
            }

            is JwNativeSession.LoginOutcome.Failed -> {
                error = outcome.message
                writeJwLog(context, session, "登录", outcome.message)
            }
        }
    }

    fun refreshCaptcha() {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { runCatching { session.captcha() }.getOrNull() }
            captchaBitmap = bytes?.let {
                runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
            }
        }
    }

    fun sendCode() {
        val state = reauth ?: return
        val method = state.methods.firstOrNull { it.id == reauthMethodId } ?: return
        if (reauthSending) return
        reauthSending = true
        reauthMessage = "正在发送…"
        error = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { session.sendCode(state, method) }.getOrElse {
                    JwNativeSession.CodeOutcome.Failed(it.message ?: "验证码发送失败")
                }
            }
            reauthSending = false
            when (outcome) {
                is JwNativeSession.CodeOutcome.Sent -> {
                    reauthSent = true
                    reauthMessage = "验证码已发送，请去「${method.name}」查看"
                }

                // 失败走 error：卡片顶上那一行会用红字显示，和「已发送」的灰字区分开。
                is JwNativeSession.CodeOutcome.Failed -> {
                    error = outcome.message
                    writeJwLog(context, session, "发送验证码", outcome.message)
                }
            }
        }
    }

    fun submitCode() {
        val state = reauth ?: return
        val method = state.methods.firstOrNull { it.id == reauthMethodId } ?: return
        val code = reauthCode.trim()
        if (code.isBlank() || busy) return
        focus.clearFocus()
        busy = true
        reauthMessage = "正在验证…"
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { session.submitCode(state, method, code) }.getOrElse {
                    JwNativeSession.LoginOutcome.Failed(it.message ?: "认证失败")
                }
            }
            busy = false
            when (outcome) {
                is JwNativeSession.LoginOutcome.Ok -> {
                    reauth = null
                    JwNativeSessions.setAuthedUser(channel, user.trim())
                    JwTicketStore.save(
                        context,
                        channel.casLoginUrl,
                        user.trim(),
                        session.exportCookies(),
                    )
                    resumed = true
                    JwAccountStore.save(context, user.trim(), password)
                    scanTerms(years)
                }

                is JwNativeSession.LoginOutcome.NeedReauth -> {
                    reauth = outcome.state
                    // 码错了就清掉、退回「发送验证码」：让用户重新发一张，而不是对着
                    // 一个已经失效的码反复点提交。
                    reauthCode = ""
                    reauthSent = false
                    error = outcome.state.hint ?: "验证码不正确，请重新获取"
                }

                is JwNativeSession.LoginOutcome.NeedCaptcha ->
                    error = "认证后又要求图片验证码，请重新登录"

                is JwNativeSession.LoginOutcome.Failed -> {
                    error = outcome.message
                    writeJwLog(context, session, "提交验证码", outcome.message)
                }
            }
        }
    }

    fun startImport() {
        val picked = found.filter { it.term.key in selected }
        if (picked.isEmpty() || importing) return
        sheetOpen = false
        importing = true
        note = "正在获取课表…"
        scope.launch {
            val bundles = withContext(Dispatchers.IO) {
                picked.mapNotNull { item ->
                    runCatching { JwNativeSync.take(session, item.term) }.getOrNull()
                }
            }
            importing = false
            note = null
            // 某个学期可能整批解析失败（全部是坏时间字段），返回的 Bundle 里课程为空；
            // 这种不能拿去覆盖课表，只把警告交给用户看。
            val usable = bundles.filter { it.courses.isNotEmpty() }
            if (usable.isEmpty()) {
                val detail = bundles.flatMap { it.warnings }.firstOrNull()
                error = if (detail != null) {
                    "没取到可导入的课程：$detail"
                } else {
                    "没取到课表，可能教务限流，稍后再试"
                }
                return@launch
            }
            // 不直接写库：先把「新增 / 更新 / 移除」摆出来，用户确认后才落。
            pendingImport = usable to
                vm.previewJwImport(usable.map { it.semester to it.courses })
        }
    }

    /** 确认卡点「导入」之后才真正落库。 */
    fun applyImport(bundles: List<JwTermSync.Bundle>) {
        importing = true
        note = "正在写入课表…"
        scope.launch {
            vm.importFromJwBatch(bundles) { ok ->
                importing = false
                note = null
                if (ok) {
                    onImported()
                    // 顺手把考试 / 成绩也抓回来：同一份会话、失败不打扰（见 ViewModel 注释）。
                    vm.syncExamGradesQuietly(context)
                } else {
                    error = "写入课表失败，请重试"
                }
            }
        }
    }

    /**
     * 换通道：Cookie 罐、学期缓存、二次认证状态全部属于「上一条通道」，必须一起作废。
     *
     * 两条通道是两个完全独立的会话（[JwNativeSessions] 按通道各存一份），
     * 不清的话会把在校园网里认证出来的票带进校外通道，服务端一看就对不上。
     */
    fun switchRoute(pref: String) {
        showRoutes = false
        if (pref == routePref) return
        routePref = pref
        // **不清任何一方的 Cookie 罐**：两条通道本来就各存各的会话，手选只是换个入口，
        // 把另一条也注销掉纯属多杀一刀（切回去还得重新收码）。要清的是页面上的
        // 一次性状态：学期列表、二次认证、错误都很可能是上一条通道的结论。
        JwNativeSessions.clearCache()
        JwTermCache.clear(context)
        resumed = false
        restoring = false
        found = emptyList()
        selected = emptySet()
        reauth = null
        captchaBitmap = null
        captchaInput = ""
        error = null
        note = null
        // 用户手选说明他对自动结果不信了：下次重新探，别再拿旧结论应付他。
        if (pref != JwNativeRouter.AUTO) JwNativeRouter.invalidate()
    }

    /**
     * 清除这台设备上留下的登录缓存（菜单里的「清除登录缓存」）。
     *
     * 清的是「票、Cookie、学期列表」这三样一次性状态，**不动保存的学号和密码**：
     * 用户要的是「重新登一次」，不是「把我记的账号删了」。
     */
    fun clearTicket() {
        val account = user.trim()
        // 两条通道的票一起清：菜单写的是「本机登录状态」，只清当前那一条
        // 会让人切个通道又自动连上，看着像没清掉。
        if (account.isNotBlank()) {
            school.routes.forEach { route ->
                JwTicketStore.clear(context, route.casLoginUrl, account)
            }
        }
        school.routes.forEach { route ->
            JwNativeSessions.of(route).clearCookies()
            JwNativeSessions.reset(route)
        }
        JwNativeSessions.clearCache()
        JwTermCache.clear(context)
        resumed = false
        restoring = false
        found = emptyList()
        selected = emptySet()
        reauth = null
        error = null
        note = "已清除登录缓存，下次需要重新登录"
    }

    // 底部是窄胶囊（[DockPillWidth] 140dp），文案压到四字以内，长了会挤成一团。
    val primaryText = when {
        importing -> "导入中"
        scanning -> "查找学期"
        probing || restoring -> "连接中"
        busy -> "登录中"
        reauth != null -> if (reauthSent) "完成认证" else "发送验证码"
        resumed -> "获取课表"
        else -> "登录"
    }
    // 认证阶段这颗胶囊就是「下一步」：还没发码时点它发码，发完码再点它提交。
    // 原来的判定是「没填验证码就禁用」，于是整颗是灰的——屏幕上唯一的按钮灰着，
    // 等于没告诉用户下一步该干什么。
    val primaryEnabled = when {
        // 通道还没判出来时不放行：这一刻还不知道该往哪儿登。
        probing || busy || scanning || importing || restoring -> false
        reauth != null -> if (reauthSent) reauthCode.isNotBlank() else !reauthSending
        // 学号/密码没填完时也别给一颗视死如归的亮按钮：填齐了它才亮起来。
        else -> user.isNotBlank() && password.isNotBlank()
    }
    val primaryIcon = when {
        importing || scanning || busy || restoring || probing -> AppIcons.Refresh
        reauth != null && reauthSent -> AppIcons.ShieldCheck
        reauth != null -> AppIcons.Mail
        // 已连上、胶囊写着「获取课表」：这是「把教务那边的课表取回本机」的动作，
        // 用 download；上面那几支才是「正在转」的状态，仍用 Refresh，两者别同图。
        resumed -> AppIcons.Download
        else -> AppIcons.Login
    }

    ScrollPage(
        // 点空白退出输入由 AppRoot 根部统一处理（全 App 一条规矩），这里不再自己挂手势。
        topBar = {
            // 顶栏只留一个「⋯」：原来右上角常驻「网页」两个字，协议正常时它是一条死路，
            // 却长在主操作位上，看起来像导课必须先选一种登录方式。
            // 「手动网页导入」收进菜单，协议被学校改掉时才用得到。
            //
            // 顶栏和菜单锚点必须放进同一个 Box：ScrollPage 的 topBar 是个普通 lambda，
            // 直接并排放两个兄弟节点会让它们重叠在同一个起点上（锚点的 y 变成状态栏顶上，
            // 而不是顶栏下沿），菜单就压到「⋯」圆钮上了。
            Box(Modifier.fillMaxWidth()) {
                PageTopBar(
                    // 标题写「教务系统」：这一页就是教务那边的入口（登录、同步），
                    // 「导入课表」是用户在这里做的事，不该占标题位。
                    title = "教务系统",
                    onBack = onBack,
                    actionIcon = AppIcons.Dots,
                    actionIconDescription = "更多",
                    onActionIcon = {
                        dismissKeyboard()
                        showMore = true
                    },
                )
                // 「更多」菜单的锚点：与课表页一样，锚的是「⋯」圆钮本身，
                // 而不是顶栏下沿。锚点盒子做成和圆钮同尺寸、同位置（顶栏 56dp 内容区里
                // 圆钮 40dp 居中 → 上边距 8dp，右边距 16dp），
                // 于是课表页那组参数（offsetY 54dp = 圆钮 40dp + 14dp 间隙）在这里
                // 得到一模一样的位置：菜单顶边离圆钮底 14dp，不贴、不压。
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(end = 16.dp, top = 8.dp)
                        .size(RoundButtonSize),
                ) {
                    if (showMore) {
                        AnimatedPopupMenu(
                            // 只剩两条后路：协议被学校改掉、或者登录态卡住了才用得到。
                            // 换账号不再是这里的一项——账号只有一个，改学号那一栏就是了。
                            items = listOf(
                                PopupMenuItem("手动网页导入") {
                                    onOpenWeb(school)
                                },
                                PopupMenuItem("清除登录缓存") {
                                    showMore = false
                                    confirmClearTicket = true
                                },
                            ),
                            onDismiss = { showMore = false },
                            // 与课表页「更多」菜单同一组参数：宽度、行高、间隙全走默认值。
                            offsetY = 54.dp,
                        )
                    }
                }
            }
        },
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            // 底部要留出浮层胶囊的高度 + 间距，最后一行内容不能被压在玻璃下面。
            bottom = 176.dp,
        ),
        spacing = SettingsStyle.CardGap,
        bottomBar = {
            // 主操作走底部那颗液态玻璃胶囊（与「添加时段」「删除课程」同一颗），
            // 不再用旧的黑色实心胶囊：这一页整面都是玻璃/卡片，黑块压在上面像另一个 App 的按钮。
            //
            // 学期面板打开时整颗**滑出屏幕**：两块玻璃同屏、面板下缘正好压在胶囊上，
            // 两边都是半透明表面，会互相透出对方的边和阴影（用户说的「玻璃叠玻璃」）。
            // 只用 offset 平移，不用 alpha / scale / graphicsLayer——那些都会建离屏层，
            // 玻璃的阴影在首帧会按矩形画成方角。面板本身是每帧重采样 backdrop 的，
            // 胶囊滑走的每一帧都会被如实折射，不会留下残影。
            val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
            val dockHide by animateFloatAsState(
                targetValue = if (sheetOpen) 1f else 0f,
                animationSpec = tween(if (sheetOpen) 140 else 200),
                label = "dockHide",
            )
            GlassDockSlot(
                modifier = Modifier.offset(
                    y = imeBottom + DockHideDistance * dockHide,
                ),
            ) {
                GlassDock(
                    text = primaryText,
                    icon = primaryIcon,
                    enabled = primaryEnabled && !sheetOpen,
                    modifier = Modifier.width(DockPillWidth),
                    onClick = {
                        when {
                            reauth != null -> if (reauthSent) submitCode() else sendCode()
                            // 已经连上过（这颗胶囊写着「获取课表」）：直接查学期就好。
                            // 再拿票换一遍纯属多余，换失败还会把本来好用的会话拆掉——
                            // 2026-12-10 那次「连不上」就是在这一步多换了一次票。
                            resumed -> scope.launch { scanTerms(years) }
                            else -> scope.launch { doLogin() }
                        }
                    },
                )
            }
        },
    ) {
        // ------------------------------------------------------------ 登录卡
        SettingsCard(title = "教务账号", dividerStart = SettingsStyle.DividerStartNoIcon) {
            FormRow(label = "学校", horizontalPadding = CARD_ROW_PADDING) {
                Text(
                    text = school.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
            SettingsDivider()
            // 通道：进页面已经自动判好了，这一行只是「现在走哪条」。点它弹菜单选，不在这张卡里
            // 展开——展开会把学号密码往下推一屏。
            // 菜单直接用课表页那套弹出菜单（[AnimatedPopupMenu]）：从这一行展开、
            // 带勾选，和关于页的「更新渠道」是同一种交互，不再是一整块对话框。
            // **自动时只写「自动」**：那只是一次探测的结论，写出来会被读成「已经选定了」。
            // 只有手动指定过，才在这里写通道名。文案也不叫「自动判断」——「判断」是它的实现，
            // 用户要的是「不用我管」这个结果，两个字就够。
            Box {
                FormRow(
                    label = "通道",
                    horizontalPadding = CARD_ROW_PADDING,
                    onClick = {
                        // 学号/密码刚输到一半就点通道：先收起键盘，否则键盘会压在菜单下面。
                        dismissKeyboard()
                        showRoutes = true
                    },
                ) {
                    Text(
                        // 探测中也不写「正在判断…」：自动模式下这一行本来就该是「自动」，
                        // 探测只是它背后的一次实现细节，写出来反而像多了个步骤要等。
                        // 手选过就写通道名（按 routePref 取，探测还没落定也不会写成上一条的名字）。
                        text = if (routePref == JwNativeRouter.AUTO) {
                            "自动"
                        } else {
                            school.routes.firstOrNull { it.key == routePref }?.label ?: channel.label
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.width(4.dp))
                    // 行尾符号与关于页「更新渠道」同一颗：UnfoldMore（紧挨着的上下双三角，
                    // 表示「这里可以展开选一个」），18dp、颜色与左侧结论文字完全一致。
                    // 原来用右尖括号，读起来像「进下一页」，而这里只是原地弹菜单。
                    Icon(
                        imageVector = AppIcons.Selector,
                        contentDescription = "切换通道",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (showRoutes) {
                    AnimatedPopupMenu(
                        items = buildList {
                            add(
                                PopupMenuItem(
                                    label = "自动",
                                    checked = routePref == JwNativeRouter.AUTO,
                                    showCheck = true,
                                ) { switchRoute(JwNativeRouter.AUTO) },
                            )
                            school.routes.forEach { route ->
                                add(
                                    PopupMenuItem(
                                        label = route.label,
                                        checked = routePref == route.key,
                                        showCheck = true,
                                    ) { switchRoute(route.key) },
                                )
                            }
                        },
                        onDismiss = { showRoutes = false },
                        // 行高 54dp：往下让开一整行，菜单才不会压在这行上。
                        width = 168.dp,
                        rowHeight = 44.dp,
                        offsetY = SettingsStyle.RowHeight,
                    )
                }
            }
            SettingsDivider()
            FormRow(label = "学号", horizontalPadding = CARD_ROW_PADDING) {
                InlineTextField(
                    value = user,
                    onValueChange = { user = it },
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Number,
                    placeholder = "请输入学号",
                )
            }
            SettingsDivider()
            FormRow(label = "密码", horizontalPadding = CARD_ROW_PADDING) {
                InlineTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    visualTransformation = PasswordVisualTransformation(),
                    placeholder = "请输入密码",
                )
            }
            if (captchaBitmap != null) {
                SettingsDivider()
                FormRow(label = "验证码", horizontalPadding = CARD_ROW_PADDING) {
                    InlineTextField(
                        value = captchaInput,
                        onValueChange = { captchaInput = it },
                        modifier = Modifier.weight(1f),
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    )
                    Spacer(Modifier.width(12.dp))
                    Image(
                        bitmap = captchaBitmap!!.asImageBitmap(),
                        contentDescription = "换一张验证码",
                        modifier = Modifier
                            .height(32.dp)
                            .width(96.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { refreshCaptcha() },
                    )
                }
            }
        }

        // ------------------------------------------------------------ 二次认证卡
        val state = reauth
        if (state != null) {
            SettingsCard(title = "二次认证", dividerStart = SettingsStyle.DividerStartNoIcon) {
                // 说明坐在卡片顶端，和下面那行之间**不画分割线**：分割线是「行与行之间」
                // 的东西，说明不是一行，画上去会让人以为这是一行表单。
                // 发码/提交失败的原因也走这里（红字），不再另起一块提示把卡片顶开。
                val notice = error ?: reauthMessage
                Text(
                    text = notice ?: "验证码会发到你的企业微信，收到后填在这里",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error != null) DangerInk else TextSecondary,
                    modifier = Modifier.padding(
                        start = CARD_ROW_PADDING,
                        end = CARD_ROW_PADDING,
                        top = 12.dp,
                        bottom = 10.dp,
                    ),
                )
                // 只有一种方式时不摆单选：只有一行勾本来就没得选，
                // 反而让人以为要在这里点一下才能继续。
                if (state.methods.size > 1) {
                    state.methods.forEachIndexed { index, method ->
                        if (index > 0) SettingsDivider()
                        FormRow(
                            label = method.name,
                            horizontalPadding = CARD_ROW_PADDING,
                            onClick = {
                                if (reauthMethodId != method.id) {
                                    reauthMethodId = method.id
                                    reauthSent = false
                                    reauthCode = ""
                                }
                            },
                        ) {
                            if (reauthMethodId == method.id) {
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = null,
                                    tint = Accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                // 输入框和按钮**固定在同一个位置**：发送前输入框不可填、按钮写「发送」，
                // 发送后原地变「重新发送」。原来是发送前只有一颗按钮、发送后才有输入框，
                // 行结构跳一下，看着乱也容易误点。
                // 发码前那颗「发送」用主题蓝：它是这一步唯一的动作，写成一个灰黑小字
                // 就没人看得出这里能点（截图里看着就是一行说明文字）。
                FormRow(label = "验证码", horizontalPadding = CARD_ROW_PADDING) {
                    InlineTextField(
                        value = reauthCode,
                        onValueChange = { reauthCode = it },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(codeFocus),
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                        enabled = reauthSent,
                    )
                    Spacer(Modifier.width(12.dp))
                    TextActionButton(
                        text = when {
                            reauthSending -> "发送中…"
                            reauthSent -> "重新发送"
                            else -> "发送"
                        },
                        enabled = !reauthSending,
                        contentColor = if (reauthSent) InteractionInk else Accent,
                        emphasized = !reauthSent,
                        onClick = { sendCode() },
                    )
                }
            }
        }

        // ------------------------------------------------------------ 出错提示
        // 只显示「卡住了」的原因；进度（正在登录 / 正在查学期）交给底部胶囊，
        // 免得同一件事在页面里说两遍、还把卡片顶来顶去。
        // 左缩进跟卡片内文字对齐，读起来像上面那张卡的注脚。
        // 认证阶段的错误已经显示在那张卡的说明行里（红字），这里不再重复一遍。
        if (error != null && reauth == null) {
            Text(
                text = error.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = DangerInk,
                modifier = Modifier.padding(
                    start = SettingsStyle.ScreenPadding + CARD_ROW_PADDING,
                    end = SettingsStyle.ScreenPadding + CARD_ROW_PADDING,
                ),
            )
        }

        // 页面到这就结束了：「手动网页导入」「清票据」都在顶栏「⋯」菜单里，
        // 这里不再摆任何一行「跳到别处」的入口。
    }

    // ------------------------------------------------------------ 学期面板
    // 与网页导课页共用同一个外层宿主面板，玻璃材质完全一致。
    HostedTermSyncSheet(
        open = sheetOpen,
        scanning = scanning,
        progress = note,
        found = found,
        selected = selected,
        // 与网页导课页同一条判断（共用 MAX_SCAN_YEARS），两页的面板行为一致。
        canScanMore = !scanning && years < MAX_SCAN_YEARS,
        onToggle = { key ->
            selected = if (key in selected) selected - key else selected + key
        },
        onScanMore = { scope.launch { scanTerms(years + 1) } },
        onDismiss = { sheetOpen = false },
        onClosed = { sheetOpen = false },
        onConfirm = { startImport() },
    )

    // ------------------------------------------------------------ 清缓存确认
    // 菜单里点一下就清票、清 Cookie、清学期缓存，代价是下次要重新登一次；这一步不能
    // 顺手做完。入口在右上角「⋯」里，属于屏幕上半部分，所以用居中弹窗，不用贴底面板。
    // 确认键染红（2026-12-11 用户要求）：它虽然不删账号，但确实把登录态清空了。
    if (confirmClearTicket) {
        ConfirmDialog(
            title = "清除登录缓存",
            note = "清除后下次需要重新登录，已保存的学号和密码不受影响",
            confirmText = "清除",
            destructive = true,
            onConfirm = {
                confirmClearTicket = false
                clearTicket()
            },
            onDismiss = { confirmClearTicket = false },
        )
    }

    // ------------------------------------------------------------ 导入确认
    // 原来点「导入」就直接覆盖写库，用户看不到会动多少、也拦不住。
    // 现在先把「新增 / 更新 / 移除」摆出来，确认之后才落。
    pendingImport?.let { (bundles, preview) ->
        AppConfirmDialog(
            title = "确认导入",
            subtitle = if (preview.unchanged) {
                "课表和教务完全一致，导入不会改动任何课程"
            } else {
                "手动添加的课程不会被删除"
            },
            primaryLabel = "导入",
            onPrimary = {
                pendingImport = null
                applyImport(bundles)
            },
            secondaryLabel = "取消",
            onDismiss = { pendingImport = null },
            onSecondary = { pendingImport = null },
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
                        // 移除只会在「教务撤课」时出现，没有就不写，免得像固定格式里的空位。
                        if (term.plan.removed > 0) append(" · 移除 ${term.plan.removed} 门")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            val warnings = bundles.flatMap { it.warnings }
            if (warnings.isNotEmpty()) {
                Text(
                    text = "有 ${warnings.size} 条课程记录未能解析，已跳过：",
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerInk,
                    modifier = Modifier.padding(top = AppSpacing.Sm),
                )
                warnings.take(5).forEach { warning ->
                    Text(
                        text = "· $warning",
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerInk,
                        modifier = Modifier.padding(top = AppSpacing.Xs),
                    )
                }
                if (warnings.size > 5) {
                    Text(
                        text = "…还有 ${warnings.size - 5} 条，导入后可在课表里手动补上",
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerInk,
                        modifier = Modifier.padding(top = AppSpacing.Xs),
                    )
                }
            }
        }
    }

}

/** 卡片内行的左右留白（与设置卡内其它行一致）。 */
private val CARD_ROW_PADDING = 16.dp

/**
 * 底部胶囊「让开学期面板」时往下平移的距离。
 *
 * 只需大于「胶囊高度 64 + 底距 18 + 手势条」，给到 190dp 是为了让阴影也一起出屏——
 * 少了的话面板下缘还会透出一小段胶囊的投影。
 */
private val DockHideDistance = 190.dp

/**
 * 登录链路排障日志：写到应用私有目录 `files/jw-login.log`（`run-as` / adb 可直接拉）。
 *
 * 只记请求地址、状态码、跳转、服务端提示原文——**不含密码、Cookie、票据**。
 * 每一步失败（登录 / 发码 / 提交验证码）都会覆盖成这一轮的最新记录。
 */
private fun writeJwLog(
    context: android.content.Context,
    session: JwNativeSession,
    stage: String,
    message: String,
) {
    runCatching {
        val file = java.io.File(context.filesDir, "jw-login.log")
        file.writeText(
            buildString {
                append("time=").append(System.currentTimeMillis()).append('\n')
                append("stage=").append(stage).append('\n')
                append("msg=").append(message).append('\n')
                append("channel=").append(session.traceChannel).append("\n\n")
                append(session.trace)
                append("\n=== 服务端返回原文 ===\n")
                append(session.lastHtml)
            },
        )
    }
}
