package com.hischedule.baselineprofile.jank

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * S06–S09、S17：课表页（7×12 Canvas 网格、Pager 翻周、选周浮层、加号菜单、课程详情、旋转）。
 */
@RunWith(AndroidJUnit4::class)
class WeekBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    private fun androidx.benchmark.macro.MacrobenchmarkScope.enterWeek() {
        freshLaunch()
        device.tapDock("课表")
        device.waitWeekReady()
        device.awaitWeekSettled(SEED_WEEK)
        Thread.sleep(300)
    }

    /** S06：课表页连续左滑 3 周（4→7），再右滑 3 周（7→4）。 */
    @Test
    fun week_pager_swipe() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { enterWeek() },
            ) {
                val w = displayWidth.toFloat()
                val h = displayHeight.toFloat()
                val left = w * 0.83f
                val right = w * 0.17f
                val y = h * 0.54f
                for (target in (SEED_WEEK + 1)..(SEED_WEEK + 3)) {
                    fling(left, y, right, y, durationMs = 260)
                    awaitWeekSettled(target)
                    Thread.sleep(120)
                }
                for (target in (SEED_WEEK + 2) downTo SEED_WEEK) {
                    fling(right, y, left, y, durationMs = 260)
                    awaitWeekSettled(target)
                    Thread.sleep(120)
                }
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S07：课表页点「第 X 周 ▾」→ 选周浮层 → 点第 6 周 → 翻周动画。 */
    @Test
    fun week_picker_open_select() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { enterWeek() },
            ) {
                tapDesc("选择周次")
                // 第 6 周格子（当前查看第 4 周：第 6 周不带「本周 / 当前查看」后缀）
                awaitDesc("第6周，1月4日")
                awaitText("取消")
                Thread.sleep(200)
                tapDesc("第6周，1月4日")
                awaitWeekSettled(SEED_WEEK + 2)
                Thread.sleep(300)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S08：课表页点右上「+」打开玻璃菜单 → 返回关闭。 */
    @Test
    fun week_plus_menu() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { enterWeek() },
            ) {
                tapDesc("添加与管理课程")
                awaitText("手动添课")
                awaitText("切换学期")
                Thread.sleep(200)
                pressBack()
                waitUntil(3_000, "加号菜单关闭") { findObject(By.text("手动添课")) == null }
                Thread.sleep(200)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S09：课表页点课程块（周三 3-4 节「编译原理」）打开详情面板 → 返回关闭。 */
    @Test
    fun course_detail_sheet() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { enterWeek() },
            ) {
                val header = weekHeader()
                tapWeekBlock(day = 3, startPeriod = 3, endPeriod = 4, header = header)
                awaitText("编译原理", 4_000)
                awaitText("周三 · 第3-4节", 3_000)
                Thread.sleep(250)
                pressBackAndWaitGone("编译原理")
                Thread.sleep(250)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S17：课表页 竖 → 横（独立整周网格分支 + 左侧竖排 dock）→ 竖。 */
    @Test
    fun rotate_week() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { enterWeek() },
            ) {
                rotateToLandscape()
                waitWeekReady()
                awaitWeekSettled(SEED_WEEK)
                Thread.sleep(250)
                rotateToPortrait()
                waitWeekReady()
                awaitWeekSettled(SEED_WEEK)
                Thread.sleep(250)
            }
        } finally {
            restoreDeviceState()
        }
    }
}
