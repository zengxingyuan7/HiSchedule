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
 * 登录成功后的静默导入：**只导「当前学期」这一张，不弹学期面板、不出确认卡**。
 *
 * 2026-12-19 用户改口径：「只导当前课表，其他学期的课表任务手动」——之前是登录即把
 * 所有有课的学期一次导完（2026-12-18 的做法），代价是登录后要连打好几个学期的接口，
 * 学生多数时候只关心眼前这一张。
 *
 * 与 [JwImportFlow] 的分工：
 * - 本流程只在登录成功时由 AppRoot 触发，全程无 UI，只在「当前学期没课表」等关键结果上
 *   走一句 `postMessage`（2026-12-19 删掉过程播报与常规成功播报）；
 * - [JwImportFlow] 是「＋ → 教务导课」的手动入口，保留学期面板与确认卡——
 *   要别的学期、或者想先看改动量，都走那条。
 *
 * 「当前学期」用 [JwTerm.guess]（8 月及以后算秋季，其余算春季），和手动面板的默认勾选
 * 是同一个推断，两处口径不会分叉。
 *
 * 失败一律**不跳登录页**：这个流程是登录的附带动作，会话刚建立过还失败说明是网络 /
 * 限流问题，再把人推去登录只会形成循环。当前学期还没排课时也只提示一句、不猜别的学期：
 * 猜错会把用户没在上的课表导进来并切过去。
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
        val term = JwTerm.guess()
        // 会话恢复的阶段日志不再透出：过程播报一闪而过、属于轻打扰（2026-12-19 用户要求）。
        // onProgress 有默认空实现，不传就不弹。
        val resumed = resumeJwSession(context, school, account)
        if (resumed == null) {
            // 静默失败：这是登录的附带动作，页内有账号状态 / 手动导课入口，不再弹轻提示打扰。
            finish()
            return@LaunchedEffect
        }
        val (session, channel) = resumed

        // take 自己会「先要课表、再要校历」，不需要先扫一遍学期；单个学期一次请求，
        // 校历失败也不影响导入（开学日留空，界面不显示「第 X 周」）。
        val result = withContext(Dispatchers.IO) {
            runCatching { JwNativeSync.take(session, term) }
        }
        val bundle = result.getOrNull()
        if (bundle == null) {
            // 取数失败 ≠ 这个学期没课：把真实原因说出来。会话过期顺手清掉作废的 Cookie，
            // 别提示成「还没有课表」让用户以为学校没排课。
            val message = result.exceptionOrNull()?.message.orEmpty()
            if (message.contains("过期") || message.contains("重新登录")) {
                session.clearCookies()
                JwNativeSessions.reset(channel)
            }
            vm.postMessage("导入失败：${message.ifBlank { "网络不给力，稍后再试" }}")
            finish()
            return@LaunchedEffect
        }
        if (bundle.courses.isEmpty()) {
            // 有解析警告却一门都没留下：是解析失败，不是学校没排课，别误报成「还没有课表」。
            val detail = bundle.warnings.firstOrNull()
            vm.postMessage(
                if (detail != null) {
                    "导入失败：$detail"
                } else {
                    // 不猜相邻学期：教务没排课、或者放假中，猜错就会把别的学期的课表导进来并切过去。
                    "${term.label} 还没有课表；其他学期可在「＋ → 教务导课」里选"
                },
            )
            finish()
            return@LaunchedEffect
        }

        // 落库走同一个入口：手动课保护、校历开学日、切到「今天在上」那张的规则都与手动导课一致。
        vm.importFromJwBatch(listOf(bundle)) { finish() }
    }
}
