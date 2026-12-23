package com.hischedule.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.hischedule.baselineprofile.jank.APP
import com.hischedule.baselineprofile.jank.SEED_DIST_TOTAL
import com.hischedule.baselineprofile.jank.SEED_EXAM_PAST_PREV_YEAR
import com.hischedule.baselineprofile.jank.SEED_EXAM_UPCOMING
import com.hischedule.baselineprofile.jank.SEED_GRADE_TOTAL
import com.hischedule.baselineprofile.jank.SEED_WEEK
import com.hischedule.baselineprofile.jank.WEEKS_SHEET_NOTE
import com.hischedule.baselineprofile.jank.await
import com.hischedule.baselineprofile.jank.awaitDesc
import com.hischedule.baselineprofile.jank.awaitText
import com.hischedule.baselineprofile.jank.awaitWeekSettled
import com.hischedule.baselineprofile.jank.center
import com.hischedule.baselineprofile.jank.dateOfWeekdayInCurrentWeek
import com.hischedule.baselineprofile.jank.displayHeight
import com.hischedule.baselineprofile.jank.displayWidth
import com.hischedule.baselineprofile.jank.dockTab
import com.hischedule.baselineprofile.jank.dragSlow
import com.hischedule.baselineprofile.jank.findObject
import com.hischedule.baselineprofile.jank.fling
import com.hischedule.baselineprofile.jank.pressBack
import com.hischedule.baselineprofile.jank.pressBackAndWaitGone
import com.hischedule.baselineprofile.jank.restoreDeviceState
import com.hischedule.baselineprofile.jank.scrollToText
import com.hischedule.baselineprofile.jank.seedData
import com.hischedule.baselineprofile.jank.skipWelcomeIfNeeded
import com.hischedule.baselineprofile.jank.swipeUp
import com.hischedule.baselineprofile.jank.tapDesc
import com.hischedule.baselineprofile.jank.tapDock
import com.hischedule.baselineprofile.jank.tapText
import com.hischedule.baselineprofile.jank.tapWeekBlock
import com.hischedule.baselineprofile.jank.waitMineReady
import com.hischedule.baselineprofile.jank.waitTodayReady
import com.hischedule.baselineprofile.jank.waitUntil
import com.hischedule.baselineprofile.jank.waitWeekReady
import com.hischedule.baselineprofile.jank.weekHeader
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 采集 Baseline Profile（ART 预编译用的热路径清单）：只走**正常使用**路线——
 * 冷启动 → 今日页 → 成绩 / 成绩分布 / 考试 / 空教室 → 课表（翻周、选周、加号菜单、
 * 课程详情、手动添课 + 节数滚轮）→ 我的（教学周数、课表管理）→ 回今日。
 *
 * 不录横屏旋转、深浅色切换、字号切换这类「改系统设置」的路径：预热只服务日常打开即用的场景。
 *
 * 数据来自 benchmark 变体里的 `SeedDataActivity`（`app/src/benchmark` 源集，只进 benchmark 包），
 * 开头整库覆盖注入：3 学期 / 19 门课 / 35 场考试 / 56 条成绩，未登录、浅色、1.0 字号。
 * 不带数据跑的话成绩汇总卡、分布柱、课表网格、教学周数面板一个都不会组合，profile 等于白采。
 *
 * 每次跳转都断言到位（等不到目标文案 / 描述直接失败），不静默跳过。
 *
 * 采集产物在 `baselineprofile/build/outputs/connected_android_test_additional_output/benchmark/connected/<设备>/`
 * 下的 `BaselineProfileGenerator_generate-startup-prof.txt`，整份覆盖到 `app/src/main/baseline-prof.txt` 后
 * `./gradlew :app:assembleRelease` 即合进 APK 的 `assets/dexopt/baseline.prof`。
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        try {
            rule.collect(
                packageName = APP,
                includeInStartupProfile = true,
            ) {
                // ---- 0. 注入种子数据并冷启动到今日页 ------------------------------------------
                seedData()
                startActivityAndWait()
                skipWelcomeIfNeeded()
                waitTodayReady()
                Thread.sleep(600)

                val w = displayWidth.toFloat()
                val h = displayHeight.toFloat()

                // ---- 1. 今日 → 成绩 → 成绩分布 → 返回 ------------------------------------------
                tapText("成绩")
                awaitText("成绩查询")
                awaitText("加权绩点")
                awaitText(SEED_GRADE_TOTAL)
                Thread.sleep(300)
                tapText("成绩分布")
                awaitText(SEED_DIST_TOTAL)
                Thread.sleep(500)
                pressBack()
                waitTodayReady()
                Thread.sleep(200)

                // ---- 2. 今日 → 考试 → 切学年 → 列表滚动 → 返回 ---------------------------------
                tapText("考试")
                awaitText("考试查询")
                awaitText(SEED_EXAM_UPCOMING)
                Thread.sleep(250)
                tapText("2025-2026")
                awaitText(SEED_EXAM_PAST_PREV_YEAR)
                Thread.sleep(250)
                swipeUp(w * 0.5f, h * 0.78f, h * 0.34f, 300)
                Thread.sleep(200)
                swipeUp(w * 0.5f, h * 0.78f, h * 0.34f, 300)
                Thread.sleep(200)
                pressBack()
                waitTodayReady()
                Thread.sleep(200)

                // ---- 3. 今日 → 空教室 → 切星期 → 返回 -----------------------------------------
                tapText("空教室")
                awaitText("空教室查询")
                awaitDesc("选择周次")
                awaitText("1-2")
                Thread.sleep(250)
                tapText("五")
                awaitText(dateOfWeekdayInCurrentWeek(5))
                Thread.sleep(250)
                pressBack()
                waitTodayReady()
                Thread.sleep(200)

                // ---- 4. dock 点课表 → 翻周 Pager（下一周再翻回本周）----------------------------
                tapDock("课表")
                waitWeekReady()
                awaitWeekSettled(SEED_WEEK)
                Thread.sleep(350)
                val left = w * 0.83f
                val right = w * 0.17f
                val midY = h * 0.54f
                fling(left, midY, right, midY, durationMs = 260)
                awaitWeekSettled(SEED_WEEK + 1)
                Thread.sleep(200)
                fling(right, midY, left, midY, durationMs = 260)
                awaitWeekSettled(SEED_WEEK)
                Thread.sleep(250)

                // ---- 5. 选周浮层：打开 → 选第 6 周 → 再打开选回第 4 周 -------------------------
                tapDesc("选择周次")
                awaitDesc("第6周，1月4日")
                awaitText("取消")
                Thread.sleep(200)
                tapDesc("第6周，1月4日")
                awaitWeekSettled(SEED_WEEK + 2)
                Thread.sleep(250)
                tapDesc("选择周次")
                awaitDesc("第4周，12月21日，本周")
                Thread.sleep(200)
                tapDesc("第4周，12月21日，本周")
                awaitWeekSettled(SEED_WEEK)
                Thread.sleep(250)

                // ---- 6. 加号玻璃菜单 开 / 关 --------------------------------------------------
                tapDesc("添加与管理课程")
                awaitText("手动添课")
                awaitText("切换学期")
                Thread.sleep(250)
                pressBack()
                waitUntil(3_000, "加号菜单关闭") { findObject(By.text("手动添课")) == null }
                Thread.sleep(200)

                // ---- 7. 课程详情面板（周三 3-4 节「编译原理」）---------------------------------
                tapWeekBlock(day = 3, startPeriod = 3, endPeriod = 4, header = weekHeader())
                awaitText("编译原理", 4_000)
                awaitText("周三 · 第3-4节", 3_000)
                Thread.sleep(250)
                pressBackAndWaitGone("编译原理")
                Thread.sleep(200)

                // ---- 8. 手动添课：长表单滚动 + 课程节数三列滚轮 --------------------------------
                tapDesc("添加与管理课程")
                awaitText("手动添课")
                Thread.sleep(150)
                tapText("手动添课")
                awaitText("添加课程")
                awaitText("保存")
                awaitText("请选择课程节数")
                Thread.sleep(250)
                swipeUp(w * 0.5f, h * 0.72f, h * 0.34f, 300)
                Thread.sleep(200)
                scrollToText("请选择课程节数").click()
                awaitText("确定")
                awaitText("周一")
                val startCol = await(By.text("第1节"))
                val sc = startCol.center()
                Thread.sleep(200)
                dragSlow(sc.x, sc.y + 30f, sc.x, sc.y - 140f, durationMs = 260, holdMs = 0)
                Thread.sleep(300)
                pressBackAndWaitGone("确定")
                Thread.sleep(200)
                pressBack()
                waitWeekReady()
                Thread.sleep(200)

                // ---- 9. dock 点我的 → 教学周数面板 + 滚轮 --------------------------------------
                tapDock("我的")
                waitMineReady()
                Thread.sleep(300)
                tapText("教学周数")
                awaitText(WEEKS_SHEET_NOTE)
                awaitText("确定")
                Thread.sleep(250)
                val weeksWheel = awaitText("20周")
                val wc = weeksWheel.center()
                dragSlow(wc.x, wc.y + 60f, wc.x, wc.y - 150f, durationMs = 260, holdMs = 0)
                Thread.sleep(300)
                pressBackAndWaitGone(WEEKS_SHEET_NOTE)
                Thread.sleep(200)

                // ---- 10. 课表管理 → 列表滚动 → 返回 -------------------------------------------
                tapText("课表管理")
                awaitText("2026-2027学年")
                awaitText("新建")
                Thread.sleep(300)
                swipeUp(w * 0.5f, h * 0.70f, h * 0.34f, 300)
                Thread.sleep(250)
                swipeUp(w * 0.5f, h * 0.70f, h * 0.34f, 300)
                Thread.sleep(250)
                pressBack()
                awaitText("备份与恢复")
                Thread.sleep(200)

                // ---- 11. dock 回今日页收尾 -----------------------------------------------------
                tapDock("今日")
                waitTodayReady()
                Thread.sleep(400)
            }
        } finally {
            restoreDeviceState()
        }
    }
}
