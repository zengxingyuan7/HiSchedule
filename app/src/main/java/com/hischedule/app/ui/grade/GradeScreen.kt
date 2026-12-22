package com.hischedule.app.ui.grade

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.Grade
import com.hischedule.app.domain.GradeSubScore
import com.hischedule.app.domain.GradeSummary
import com.hischedule.app.domain.ScoreDistribution
import com.hischedule.app.domain.scoreDistribution
import com.hischedule.app.domain.summarizeGrades
import com.hischedule.app.ui.AccountStatus
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.ExpandReveal
import com.hischedule.app.ui.components.LoginRequiredHint
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.PagerDots
import com.hischedule.app.ui.components.ScoreDistributionBar
import com.hischedule.app.ui.components.ScoreDistributionSegment
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.SessionExpiredBanner
import com.hischedule.app.ui.components.StateTransition
import com.hischedule.app.ui.components.TermRailPicker
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.noRippleClick
import com.hischedule.app.ui.components.settings.HeroMetric
import com.hischedule.app.ui.components.settings.HeroMetricContent
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.splitTermKey
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.PageNote
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.ScoreAverage
import com.hischedule.app.ui.theme.ScoreExcellent
import com.hischedule.app.ui.theme.ScoreFail
import com.hischedule.app.ui.theme.ScoreGood
import com.hischedule.app.ui.theme.ScorePass
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.util.Locale
import kotlinx.coroutines.launch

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
fun GradeScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val grades by vm.grades.collectAsState()
    val syncing by vm.gradesSyncing.collectAsState()
    // 账号状态只读共享的唯一一份（在线 / 离线 / 未登录 / 核验中），本页不再自己猜。
    val accountStatus by vm.accountStatus.collectAsState()
    val accountCheckUnreachable by vm.accountCheckUnreachable.collectAsState()
    val sessionExpired = accountStatus == AccountStatus.Offline
    val subScoreLoading by vm.subScoreLoading.collectAsState()
    val subScoreFailed by vm.subScoreFailed.collectAsState()
    val gradesRefreshVersion by vm.gradesRefreshVersion.collectAsState()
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

    // 进页实际请求一次教务核验会话（20 秒内复用启动结果）：确认过期就画出来就挂过期条，
    // 不必等用户点刷新失败才知道；缓存照常显示。
    LaunchedEffect(Unit) { vm.syncAccountSession(context) }
    // 已确认在线且缓存为空（首启刚登录 / 换学期）：自动补抓一次。
    // 只在本进程试一次（见 [ScheduleViewModel.autoFetchGradesIfNeeded]），失败交给右上角刷新。
    LaunchedEffect(accountStatus) {
        if (accountStatus == AccountStatus.Online && grades.isEmpty()) {
            vm.autoFetchGradesIfNeeded(context)
        }
    }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "成绩查询",
                onBack = onBack,
                actionIcon = AppIcons.Refresh,
                actionIconDescription = "刷新成绩",
                // 离线 / 未登录时点刷新也拿不到数据；核验中与在线都允许重试。
                actionIconEnabled = accountStatus != AccountStatus.Offline &&
                    accountStatus != AccountStatus.NotSignedIn,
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
        // 加载中 / 空 / 有内容之间走统一的状态过渡，不再一帧硬切（见 StateTransition）。
        val gradeState = when {
            grades.isNotEmpty() -> "content"
            syncing -> "loading"
            accountStatus == AccountStatus.Unknown -> "checking"
            else -> "empty"
        }
        StateTransition(state = gradeState, label = "gradeState") { state ->
            when (state) {
                "loading" -> HintSlot { CenteredHint("正在获取成绩…") }
                "checking" -> HintSlot {
                    CenteredHint(
                        if (accountCheckUnreachable) {
                            "无法确认登录状态，请检查网络后重试"
                        } else {
                            "正在确认登录状态…"
                        },
                    )
                }
                "empty" -> HintSlot {
                    // 缓存为空不等于「真没成绩」：没登录 / 会话过期时说那句是谎报；
                    // 已确认在线还为空才是真的还没有成绩。
                    when (accountStatus) {
                        AccountStatus.Online -> EmptyHint(
                            icon = AppIcons.ChartColumn,
                            text = "还没有成绩",
                        )
                        AccountStatus.Offline -> LoginRequiredHint(
                            icon = AppIcons.ChartColumn,
                            verb = "查看成绩",
                            expired = true,
                            onLogin = onOpenLogin,
                        )
                        else -> LoginRequiredHint(
                            icon = AppIcons.ChartColumn,
                            verb = "查看成绩",
                            expired = false,
                            onLogin = onOpenLogin,
                        )
                    }
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap)) {
                    // 缓存照常显示；会话失效时在顶部挂一行安静的「登录已过期，去登录」，
                    // 不发 Snackbar——那条一闪而过，用户点过刷新却没变化的困惑消不掉。
                    if (sessionExpired) {
                        SessionExpiredBanner(verb = "更新成绩", onLogin = onOpenLogin)
                    }
                    // 顶部只留一张卡：「汇总」和「成绩分布」同卡左右滑（也可以点卡上方的文字标签切），
                    // 原来两张独立的卡占掉两条卡片间距+两条组标题，把课程列表挤到了屏幕外。
                    GradeSummaryCard(summary = summary, distribution = distribution)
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
                                                    style = AppTabular,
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
                                                    animationSpec = tween(MotionScale.of(AppMotion.Expand)),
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
                                    // 刷新版本变化时也让展开中的行重新判断：已有缓存直接命中，
                                    // 没缓存 / 之前没明细的自动补拉，不再误显示「教务没有给出分项明细」。
                                    ExpandReveal(visible = expanded) {
                                        LaunchedEffect(grade.id, gradesRefreshVersion) {
                                            vm.loadGradeSubScores(context, grade)
                                        }
                                        // ExpandReveal 用的是顶层 AnimatedVisibility（非 ColumnScope 重载），
                                        // content 里多个 children 会全叠在 (0,0)。空教室、加课页那些调用点
                                        // 要么只放单个根节点，要么自己包了 Column——这里也必须自己包一层，
                                        // 否则分隔线和多行分项会挤成一行。
                                        Column {
                                            SettingsDivider()
                                            // 分项加载完成 / 空提示之间也走同一套状态淡入，不再硬切。
                                            val subState = when {
                                                grade.subScores.isNotEmpty() -> "content"
                                                grade.id in subScoreLoading -> "loading"
                                                grade.jxbId.isBlank() -> "noEntry"
                                                grade.id in subScoreFailed -> "failed"
                                                else -> "none"
                                            }
                                            StateTransition(state = subState, label = "subScoreState") { state ->
                                                when (state) {
                                                    "content" -> SubScoreSummary(grade.subScores)
                                                    "loading" -> SubScoreHint("正在读取分项…")
                                                    "noEntry" -> SubScoreHint("旧缓存没有明细入口，刷新成绩后再点开")
                                                    "failed" -> SubScoreFailed {
                                                        vm.loadGradeSubScores(context, grade)
                                                    }
                                                    else -> SubScoreHint("教务没有给出分项明细")
                                                }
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
    }
}

/**
 * 顶部汇总卡：一张 [SettingsCard] 里放「汇总」和「成绩分布」两页，左右滑切换，
 * 卡上方两个文字标签双向同步（点标签滚到那一页，滑到那一页标签跟着变）；
 * 卡片下方居中两枚 [PagerDots]：当前页的点拉成短胶囊，给两页内容一个位置暗示。
 * 点在卡外而不是叠在卡上，白卡内部保持只有内容本身。
 *
 * 为什么合卡：两页是同一份成绩的两个切面（一个看水平、一个看结构），
 * 分成两张卡时每条卡片间距 + 组标题固定吃掉约 50dp，首屏能看见的课程就少一两门。
 * 合成一张后只保留一组卡上留白，滑走的那一页不占纵向空间。
 *
 * 没有可计入分布的数值分（全是等级制 / 还没出分）时只留「汇总」一页，
 * 标签还原成静态的组标题（不装作可点），也不显示导航点。
 */
@Composable
private fun GradeSummaryCard(
    summary: GradeSummary,
    distribution: ScoreDistribution,
) {
    val hasDistribution = distribution.scoredCourses > 0
    val pageCount = if (hasDistribution) 2 else 1
    val pagerState = rememberPagerState(pageCount = { pageCount })
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxWidth()) {
        // 标签行占的就是 SettingsCard 普通组标题那一格（同左缩进、同下间距），
        // 这样这页卡片的纵向节奏和其他页的「组标题 + 卡」完全一致。
        Row(
            modifier = Modifier.padding(
                start = SettingsStyle.ScreenPadding + 4.dp,
                bottom = 8.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SummaryTab(
                label = "汇总",
                selected = pagerState.currentPage == 0,
                clickable = hasDistribution,
                onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
            )
            if (hasDistribution) {
                Spacer(Modifier.width(AppSpacing.Lg))
                SummaryTab(
                    label = "成绩分布",
                    selected = pagerState.currentPage == 1,
                    clickable = true,
                    onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                )
            }
        }
        SettingsCard {
            if (hasDistribution) {
                // 两页等高：滑动时卡片高度不动，下面的学期轨道和课程卡不会跟着抖。
                EqualHeightPager(
                    pagerState = pagerState,
                    pageCount = pageCount,
                    // 分布页底部那句「等级制成绩没有数值分…」会多一行，量高缓存要跟着区分。
                    heightKey = if (distribution.scoredCourses < summary.totalCourses) 1 else 0,
                ) { page ->
                    when (page) {
                        0 -> SummaryPage(summary)
                        // 分布页只在成为当前页时才播柱子生长（相邻页会被 Pager 提前组合，
                        // 不把当前页作为开关的话，滑过来时动画早就播完了）。
                        else -> DistributionPage(
                            totalCourses = summary.totalCourses,
                            distribution = distribution,
                            active = pagerState.currentPage == 1,
                        )
                    }
                }
            } else {
                SummaryPage(summary)
            }
        }
        if (hasDistribution) {
            Spacer(Modifier.height(AppSpacing.Sm))
            PagerDots(
                pageCount = pageCount,
                currentPage = pagerState.currentPage,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                // 2026-12-19 用户要求：选中点从品牌蓝换回墨色，和上方标签同为黑白口径。
                activeColor = InteractionInk,
            )
        }
    }
}

/** 卡上方的文字标签：选中用主墨色 `TextPrimary` + 半粗，未选中退成组标题的灰（2026-12-19 从蓝换黑）。 */
@Composable
private fun SummaryTab(
    label: String,
    selected: Boolean,
    clickable: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) TextPrimary else TextSecondary,
        maxLines = 1,
        modifier = if (clickable) {
            Modifier.clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                role = Role.Tab,
                onClick = onClick,
            )
        } else {
            Modifier
        },
    )
}

/**
 * 汇总页：**一个主数字 + 三枚指标**，不是四行等高。
 *
 * 原来「加权绩点 / 加权平均分 / 已获学分 / 挂科」四行字号、颜色、字重完全一样，
 * 这页最该被看见的那个数（加权绩点）被自己的一堆注脚埋掉了。
 * 现在绩点用 AppType.Display 单独立住，其余三个退到下面一行并排。
 */
@Composable
private fun SummaryPage(summary: GradeSummary) {
    // 汇总页保持白卡底、不按绩点档位染色（2026-12-19 用户要求去掉颜色，换回白底）。
    // 仍必须 fillMaxSize：这张页和「成绩分布」页在同一个等高 Pager 里，
    // 汇总页内容比分布页矮，wrap 高度的 Box 只到内容底边。
    Box(modifier = Modifier.fillMaxSize()) {
        HeroMetricContent(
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
    }
}

/**
 * 分布页：先写统计范围，再放竖柱分布图和逐档数量。
 *
 * 这张页只读 [ScoreDistribution]（累计、有效成绩口径），不跟下面的学期切换联动；
 * 课程列表仍只显示当前学期。两个范围在文案上写清楚，避免把「累计 65 门」
 * 误读成当前学期。
 */
@Composable
private fun DistributionPage(
    totalCourses: Int,
    distribution: ScoreDistribution,
    active: Boolean,
) {
    val highest = distribution.highestScore?.let(::shortScoreText) ?: "—"
    val lowest = distribution.lowestScore?.let(::shortScoreText) ?: "—"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.Lg)
            .padding(top = AppSpacing.Md, bottom = AppSpacing.Lg),
    ) {
        // 统计口径行：日常字号同一行左右分开；大字号放不下时自动折成两行，
        // 不再把左边的「累计 65 门课程」挤到只剩「累计」。
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.Xs),
        ) {
            val captionStyle = SpanStyle(fontWeight = FontWeight.SemiBold, color = TextPrimary)
            Text(
                text = buildAnnotatedString {
                    append("累计 ")
                    withStyle(captionStyle) { append(distribution.scoredCourses.toString()) }
                    append(" 门")
                    append(if (distribution.scoredCourses < totalCourses) "有分数课程" else "课程")
                },
                fontSize = AppType.BodySmall,
                color = TextSecondary,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = buildAnnotatedString {
                    append("最高 ")
                    withStyle(captionStyle) { append(highest) }
                    append(" · 最低 ")
                    withStyle(captionStyle) { append(lowest) }
                },
                fontSize = AppType.Footnote,
                color = TextSecondary,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.height(AppSpacing.Md))
        ScoreDistributionBar(
            active = active,
            segments = listOf(
                // 只有柱子带语义色（轨道是中性 `InteractionPale`）；数量一律走默认主文字色，
                // 只有不及格那一档的数量用危险红标住——一眼能扫到的只有「挂了多少门」。
                ScoreDistributionSegment("90–100", distribution.excellent, ScoreExcellent),
                ScoreDistributionSegment("80–89", distribution.good, ScoreGood),
                ScoreDistributionSegment("70–79", distribution.medium, ScoreAverage),
                ScoreDistributionSegment("60–69", distribution.pass, ScorePass),
                ScoreDistributionSegment(
                    "<60",
                    distribution.fail,
                    ScoreFail,
                    valueColor = DangerInk,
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

/**
 * 高度取所有页里最高的那一页、滑起来卡片高度不跳的 [HorizontalPager]。
 *
 * [HorizontalPager] 自己的高度只跟已经量的页走：两页内容一高一矮，
 * 滑到矮的那页时卡片会瞬间变矮、下面的内容整个往上弹。所以先用
 * [SubcomposeLayout] 把每页内容以「不限高」量一遍取最大高度，再用这个固定高度
 * 把真正的 Pager 放进去。量高那几份只量不摆、不画出来；页内容都是静态文字与条，
 * 多组合一次没有副作用。
 */
@Composable
private fun EqualHeightPager(
    pagerState: PagerState,
    pageCount: Int,
    modifier: Modifier = Modifier,
    /** 影响页高的「额外内容」标量（同一宽度、同一字号下高度只跟它有关，例如有没有那一句注解）。 */
    heightKey: Int = 0,
    pageContent: @Composable (Int) -> Unit,
) {
    val density = LocalDensity.current
    SubcomposeLayout(modifier = modifier.fillMaxWidth()) { constraints ->
        val width = constraints.maxWidth
        // 量高要把两页内容各组合一次，是进页最重的一步；高度只由宽度、字号和那句注解决定，
        // 所以量过一次就记下来，之后进页面直接复用（2026-12-19 用户反馈「第一次进成绩页卡一下」）。
        val key = width * 31 + (density.density * 1000).toInt() * 17 +
            (density.fontScale * 100).toInt() * 7 + heightKey
        val height = if (PagerHeightCache.key == key) {
            PagerHeightCache.height
        } else {
            val measureConstraints = Constraints(maxWidth = width)
            val measured = (0 until pageCount).maxOfOrNull { page ->
                subcompose("measure-$page") { pageContent(page) }
                    .maxOfOrNull { it.measure(measureConstraints).height } ?: 0
            } ?: 0
            PagerHeightCache.key = key
            PagerHeightCache.height = measured
            measured
        }
        val heightDp = with(density) { height.toDp() }
        val pagerPlaceables = subcompose("pager") {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heightDp),
                beyondViewportPageCount = pageCount - 1,
            ) { page -> pageContent(page) }
        }.map { it.measure(Constraints.fixed(width, height)) }
        layout(width, height) {
            pagerPlaceables.forEach { it.place(0, 0) }
        }
    }
}

/**
 * 「汇总 / 成绩分布」卡的量高缓存：宽度 + 字号 + 有没有那句注解决定页高，
 * 这三样不变时不必每进一次页面就把两页各组合一遍再量。
 */
private object PagerHeightCache {
    var key: Int = -1
    var height: Int = 0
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
 * 已展开课程的分项明细：不另起面板，直接在白卡的细分割线下排两列分项。
 *
 * 各项按占比从大到小排列（占比相同的期末优先；占比缺失的排最后并保持教务原顺序）；
 * 中间 1dp 竖线隔开。每项两行：第一行项名（主色）与权重（次灰）同行，
 * 第二行 22sp 加粗分数（不及格用 [DangerInk]）。
 * 没有占比进度条、没有灰底、没有第二层圆角，和整页白卡 + 细线的语言一致。
 *
 * 只有一项时不画竖线；仅有两项时两列一行，三项及以上每行三列、多出的折行。
 * 分数非数值（优秀 / 合格）照原文显示。
 */
@Composable
private fun SubScoreSummary(subScores: List<GradeSubScore>) {
    val ordered = subScores.sortedWith(
        compareByDescending<GradeSubScore> { weightPercent(it.weightText) ?: -1f }
            .thenByDescending { it.itemName.contains("期末") },
    )
    val perRow = if (ordered.size > 2) 3 else ordered.size.coerceAtLeast(1)
    val gutter = if (perRow == 3) AppSpacing.Sm else AppSpacing.Md
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = SettingsStyle.DividerStartNoIcon,
                end = SettingsStyle.RowPaddingEnd,
                top = AppSpacing.Md,
                bottom = AppSpacing.Md,
            ),
    ) {
        ordered.chunked(perRow).forEachIndexed { rowIndex, rowItems ->
            if (rowIndex > 0) Spacer(Modifier.height(AppSpacing.Md))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
            ) {
                repeat(perRow) { slot ->
                    val sub = rowItems.getOrNull(slot)
                    if (sub == null) {
                        // 末行不足三列时用空位占住列宽，剩下的分项不被拉宽。
                        Spacer(Modifier.weight(1f))
                    } else {
                        if (slot > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(AppSpacing.Hairline)
                                    .background(Divider),
                            )
                        }
                        SubScoreColumn(
                            sub = sub,
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    when {
                                        perRow == 1 -> Modifier
                                        slot == 0 -> Modifier.padding(end = gutter)
                                        slot == perRow - 1 -> Modifier.padding(start = gutter)
                                        else -> Modifier.padding(horizontal = gutter)
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubScoreColumn(sub: GradeSubScore, modifier: Modifier = Modifier) {
    val failed = sub.scoreText.trim().toDoubleOrNull()?.let { it < 60.0 } ?: false
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = plainSubScoreName(sub.itemName),
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .alignByBaseline(),
            )
            if (weightPercent(sub.weightText) != null) {
                Spacer(Modifier.width(AppSpacing.Sm))
                Text(
                    text = sub.weightText.trim(),
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        Spacer(Modifier.height(AppSpacing.Xs))
        Text(
            text = sub.scoreText,
            style = AppTabular,
            fontSize = AppType.Hero,
            fontWeight = FontWeight.SemiBold,
            color = if (failed) DangerInk else TextPrimary,
            maxLines = 1,
        )
    }
}

/** 把 `25%` 这类占比原文转成百分数；解析不了返回 null。 */
private fun weightPercent(weightText: String): Float? {
    val raw = weightText.trim().removeSuffix("%").trim()
    val value = raw.toFloatOrNull() ?: return null
    if (value <= 0f) return null
    // 兼容教务偶尔给的 0.25 这种小数写法。
    return if (weightText.contains('.') && value <= 1f) value * 100f else value
}

/** 教务返回的项名常自带「【平时】」括号，面板上只保留文字本身。 */
private fun plainSubScoreName(raw: String): String {
    var name = raw.trim()
    while ((name.startsWith("【") && name.endsWith("】")) ||
        (name.startsWith("[") && name.endsWith("]"))
    ) {
        name = name.substring(1, name.length - 1).trim()
    }
    return name.ifEmpty { raw.trim() }
}

/**
 * 分项区里的一行短提示。
 *
 * 不是整页空态，别用 [HintSlot]（默认 220dp）把一张课程卡撑成半屏；
 * 只留一档上下内边距的一行灰字，展开后卡片长高多少一眼能预期。
 */
/** 分项拉取失败（断网 / 超时 / 会话失效）：说清是没取到，并给原地重试。 */
@Composable
private fun SubScoreFailed(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = AppSpacing.Md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "获取分项成绩失败",
            fontSize = AppType.Footnote,
            color = TextSecondary,
        )
        Spacer(Modifier.height(AppSpacing.Xs))
        Text(
            text = "重试",
            fontSize = AppType.Footnote,
            fontWeight = FontWeight.Medium,
            color = Accent,
            modifier = Modifier.noRippleClick(onRetry),
        )
    }
}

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
