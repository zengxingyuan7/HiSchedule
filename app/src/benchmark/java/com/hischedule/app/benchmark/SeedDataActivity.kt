package com.hischedule.app.benchmark

import android.app.Activity
import android.os.Bundle
import android.util.Log
import com.hischedule.app.data.NavStateStore
import com.hischedule.app.data.ScheduleRepository
import com.hischedule.app.data.SettingsDataStore
import com.hischedule.app.domain.parseBackup
import com.hischedule.app.scraper.JwAccountLogout
import com.hischedule.app.scraper.JwCredentialStore
import com.hischedule.app.scraper.JwSchools
import kotlinx.coroutines.runBlocking

/**
 * 性能基线用的种子入口（只在 benchmark 变体里，见 app/src/benchmark/AndroidManifest.xml）。
 *
 * 做三件事，全部在后台线程一次做完，完成后打一条 logcat 标记再 finish：
 * 1. 读 `assets/perf-fixture.json`（由 `tools/perf/gen_fixture.py` 生成），用 App 自己的
 *    `parseBackup` 解析 —— 和「从备份恢复」走同一套校验与落库；
 * 2. `ScheduleRepository.restoreBackup` 整库覆盖（学期 / 课程 / 作息 / 考试 / 成绩 / 设置）；
 * 3. `SettingsDataStore.setOnboardingDone()` 跳过首启欢迎页，清掉上次停留的导航状态；
 * 4. 清掉教务登录态（账号 / 票据 / Cookie / 学籍资料），固定为「未登录」口径——否则同签名覆盖安装
 *    保留了真实账号时，我的页会变成已登录布局、各页缓存也会串。
 *
 * 测试侧（PerfHarness）先 `am force-stop` 再拉起本 Activity，轮询 logcat 里的
 * `SEED_DONE` / `SEED_FAILED` 判断完成；失败直接让用例失败，不拿空数据或旧数据凑合。
 */
class SeedDataActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Thread {
            var ok = false
            var message: String
            try {
                val app = applicationContext
                val text = assets.open(FIXTURE_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val data = parseBackup(text)
                val repo = ScheduleRepository.get(app)
                runBlocking {
                    repo.restoreBackup(data)
                    SettingsDataStore(app).setOnboardingDone()
                }
                NavStateStore.clear(app)
                // 连教务登录态一起清掉：手机上如果之前登录过真实账号（测试包同签名覆盖安装不会清数据），
                // 我的页会变成「已登录」卡片布局（教学周数 / 备份与恢复 被挤到首屏之外），
                // 成绩 / 考试也可能串到真实账号的缓存；种子口径固定为「未登录」。
                val school = JwSchools.all.firstOrNull { it.native != null } ?: JwSchools.all.first()
                JwAccountLogout.perform(app, school)
                JwCredentialStore.clear(app)
                ok = data.skipped == 0 &&
                    data.semesters.isNotEmpty() &&
                    data.courses.isNotEmpty() &&
                    data.grades.isNotEmpty()
                message = "semesters=${data.semesters.size} courses=${data.courses.size} " +
                    "exams=${data.exams.size} grades=${data.grades.size} skipped=${data.skipped}"
            } catch (t: Throwable) {
                message = "error=${t.javaClass.simpleName}: ${t.message}"
            }
            Log.i(TAG, if (ok) "SEED_DONE $message" else "SEED_FAILED $message")
            runOnUiThread {
                setResult(if (ok) RESULT_OK else RESULT_CANCELED)
                finish()
            }
        }.start()
    }

    companion object {
        const val TAG = "HiSeed"
        const val FIXTURE_ASSET = "perf-fixture.json"
    }
}
