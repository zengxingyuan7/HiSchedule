package com.hischedule.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 采集 Baseline Profile：把 App 真正会走的热路径跑一遍，让 ART 记住这些类和方法。
 *
 * 覆盖四段，正好是用户感觉得到卡顿的地方：
 * - 冷启动（含首启欢迎页，若出现就点「暂不登录，先看看」进主界面）；
 * - 今日页首屏（玻璃 dock、页头、议程卡、周课量柱）；
 * - **成绩页**：冷启动后第一个二级页（顶栏玻璃按钮 + ScrollPage 录制层 + 汇总卡 Pager
 *   都是第一次加载，2026-12-19 实测首帧 ~150ms）；
 * - 课表页：Pager 网格与切 tab。
 *
 * **每一次跳转都必须断言到位**（2026-12-20 修）：之前所有点击都是 `?.click()`，一旦页面
 * 停在欢迎页就静默跳过，测试照样「通过」，采出来的 profile 里 `GradeScreenKt` /
 * `WeekScreenKt` 全是 0——等于白跑。现在找不到目标页就直接 `assertNotNull` / fail。
 *
 * **必须带数据跑**（2026-12-20 补）：空缓存时成绩页渲染的是 `LoginRequiredHint`，
 * 汇总卡、Pager、成绩分布、课程行、学期轨道**一个都不会组合**；空课表同理没有网格。
 * 这样的 profile 只覆盖启动与导航，`GradeSummaryCard` / `ScoreDistributionBar` /
 * `TermRailPicker` / `HeroMetricContent` 计数全是 0。所以这里显式断言「加权绩点」
 * 与「每周课量」存在——没数据就失败，宁可红一次，也不要再产出一份只覆盖空页面的 profile。
 *
 * 跑法见 `baselineprofile/build.gradle.kts` 的注释。
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        rule.collect(
            packageName = "com.hischedule.app",
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()

            // 首启会停在欢迎页；有就点「暂不登录，先看看」进今日页。数据被清空后的
            // 每一次采集都会走到这里，所以不能假设它不存在。
            val skipWelcome = device.findObject(By.text("暂不登录，先看看"))
            if (skipWelcome != null) {
                skipWelcome.click()
            }

            // 今日页首屏：等玻璃 dock 与页头落位。
            val today = device.wait(Until.findObject(By.text("今日")), 8_000)
            assertNotNull("没有进入今日页（可能仍停在欢迎页）", today)
            assertTrue(
                "今日页没有课表数据（缺「每周课量」）：采集必须带已导入的课表，" +
                    "否则议程卡 / 周课量柱不会被组合",
                device.wait(Until.hasObject(By.text("每周课量")), 5_000),
            )
            Thread.sleep(1_200)

            // 成绩：冷启动后第一个二级页（首用成本最高的一段）。
            val grades = device.wait(Until.findObject(By.text("成绩")), 3_000)
            assertNotNull("今日页没有找到「成绩」入口", grades)
            grades.click()
            assertTrue(
                "成绩页没有打开（没等到「成绩查询」标题）",
                device.wait(Until.hasObject(By.text("成绩查询")), 5_000),
            )
            assertTrue(
                "成绩页没有缓存数据（等不到「加权绩点」）：先登录并刷新一次成绩再采集，" +
                    "否则汇总卡 / 分布 Pager / 课程行都不会组合",
                device.wait(Until.hasObject(By.text("加权绩点")), 5_000),
            )
            Thread.sleep(1_500)

            // 汇总卡是「汇总 / 成绩分布」两页 HorizontalPager。相邻页会被 Pager 提前组合，
            // 但分布页的柱子生长动画只在它成为当前页（active=true）时才跑。显式点「成绩分布」
            // 标签切过去，把 ScoreDistributionBar 的 active 路径也录进 profile，别只靠预组合。
            val distTab = device.wait(Until.findObject(By.text("成绩分布")), 3_000)
            assertNotNull("成绩页没有「成绩分布」标签（汇总卡只剩一页？）", distTab)
            distTab.click()
            assertTrue(
                "点「成绩分布」后没到分布页（等不到「累计 X 门」统计行）",
                device.wait(Until.hasObject(By.textStartsWith("累计")), 4_000),
            )
            Thread.sleep(1_000)

            device.pressBack()
            Thread.sleep(600)

            // 课表：Pager + 网格（没有课表时是空态，同样会加载页面骨架）。
            val week = device.wait(Until.findObject(By.text("课表")), 3_000)
            assertNotNull("没有找到「课表」tab", week)
            week.click()
            Thread.sleep(1_500)

            // 回到今日，保证退出时停在首屏。
            device.findObject(By.text("今日"))?.click()
            Thread.sleep(500)
        }
    }
}
