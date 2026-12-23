package com.hischedule.baselineprofile.jank

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * S10–S15：二级页导航（成绩 / 空教室 / 我的 / 考试 / 添课 / 课表管理）。
 *
 * 种子数据为「未登录」状态：空教室页只显示筛选栏与登录引导（没有结果列表），
 * 因此 S11 的「结果列表滚动」按现实改成筛选切换 + 页面滑动（over-scroll）。
 */
@RunWith(AndroidJUnit4::class)
class NavigationBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** S10：今日页点「成绩」→ 首帧 → 切「成绩分布」→ 返回。 */
    @Test
    fun today_to_grades() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { freshLaunch() },
            ) {
                tapText("成绩")
                awaitText("成绩查询")
                awaitText("加权绩点")
                awaitText(SEED_GRADE_TOTAL)
                Thread.sleep(250)
                tapText("成绩分布")
                awaitText(SEED_DIST_TOTAL)
                Thread.sleep(600) // 分布柱生长动画
                pressBack()
                waitTodayReady()
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S11：今日页点「空教室」→ 切星期 / 节次筛选 → 页面滑动 → 返回。 */
    @Test
    fun today_to_empty_rooms() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { freshLaunch() },
            ) {
                tapText("空教室")
                awaitText("空教室查询")
                awaitDesc("选择周次")
                awaitText("1-2")
                Thread.sleep(250)
                tapText("五")
                awaitText(dateOfWeekdayInCurrentWeek(5))
                tapText("3-4")
                Thread.sleep(200)
                tapText("5-6")
                Thread.sleep(250)
                swipeUp(displayWidth * 0.5f, displayHeight * 0.72f, displayHeight * 0.36f, 300)
                Thread.sleep(300)
                pressBack()
                waitTodayReady()
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S12：我的页滑动 → 点「教学周数」→ 滚轮滚动 → 关闭。 */
    @Test
    fun mine_scroll_and_weeks_sheet() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = {
                    freshLaunch()
                    device.tapDock("我的")
                    device.waitMineReady()
                    Thread.sleep(250)
                },
            ) {
                // 1.0 字号下我的页一屏放得下，这次上滑是 over-scroll 手势
                swipeUp(displayWidth * 0.5f, displayHeight * 0.70f, displayHeight * 0.36f, 300)
                Thread.sleep(250)
                tapText("教学周数")
                awaitText(WEEKS_SHEET_NOTE)
                awaitText("确定")
                Thread.sleep(250)
                val wheel = awaitText("20周")
                val c = wheel.center()
                dragSlow(c.x, c.y + 60f, c.x, c.y - 150f, durationMs = 260, holdMs = 0)
                Thread.sleep(350)
                pressBackAndWaitGone(WEEKS_SHEET_NOTE)
                Thread.sleep(250)
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S13：今日页点「考试」→ 切学年（2025-2026 第 2 学期）→ 列表滚动 → 返回。 */
    @Test
    fun exams_page() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = { freshLaunch() },
            ) {
                tapText("考试")
                awaitText("考试查询")
                awaitText(SEED_EXAM_UPCOMING)
                Thread.sleep(250)
                tapText("2025-2026")
                awaitText(SEED_EXAM_PAST_PREV_YEAR)
                awaitText("9 场")
                Thread.sleep(250)
                swipeUp(displayWidth * 0.5f, displayHeight * 0.78f, displayHeight * 0.34f, 300)
                Thread.sleep(250)
                swipeUp(displayWidth * 0.5f, displayHeight * 0.78f, displayHeight * 0.34f, 300)
                Thread.sleep(250)
                pressBack()
                waitTodayReady()
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S14：课表页「+」→ 手动添课 → 滚动表单 → 打开节数滚轮滚动 → 返回。 */
    @Test
    fun add_course_form() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = {
                    freshLaunch()
                    device.tapDock("课表")
                    device.waitWeekReady()
                    device.awaitWeekSettled(SEED_WEEK)
                    Thread.sleep(250)
                },
            ) {
                tapDesc("添加与管理课程")
                awaitText("手动添课")
                Thread.sleep(150)
                tapText("手动添课")
                awaitText("添加课程")
                awaitText("保存")
                awaitText("请选择课程节数")
                Thread.sleep(300)
                // 长表单上下滚一段
                swipeUp(displayWidth * 0.5f, displayHeight * 0.72f, displayHeight * 0.34f, 300)
                Thread.sleep(250)
                dragSlow(
                    displayWidth * 0.5f,
                    displayHeight * 0.36f,
                    displayWidth * 0.5f,
                    displayHeight * 0.74f,
                    durationMs = 300,
                    holdMs = 0,
                )
                Thread.sleep(250)
                // 打开「课程节数」三列滚轮（星期 / 开始节 / 结束节），拖开始节那一列
                scrollToText("请选择课程节数").click()
                awaitText("确定")
                awaitText("周一")
                val startCol = await(By.text("第1节"))
                val c = startCol.center()
                Thread.sleep(200)
                dragSlow(c.x, c.y + 30f, c.x, c.y - 140f, durationMs = 260, holdMs = 0)
                Thread.sleep(350)
                pressBackAndWaitGone("确定")
                Thread.sleep(250)
                pressBack()
                waitWeekReady()
            }
        } finally {
            restoreDeviceState()
        }
    }

    /** S15：我的页 → 课表管理 → 滚动 → 返回。 */
    @Test
    fun semester_manage() {
        try {
            rule.measureRepeated(
                packageName = APP,
                metrics = frameMetrics(),
                compilationMode = CompilationMode.DEFAULT,
                iterations = 5,
                setupBlock = {
                    freshLaunch()
                    device.tapDock("我的")
                    device.waitMineReady()
                    Thread.sleep(250)
                },
            ) {
                tapText("课表管理")
                awaitText("2026-2027学年")
                awaitText("新建")
                Thread.sleep(300)
                swipeUp(displayWidth * 0.5f, displayHeight * 0.70f, displayHeight * 0.34f, 300)
                Thread.sleep(250)
                swipeUp(displayWidth * 0.5f, displayHeight * 0.70f, displayHeight * 0.34f, 300)
                Thread.sleep(250)
                pressBack()
                awaitText("备份与恢复")
                Thread.sleep(250)
            }
        } finally {
            restoreDeviceState()
        }
    }
}
