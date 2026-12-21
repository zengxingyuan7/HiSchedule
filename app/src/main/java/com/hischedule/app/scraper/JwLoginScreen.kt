package com.hischedule.app.scraper

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.Icon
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.data.ScheduleRepository
import com.hischedule.app.ui.components.AuthField
import com.hischedule.app.ui.components.DockPillWidth
import com.hischedule.app.ui.components.GlassDock
import com.hischedule.app.ui.components.GlassDockSlot
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.noRippleClick
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 教务登录页（App 级独立页面）：只做一件事——把教务会话认证出来，成功后回调 [onSuccess] 返回。
 *
 * 从「导课页的附属步骤」提为独立能力（2026-12-17）：入口有三处——我的页「教务账号」、
 * 首启引导、以及考试 / 成绩 / 空教室会话失效时的「去登录」。一处登录，四处共用同一份会话。
 *
 * [onSuccess] 由调用方决定回哪里：常规导课入口回导课页继续选学期；考试 / 成绩的「去登录」
 * 回来源页补刷；首启则继续引导首次导课。登录页**不导课、不扫描学期、不写课表**。
 *
 * 认证本身和原来的导课页完全同一套（[JwNativeSession]：账密 + 图片验证码 + 企业微信
 * 二次认证 + CAS 换票），协议层一行没改；只是把 UI 与流程编排搬到了这里。
 *
 * 版式（2026-12-17 改版，跟软件现有白卡 + 发丝线风格统一）：
 * - 顶栏只留返回圆钮与居中的校名「广东海洋大学」；通道自动探测，页面不再有切换入口；
 * - 一张白卡（[SettingsCard]）：「教务系统」走公共组件 title 画在卡片外上方，卡内三行
 *   （[AuthField]）学号 / 密码 / 验证码，标签常驻左侧，
 *   聚焦时标签与光标转 `Accent`；图片验证码与二次认证验证码共用第三行，原地展开不换页；
 * - 二次认证时账密两行保留并压暗锁定，下方发丝线隔出验证码行；自动发送第一条验证码，
 *   只留一行「已发送至企业微信」提示，不做验证方式切换；顶栏返回先退一步回账密状态；
 * - 主行动是贴底液态玻璃胶囊 [GlassDock]（图标在上文字在下），不是实心大胶囊。
 *
 * 账号只记一个（[JwAccountStore]）：进页面学号、密码已填好，换人直接改这两栏，登录成功覆盖。
 */
@Composable
fun JwLoginScreen(
    school: JwSchool,
    onBack: () -> Unit,
    /** 认证成功（含票据静默续上）：调用方决定回哪里、要不要补刷。 */
    onSuccess: () -> Unit,
) {
    if (school.routes.isEmpty()) return

    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    fun dismissKeyboard() {
        keyboard?.hide()
        focus.clearFocus()
    }

    // 通道自动探测：进页面先判一次，不再给手动切换入口。
    var channel by remember(school) { mutableStateOf(school.routes.first()) }
    var probing by remember(school) { mutableStateOf(true) }
    val session = remember(channel) { JwNativeSessions.of(channel) }
    // 这份 Cookie 罐当前是按哪个学号准备的：同一人反复试（验证码填错等）保留已拉好的
    // 登录页表单与指纹，换人才清——否则每次点登录都白重拉一遍登录页 + 指纹。
    var sessionAccount by remember(channel) { mutableStateOf("") }

    val savedAccount = remember { JwAccountStore.load(context) }
    var user by remember { mutableStateOf(savedAccount?.user.orEmpty()) }
    var password by remember { mutableStateOf(savedAccount?.password.orEmpty()) }
    var passwordVisible by remember { mutableStateOf(false) }

    // 静默续期正在进行：锁住底部胶囊，避免和续期抢同一份 Cookie 罐。
    var restoring by remember { mutableStateOf(false) }

    /**
     * 用本地票据静默续会话（免密码、免企业微信码）。成功即视为已登录，[onSuccess] 返回。
     * 失败分两种：票被服务端否掉 → 票和 Cookie 一起删；网络异常 / 还要二次认证 → 留着下次再试。
     */
    suspend fun resumeWithTicket(account: String, bound: JwTicketStore.Bound): Boolean {
        if (account.isBlank()) return false
        val ch = bound.channel
        val s = JwNativeSessions.of(ch)
        if (JwNativeSessions.authedUser(ch) == account && s.hasTicket()) return true
        restoring = true
        s.importCookies(bound.cookies)
        val outcome = withContext(Dispatchers.IO) {
            runCatching { s.completeService() }.getOrNull()
        }
        restoring = false
        return when (outcome) {
            is JwNativeSession.LoginOutcome.Ok -> {
                JwNativeSessions.setAuthedUser(ch, account)
                true
            }

            is JwNativeSession.LoginOutcome.Failed -> {
                writeJwLog(context, s, "续期", outcome.message)
                if (outcome.ticketInvalid) {
                    JwTicketStore.clear(context, ch, account)
                    s.clearCookies()
                    JwNativeSessions.reset(ch)
                }
                false
            }

            else -> false
        }
    }

    // 进页面：有票据先按票据绑定的通道静默续一次，不跟着自动探测换通道；
    // 没有票 / 续不上再按当前网络自动选通道，登录成功后票据绑定到新通道。
    LaunchedEffect(school) {
        probing = true
        val account = JwAccountStore.load(context)?.user.orEmpty()
        val bound = withContext(Dispatchers.IO) {
            if (account.isBlank()) null else JwTicketStore.loadBound(context, school, account)
        }
        val picked = withContext(Dispatchers.IO) {
            bound?.channel ?: JwNativeRouter.resolve(school.routes, JwNativeRouter.AUTO)
        }
        channel = picked
        probing = false
        if (bound != null && resumeWithTicket(account, bound)) {
            JwProfileSync.prefetch(context, school, account)
            onSuccess()
            return@LaunchedEffect
        }
        if (bound != null) {
            val fallback = withContext(Dispatchers.IO) {
                JwNativeRouter.resolve(school.routes, JwNativeRouter.AUTO)
            }
            channel = fallback
        }
    }

    var captchaInput by remember { mutableStateOf("") }
    var captchaBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val captchaFocus = remember { FocusRequester() }
    LaunchedEffect(captchaBitmap) {
        if (captchaBitmap != null) runCatching { captchaFocus.requestFocus() }
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var reauth by remember { mutableStateOf<JwNativeSession.JwReauthState?>(null) }
    var reauthMethodId by remember { mutableStateOf("") }
    var reauthCode by remember { mutableStateOf("") }
    var reauthSent by remember { mutableStateOf(false) }
    var reauthSending by remember { mutableStateOf(false) }
    var reauthMessage by remember { mutableStateOf<String?>(null) }
    // 重发冷却：发送成功后 60 秒内不再允许重发，避免连点刷验证码。
    var reauthCooldown by remember { mutableStateOf(0) }
    // 每次发送成功递增，用来重新聚焦验证码框（含「重新发送」）。
    var focusCodeNonce by remember { mutableStateOf(0) }
    val codeFocus = remember { FocusRequester() }
    // 进入二次认证后自动发第一条验证码。
    var autoSendPending by remember { mutableStateOf(false) }

    LaunchedEffect(reauthCooldown) {
        if (reauthCooldown > 0) {
            delay(1000)
            reauthCooldown -= 1
        }
    }
    LaunchedEffect(focusCodeNonce) {
        if (focusCodeNonce > 0) runCatching { codeFocus.requestFocus() }
    }

    /** 默认优先企业微信，其次接口当前指定的方式；不提供页面切换入口。 */
    fun selectReauthMethod(state: JwNativeSession.JwReauthState) {
        val wecom = state.methods.firstOrNull {
            it.name.contains("企业微信") || it.name.contains("企微")
        }
        val current = state.methods.firstOrNull { it.id == state.reAuthType }
        reauthMethodId = (wecom ?: current ?: state.methods.firstOrNull())?.id.orEmpty()
    }

    /** 进入二次认证状态（同屏展开验证码行）：重置输入并排队自动发送第一条验证码。 */
    fun beginReauth(state: JwNativeSession.JwReauthState) {
        reauth = state
        reauthCode = ""
        reauthSent = false
        reauthSending = false
        reauthCooldown = 0
        reauthMessage = null
        error = null
        selectReauthMethod(state)
        autoSendPending = true
    }

    /** 认证成功后的统一收尾：写票 / 记账号 / 报成功。导课与补刷交给调用方。 */
    suspend fun onAuthenticated(account: String, secret: String) {
        captchaBitmap = null
        captchaInput = ""
        reauth = null
        reauthMessage = null
        autoSendPending = false
        JwNativeSessions.setAuthedUser(channel, account)
        JwTicketStore.save(context, channel, account, session.exportCookies())
        val previousOwner = JwAccountStore.resultsOwner(context)
        JwAccountStore.save(context, account, secret)
        JwAccountStore.setResultsOwner(context, account)
        if (previousOwner != null && previousOwner != account) {
            // 换人了：成绩 / 考试 / 学籍资料属于上一个学生，不能留给新账号。
            withContext(Dispatchers.IO) {
                ScheduleRepository.get(context).clearStudentResults()
                JwProfileStore.clear(context)
                JwAccountLogout.clearLog(context)
            }
        }
        // 登录成功顺手预热学生资料（姓名 / 学籍），不阻塞回跳；失败静默，资料页可重试。
        JwProfileSync.prefetch(context, school, account)
        onSuccess()
    }

    fun refreshCaptcha() {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { runCatching { session.captcha() }.getOrNull() }
            val decoded = bytes?.let {
                runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
            }
            if (decoded != null) {
                captchaInput = ""
                captchaBitmap = decoded
            }
        }
    }

    /** 二次认证顶栏返回：丢弃本次验证码状态，解锁账密两行、回第一步。 */
    fun backToPassword() {
        reauth = null
        reauthCode = ""
        reauthSent = false
        reauthSending = false
        reauthCooldown = 0
        reauthMessage = null
        error = null
        autoSendPending = false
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
                    // 新码到了：旧输入作废，清空并重新聚焦验证码框；同时开始重发冷却。
                    reauthCode = ""
                    reauthCooldown = ResendCooldownSeconds
                    focusCodeNonce += 1
                    reauthMessage = "已发送至${method.name}"
                }

                is JwNativeSession.CodeOutcome.Failed -> {
                    error = outcome.message
                    reauthMessage = null
                    writeJwLog(context, session, "发送验证码", outcome.message)
                }
            }
        }
    }

    // 进入二次认证后：自动发第一条验证码；正在发送时等它结束再发下一条。
    LaunchedEffect(autoSendPending, reauth, reauthMethodId, reauthSending) {
        val state = reauth
        if (autoSendPending && state != null && !reauthSending) {
            if (state.methods.any { it.id == reauthMethodId }) {
                autoSendPending = false
                sendCode()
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
        error = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { session.submitCode(state, method, code) }.getOrElse {
                    JwNativeSession.LoginOutcome.Failed(it.message ?: "认证失败")
                }
            }
            busy = false
            when (outcome) {
                is JwNativeSession.LoginOutcome.Ok ->
                    onAuthenticated(user.trim(), password)

                is JwNativeSession.LoginOutcome.NeedReauth -> {
                    // 验证码不对：留在验证码行，旧输入清空，用户可点右侧重发。
                    reauth = outcome.state
                    reauthCode = ""
                    reauthSent = false
                    reauthCooldown = 0
                    reauthMessage = null
                    error = outcome.state.hint ?: "验证码不正确，请重新获取"
                }

                is JwNativeSession.LoginOutcome.NeedCaptcha -> {
                    reauthMessage = null
                    error = "认证后又要求图片验证码，请重新登录"
                }

                is JwNativeSession.LoginOutcome.Failed -> {
                    error = outcome.message
                    reauthMessage = null
                    writeJwLog(context, session, "提交验证码", outcome.message)
                }
            }
        }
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
        session.trace.setLength(0)
        // 这个进程里已完整认证过同一人：先拿 CAS 票据换一次教务会话，换到就直接成功返回。
        if (account == JwNativeSessions.authedUser(channel) && session.hasTicket()) {
            val renewed = withContext(Dispatchers.IO) {
                runCatching { session.completeService() }.getOrNull()
            }
            when (renewed) {
                is JwNativeSession.LoginOutcome.Ok -> {
                    busy = false
                    onAuthenticated(account, secret)
                    return
                }

                is JwNativeSession.LoginOutcome.NeedReauth -> {
                    busy = false
                    beginReauth(renewed.state)
                    return
                }

                else -> {
                    val why = (renewed as? JwNativeSession.LoginOutcome.Failed)?.message
                        ?: "换票没有返回结果"
                    writeJwLog(context, session, "续期", why)
                    session.clearCookies()
                    JwNativeSessions.reset(channel)
                }
            }
        } else if (account != JwNativeSessions.authedUser(channel) && sessionAccount != account) {
            // 换人了（或首次登录）：上一个人的 Cookie / 预准备表单都不能再用。
            // 同一人重试时不再清，保住已缓存的登录页表单与设备指纹。
            session.clearCookies()
            JwNativeSessions.clearCache()
            sessionAccount = account
        }
        val captcha = captchaInput
        val outcome = withContext(Dispatchers.IO) {
            runCatching {
                var form = session.openLoginForm()
                if (form == null && session.loginPageAlreadyAuthed && session.hasTicket()) {
                    val renewed = session.completeService()
                    if (renewed is JwNativeSession.LoginOutcome.Ok) {
                        return@runCatching renewed
                    }
                    session.clearCookies()
                    JwNativeSessions.reset(channel)
                    form = session.openLoginForm()
                } else if (form == null && session.hasTicket()) {
                    session.clearCookies()
                    JwNativeSessions.reset(channel)
                    form = session.openLoginForm()
                }
                if (form == null) {
                    return@runCatching JwNativeSession.LoginOutcome.Failed(
                        session.loginPageFailureMessage()
                            ?: "教务没有返回登录页，请稍后再试",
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
        when (outcome) {
            is JwNativeSession.LoginOutcome.Ok -> onAuthenticated(account, secret)

            is JwNativeSession.LoginOutcome.NeedCaptcha -> {
                captchaInput = ""
                captchaBitmap = outcome.image?.let {
                    runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull()
                }
                error = if (captchaBitmap == null) {
                    "教务要求图片验证码，但没取到验证码图，请稍后再试"
                } else {
                    "请输入图片验证码"
                }
            }

            is JwNativeSession.LoginOutcome.NeedReauth -> beginReauth(outcome.state)

            is JwNativeSession.LoginOutcome.Failed -> {
                error = outcome.message
                writeJwLog(context, session, "登录", outcome.message)
                // 失败后旧表单的 execution / 盐可能已作废，下一次重新拉登录页（Cookie 与指纹保留）。
                session.invalidateLoginForm()
                // 已经出现过图片验证码：失败后旧图通常作废，清空输入并自动换一张，
                // 否则用户拿旧码反复提交只会继续失败。
                if (captchaBitmap != null) {
                    captchaInput = ""
                    refreshCaptcha()
                }
            }
        }
    }

    val busyNow = probing || restoring || busy || reauthSending
    val dockText = when {
        probing || restoring -> "连接中"
        busy -> if (reauth != null) "验证中" else "登录中"
        reauthSending -> "发送中"
        reauth != null -> if (reauthSent) "验证" else "发送"
        else -> "登录"
    }
    val dockIcon = when {
        busyNow -> AppIcons.Refresh
        reauth != null -> AppIcons.ShieldCheck
        else -> AppIcons.Login
    }
    val dockEnabled = when {
        probing || restoring || busy || reauthSending -> false
        reauth != null -> if (reauthSent) reauthCode.isNotBlank() else true
        else -> user.isNotBlank() && password.isNotBlank()
    }
    val onPrimary: () -> Unit = {
        when {
            reauth != null -> if (reauthSent) submitCode() else sendCode()
            else -> scope.launch { doLogin() }
        }
    }

    val scrollState = rememberScrollState()
    ScrollPage(
        modifier = Modifier.imePadding(),
        scrollState = scrollState,
        topBar = {
            PageTopBar(
                title = "广东海洋大学",
                onBack = {
                    if (reauth != null) {
                        dismissKeyboard()
                        backToPassword()
                    } else {
                        onBack()
                    }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GlassDockSlot {
                    GlassDock(
                        text = dockText,
                        icon = dockIcon,
                        enabled = dockEnabled,
                        onClick = onPrimary,
                        modifier = Modifier.widthIn(min = DockPillWidth),
                    )
                }
            }
        },
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            bottom = 132.dp,
        ),
    ) {
        val state = reauth
        val captchaError = state == null && captchaBitmap != null && error?.contains("验证码") == true
        val userError = state == null && captchaBitmap == null && error != null &&
            (error!!.contains("学号") || error!!.contains("账号"))
        val passwordError = state == null && captchaBitmap == null && error != null &&
            (error!!.contains("密码") || error!!.contains("账号"))

        // 白卡表单：和设置页同一种卡片与发丝线，三行标签固定在左，输入无框。
        // 「教务系统」用公共组件的 title 画在卡片外上方（不是卡内），校名归顶栏。
        SettingsCard(
            title = "教务系统",
            dividerStart = SettingsStyle.DividerStartNoIcon,
            dividerEnd = SettingsStyle.DividerEnd,
        ) {
            AuthField(
                value = user,
                onValueChange = { next ->
                    if (error != null) error = null
                    // 换学号时清掉旧的已保存密码，避免把 A 的密码送给 B 的账号。
                    if (next != user && savedAccount != null && next != savedAccount.user) {
                        password = ""
                        passwordVisible = false
                    }
                    user = next
                },
                label = "学号",
                placeholder = "请输入学号",
                enabled = state == null,
                isError = userError,
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
                keyboardActions = KeyboardActions(
                    onNext = { focus.moveFocus(FocusDirection.Down) },
                ),
            )
            SettingsDivider()
            AuthField(
                value = password,
                onValueChange = {
                    if (error != null) error = null
                    password = it
                },
                label = "密码",
                placeholder = "请输入密码",
                enabled = state == null,
                isError = passwordError,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                keyboardActions = KeyboardActions(
                    onDone = {
                        dismissKeyboard()
                        scope.launch { doLogin() }
                    },
                ),
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailing = {
                    if (state == null) {
                        Box(
                            modifier = Modifier
                                .size(TouchMin)
                                .clip(AppRadius.Capsule)
                                .noRippleClick { passwordVisible = !passwordVisible },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) AppIcons.Eye else AppIcons.EyeClosed,
                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                                tint = TextSecondary,
                                modifier = Modifier.size(AppSpacing.Xl),
                            )
                        }
                    }
                },
            )

            if (state == null) {
                if (captchaBitmap != null) {
                    SettingsDivider()
                    AuthField(
                        value = captchaInput,
                        onValueChange = {
                            if (error != null) error = null
                            captchaInput = it
                        },
                        label = "验证码",
                        placeholder = "请输入验证码",
                        isError = captchaError,
                        // 验证码可能含字母：用文本键盘，不能用纯数字键盘。
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done,
                        keyboardActions = KeyboardActions(
                            onDone = {
                                dismissKeyboard()
                                scope.launch { doLogin() }
                            },
                        ),
                        letterSpacing = 1.5.sp,
                        focusRequester = captchaFocus,
                        trailing = {
                            Image(
                                bitmap = captchaBitmap!!.asImageBitmap(),
                                contentDescription = "换一张验证码",
                                modifier = Modifier
                                    .width(CaptchaWidth)
                                    .height(CaptchaHeight)
                                    .clip(RoundedCornerShape(AppRadius.Tag))
                                    .noRippleClick { refreshCaptcha() },
                            )
                        },
                    )
                }
            } else {
                // 二次认证：账密两行留在原位压暗锁定，下方发丝线隔出验证码行（不换页、不换标题）。
                SettingsDivider()
                val resendText = when {
                    reauthSending -> "发送中"
                    !reauthSent -> "发送"
                    reauthCooldown > 0 -> "${reauthCooldown}s"
                    else -> "重新发送"
                }
                val resendEnabled = !reauthSending && (!reauthSent || reauthCooldown == 0)
                AuthField(
                    value = reauthCode,
                    onValueChange = {
                        if (error != null) error = null
                        reauthCode = it
                    },
                    label = "验证码",
                    placeholder = "请输入验证码",
                    enabled = reauthSent,
                    isError = reauthSent && error != null,
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                    keyboardActions = KeyboardActions(
                        onDone = {
                            dismissKeyboard()
                            submitCode()
                        },
                    ),
                    focusRequester = codeFocus,
                    letterSpacing = 2.sp,
                    trailing = {
                        ResendAction(
                            text = resendText,
                            enabled = resendEnabled,
                            onClick = { sendCode() },
                        )
                    },
                )
            }
        }

        val notice = if (state == null) error else (error ?: reauthMessage)
        if (notice != null) {
            Spacer(Modifier.height(AppSpacing.Sm))
            Text(
                text = notice,
                fontSize = AppType.Footnote,
                color = if (error != null) DangerInk else TextSecondary,
                modifier = Modifier.padding(
                    start = SettingsStyle.ScreenPadding + AppSpacing.Xs,
                    end = SettingsStyle.ScreenPadding + AppSpacing.Xs,
                ),
            )
        }
    }
}

/** 图片验证码显示区域的宽高（点图换一张）。 */
private val CaptchaWidth = 84.dp
private val CaptchaHeight = 30.dp

/** 登录页可点元素的最小触控尺寸。 */
private val TouchMin = 44.dp

/** 二次认证验证码发送后的重发冷却秒数。 */
private const val ResendCooldownSeconds = 60

/**
 * 验证码行右侧的文字动作：可点时为 `Accent`，冷却 / 发送中为次级灰；
 * 文案随状态变「发送 / 发送中 / 58s / 重新发送」，不进胶囊、不画描边。
 */
@Composable
private fun ResendAction(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = TouchMin)
            .clip(AppRadius.Capsule)
            .then(if (enabled) Modifier.noRippleClick(onClick) else Modifier)
            .padding(horizontal = AppSpacing.Xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = AppType.Footnote,
            color = if (enabled) Accent else TextSecondary,
            maxLines = 1,
        )
    }
}

/**
 * 登录链路排障日志：写到应用私有目录 `files/jw-login.log`（`run-as` / adb 可直接拉）。
 * 只记请求地址、状态码、跳转、服务端提示原文——不含密码、Cookie、票据。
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
