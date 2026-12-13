package com.hischedule.app.ui.grade

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.Grade
import com.hischedule.app.domain.summarizeGrades
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.PageNote
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.TextPrimary
import java.util.Locale

/**
 * 成绩页：教务「学生成绩」的一份本地缓存 + 按学期分组的学分加权汇总。
 *
 * 汇总口径与参考实现一致（`gradeParser.ts` 的 `computeGpaSummary`，GPL-3.0）：
 * 重修 / 补考同一门课只算最好的一次，绩点与平均分都按学分加权。
 * 汇总数字放在第一张卡里；下面只显示当前学期（默认最新一期）的课程行，
 * 别的学期在卡首那一行手动切。学生看成绩只有两个问题：
 * 「我大概什么水平」和「某一学期那门课多少分」。
 *
 * 为什么不一次铺全部学期：`ScrollPage` 是普通 Column，没有懒加载。
 * 全部学期（几十上百行）同时在树里，进页面首帧测排就会卡一下；
 * 只组合当前学期，切学期也恒定是一个学期的量。
 */
@Composable
fun GradeScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
    val grades by vm.grades.collectAsState()
    val syncing by vm.gradesSyncing.collectAsState()
    val context = LocalContext.current
    val summary = remember(grades) { summarizeGrades(grades) }
    // 默认跟随最新一期；切过的学期记在 key 里，刷新后若它已不在就自动退回最新。
    var selectedTermKey by remember { mutableStateOf<String?>(null) }
    var termMenuExpanded by remember { mutableStateOf(false) }
    val terms = summary.terms
    val currentTerm = remember(terms, selectedTermKey) {
        terms.firstOrNull { it.termKey == selectedTermKey } ?: terms.firstOrNull()
    }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "成绩",
                onBack = onBack,
                actionIcon = AppIcons.Refresh,
                actionIconDescription = "刷新成绩",
                actionIconRotating = syncing,
                onActionIcon = { vm.refreshGrades(context) },
            )
        },
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            bottom = AppSpacing.Xxl,
        ),
        spacing = SettingsStyle.CardGap,
    ) {
        if (grades.isEmpty()) {
            HintSlot {
                if (syncing) {
                    CenteredHint("正在获取成绩…")
                } else {
                    EmptyHint(icon = AppIcons.ChartColumn, text = "还没有成绩")
                }
            }
        } else {
            SettingsCard(title = "汇总") {
                SummaryRow("加权绩点", gpaText(summary.weightedGpa))
                SettingsDivider()
                SummaryRow("加权平均分", scoreText(summary.weightedAvgScore))
                SettingsDivider()
                // 没挂过科时「已获」和「尝试」本来就是同一个数，只写一个更省一眼；
                // 挂过科才写成「已获 / 尝试」，两个数字的差就是被重复算进去的重修学分。
                SummaryRow(
                    "已获学分",
                    creditValue(summary.totalCreditsEarned, summary.totalCreditsAttempted),
                )
                SettingsDivider()
                SummaryRow(
                    "挂科",
                    "${summary.failedCourses} 门",
                    valueColor = if (summary.failedCourses > 0) DangerInk else null,
                )
            }
            // 只组合当前选中的学期（默认最新），不是把全部学期一次性塞进 Column。
            // 这一页卡在主帧测排所有课程行：65 门 × 所有学期同时进树，首帧就几十上百行。
            // 切学期只换这一行的数据，组合量恒定在一个学期。
            if (currentTerm != null) {
                // 学期入口做在卡片标题上：标题写「现在是哪一期 · 绩点」，右侧一枚双尖角表示
                // 这里能切；**卡内不再有长得像科目的切换行**（那会被读成第一门课）。
                // 绩点这个词和汇总卡、课程行副标题统一，全页不再混用「GPA」。
                // 整卡没有图标行，分隔线从文字左缘起笔。
                SettingsCard(
                    title = "${currentTerm.termKey} · 绩点 ${gpaText(currentTerm.weightedGpa)}",
                    titleAction = { termMenuExpanded = true },
                    titlePopup = {
                        if (termMenuExpanded) {
                            AnimatedPopupMenu(
                                items = terms.map { term ->
                                    PopupMenuItem(
                                        label = term.termKey,
                                        checked = term.termKey == currentTerm.termKey,
                                        showCheck = true,
                                    ) { selectedTermKey = term.termKey }
                                },
                                onDismiss = { termMenuExpanded = false },
                                // 学期名「2026-2027 第1学期」约 130dp，172dp 默认宽度会截断。
                                width = 208.dp,
                                // Popup 锚在标题行上，从它下沿往下长。
                                offsetY = 30.dp,
                            )
                        }
                    },
                    dividerStart = SettingsStyle.DividerStartNoIcon,
                ) {
                    currentTerm.courses.forEach { grade ->
                        SettingsDivider()
                        SettingsRow(
                            title = grade.courseName,
                            subtitle = gradeDetail(grade),
                            value = grade.scoreText,
                            // 没通过的分数用危险色标住：一眼扫过去就知道哪门要重修。
                            valueColor = if (grade.passed) TextPrimary else DangerInk,
                            // 课程性质（必修 / 选修 / 限选）跟在课名后面当小标签；
                            // 教务没给性质时是「普通课程」，那种情况不占一个标签的位置。
                            // 「估算」= 这条的绩点是本机按分数折算的（教务没给官方 `jd`），
                            // 逐行标出来，汇总卡上的加权绩点才不会看着像官方数字。
                            tags = buildList {
                                if (grade.category.isNotBlank() && grade.category != "普通课程") {
                                    add(grade.category)
                                }
                                if (grade.gpaEstimated) add("估算")
                            },
                            showChevron = false,
                        )
                    }
                }
            }
            // 只有真的存在折算行才写这一句：全部是官方绩点时，多一句解释只是噪音。
            // 位置在整页最后（[PageNote] 的固定用法：相关卡片之后的一段注解）。
            if (grades.any { it.gpaEstimated }) {
                PageNote("标「估算」的成绩，教务没有返回官方绩点，已按分数折算，仅供参考。")
            }
        }
    }
}

/**
 * 汇总卡里的一行：左边名字、右边数字，不可点、不带箭头。
 *
 * 数字统一走主色（不是默认那次级灰）：这张卡整页最上面，要能一眼扫完；
 * 只有「挂科」在大于 0 时换成危险色。
 */
@Composable
private fun SummaryRow(title: String, value: String, valueColor: Color? = null) {
    SettingsRow(
        title = title,
        value = value,
        valueColor = valueColor ?: TextPrimary,
        showChevron = false,
    )
}

/** 已获学分：一般只有一个数字，挂过科才显示「已获 / 尝试」。 */
private fun creditValue(earned: Double, attempted: Double): String =
    if (attempted > earned) "${creditText(earned)} / ${creditText(attempted)}" else creditText(earned)

/** 「学分 3.0 · 绩点 4.0 · 张三」；没有教师时省掉最后一段。 */
private fun gradeDetail(grade: Grade): String = buildList {
    add("学分 ${creditText(grade.credit)}")
    add("绩点 ${gpaText(grade.gpa)}")
    if (grade.teacher.isNotBlank()) add(grade.teacher)
}.joinToString(" · ")

/** 学分：整数不带小数（「3 学分」比「3.0 学分」干净），半个学分的照常显示一位。 */
private fun creditText(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else String.format(Locale.US, "%.1f", value)

private fun gpaText(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun scoreText(value: Double): String = String.format(Locale.US, "%.1f", value)
