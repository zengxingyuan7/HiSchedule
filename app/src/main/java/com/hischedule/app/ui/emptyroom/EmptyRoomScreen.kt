package com.hischedule.app.ui.emptyroom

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.EmptyRoom
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.WeekPickerGrid
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.PageNote
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.LocalTime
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

    var week by remember(semester?.id) { mutableIntStateOf(thisWeek ?: 1) }
    var day by remember(semester?.id) { mutableIntStateOf(today.dayOfWeek.value) }
    // 默认选「下一大节」：进来就能看到现在去哪儿自习，而不是先让用户挑条件。
    var pickedBlocks by remember(semester?.id) {
        mutableStateOf(setOf(nextBlock(blocks, settings.periodTimes.map { it.start })?.first ?: blocks.first().first))
    }
    var campusId by remember { mutableStateOf<String?>(null) }
    var buildingId by remember { mutableStateOf<String?>(null) }
    var sectionExpanded by remember { mutableStateOf(false) }
    var dayMenuExpanded by remember { mutableStateOf(false) }
    // 刷新按钮：条件没变也要重查一次，靠这个记数把 LaunchedEffect 再点一次火。
    var reloadToken by remember { mutableIntStateOf(0) }

    val sections = remember(pickedBlocks) {
        pickedBlocks.sorted().flatMap { start -> (start until start + 2).filter { it <= lastPeriod } }
    }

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
    LaunchedEffect(state.buildings, campusId) {
        if (buildingId == null || state.buildings.none { it.id == buildingId }) {
            buildingId = state.buildings.firstOrNull()?.id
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

    val buildingName = state.buildings.firstOrNull { it.id == buildingId }?.name ?: "全部楼栋"
    val campusName = state.campuses.firstOrNull { it.id == campusId }?.name ?: "全部校区"
    // 校区在本地筛：教务那个 `xqh_id` 过滤完，楼栋清单并不会跟着换，
    // 于是「海滨 + 湖光的楼」这种组合能查出一份看着像空、其实不属于这个校区的列表。
    val roomsInCampus = remember(state.rooms, campusName) {
        if (campusName == "全部校区") {
            state.rooms
        } else {
            state.rooms.filter { it.campus.isBlank() || it.campus == campusName }
        }
    }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "空教室查询",
                onBack = onBack,
                actionIcon = AppIcons.Refresh,
                actionIconDescription = "重新查询",
                actionIconRotating = state.loading,
                onActionIcon = { reloadToken++ },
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
            // 条件卡：三行，行内不做图标——这一页的条件都是「取值」，不给每行配一个符号。
            SettingsCard(dividerStart = SettingsStyle.DividerStartNoIcon) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterField("周次：", "第 $week 周", Modifier.weight(1f)) {
                        if (sheetHost != null) {
                            sheetHost.show { close ->
                                GlassSheet(
                                    title = "选择周次",
                                    onDismiss = close,
                                    confirmText = null,
                                    cancelText = "取消",
                                ) {
                                    WeekPickerGrid(
                                        totalWeeks = semester?.totalWeeks ?: 20,
                                        isSelected = { it == week },
                                        onPick = {
                                            week = it
                                            close()
                                        },
                                        currentWeek = thisWeek,
                                    )
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        FilterField("星期：", weekdayLabel(day), Modifier.fillMaxWidth()) {
                            dayMenuExpanded = true
                        }
                        if (dayMenuExpanded) {
                            AnimatedPopupMenu(
                                items = (1..7).map { value ->
                                    PopupMenuItem(
                                        label = weekdayLabel(value),
                                        checked = value == day,
                                        showCheck = true,
                                    ) {
                                        day = value
                                        dayMenuExpanded = false
                                    }
                                },
                                onDismiss = { dayMenuExpanded = false },
                                width = 124.dp,
                                offsetY = 30.dp,
                            )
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
                    FilterField("节次：", blockSummary(pickedBlocks), Modifier.weight(1f)) {
                        sectionExpanded = !sectionExpanded
                    }
                    // 右侧不再挂第二颗可点文字：点左边那一组就展开，少一个要理解的目标。
                    Text(
                        text = if (sectionExpanded) "收起" else "可多选",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                    )
                }
                if (sectionExpanded) {
                    // 展开后原地长出格子，不另起弹层：选节次是这一页最常改的条件，
                    // 弹层会把结果列表盖住，改一次要开一次关一次。
                    Column(
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = 14.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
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
                                        OptionList(
                                            options = state.campuses.map { it.id to it.name },
                                            selectedId = campusId,
                                            onPick = {
                                                campusId = it
                                                // 换校区就清掉楼栋：别的校区的楼名在这边不存在。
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
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterField("楼栋：", buildingName, Modifier.weight(1f)) {
                        if (sheetHost != null) {
                            sheetHost.show { close ->
                                GlassSheet(
                                    title = "选择楼栋",
                                    onDismiss = close,
                                    confirmText = null,
                                    cancelText = "取消",
                                ) {
                                    OptionList(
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

            when {
                state.error != null -> HintSlot { CenteredHint(state.error.orEmpty()) }
                // 还没查过就不写「没有空教室」：那会在清单读到之前先闪一句假结论。
                !state.queried -> HintSlot {
                    CenteredHint(if (state.loading) "正在查询空教室…" else "正在读取楼栋…")
                }
                state.loading && state.rooms.isEmpty() ->
                    HintSlot { CenteredHint("正在查询空教室…") }
                sections.isEmpty() -> HintSlot { CenteredHint("先选要用的节次") }
                roomsInCampus.isEmpty() && state.rooms.isNotEmpty() ->
                    HintSlot { CenteredHint("「$buildingName」不在$campusName，换一栋楼看看") }
                roomsInCampus.isEmpty() ->
                    HintSlot { CenteredHint("这个时段没有符合条件的空教室") }
                else -> {
                    // 教务已按楼栋 + 教室号排好，这里只管分组：一组一张卡，标题写明几间。
                    // 组之间按房间数从多到少：楼下房间多，才是「能坐下的地方」，
                    // 像「工厂」这种只有一间虚拟教室的组自然沉到最后。
                    roomsInCampus.groupBy { it.building }
                        .entries
                        .sortedByDescending { it.value.size }
                        .forEach { (building, rooms) ->
                        SettingsCard(
                            title = "$building · ${rooms.size} 间",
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
            if (state.rooms.isNotEmpty()) {
                PageNote("来自教务「空闲教室查询」，需要教务在线；只代表查询这一秒的状态。")
            }
        }
    }
}

/** 一间教室：教室号 + 楼层类别 + 座位数。不可点——点进去也没有更多内容。 */
@Composable
private fun EmptyRoomRow(room: EmptyRoom) {
    SettingsRow(
        title = room.displayName,
        subtitle = room.detail.ifEmpty { null },
        value = room.seatsText,
        valueColor = TextPrimary,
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
private fun blockSummary(picked: Set<Int>): String {
    if (picked.isEmpty()) return "未选"
    return picked.sorted()
        .map { start -> "$start-${start + 1}" }
        .joinToString("、")
}

private fun blockLabel(block: IntRange, lastPeriod: Int): String {
    val end = block.last.coerceAtMost(lastPeriod)
    return if (end > block.first) "${block.first}-$end" else block.first.toString()
}

/**
 * 默认选哪一节：取「还没开始的第一大节」——进页面时最有用的就是接下来去哪儿。
 * 今天已经上完了就退回最后一个大节，至少给出一份而不是空结果。
 */
private fun nextBlock(blocks: List<IntRange>, starts: List<LocalTime>): IntRange? {
    if (blocks.isEmpty()) return null
    val now = LocalTime.now()
    return blocks.firstOrNull { block ->
        starts.getOrNull(block.first - 1)?.isAfter(now) == true
    } ?: blocks.last()
}
