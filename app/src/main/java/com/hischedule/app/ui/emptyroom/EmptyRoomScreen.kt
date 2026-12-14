package com.hischedule.app.ui.emptyroom

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.EmptyRoom
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.ExpandReveal
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.WheelPickerSheet
import com.hischedule.app.ui.components.WheelSpec
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.PageNote
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.Outline
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * 空教室：按「第几周 / 周几 / 哪几节」问教务「这几节哪间教室没人用」。
 *
 * 数据是即时查询，不落库也不缓存——这一秒空不代表下一节还空，存下来只会骗人。
 * 因此这页没有「上次查过什么」的包袱：进来按「本周 + 今天 + 下一大节」先查一次，
 * 改条件就重查，离开页面就作废。
 *
 * 会话走的是导课留下的那一份（[ScheduleViewModel.queryEmptyRooms] 内部续票），
 * 不需要在这页再登录；票过期时提示和成绩 / 考试两页一字不差。
 */
@Composable
fun EmptyRoomScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val semester by vm.selectedSemester.collectAsState()
    val state by vm.emptyRoomState.collectAsState()
    val settings by vm.settings.collectAsState()
    val sheetHost = LocalGlassSheetHost.current

    val today = LocalDate.now()
    val thisWeek = currentTeachingWeek(semester, today)

    // 大节：两节一组，和课表里那块课占据的行数一致（作息是 12 节 → 1-2 … 11-12）。
    val lastPeriod = settings.periodTimes.size.coerceAtLeast(2)
    val blocks = remember(lastPeriod) { (1..lastPeriod step 2).map { it until it + 2 } }

    // 默认查「现在 / 接下来」：正在上的大节优先，没开始就下一大节，
    // 今天都结束了就切到明天第一大节；周次跟着目标日期算，跨周也是对的。
    val (defaultDate, defaultBlock) = remember(semester?.id) {
        defaultTarget(
            today = today,
            now = LocalTime.now(),
            blocks = blocks,
            starts = settings.periodTimes.map { it.start },
            ends = settings.periodTimes.map { it.end },
        )
    }
    val totalWeeks = (semester?.totalWeeks ?: DEFAULT_SEMESTER_WEEKS).coerceAtLeast(1)
    val defaultWeek = currentTeachingWeek(semester, defaultDate) ?: 1
    var week by remember(semester?.id) { mutableIntStateOf(defaultWeek) }
    var day by remember(semester?.id) { mutableIntStateOf(defaultDate.dayOfWeek.value) }
    var pickedBlocks by remember(semester?.id) { mutableStateOf(setOf(defaultBlock.first)) }
    // 条件卡默认收起：进来先看结果，要改条件再展开。
    var filtersExpanded by remember(semester?.id) { mutableStateOf(false) }
    var campusId by remember { mutableStateOf<String?>(null) }
    var buildingId by remember { mutableStateOf<String?>(null) }

    // 翻一天：跨周自动进位（第 16 周周日 → 第 17 周周一），翻出学期就不动。
    fun shiftDay(delta: Int) {
        var d = day + delta
        var w = week
        while (d > 7) {
            d -= 7
            w += 1
        }
        while (d < 1) {
            d += 7
            w -= 1
        }
        if (w !in 1..totalWeeks) return
        day = d
        week = w
    }

    // 知道开学日才算得出真实日期；不知道时退化成「第 N 周 + 周几」。
    val targetDate = semester?.startDate?.let { start ->
        start.plusWeeks((week - 1).toLong()).plusDays((day - 1).toLong())
    }
    // 刷新按钮：条件没变也要重查一次，靠这个记数把 LaunchedEffect 再点一次火。
    var reloadToken by remember { mutableIntStateOf(0) }

    // 勾了 1-2、3-4 这种连着的大节时，合并成一段（1-4）再往下走：
    // 教务那边是按位或查「这几节全空」，连着的和不连着的语义一样，只是分开写会把
    // 摘要念成「1-2、3-4」、把一次查询拆成两段读。合并只影响「怎么读」，不影响结果。
    val mergedRanges = remember(pickedBlocks, lastPeriod) {
        mergeSelectedBlocks(pickedBlocks, lastPeriod)
    }
    val sections = remember(mergedRanges) { mergedRanges.flatMap { it.toList() } }

    // 条件一变就重查；连点多枚节次时只发最后一次（200ms 内的抖动合掉）。
    // 进页面先把校区 / 楼栋清单读回来：没有楼栋就不发查询（见 queryEmptyRooms 的注释）。
    LaunchedEffect(semester?.id) {
        if (semester != null) vm.loadEmptyRoomOptions(context)
    }

    // 校区默认值：优先湖光（主校区，绝大多数课在这边），没有就取教务给的第一项。
    // 只在还没选过时落一次；用户手动换过就不再覆盖。
    LaunchedEffect(state.campuses) {
        if (campusId == null) {
            campusId = state.campuses.firstOrNull { it.name.contains("湖光") }?.id
                ?: state.campuses.firstOrNull()?.id
        }
    }

    // 楼栋没有「全部」：不带楼栋时教务返回的是一份被削过的列表（实测同一时刻
    // 「全部楼栋」108 间、只查广学楼 129 间——子集比全集还多），那种数字不能给人看。
    // 因此默认落在教务列出的第一栋楼上，用户换校区时也跟着重选。
    // 换校区后楼栋清单要重新拉；清单回来之前不拿旧校区的楼去查。
    LaunchedEffect(campusId) {
        campusId?.let { vm.loadEmptyRoomBuildings(context, it) }
    }

    LaunchedEffect(state.buildings, state.buildingsCampusId, campusId) {
        if (campusId == null || state.buildingsCampusId == campusId) {
            if (buildingId == null || state.buildings.none { it.id == buildingId }) {
                buildingId = state.buildings.firstOrNull()?.id
            }
        }
    }

    LaunchedEffect(week, day, sections, buildingId, semester?.id, reloadToken) {
        delay(200)
        vm.queryEmptyRooms(
            context = context,
            week = week,
            dayOfWeek = day,
            sections = sections,
            buildingId = buildingId,
        )
    }

    val buildingName = state.buildings.firstOrNull { it.id == buildingId }?.name
    val campusName = state.campuses.firstOrNull { it.id == campusId }?.name ?: "未选择校区"
    // 校区在本地再兜一层：按校区取楼栋后理论上不会串，但接口偶尔会带回别的校区。
    // 这层只做过滤，不再用它解释空结果。
    val roomsInCampus = remember(state.rooms, campusId, campusName) {
        if (campusId == null) {
            state.rooms
        } else {
            state.rooms.filter { it.campus.isBlank() || it.campus == campusName }
        }
    }
    // 收起时的摘要：有真实日期就写日期（这页问的是「哪一天」），没有就退回「第 N 周」。
    // 周次本身在展开态的副行里，收起的这一行不再重复塞四个条件。
    val filterSummary = buildString {
        val date = targetDate
        if (date != null) {
            append("${date.monthValue}月${date.dayOfMonth}日 ")
        } else if (thisWeek == null) {
            append("第 $week 周（手动） ")
        }
        append(weekdayLabel(day))
        append(" · ")
        append(sectionSummaryLabel(mergedRanges))
        if (buildingName != null) {
            append(" · ")
            append(buildingName)
        }
    }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "空教室查询",
                onBack = onBack,
                actionIcon = AppIcons.Refresh,
                actionIconDescription = "重新查询",
                actionIconRotating = state.loading || state.optionsLoading,
                onActionIcon = {
                    reloadToken++
                    if (state.campuses.isEmpty()) vm.loadEmptyRoomOptions(context)
                    campusId?.let { id ->
                        // 清单没回来或读失败时，刷新也顺带重试一次楼栋。
                        if (state.buildingsCampusId != id || state.buildings.isEmpty()) {
                            vm.loadEmptyRoomBuildings(context, id)
                        }
                    }
                },
            )
        },
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            bottom = AppSpacing.Xxl,
        ),
        spacing = SettingsStyle.CardGap,
    ) {
        if (semester == null) {
            HintSlot { CenteredHint("先导入一张课表，才知道要查哪个学期") }
            return@ScrollPage
        }

        Column(verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap)) {
            // 条件卡：默认收起成一行摘要，点开才展开「周次 / 星期 / 节次 / 校区 / 楼栋」。
            // 这样首屏先看到结果，而不是先看到一整张筛选表；摘要本身也是收起入口。
            SettingsCard(dividerStart = SettingsStyle.DividerStartNoIcon) {
                // 这一行有**两种身份**，长相必须跟着变，否则展开后它会被读成「又一个可选字段」：
                // - 收起时：它是这页的第二行标题——15sp 主色 Medium、52dp 高、右侧一个「展开」箭头；
                // - 展开时：它退成这组条件的组标题——12sp 次要色、40dp 高、右侧变成「收起」。
                // 下面的字段行则始终是「灰标签 + 深色值 + 双尖角」。
                // 三种长相差异（字号 / 颜色 / 箭头方向）叠起来，才一眼分得清谁是概括、谁是字段。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (filtersExpanded) 40.dp else 52.dp)
                        .clickable(
                            interactionSource = null,
                            indication = pressHighlight(RowPressed),
                        ) { filtersExpanded = !filtersExpanded }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        // 展开时写「筛选条件」而不重复摘要：下面第一行就是日期步进，
                        // 两行都写「12月14日 周一」等于同一句话说两遍。
                        text = if (filtersExpanded) "筛选条件" else filterSummary,
                        fontSize = if (filtersExpanded) AppType.Footnote else AppType.RowTitle,
                        fontWeight = if (filtersExpanded) FontWeight.Normal else FontWeight.Medium,
                        color = if (filtersExpanded) TextSecondary else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(AppSpacing.Sm))
                    // 只有箭头变向，不再写「收起」二字：节次那一行右侧也有一个「收起」，
                    // 同一张卡里两个「收起」会让人分不清收哪一个。
                    // 方向用旋转动画（180°）而不是换图标：换图标是一帧闪过去，和下面 220ms 的
                    // 展开动画节奏对不上。
                    val chevronTurn by animateFloatAsState(
                        targetValue = if (filtersExpanded) 180f else 0f,
                        animationSpec = tween(AppMotion.Expand),
                        label = "filterChevronTurn",
                    )
                    Icon(
                        imageVector = AppIcons.ChevronDown,
                        contentDescription = if (filtersExpanded) "收起筛选条件" else "展开筛选条件",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(chevronTurn),
                    )
                }
                // 展开动画走公共的 ExpandReveal（220ms 从行下缘长出 / 180ms 收起）：
                // 原来直接 `if (filtersExpanded)` 换内容，卡片是"啪"地跳高一截，很生硬。
                ExpandReveal(visible = filtersExpanded) {
                    Column {
                    SettingsDivider()
                    // 日期步进：一天一天翻，跨周自动进位（第 16 周周日 → 第 17 周周一）。
                    // 原来这里是「周次面板（20 个圆点）+ 星期下拉」两个控件：查空教室问的是
                    // 「这一天有没有空教室」，翻一天比先挑周再挑星期少一步、也不用读 20 个圆点。
                    // 只有知道开学日时才显示真实日期；不知道就退化成「第 N 周 + 周几」。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DayStepButton(
                            icon = AppIcons.ChevronLeft,
                            description = "前一天",
                            enabled = !(week == 1 && day == 1),
                        ) { shiftDay(-1) }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                // 中间这块可点：滚轮快速跳到任意一周（步进只管前后一天）。
                                // 否则从第 16 周看第 20 周要点 28 下。
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    interactionSource = null,
                                    indication = pressHighlight(RowPressed),
                                ) {
                                    if (sheetHost != null) {
                                        sheetHost.show { close ->
                                            WheelPickerSheet(
                                                title = "选择周次",
                                                columns = listOf(
                                                    WheelSpec(
                                                        values = (1..totalWeeks).map { "第 $it 周" },
                                                        initialIndex = (week - 1)
                                                            .coerceIn(0, totalWeeks - 1),
                                                    ),
                                                ),
                                                note = "只换周次，${weekdayLabel(day)}不变。",
                                                onDismiss = close,
                                                onConfirm = { picked ->
                                                    week = (picked.firstOrNull() ?: week - 1) + 1
                                                    close()
                                                },
                                            )
                                        }
                                    }
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = targetDate?.let { "${it.monthValue}月${it.dayOfMonth}日" }
                                        ?: "第 $week 周",
                                    fontSize = AppType.RowTitle,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                )
                                // 双尖角：和「校区 / 楼栋」同一套「这里还能选」的提示。
                                Spacer(Modifier.width(AppSpacing.Xs))
                                Icon(
                                    imageVector = AppIcons.Selector,
                                    contentDescription = "选择周次",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Text(
                                text = if (targetDate != null) {
                                    "${weekdayLabel(day)} · 第 $week 周"
                                } else {
                                    weekdayLabel(day)
                                },
                                fontSize = AppType.Footnote,
                                color = TextSecondary,
                                maxLines = 1,
                            )
                        }
                        DayStepButton(
                            icon = AppIcons.ChevronRight,
                            description = "后一天",
                            enabled = !(week == totalWeeks && day == 7),
                        ) { shiftDay(1) }
                    }
                    SettingsDivider()
                    // 节次常驻铺开：它是最常改的条件，不再藏一层「节次：9-10 ⇕ / 收起」。
                    // 一行一个标签 + 两行等宽格子，展开条件卡就能直接点。
                    Column(
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 14.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "节次（可多选）",
                            fontSize = AppType.Footnote,
                            color = TextSecondary,
                        )
                        blocks.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { block ->
                                    SectionChip(
                                        label = blockLabel(block, lastPeriod),
                                        selected = block.first in pickedBlocks,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        pickedBlocks = if (block.first in pickedBlocks) {
                                            pickedBlocks - block.first
                                        } else {
                                            pickedBlocks + block.first
                                        }
                                    }
                                }
                                // 最后一行不满时用等宽空位补齐，三列才始终对得齐。
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    // 校区行始终在：它决定下面那份楼栋清单，藏起来会让「换校区」无处可点；
                    // 只有一个校区时点开也只有一项，但至少读得出「现在查的是哪边」。
                    run {
                        SettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterField("校区：", campusName, Modifier.weight(1f)) {
                                if (sheetHost != null) {
                                    sheetHost.show { close ->
                                        GlassSheet(
                                            title = "选择校区",
                                            onDismiss = close,
                                            confirmText = null,
                                            cancelText = "取消",
                                        ) {
                                            if (state.campuses.isEmpty()) {
                                                Box(Modifier.fillMaxWidth().height(80.dp)) {
                                                    CenteredHint(
                                                        if (state.optionsLoading) "正在读取校区…" else "没有读到校区",
                                                    )
                                                }
                                            } else {
                                                OptionList(
                                                    options = state.campuses.map { it.id to it.name },
                                                    selectedId = campusId,
                                                    onPick = {
                                                        campusId = it
                                                        // 换校区就清掉楼栋：楼栋清单要按新校区重新拉。
                                                        buildingId = null
                                                        close()
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterField(
                            "楼栋：",
                            buildingName ?: if (state.optionsLoading) "读取中…" else "未选择",
                            Modifier.weight(1f),
                        ) {
                            if (sheetHost != null) {
                                sheetHost.show { close ->
                                    GlassSheet(
                                        title = "选择楼栋",
                                        onDismiss = close,
                                        confirmText = null,
                                        cancelText = "取消",
                                    ) {
                                        when {
                                            state.optionsLoading ||
                                                (campusId != null && state.buildingsCampusId != campusId) ->
                                                Box(Modifier.fillMaxWidth().height(80.dp)) {
                                                    CenteredHint("正在读取楼栋…")
                                                }

                                            state.buildings.isEmpty() ->
                                                Box(Modifier.fillMaxWidth().height(80.dp)) {
                                                    CenteredHint("这个校区暂时没有可查询的楼栋")
                                                }

                                            else -> OptionList(
                                                options = state.buildings.map { it.id to it.name },
                                                selectedId = buildingId,
                                                onPick = {
                                                    buildingId = it
                                                    close()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }

            // 开学日没设置时周次是手填的：写在页面上，不假装知道现在是第几周。
            if (thisWeek == null) {
                PageNote("开学日未设置，周次请手动确认。")
            }

            when {
                state.error != null -> HintSlot { CenteredHint(state.error.orEmpty()) }
                // 校区/楼栋一条都没读回来：以前这里会一直停在「正在准备查询…」——
                // 那句话是假的，其实什么都没在跑（教务没登录、会话过期、网络不通都会走这里）。
                // 说清事实并给出下一步，用户才知道是去登录还是点刷新。
                campusId == null && !state.optionsLoading && state.campuses.isEmpty() ->
                    HintSlot { CenteredHint("没读到校区，点右上角刷新重试") }
                // 节次没选时查询会直接返回，先把这个前提说清楚。
                sections.isEmpty() -> HintSlot { CenteredHint("先选要用的节次") }
                campusId != null && state.buildingsCampusId != campusId ->
                    HintSlot { CenteredHint("正在读取楼栋…") }
                campusId != null && state.buildingsCampusId == campusId &&
                    state.buildings.isEmpty() && !state.optionsLoading ->
                    HintSlot { CenteredHint("这个校区暂时没有可查询的楼栋") }
                // 还没查过就不写「没有空教室」：那会在清单读到之前先闪一句假结论。
                // 这里把「读校区/楼栋」和「查空教室」分开说：一直停在同一句话上时，
                // 用户至少知道卡在哪一步，而不是盯着「正在准备查询…」猜。
                !state.queried || (state.loading && roomsInCampus.isEmpty()) -> HintSlot {
                    CenteredHint(
                        when {
                            state.optionsLoading -> "正在读取楼栋…"
                            state.loading -> "正在查询空教室…"
                            else -> "正在准备查询…"
                        },
                    )
                }
                roomsInCampus.isEmpty() -> HintSlot {
                    EmptyHint(icon = AppIcons.Building, text = "这个时段没有空教室")
                }
                else -> {
                    // 教务已按楼栋 + 教室号排好，这里只管分组：一组一张卡，标题写明几间。
                    // 组之间按房间数从多到少：楼下房间多，才是「能坐下的地方」，
                    // 像「工厂」这种只有一间虚拟教室的组自然沉到最后。
                    val grouped = remember(roomsInCampus) {
                        roomsInCampus.groupBy { it.building }
                            .entries
                            .sortedByDescending { it.value.size }
                    }
                    // 结果头：先回答「有几间、几栋、什么时候查的」，再往下读楼栋。
                    // 改条件时不再整屏清空结果（那会让人以为查询失败），
                    // 只在右侧把时间换成「查询中…」，新结果回来原地替换。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SettingsStyle.ScreenPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${roomsInCampus.size} 间空教室",
                            fontSize = AppType.RowTitle,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                        )
                        // 只有一栋时不再写「1 栋」：下面的分组标题已经写着「博文楼 · 54 间」，
                        // 再报一次栋数等于把同一个数字说两遍。
                        if (grouped.size > 1) {
                            Spacer(Modifier.width(AppSpacing.Sm))
                            Text(
                                text = "${grouped.size} 栋",
                                fontSize = AppType.BodySmall,
                                color = TextSecondary,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        val stamp = when {
                            state.loading -> "查询中…"
                            else -> state.queriedAt?.let { "${it.format(TimeFormatter)} 更新" }.orEmpty()
                        }
                        if (stamp.isNotEmpty()) {
                            Text(
                                text = stamp,
                                fontSize = AppType.BodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    grouped.forEach { (building, rooms) ->
                        SettingsCard(
                            // 只有一栋时标题不写数字：上面那行「41 间空教室」已经报了总数，
                            // 再写一次「博文楼 · 41 间」是同一个数字说两遍（用户指出的）。
                            // 多栋时每个标题的数字才有意义——它回答「这栋楼里有几间」。
                            title = if (grouped.size > 1) {
                                "$building · ${rooms.size} 间"
                            } else {
                                building.ifBlank { null }
                            },
                            dividerStart = SettingsStyle.DividerStartNoIcon,
                        ) {
                            rooms.forEachIndexed { index, room ->
                                if (index > 0) SettingsDivider()
                                EmptyRoomRow(room)
                            }
                        }
                    }
                }
            }

            if (roomsInCampus.size >= RESULT_LIMIT) {
                PageNote("结果已经到 ${RESULT_LIMIT} 间上限，先选一栋楼或收窄节次再看。")
            }
            if (roomsInCampus.isNotEmpty()) {
                PageNote("来自教务「空闲教室查询」，需要教务在线；只代表查询这一秒的状态。")
            }
        }
    }
}

/**
 * 日期步进按钮：左右各一枚，翻一天。
 *
 * 40dp 点击区（够拇指）、图标 18dp；翻到学期两端时置灰且不可点——
 * 置灰比"点了没反应"诚实。不用胶囊或玻璃：它就在白卡里，页面正文层的动作走扁平样式。
 */
@Composable
private fun DayStepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) TextPrimary else Outline,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 一间教室：教室号 + 楼层类别 + 座位数。不可点——点进去也没有更多内容。 */
@Composable
private fun EmptyRoomRow(room: EmptyRoom) {
    SettingsRow(
        title = room.displayName,
        subtitle = room.detail.ifEmpty { null },
        value = room.seatsText,
        valueColor = TextSecondary,
        showChevron = false,
    )
}

/**
 * 条件行里的一个选择器：灰标签 + 深色的值 + 一枚双尖角。
 *
 * 和成绩 / 考试页「学年：」那一行同一套读法（见 `TermPickerRow` 的 `PickerLabel`），
 * 只是这里装在设置卡里、左右内边距按卡片的 16dp。
 */
@Composable
private fun FilterField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = TextSecondary,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
            maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = AppIcons.Selector,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(14.dp),
        )
    }
}

/** 一节次格子：选中填浅色底 + 主色字，未选只留一条发丝描边。 */
@Composable
private fun SectionChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) InteractionPale else Color.Transparent)
            .then(
                if (selected) Modifier else Modifier.border(0.5.dp, Divider, RoundedCornerShape(9.dp)),
            )
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Accent else TextPrimary,
        )
    }
}

/** 校区 / 楼栋列表：玻璃面板里的一列单选，带勾。 */
@Composable
private fun OptionList(
    options: List<Pair<String?, String>>,
    selectedId: String?,
    onPick: (String?) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        options.forEach { (id, name) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                    ) { onPick(id) }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (id == selectedId) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (id != options.last().first) {
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(Divider))
            }
        }
    }
}

/** 与接口里 `queryModel.showCount` 同一个数：到顶就说明列表被截断了，得提醒一句。 */
private const val RESULT_LIMIT = 200

// ---------------------------------------------------------------- 文案与小工具

private fun weekdayLabel(day: Int): String =
    listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日").getOrNull(day - 1) ?: "周一"

/** 「1-2、3-4」；一节没选时写「未选」。 */
/**
 * 勾选的大节 → 连续的节次区间（含端点）。
 *
 * `{1, 3}`（1-2 节 + 3-4 节）→ `1..4`；`{1, 9}` → `1..2`、`9..10`。
 * 合并的只是读法：教务按位或查「这几节全空」，连着与不连着本来就等价，
 * 但摘要写成「1-4 节」比「1-2、3-4」少一个顿号，也少一次心算。
 */
private fun mergeSelectedBlocks(picked: Set<Int>, lastPeriod: Int): List<IntRange> {
    if (picked.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var from = -1
    var to = -1
    picked.sorted().forEach { start ->
        val end = (start + 1).coerceAtMost(lastPeriod)
        // 上一段正好接在这段前面（大节间隔 2）就连上。
        if (from >= 0 && start == to + 1) {
            to = end
        } else {
            if (from >= 0) ranges += from..to
            from = start
            to = end
        }
    }
    if (from >= 0) ranges += from..to
    return ranges
}

/** 节次的读法：`1..4` → 「1-4 节」，多段用「、」隔着（`1-4、9-10 节`）。 */
private fun sectionSummaryLabel(ranges: List<IntRange>): String {
    if (ranges.isEmpty()) return "未选"
    val body = ranges.joinToString("、") { range ->
        if (range.first == range.last) "${range.first}" else "${range.first}-${range.last}"
    }
    return "$body 节"
}

private fun blockLabel(block: IntRange, lastPeriod: Int): String {
    val end = block.last.coerceAtMost(lastPeriod)
    return if (end > block.first) "${block.first}-$end" else block.first.toString()
}

/**
 * 进来默认查哪一段：正在上的大节 → 还没开始的第一大节 → 明天第一大节。
 *
 * 不再「今天上完了就查最后一节」：那一节已经过去，查出来的空教室没有意义。
 * 日期一起返回，调用方才能用同一天去算教学周，跨周时不会拿今天的周次配明天的星期。
 */
private fun defaultTarget(
    today: LocalDate,
    now: LocalTime,
    blocks: List<IntRange>,
    starts: List<LocalTime>,
    ends: List<LocalTime>,
): Pair<LocalDate, IntRange> {
    if (starts.isEmpty()) return today to blocks.first()
    val current = blocks.firstOrNull { block ->
        val start = starts.getOrNull(block.first - 1) ?: return@firstOrNull false
        val end = ends.getOrNull(block.last - 1) ?: return@firstOrNull false
        !now.isBefore(start) && now.isBefore(end)
    }
    if (current != null) return today to current
    val next = blocks.firstOrNull { block ->
        starts.getOrNull(block.first - 1)?.isAfter(now) == true
    }
    return if (next != null) today to next else today.plusDays(1) to blocks.first()
}

/** 结果头的「21:47 更新」。 */
private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
