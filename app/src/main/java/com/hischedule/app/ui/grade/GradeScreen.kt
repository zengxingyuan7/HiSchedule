package com.hischedule.app.ui.grade

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.Grade
import com.hischedule.app.domain.ScoreDistribution
import com.hischedule.app.domain.scoreDistribution
import com.hischedule.app.domain.summarizeGrades
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.ExpandReveal
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScoreDistributionBar
import com.hischedule.app.ui.components.ScoreDistributionSegment
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.TermRailPicker
import com.hischedule.app.ui.components.settings.HeroMetric
import com.hischedule.app.ui.components.settings.HeroMetricCard
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.splitTermKey
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.PageNote
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.ScoreAverage
import com.hischedule.app.ui.theme.ScoreExcellent
import com.hischedule.app.ui.theme.ScoreFail
import com.hischedule.app.ui.theme.ScoreGood
import com.hischedule.app.ui.theme.ScorePass
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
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
    val subScoreLoading by vm.subScoreLoading.collectAsState()
    val context = LocalContext.current
    // 明细手风琴：一次只展开一门，切学期换到别的课后旧 key 自然落空。
    var expandedGradeId by remember { mutableStateOf<String?>(null) }
    val summary = remember(grades) { summarizeGrades(grades) }
    val distribution = remember(grades) { scoreDistribution(grades) }
    // 默认跟随最新一期；切过的学期记在 key 里，刷新后若它已不在就自动退回最新。
    var selectedTermKey by remember { mutableStateOf<String?>(null) }
    val terms = summary.terms
    val currentTerm = remember(terms, selectedTermKey) {
        terms.firstOrNull { it.termKey == selectedTermKey } ?: terms.firstOrNull()
    }
    // 教务的 termKey 是「2026-2027 第1学期」一整串，拆成两段才能让两个下拉各管一段。
    // 拆法和那两枚下拉本身都在 [TermPickerRow] 里，考试页用的是同一个。
    val splits = remember(terms) { terms.map { splitTermKey(it.termKey, it.termOrder) } }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "成绩查询",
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
            // 汇总卡：**一个主数字 + 三枚指标**，不是四行等高。
            // 原来「加权绩点 / 加权平均分 / 已获学分 / 挂科」四行字号、颜色、字重完全一样，
            // 这页最该被看见的那个数（加权绩点）被自己的一堆注脚埋掉了。
            // 现在绩点用 AppType.Hero 单独立住，其余三个退到下面一行并排。
            // 卡内没有图标行，所以版式与下面那张课程卡同源（HeroMetricCard 内部就是 SettingsCard）。
            HeroMetricCard(
                title = "汇总",
                heroLabel = "加权绩点",
                heroValue = gpaText(summary.weightedGpa),
                // 注脚给「这个绩点是几门课算出来的」：一个 3.10 单独摆着，读者没法判断分量。
                heroCaption = "共 ${summary.totalCourses} 门",
                metrics = listOf(
                    HeroMetric("加权平均分", scoreText(summary.weightedAvgScore)),
                    // 没挂过科时「已获」和「尝试」本来就是同一个数，只写一个更省一眼；
                    // 挂过科才写成「已获 / 尝试」，两个数字的差就是被重复算进去的重修学分。
                    HeroMetric("已获学分", creditValue(summary.totalCreditsEarned, summary.totalCreditsAttempted)),
                    HeroMetric(
                        "挂科",
                        "${summary.failedCourses} 门",
                        valueColor = if (summary.failedCourses > 0) DangerInk else null,
                    ),
                ),
            )
            if (distribution.scoredCourses > 0) {
                GradeDistributionCard(
                    totalCourses = summary.totalCourses,
                    distribution = distribution,
                )
            }
            // 只组合当前选中的学期（默认最新），不是把全部学期一次性塞进 Column。
            // 这一页卡在主帧测排所有课程行：65 门 × 所有学期同时进树，首帧就几十上百行。
            // 切学期只换这一行的数据，组合量恒定在一个学期。
            if (currentTerm != null) {
                Column {
                    // 学年直接排在轨道上，学期只列当前学年；右边是这一期的绩点。
                    // 只有一份状态：换学年时落到那一届最新一学期。
                    TermRailPicker(
                        currentKey = currentTerm.termKey,
                        terms = splits,
                        onPick = { selectedTermKey = it.termKey },
                        trailingLabel = "绩点",
                        trailingValue = gpaText(currentTerm.weightedGpa),
                    )
                    // 卡内不再有长得像科目的切换行（那会被读成第一门课），
                    // 整卡也没有图标行，分隔线从文字左缘起笔。
                    SettingsCard(
                        title = "课程 · ${currentTerm.courses.size} 门",
                        dividerStart = SettingsStyle.DividerStartNoIcon,
                    ) {
                        currentTerm.courses.forEachIndexed { index, grade ->
                            if (index > 0) SettingsDivider()
                            val expanded = expandedGradeId == grade.id
                            SettingsRow(
                                title = grade.courseName,
                                subtitle = gradeDetail(grade),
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
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // 分数固定成右侧一列：所有行的数字右缘对齐，扫读时只走一条竖线。
                                        // 没通过的分数用危险色标住，一眼就知道哪门要重修。
                                        Text(
                                            text = grade.scoreText,
                                            fontSize = AppType.Title,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (grade.passed) TextPrimary else DangerInk,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(end = AppSpacing.Sm),
                                        )
                                        // 展开 / 收起用旋转而不是换图标：和空教室筛选卡同一套节奏，
                                        // 换图标是一帧闪过去，跟下面 220ms 的展开动画对不上。
                                        val turn by animateFloatAsState(
                                            targetValue = if (expanded) 180f else 0f,
                                            animationSpec = tween(AppMotion.Expand),
                                            label = "subScoreChevronTurn",
                                        )
                                        Icon(
                                            imageVector = AppIcons.ChevronDown,
                                            contentDescription = if (expanded) "收起分项明细" else "展开分项明细",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp).rotate(turn),
                                        )
                                    }
                                },
                                onClick = { expandedGradeId = if (expanded) null else grade.id },
                            )
                            // 分项不会随成绩刷新变：点开时抓一次、落库缓存，之后直接读本地。
                            ExpandReveal(visible = expanded) {
                                LaunchedEffect(grade.id) { vm.loadGradeSubScores(context, grade) }
                                // ExpandReveal 用的是顶层 AnimatedVisibility（非 ColumnScope 重载），
                                // content 里多个 children 会全叠在 (0,0)。空教室、加课页那些调用点
                                // 要么只放单个根节点，要么自己包了 Column——这里也必须自己包一层，
                                // 否则分隔线和多行分项会挤成一行。
                                Column {
                                    SettingsDivider()
                                    when {
                                        grade.subScores.isNotEmpty() ->
                                            grade.subScores.forEachIndexed { index, sub ->
                                                if (index > 0) SettingsDivider()
                                                SettingsRow(
                                                    title = sub.itemName,
                                                    subtitle = "占比 ${sub.weightText}",
                                                    value = sub.scoreText,
                                                    valueColor = TextPrimary,
                                                    showChevron = false,
                                                )
                                            }

                                        grade.id in subScoreLoading -> SubScoreHint("正在读取分项…")
                                        grade.jxbId.isBlank() -> SubScoreHint("旧缓存没有明细入口，刷新成绩后再点开")
                                        else -> SubScoreHint("教务没有给出分项明细")
                                    }
                                }
                            }
                        }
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
 * 累计成绩分布卡：标题在外，卡内先写统计范围，再放分段条和逐档数量。
 *
 * 这张卡只读 [ScoreDistribution]（累计、有效成绩口径），不跟下面的学期切换联动；
 * 课程列表仍只显示当前学期。两个范围在文案上写清楚，避免把「累计 65 门」
 * 误读成当前学期。
 */
@Composable
private fun GradeDistributionCard(
    totalCourses: Int,
    distribution: ScoreDistribution,
) {
    val caption = if (distribution.scoredCourses < totalCourses) {
        "累计 ${distribution.scoredCourses} 门有分数课程"
    } else {
        "累计 ${distribution.scoredCourses} 门课程"
    }
    val highest = distribution.highestScore?.let(::shortScoreText) ?: "—"
    val lowest = distribution.lowestScore?.let(::shortScoreText) ?: "—"

    SettingsCard(title = "成绩分布") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.Lg)
                .padding(top = AppSpacing.Md, bottom = AppSpacing.Lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = caption,
                    fontSize = AppType.BodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "最高 $highest · 最低 $lowest",
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(AppSpacing.Md))
            ScoreDistributionBar(
                segments = listOf(
                    ScoreDistributionSegment(
                        "90–100",
                        distribution.excellent,
                        ScoreExcellent,
                        valueColor = ScoreExcellent,
                    ),
                    ScoreDistributionSegment(
                        "80–89",
                        distribution.good,
                        ScoreGood,
                        valueColor = ScoreGood,
                    ),
                    ScoreDistributionSegment(
                        "70–79",
                        distribution.medium,
                        ScoreAverage,
                        valueColor = ScoreAverage,
                    ),
                    ScoreDistributionSegment(
                        "60–69",
                        distribution.pass,
                        ScorePass,
                        valueColor = ScorePass,
                    ),
                    ScoreDistributionSegment(
                        "<60",
                        distribution.fail,
                        ScoreFail,
                        valueColor = ScoreFail,
                    ),
                ),
            )
            if (distribution.scoredCourses < totalCourses) {
                Spacer(Modifier.height(AppSpacing.Sm))
                Text(
                    text = "等级制成绩没有数值分，未计入分布",
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                )
            }
        }
    }
}

/** 已获学分：一般只有一个数字，挂过科才显示「已获 / 尝试」。 */
private fun creditValue(earned: Double, attempted: Double): String =
    if (attempted > earned) "${creditText(earned)} / ${creditText(attempted)}" else creditText(earned)

/**
 * 「学分：3　绩点：4.00」（中间是一个全角空格，不是「·」）。
 *
 * 两个词后面带冒号，和上方「学年：/ 学期：」那一行的读法统一：冒号前面是名字、
 * 后面是值，扫读时眼睛只追冒号右边那两个数。
 *
 * 分隔符从「·」换成全角空格：两个「名字：值」之间本来就不需要符号，
 * 那个中点在一片灰字里比两段正文都显眼，读起来像被切断了。
 *
 * 不放教师名：这一行是给扫读用的，学分和绩点是这页要回答的两个数；教师既不参与任何判断，
 * 又常常是两三个名字（教务 `jsxm` 原样拼），一长就把副标题折到第二行，
 * 行高比上下都高，整张卡的扫读节奏就断了。真要查「这门课谁教的」，
 * 当学期去看课表，往届再考虑做课程详情。
 */
private fun gradeDetail(grade: Grade): String =
    "学分：${creditText(grade.credit)}\u3000绩点：${gpaText(grade.gpa)}"

/**
 * 学分一律保留一位小数（「3.0」「1.5」「48.0」）。
 *
 * 不再「整数就不带小数点」：课程行是**一列数字里的一格**，3 和 1.5 混排时
 * 小数点在不在会让上下两行的数字左缘对不齐；汇总卡的「已获学分」跟它同一套口径，
 * 免得同一页里同一个词有两种写法。
 */
private fun creditText(value: Double): String = String.format(Locale.US, "%.1f", value)

private fun gpaText(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun scoreText(value: Double): String = String.format(Locale.US, "%.1f", value)

/** 最高 / 最低分在卡头只占一行：整数去掉 `.0`，真有半档时保留一位小数。 */
private fun shortScoreText(value: Double): String =
    if (value == value.toInt().toDouble()) value.toInt().toString()
    else String.format(Locale.US, "%.1f", value)

/**
 * 分项区里的一行短提示。
 *
 * 不是整页空态，别用 [HintSlot]（默认 220dp）把一张课程卡撑成半屏；
 * 只留一档上下内边距的一行灰字，展开后卡片长高多少一眼能预期。
 */
@Composable
private fun SubScoreHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.Md),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = AppType.Footnote,
            color = TextSecondary,
        )
    }
}
