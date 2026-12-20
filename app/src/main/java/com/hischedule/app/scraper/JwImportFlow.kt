package com.hischedule.app.scraper

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.CourseMergePreview
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「教务导课」的弹窗流程：不占页面，从周课表「＋ → 教务导课」触发后直接把学期面板顶出来。
 *
 * 触发后按顺序做：
 * 1. 先把底部学期面板弹出来，显示「正在连接教务…」（不给用户一段没反馈的空白等待）；
 * 2. 自动选通道，本进程已完整认证过就直接复用活会话，否则用本地票据静默续一次；
 * 3. 会话可用 → 立刻扫描可导入的学期，结果填进面板（默认勾当前学期）；
 * 4. 没存账号 / 票据失效 → 回调 [onNeedLogin] 跳独立登录页；登录成功后调用方再次触发本流程。
 *
 * 导入确认卡也在这里画（走全局 AppDialogHost），整个流程结束 / 被取消都通过 [onFinished]
 * 通知调用方把本流程从组合里摘掉。
 */
@Composable
fun JwImportFlow(
    vm: ScheduleViewModel,
    school: JwSchool,
    /** 没有可用会话时回调：由调用方跳登录页，成功后重新触发本流程。 */
    onNeedLogin: () -> Unit,
    /** 流程结束（导入完成 / 取消 / 失败）：调用方撤掉本流程。 */
    onFinished: () -> Unit,
) {
    if (school.routes.isEmpty()) {
        LaunchedEffect(Unit) { onFinished() }
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sheetOpen by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    /** 面板是流程自己收起的（去取课表 / 出确认卡），不是用户取消：宿主回传 onClosed 时别当成取消。 */
    var keepAlive by remember { mutableStateOf(false) }

    /** 正在定通道 / 续会话。和 [scanning] 一起驱动面板里的进度文字。 */
    var preparing by remember { mutableStateOf(true) }
    var scanning by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<String?>("正在连接教务…") }
    var found by remember { mutableStateOf<List<JwNativeSync.Found>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var years by remember { mutableStateOf(2) }
    var importing by remember { mutableStateOf(false) }
    var pendingImport by remember {
        mutableStateOf<Pair<List<JwNativeSync.Bundle>, CourseMergePreview>?>(null)
    }
    /** 部分学期取数失败的原因：写进确认卡里，不能走轻提示（会被弹窗遮住看不见）。 */
    var fetchFailures by remember { mutableStateOf<List<String>>(emptyList()) }
    var session by remember { mutableStateOf<JwNativeSession?>(null) }
    var channel by remember { mutableStateOf<JwNativeChannel?>(null) }

    fun finish() {
        if (finished) return
        finished = true
        sheetOpen = false
        onFinished()
    }

    fun defaultSelection(list: List<JwNativeSync.Found>): Set<String> {
        if (list.isEmpty()) return emptySet()
        val guess = JwTerm.guess().key
        val pick = list.firstOrNull { it.term.key == guess }?.term?.key ?: list.first().term.key
        return setOf(pick)
    }

    /** 找一份可用会话：先复用本进程已认证的活会话，再退回本地票据静默续（同登录页 / 资料同步）。 */
    suspend fun resumeSession(account: String): Pair<JwNativeSession, JwNativeChannel>? =
        resumeJwSession(context, school, account) { progress = it }

    /** 扫描可导入的学期；失败时收面板并提示 / 转登录。 */
    suspend fun scanTerms(startYears: Int) {
        if (scanning) return
        val s = session ?: return
        val ch = channel ?: return
        scanning = true
        progress = "正在查找学期…"
        var scanYears = startYears.coerceIn(1, MAX_SCAN_YEARS)
        var result: List<JwNativeSync.Found> = emptyList()
        var failure: String? = null
        while (true) {
            val terms = JwTerm.recent(years = scanYears)
            val scanned = withContext(Dispatchers.IO) {
                runCatching {
                    JwNativeSync.scan(s, terms) { done, total ->
                        scope.launch { progress = "正在查找学期 $done/$total" }
                    }
                }.onFailure { failure = it.message }.getOrDefault(emptyList())
            }
            if (scanned.isEmpty() && failure != null) break
            result = scanned
            val oldest = terms.minOfOrNull { it.startYear }
            val hasOlder = oldest != null && scanned.any { it.term.startYear == oldest }
            if (!hasOlder || scanYears >= MAX_SCAN_YEARS) break
            scanYears += 1
        }
        scanning = false
        years = scanYears
        progress = null
        if (result.isEmpty()) {
            val base = failure ?: "没有找到有课的学期，可能这个账号没有课表权限"
            if (base.contains("过期") || base.contains("重新登录")) {
                // 会话掉了：清掉这份 Cookie，请用户重新登录一次（成功后会自动再弹本面板）。
                s.clearCookies()
                JwNativeSessions.reset(ch)
                vm.postMessage(base)
                finish()
                onNeedLogin()
            } else {
                vm.postMessage(base)
                finish()
            }
            return
        }
        found = result
        selected = defaultSelection(result)
        JwTermCache.save(context, result, scanYears)
    }

    /** 取选中学期的课表，取到后弹确认卡。 */
    fun startImport() {
        val s = session ?: return
        val ch = channel ?: return
        val picked = found.filter { it.term.key in selected }
        if (picked.isEmpty() || importing) return
        keepAlive = true
        sheetOpen = false
        importing = true
        fetchFailures = emptyList()
        progress = "正在获取课表…"
        // 面板内的行内进度已经有了，不再往全局发「正在获取」轻提示（2026-12-19 删过程播报）。
        scope.launch {
            val failures = mutableListOf<String>()
            // 任一学期报「过期 / 重新登录」都算会话掉了（不能只看第一条失败：多个学期里
            // 可能第一条是网络错误、后面才是会话过期）。
            var expired = false
            val bundles = withContext(Dispatchers.IO) {
                picked.mapNotNull { item ->
                    runCatching { JwNativeSync.take(s, item.term) }
                        .onFailure { error ->
                            val msg = error.message.orEmpty()
                            failures += "${item.term.label}：${msg.ifBlank { "网络不给力" }}"
                            if (msg.contains("过期") || msg.contains("重新登录")) expired = true
                        }
                        .getOrNull()
                }
            }
            importing = false
            val usable = bundles.filter { it.courses.isNotEmpty() }
            if (usable.isEmpty()) {
                // 取数失败 ≠ 没课：先报真实原因（会话过期就清掉作废会话并去重新登录），
                // 只有真的取到了课表、但一条可导入的课程都没有时，才走下面的解析警告提示。
                if (failures.isNotEmpty()) {
                    if (expired) {
                        s.clearCookies()
                        JwNativeSessions.reset(ch)
                    }
                    vm.postMessage("导入失败：${failures.joinToString("；")}")
                    finish()
                    if (expired) onNeedLogin()
                    return@launch
                }
                val detail = bundles.flatMap { it.warnings }.firstOrNull()
                vm.postMessage(
                    if (detail != null) {
                        "没取到可导入的课程：$detail"
                    } else {
                        "教务没有返回所选学期的课程"
                    },
                )
                finish()
                return@launch
            }
            // 部分学期取失败：成功的照常走确认卡，没取到的写进确认卡正文——
            // 不能 postMessage：确认卡是遮罩弹窗，轻提示会被压在它下面看不到。
            fetchFailures = failures.toList()
            pendingImport = usable to
                vm.previewJwImport(usable.map { it.semester to it.courses })
        }
    }

    fun applyImport(bundles: List<JwNativeSync.Bundle>) {
        importing = true
        scope.launch {
            // guardShrink = false：确认卡上已经逐学期列了「新增 / 更新 / 删除」多少门，
            // 用户点确认就是知情的。守卫只用来拦「没人看就落库」的那两条静默路径。
            vm.importFromJwBatch(bundles, guardShrink = false) { ok ->
                importing = false
                if (ok) vm.syncExamGradesQuietly(context)
                finish()
            }
        }
    }

    LaunchedEffect(Unit) {
        val account = JwAccountStore.load(context)?.user.orEmpty()
        if (account.isBlank()) {
            finish()
            onNeedLogin()
            return@LaunchedEffect
        }
        // 面板先出来，连接 / 续期 / 扫描的进度都在面板里显示。
        sheetOpen = true
        val resumed = resumeSession(account)
        preparing = false
        if (resumed == null) {
            progress = null
            finish()
            onNeedLogin()
            return@LaunchedEffect
        }
        session = resumed.first
        channel = resumed.second
        scanTerms(years)
    }

    HostedTermSyncSheet(
        open = sheetOpen,
        scanning = preparing || scanning,
        progress = progress,
        found = found,
        selected = selected,
        canScanMore = !preparing && !scanning && years < MAX_SCAN_YEARS,
        onToggle = { key ->
            selected = if (key in selected) selected - key else selected + key
        },
        onScanMore = { scope.launch { scanTerms(years + 1) } },
        onDismiss = { finish() },
        onClosed = {
            sheetOpen = false
            if (!keepAlive) finish()
        },
        onConfirm = { startImport() },
    )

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
            onDismiss = {
                pendingImport = null
                finish()
            },
            onSecondary = {
                pendingImport = null
                finish()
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
            if (fetchFailures.isNotEmpty()) {
                Text(
                    text = "以下学期没取到（不会导入）：",
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerInk,
                    modifier = Modifier.padding(top = AppSpacing.Sm),
                )
                fetchFailures.forEach { failure ->
                    Text(
                        text = "· $failure",
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerInk,
                        modifier = Modifier.padding(top = AppSpacing.Xs),
                    )
                }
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

/**
 * 找一份可用会话：先复用本进程已认证的活会话，再退回本地票据静默续（同登录页 / 资料同步）。
 *
 * 「教务导课」与「立刻刷新」共用这一份：两条通路拿会话的口径必须一致，
 * 不然同一个人常常一边能续上、另一边却要重新登录。
 */
internal suspend fun resumeJwSession(
    context: Context,
    school: JwSchool,
    account: String,
    onProgress: (String) -> Unit = {},
): Pair<JwNativeSession, JwNativeChannel>? {
    // 本进程已经完整认证过这个人：通道缓存仍然有效、且就是这条时才直接复用活会话。
    // 不能拿 hasTicket()（CASTGC）判断——广海 CAS 不下发这个名字的票。
    //
    // 缓存为空 = 网络刚切过（HiScheduleApp 的 NetworkCallback 已清）或还没探过：
    // 这时不能凭 authedUser 继续走旧通道，先重新探一次；探到的还是同一条才复用，
    // 不同就换到新通道（下面用它的票据续期），别让校园网→蜂窝后卡死在旧地址上。
    school.routes.firstOrNull { JwNativeSessions.authedUser(it) == account }?.let { authed ->
        val cached = JwNativeRouter.cachedRoute(school.routes)
        if (cached != null) {
            if (cached.key == authed.key) return JwNativeSessions.of(authed) to authed
        } else {
            val probed = withContext(Dispatchers.IO) {
                runCatching { JwNativeRouter.resolve(school.routes, JwNativeRouter.AUTO) }.getOrNull()
            }
            if (probed?.key == authed.key) {
                return JwNativeSessions.of(authed) to authed
            }
        }
    }
    // 票据绑定了认证通道：按票据绑定的那条续期，不按自动探测结果找票。
    val bound = withContext(Dispatchers.IO) {
        JwTicketStore.loadBound(context, school, account)
    } ?: return null
    val route = bound.channel
    val s = JwNativeSessions.of(route)
    onProgress("正在恢复会话…")
    s.importCookies(bound.cookies)
    // CAS 对「会话票据换 service 票据」偶尔第一次先弹二次认证页（顺带刷新指纹），
    // 紧接着再换一次就 302 回教务，所以最多试两次，别一次放弃。
    repeat(2) { attempt ->
        val outcome = withContext(Dispatchers.IO) {
            runCatching { s.completeService() }.getOrNull()
        }
        when (outcome) {
            is JwNativeSession.LoginOutcome.Ok -> {
                // 续期途中退出登录 / 换人了：不能把票据写回已清空的存储。
                if (JwAccountStore.currentUser(context) != account) {
                    s.clearCookies()
                    JwNativeSessions.reset(route)
                    return null
                }
                JwNativeSessions.setAuthedUser(route, account)
                // 换票过程会刷新 Cookie，回写一份保持本地票据最新。
                JwTicketStore.save(context, route, account, s.exportCookies())
                return s to route
            }

            is JwNativeSession.LoginOutcome.Failed -> {
                writeImportLog(context, s, "续期", outcome.message)
                if (outcome.ticketInvalid) {
                    JwTicketStore.clear(context, route, account)
                    s.clearCookies()
                    JwNativeSessions.reset(route)
                    return null
                }
                if (attempt == 1) {
                    // 票据还在、请求却失败：可能是网络切换后这条通道已经不可达。
                    // 清掉自动判定缓存，下一次登录/导课会重新探测，而不是继续撞旧地址。
                    JwNativeRouter.invalidate()
                    return null
                }
            }

            is JwNativeSession.LoginOutcome.NeedReauth -> {
                if (attempt == 1) return null
            }

            else -> {
                // completeService 抛异常（连接超时 / TLS 失败等）：同样让下一次重新探测。
                JwNativeRouter.invalidate()
                return null
            }
        }
    }
    return null
}

/** 导课流程的续期排障日志（登录页那份在 JwLoginScreen）。 */
internal fun writeImportLog(
    context: Context,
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
