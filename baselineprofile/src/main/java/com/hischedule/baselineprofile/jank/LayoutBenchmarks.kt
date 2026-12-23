package com.hischedule.baselineprofile.jank

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * S16、S19–S21：不重建 Activity 的配置变化（旋转 / 深浅色）与大字号重建。
 */
@RunWith(AndroidJUnit4::class)
class LayoutBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** S16：今日页 竖 → 横 → 竖。 */
    @Test
    fun rotate_today() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { freshLaunch() },
            ) {
                rotateToLandscape()
                waitTodayReady()
                Thread.sleep(300)
                rotateToPortrait()
                waitTodayReady()
                Thread.sleep(300)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S19：横屏矮窗下打开教学周数面板 + 滚轮滚动 + 关闭。 */
    @Test
    fun landscape_weeks_sheet() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = {
                    freshLaunch()
                    device.rotateToLandscape()
                    device.waitTodayReady()
                    device.tapDock("我的")
                    device.waitMineReady()
                    device.scrollToText("教学周数")
                    Thread.sleep(300)
                },
            ) {
                tapText("教学周数")
                awaitText(WEEKS_SHEET_NOTE)
                awaitText("确定")
                Thread.sleep(250)
                val wheel = awaitText("20周")
                val c = wheel.center()
                dragSlow(c.x, c.y + 50f, c.x, c.y - 140f, durationMs = 260, holdMs = 0)
                Thread.sleep(350)
                pressBackAndWaitGone(WEEKS_SHEET_NOTE)
                Thread.sleep(250)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S20：今日页 浅 → 深 → 浅（不重建 Activity，整页重主题 + 玻璃 backdrop 重录）。 */
    @Test
    fun theme_toggle() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { freshLaunch() },
            ) {
                setNight(true, settleMs = 800)
                awaitText("空教室", 3_000)
                setNight(false, settleMs = 800)
                awaitText("空教室", 3_000)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S21：2.0 字号下：冷启动到今日页 → 切课表 → 切我的并上滑。 */
    @Test
    fun font_scale_20() {
        val d = device()
        try {
            d.rotateToPortrait()
            d.ensureNight(false)
            d.setFontScale(2.0f)
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                // fontScale=null：保持 2.0，不在 setup 里把它重置回 1.0
                setupBlock = { freshLaunch(fontScale = null) },
            ) {
                dockTab("课表").click()
                waitWeekReady()
                Thread.sleep(300)
                dockTab("我的").click()
                awaitText("课表管理")
                Thread.sleep(250)
                // 2.0 字号下我的页仍一屏放得下，这次上滑是 over-scroll 手势
                swipeUp(displayWidth * 0.5f, displayHeight * 0.70f, displayHeight * 0.36f, 300)
                Thread.sleep(300)
            }
        } finally {
            restoreDeviceState()
        }
    }
}
