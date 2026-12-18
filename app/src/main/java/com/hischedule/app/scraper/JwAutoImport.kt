package com.hischedule.app.scraper

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.hischedule.app.ui.ScheduleViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 登录成功后的静默全量导入：**把所有有课的学期一次导完，不弹学期面板、不出确认卡**。
 *
 * 2026-12-18 用户要求：「如果登录账号，会自动将所有学期的课程表导入，不需要用户确认」。
 * 与 [JwImportFlow] 的分工：
 * - 本流程只在登录成功时由 AppRoot 触发，全程无 UI，进度与结果都走 `postMessage`（Snackbar）；
 * - [JwImportFlow] 仍是「＋ → 教务导课」的手动入口，保留学期面板与确认卡——
 *   用户想只导某一个学期、或者想先看改动量时走那条。
 *
 * 为什么不复用面板流程再自动点确认：面板是「让人选」的界面，自动导入没有选择过程，
 * 把它藏起来反而多一层状态。这里只做三件事：拿会话 → 扫全部学期 → 批量落库。
 *
 * 失败一律**不跳登录页**：这个流程是登录的附带动作，会话刚建立过还失败说明是网络 /
 * 限流问题，再把人推去登录只会形成循环。
 */
@Composable
fun JwAutoImportFlow(
    vm: ScheduleViewModel,
    school: JwSchool,
    /** 流程结束（成功 / 失败 / 无账号）：调用方把本流程从组合里摘掉。 */
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    var finished by remember { mutableStateOf(false) }

    fun finish() {
        if (finished) return
        finished = true
        onFinished()
    }

    LaunchedEffect(Unit) {
        if (school.routes.isEmpty()) {
            finish()
            return@LaunchedEffect
        }
        val account = JwAccountStore.load(context)?.user.orEmpty()
        if (account.isBlank()) {
            finish()
            return@LaunchedEffect
        }
        vm.postMessage("正在导入所有学期…")
        val resumed = resumeJwSession(context, school, account)
        if (resumed == null) {
            vm.postMessage("登录状态已失效，稍后可在「＋ → 教务导课」里重试")
            finish()
            return@LaunchedEffect
        }
        val session = resumed.first

        val scan = withContext(Dispatchers.IO) { runCatching { scanAllTerms(session) } }
        val found = scan.getOrElse { emptyList() }
        if (found.isEmpty()) {
            vm.postMessage(
                scan.exceptionOrNull()?.message
                    ?: "没有找到有课的学期，可能这个账号还没有排课",
            )
            finish()
            return@LaunchedEffect
        }

        // take 逐学期取（课表 JSON 已被 scan 缓存，这里通常只剩校历一次请求）。
        // 单个学期失败只跳过它，不让一轮超时把整批导入拖掉。
        val bundles = withContext(Dispatchers.IO) {
            found.mapNotNull { item ->
                runCatching { JwNativeSync.take(session, item.term) }.getOrNull()
            }
        }.filter { it.courses.isNotEmpty() }
        if (bundles.isEmpty()) {
            vm.postMessage("没取到课表，可能教务限流，稍后再试")
            finish()
            return@LaunchedEffect
        }

        // 合并落库：同一个 importFromJwBatch，手动课保护、校历开学日、切到「今天在上」那张
        // 的规则都与手动导课完全一致；它自己会 postMessage 汇总（N 个学期 · 新增/更新/移除）。
        vm.importFromJwBatch(bundles) { finish() }
    }
}

/**
 * 从最近的学年往前扫，直到某一轮里最老的那年也有课为止（或到 [MAX_SCAN_YEARS]）。
 *
 * 逻辑与 `JwImportFlow.scanTerms` 的年限递进逐条一致：起始按当前推断学年给 2 年，
 * 若最老那一年仍有课（说明还有更早的），就加一年再扫一遍；已经扫过的学期命中
 * `JwNativeSessions` 的课表缓存，不会重复打教务。
 */
private fun scanAllTerms(session: JwNativeSession): List<JwNativeSync.Found> {
    var years = 2
    var result: List<JwNativeSync.Found> = emptyList()
    while (true) {
        val terms = JwTerm.recent(years = years)
        result = JwNativeSync.scan(session, terms)
        val oldest = terms.minOfOrNull { it.startYear }
        val hasOlder = oldest != null && result.any { it.term.startYear == oldest }
        if (!hasOlder || years >= MAX_SCAN_YEARS) break
        years += 1
    }
    return result
}
