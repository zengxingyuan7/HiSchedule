package com.hischedule.app.ui.grade

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.hischedule.app.domain.Grade
import com.hischedule.app.domain.summarizeGrades
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.TextPrimary
import java.util.Locale

/**
 * 成绩页：教务「学生成绩」的一份本地缓存 + 按学期分组的学分加权汇总。
 *
 * 汇总口径与参考实现一致（`gradeParser.ts` 的 `computeGpaSummary`，GPL-3.0）：
 * 重修 / 补考同一门课只算最好的一次，GPA 与平均分都按学分加权。
 * 汇总数字放在第一张卡里，下面每个学期一张卡——学生看成绩只有两个问题：
 * 「我大概什么水平」和「上个学期那门课多少分」。
 */
@Composable
fun GradeScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
    val grades by vm.grades.collectAsState()
    val syncing by vm.gradesSyncing.collectAsState()
    val context = LocalContext.current
    val summary = remember(grades) { summarizeGrades(grades) }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "成绩",
                onBack = onBack,
                actionIcon = AppIcons.Refresh,
                actionIconDescription = "刷新成绩",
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
                SummaryRow("加权 GPA", gpaText(summary.weightedGpa))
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
            summary.terms.forEach { term ->
                SettingsCard(title = "${term.termKey} · GPA ${gpaText(term.weightedGpa)}") {
                    term.courses.forEachIndexed { index, grade ->
                        if (index > 0) SettingsDivider()
                        SettingsRow(
                            title = grade.courseName,
                            subtitle = gradeDetail(grade),
                            value = grade.scoreText,
                            // 没通过的分数用危险色标住：一眼扫过去就知道哪门要重修。
                            valueColor = if (grade.passed) TextPrimary else DangerInk,
                            // 课程性质（必修 / 选修 / 限选）跟在课名后面当小标签；
                            // 教务没给性质时是「普通课程」，那种情况不占一个标签的位置。
                            tags = listOf(grade.category)
                                .filter { it.isNotBlank() && it != "普通课程" },
                            showChevron = false,
                        )
                    }
                }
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
