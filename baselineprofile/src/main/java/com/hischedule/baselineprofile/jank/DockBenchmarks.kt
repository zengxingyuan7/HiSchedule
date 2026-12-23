package com.hischedule.baselineprofile.jank

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * S04–S05、S18：液态玻璃 dock（竖屏底部 / 横屏左侧竖排）的拖拽与点按。
 */
@RunWith(AndroidJUnit4::class)
class DockBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** S04：竖屏 dock 按住水滴慢拖到「课表」→ 松手；再拖到「我的」。 */
    @Test
    fun dock_drag_switch() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { freshLaunch() },
            ) {
                val from = dockTab("今日").center()
                val to = dockTab("课表").center()
                dragSlow(from.x, from.y, to.x, to.y, durationMs = 700)
                waitWeekReady()
                Thread.sleep(300)

                val from2 = dockTab("课表").center()
                val to2 = dockTab("我的").center()
                dragSlow(from2.x, from2.y, to2.x, to2.y, durationMs = 700)
                waitMineReady()
                Thread.sleep(300)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S05：稳态下点按 今日 → 课表 → 我的 → 今日。 */
    @Test
    fun dock_tap_switch() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { freshLaunch() },
            ) {
                tapDock("今日")
                Thread.sleep(200)
                tapDock("课表")
                waitWeekReady()
                Thread.sleep(250)
                tapDock("我的")
                waitMineReady()
                Thread.sleep(250)
                tapDock("今日")
                waitTodayReady()
                Thread.sleep(250)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S18：横屏左侧竖排 dock 拖拽切 tab（今日 → 课表 → 我的）。 */
    @Test
    fun landscape_dock_drag() {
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
                },
            ) {
                val from = dockTab("今日").center()
                val to = dockTab("课表").center()
                dragSlow(from.x, from.y, to.x, to.y, durationMs = 700)
                waitWeekReady()
                Thread.sleep(300)

                val from2 = dockTab("课表").center()
                val to2 = dockTab("我的").center()
                dragSlow(from2.x, from2.y, to2.x, to2.y, durationMs = 700)
                waitMineReady()
                Thread.sleep(300)
            }
        } finally {
            restoreDeviceState()
        }
    }
}
