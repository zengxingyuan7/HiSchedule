package com.hischedule.app.scraper

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.ScheduleViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 「立刻刷新」：不弹学期面板、不出确认卡，直接从教务把**当前选中的那张课表**
 * （本周页正在看的学期）重新拉一遍并合并回去。
 *
 * 和「教务导课」的关系：导课负责第一次把学期带进来（要扫、要选、要确认）；
 * 这里只做日常的更新——教务改了上课周次 / 教室 / 停课，点一下就同步，流程一步到位。
 *
 * 过程全部用底部轻提示反馈：开始 → 续会话（若要）→ 结果 / 失败原因。
 * 会话复用与票据续期走 [resumeJwSession]（与导课同一份）；没有账号或票据失效时
 * 回调 [onNeedLogin] 去登录页，登录成功后调用方会再触发一次本流程。
 */
@Composable
fun JwRefreshFlow(
    vm: ScheduleViewModel,
    school: JwSchool,
    /** 没账号 / 票据失效：调用方跳登录页，成功后重新触发。 */
    onNeedLogin: () -> Unit,
    /** 本轮刷新结束（成功 / 失败 / 无课表）：调用方把本流程从组合里摘掉。 */
    onFinished: () -> Unit,
) {
    if (school.routes.isEmpty()) {
        LaunchedEffect(Unit) { onFinished() }
        return
    }

    val context = LocalContext.current
    var finished by remember { mutableStateOf(false) }

    fun finish() {
        if (finished) return
        finished = true
        onFinished()
    }

    LaunchedEffect(Unit) {
        val semester = vm.selectedSemester.value
        if (semester == null) {
            vm.postMessage("还没有课表，请先用「教务导课」导入")
            finish()
            return@LaunchedEffect
        }
        val term = jwTermOf(semester)
        if (term == null) {
            vm.postMessage("当前课表不是教务学期，无法刷新")
            finish()
            return@LaunchedEffect
        }
        val account = JwAccountStore.load(context)?.user.orEmpty()
        if (account.isBlank()) {
            finish()
            onNeedLogin()
            return@LaunchedEffect
        }

        vm.postMessage("正在刷新「${semester.name}」…")
        val resumed = resumeJwSession(context, school, account) { vm.postMessage(it) }
        if (resumed == null) {
            // 没有可续期的票据：去登录一次，登录成功回来后自动重跑。
            finish()
            onNeedLogin()
            return@LaunchedEffect
        }
        val (session, channel) = resumed

        // 直接向教务要这个学期：绕过扫描缓存，教务改过的课表才拿得到最新一份。
        val result = withContext(Dispatchers.IO) {
            runCatching { JwNativeSync.takeFresh(session, term) }
        }
        val bundle = result.getOrNull()
        if (bundle == null) {
            val message = result.exceptionOrNull()?.message.orEmpty()
            if (message.contains("过期") || message.contains("重新登录")) {
                // 会话掉了：清掉这次作废的 Cookie / 票据，请用户重新登录一次。
                session.clearCookies()
                JwNativeSessions.reset(channel)
                vm.postMessage(message)
                finish()
                onNeedLogin()
            } else {
                vm.postMessage("刷新失败：${message.ifBlank { "网络不给力，稍后再试" }}")
                finish()
            }
            return@LaunchedEffect
        }
        if (bundle.courses.isEmpty()) {
            // 教务偶尔会回一个空课表（接口限流 / 学期未开放）：不能拿它去对账，
            // 否则会把当前课表里的教务课程当成「教务已移除」全删掉。
            vm.postMessage("教务没有返回「${semester.name}」的课程，当前课表保持不变")
            finish()
            return@LaunchedEffect
        }

        // 复用批量导入的同一套合并（保留手动添加的课程、校历刷新开学日与周数）。
        vm.importFromJwBatch(listOf(bundle), refreshed = true) { ok ->
            if (ok) vm.syncExamGradesQuietly(context)
            finish()
        }
    }
}

/**
 * 本学期对应的教务学期参数：优先用导入时记下的 `jwTermKey`（`"2026-3"`），
 * 老课表没记这个键时再按学期名「2025-2026 第1学期」反推。
 */
private fun jwTermOf(semester: Semester): JwTerm? {
    semester.jwTermKey
        ?.split('-')
        ?.takeIf { it.size == 2 && it[0].isNotBlank() && it[1].isNotBlank() }
        ?.let { return JwTerm(it[0].trim(), it[1].trim()) }
    return JwTerm.fromKey(semester.name)
}
