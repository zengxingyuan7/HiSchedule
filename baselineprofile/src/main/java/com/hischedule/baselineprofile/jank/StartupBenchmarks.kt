package com.hischedule.baselineprofile.jank

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * S01–S03：冷启动类场景（见 docs/PERF_BASELINE_PLAN.md §2）。
 *
 * 启动类用例的 setupBlock 只允许 `pressHome()`：`StartupMode.COLD` 下 Macrobenchmark
 * 会在 setup 前杀进程，setup 里不能再拉起 App（包括 SeedDataActivity），否则测到的不是冷启动。
 * 种子数据在 `measureRepeated` 之前注入一次；这三个场景都不改持久化状态（当前周 / 学期），
 * 迭代之间无需重新 seed。
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** S01：冷启动到今日页，再静止 2.5s（覆盖首屏放行后的预热窗口）。 */
    @Test
    fun startup_today() {
        val d = device()
        try {
            d.rotateToPortrait()
            d.ensureNight(false)
            d.ensureFontScale(1f)
            d.seedData()
            rule.measureRepeated(
                packageName = APP,
                metrics = startupMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                startupMode = StartupMode.COLD,
                iterations = 10,
                setupBlock = { pressHome() },
            ) {
                startActivityAndWait()
                device.skipWelcomeIfNeeded()
                device.waitTodayReady()
                Thread.sleep(2_500)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S02：快捷方式 action 冷启动直达成绩页。 */
    @Test
    fun startup_shortcut_grades() {
        val d = device()
        try {
            d.rotateToPortrait()
            d.ensureNight(false)
            d.ensureFontScale(1f)
            d.seedData()
            rule.measureRepeated(
                packageName = APP,
                metrics = startupMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                startupMode = StartupMode.COLD,
                iterations = 10,
                setupBlock = { pressHome() },
            ) {
                startActivityAndWait { intent ->
                    intent.action = ACTION_SHORTCUT_GRADES
                }
                device.awaitText("成绩查询", 8_000)
                device.awaitText("加权绩点", 6_000)
                device.awaitText(SEED_GRADE_TOTAL, 4_000)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S03：冷启动出现今日页后立刻点「课表」——预热未完成就切页的最差路径。 */
    @Test
    fun startup_then_first_week_tab() {
        val d = device()
        try {
            d.rotateToPortrait()
            d.ensureNight(false)
            d.ensureFontScale(1f)
            d.seedData()
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                startupMode = StartupMode.COLD,
                iterations = 5,
                setupBlock = { pressHome() },
            ) {
                startActivityAndWait()
                // 不先等今日页数据就绪，立刻点 dock 的「课表」
                device.dockTab("课表", 3_000).click()
                device.waitWeekReady()
                device.awaitWeekSettled(SEED_WEEK)
            }
        } finally {
            restoreDeviceState()
        }
    }
}
