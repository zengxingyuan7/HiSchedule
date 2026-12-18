package com.hischedule.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.EmptyRoomOption
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.Outline
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import kotlin.math.roundToInt
import com.hischedule.app.ui.theme.OnAccent
import com.hischedule.app.ui.theme.Accent

/**
 * 空教室查询条件：周历、节次、地点三段始终可见的查询栏。
 *
 * 什么时候用：只用于空教室查询页。它不是通用筛选器模板，日期、学周和「一大节两节课」
 * 的语义都和这一页绑定。
 * 什么时候别用：成绩 / 考试这类层级选择用 `TermRailPicker`；普通表单选择用
 * `SettingsRow` / `WheelPickerSheet`。
 *
 * 设计上把三个问题按人的查询顺序排成三条轨道：
 * 「哪一天」→「哪几节」→「哪里」。不再有展开 / 收起，改条件不需要先把结果推下去。
 *
 * @param weekDates 当前教学周周一到周日的真实日期；开学日未设置时传七个 null。
 * @param selectedBlocks 已选大节的起始节次（1、3、5…）。
 */
@Composable
fun EmptyRoomFilterBar(
    week: Int,
    totalWeeks: Int,
    dayOfWeek: Int,
    weekDates: List<LocalDate?>,
    blocks: List<IntRange>,
    lastPeriod: Int,
    selectedBlocks: Set<Int>,
    campusName: String,
    buildingName: String?,
    canGoPreviousWeek: Boolean,
    canGoNextWeek: Boolean,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onPickWeek: () -> Unit,
    onPickDay: (Int) -> Unit,
    onToggleBlock: (Int) -> Unit,
    onPickLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsCard(
        modifier = modifier,
        dividerStart = SettingsStyle.DividerStartNoIcon,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.Lg, vertical = AppSpacing.Md),
        ) {
            // 「哪一天」两行贴紧算一组；「哪几节 / 哪里」之间留大一点，靠留白分组。
            Column(verticalArrangement = Arrangement.spacedBy(WeekDayGap)) {
                WeekNavigator(
                    week = week,
                    canGoPreviousWeek = canGoPreviousWeek,
                    canGoNextWeek = canGoNextWeek,
                    onPreviousWeek = onPreviousWeek,
                    onNextWeek = onNextWeek,
                    onPickWeek = onPickWeek,
                )
                WeekDayRail(
                    dayOfWeek = dayOfWeek,
                    weekDates = weekDates,
                    onPickDay = onPickDay,
                )
            }
            Spacer(Modifier.height(AppSpacing.Md))
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm)) {
                SectionRail(
                    blocks = blocks,
                    lastPeriod = lastPeriod,
                    selectedBlocks = selectedBlocks,
                    onToggleBlock = onToggleBlock,
                )
                LocationWell(
                    campusName = campusName,
                    buildingName = buildingName,
                    onClick = onPickLocation,
                )
            }
        }
    }
}

/**
 * 楼栋单选列表：一列可滚（湖光 32 栋），选中行加浅底与对勾。
 *
 * 换校区后列表回到顶部：不然从湖光滚到下面再切海滨，会停在半空。
 */
@Composable
private fun BuildingList(
    buildings: List<EmptyRoomOption>,
    selectedBuildingId: String?,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(buildings) { scrollState.scrollTo(0) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState),
    ) {
        buildings.forEach { building ->
            val selected = building.id == selectedBuildingId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.Xs)
                    .height(BuildingRowHeight)
                    .clip(RoundedCornerShape(AppRadius.Chip))
                    .clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                    ) { onPick(building.id) }
                    .padding(horizontal = AppSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = building.name,
                    fontSize = AppType.Body,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = if (selected) TextPrimary else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = null,
                        tint = InteractionInk,
                        modifier = Modifier.size(CheckIconSize),
                    )
                }
            }
        }
    }
}

/**
 * 空教室的校区 + 楼栋选择面板：上半选校区，下半是该校区的楼栋列表。
 *
 * 切换校区不关面板：楼栋清单会换成新校区的那份（读回来前显示读取中），选好楼栋
 * 才关闭并开始查询——和真实网页上两个选择器的联动一致。
 */
@Composable
fun EmptyRoomLocationSheet(
    campuses: List<EmptyRoomOption>,
    selectedCampusId: String?,
    buildings: List<EmptyRoomOption>,
    selectedBuildingId: String?,
    optionsLoading: Boolean,
    buildingsLoading: Boolean,
    onCampusPick: (String) -> Unit,
    onBuildingPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(
        title = "选择校区与楼栋",
        note = "换校区会刷新楼栋；选中楼栋后开始查询。",
        onDismiss = onDismiss,
        confirmText = null,
        cancelText = "取消",
    ) {
        // 整块内容固定高度：校区之间楼栋数差很多（湖光 32 栋 / 霞山 5 栋），
        // 高度跟着内容走会让面板每次切校区、每次读到新列表都变高变矮，底下按钮跟着跳。
        // 固定成「校区轨 + 间距 + 楼栋列表上限」，空闲区域居中放提示。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(LocationSheetBodyHeight),
        ) {
            when {
                campuses.isEmpty() && optionsLoading ->
                    LocationHint(text = "正在读取校区…", modifier = Modifier.weight(1f))

                campuses.isEmpty() ->
                    LocationHint(text = "没读到校区，取消后点右上角刷新重试", modifier = Modifier.weight(1f))

                else -> {
                    CampusRail(
                        campuses = campuses,
                        selectedCampusId = selectedCampusId,
                        onPick = onCampusPick,
                    )
                    // 校区与楼栋之间不画分割线：两段靠留白分开，不额外加一条横线。
                    Spacer(Modifier.height(AppSpacing.Xs))
                    when {
                        buildingsLoading || selectedCampusId == null ->
                            LocationHint(text = "正在读取楼栋…", modifier = Modifier.weight(1f))

                        buildings.isEmpty() ->
                            LocationHint(
                                text = "没读到这个校区的楼栋，取消后点右上角刷新重试",
                                modifier = Modifier.weight(1f),
                            )

                        else -> BuildingList(
                            buildings = buildings,
                            selectedBuildingId = selectedBuildingId,
                            onPick = onBuildingPick,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekNavigator(
    week: Int,
    canGoPreviousWeek: Boolean,
    canGoNextWeek: Boolean,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onPickWeek: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(WeekNavigatorHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左右各占一半：中间「第 N 周」始终落在正中。
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            WeekStepButton(
                icon = AppIcons.ChevronLeft,
                description = "上一周",
                enabled = canGoPreviousWeek,
                onClick = onPreviousWeek,
            )
        }
        Row(
            modifier = Modifier
                .heightIn(min = WeekButtonHeight)
                .clip(RoundedCornerShape(AppRadius.Chip))
                .clickable(
                    interactionSource = null,
                    indication = pressHighlight(RowPressed),
                    onClick = onPickWeek,
                )
                .padding(horizontal = AppSpacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "第 $week 周",
                fontSize = AppType.RowTitle,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                maxLines = 1,
            )
            Spacer(Modifier.width(AppSpacing.Xs))
            Icon(
                imageVector = AppIcons.Selector,
                contentDescription = "选择周次",
                tint = TextSecondary,
                modifier = Modifier.size(SelectorIconSize),
            )
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            WeekStepButton(
                icon = AppIcons.ChevronRight,
                description = "下一周",
                enabled = canGoNextWeek,
                onClick = onNextWeek,
            )
        }
    }
}

@Composable
private fun WeekStepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(WeekStepButtonSize)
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
            modifier = Modifier.size(WeekStepIconSize),
        )
    }
}

@Composable
private fun WeekDayRail(
    dayOfWeek: Int,
    weekDates: List<LocalDate?>,
    onPickDay: (Int) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(WeekDayRailHeight),
    ) {
        val density = LocalDensity.current
        val segPx = with(density) { (maxWidth / DaysPerWeek.toFloat()).toPx() }
        val barPx = with(density) { DayUnderlineWidth.toPx() }
        val barX = remember { Animatable(0f) }
        var positioned by remember { mutableStateOf(false) }
        val activeIndex = (dayOfWeek - 1).coerceIn(0, DaysPerWeek - 1)

        LaunchedEffect(activeIndex, segPx, barPx) {
            val target = segPx * activeIndex + (segPx - barPx) / 2f
            if (positioned) {
                barX.animateTo(
                    targetValue = target,
                    animationSpec = tween(AppMotion.Expand, easing = FastOutSlowInEasing),
                )
            } else {
                barX.snapTo(target)
                positioned = true
            }
        }

        // 底部留出下划线那一格再居中，字的底边和下划线之间才有呼吸；否则字贴着线。
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = DayUnderlineGap),
        ) {
            repeat(DaysPerWeek) { index ->
                val date = weekDates.getOrNull(index)
                val selected = index == activeIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(AppSpacing.Sm))
                        .clickable(
                            interactionSource = null,
                            indication = pressHighlight(RowPressed),
                        ) { onPickDay(index + 1) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = weekdayShortLabel(index + 1),
                            fontSize = AppType.Micro,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            color = if (selected) TextPrimary else TextSecondary,
                            maxLines = 1,
                        )
                        if (date != null) {
                            Text(
                                text = date.dayOfMonth.toString(),
                                fontSize = AppType.RowTitle,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) TextPrimary else TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset { IntOffset(barX.value.roundToInt(), 0) }
                .size(DayUnderlineWidth, DayUnderlineHeight)
                .background(TextPrimary, AppRadius.Capsule),
        )
    }
}

@Composable
private fun SectionRail(
    blocks: List<IntRange>,
    lastPeriod: Int,
    selectedBlocks: Set<Int>,
    onToggleBlock: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SectionRailHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterLabel("节次")
        Spacer(Modifier.width(AppSpacing.Sm))
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            blocks.forEach { block ->
                val selected = block.first in selectedBlocks
                val fill by animateColorAsState(
                    targetValue = if (selected) Accent else Color.Transparent,
                    animationSpec = tween(AppMotion.Fade),
                    label = "sectionFill",
                )
                val ink by animateColorAsState(
                    targetValue = if (selected) OnAccent else TextSecondary,
                    animationSpec = tween(AppMotion.Fade),
                    label = "sectionInk",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(AppRadius.Chip))
                        .background(fill)
                        .clickable(
                            interactionSource = null,
                            indication = pressHighlight(RowPressed),
                        ) { onToggleBlock(block.first) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = blockLabel(block, lastPeriod),
                        fontSize = AppType.BodySmall,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        color = ink,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun LocationWell(
    campusName: String,
    buildingName: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(LocationWellHeight)
            .clip(RoundedCornerShape(AppRadius.Chip))
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterLabel("地点")
        Spacer(Modifier.width(AppSpacing.Sm))
        Text(
            text = "$campusName · ${buildingName ?: "请选择楼栋"}",
            fontSize = AppType.Body,
            fontWeight = FontWeight.Medium,
            color = if (buildingName != null) TextPrimary else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = AppIcons.Selector,
            contentDescription = "选择校区与楼栋",
            tint = TextSecondary,
            modifier = Modifier.size(SelectorIconSize),
        )
    }
}

@Composable
private fun CampusRail(
    campuses: List<EmptyRoomOption>,
    selectedCampusId: String?,
    onPick: (String) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val viewportPx = with(density) { maxWidth.toPx() }
        val segmentWidth = maxOf(
            maxWidth / campuses.size.toFloat(),
            CampusTabMinWidth,
        )
        val contentWidth = segmentWidth * campuses.size.toFloat()
        val scrollState = rememberScrollState()
        val activeIndex = campuses.indexOfFirst { it.id == selectedCampusId }
        val barX by animateDpAsState(
            targetValue = if (activeIndex >= 0) {
                segmentWidth * activeIndex.toFloat() +
                    (segmentWidth - CampusUnderlineWidth) / 2f
            } else {
                (segmentWidth - CampusUnderlineWidth) / 2f
            },
            animationSpec = tween(AppMotion.Expand, easing = FastOutSlowInEasing),
            label = "campusUnderline",
        )

        LaunchedEffect(activeIndex, segmentWidth, scrollState.maxValue) {
            if (activeIndex < 0) return@LaunchedEffect
            val center = segmentWidth * (activeIndex + 0.5f)
            val target = (with(density) { center.toPx() } - viewportPx / 2f)
                .coerceIn(0f, scrollState.maxValue.toFloat())
            scrollState.animateScrollTo(target.roundToInt())
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState),
        ) {
            Box(
                modifier = Modifier
                    .width(contentWidth)
                    .height(CampusRailHeight),
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    campuses.forEach { campus ->
                        val selected = campus.id == selectedCampusId
                        Box(
                            modifier = Modifier
                                .width(segmentWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(AppRadius.Chip))
                                .clickable(
                                    interactionSource = null,
                                    indication = pressHighlight(RowPressed),
                                ) { onPick(campus.id) }
                                .padding(horizontal = AppSpacing.Xs),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = campus.name,
                                fontSize = AppType.BodySmall,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                color = if (selected) TextPrimary else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (activeIndex >= 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = barX)
                            .size(CampusUnderlineWidth, CampusUnderlineHeight)
                            .background(TextPrimary, AppRadius.Capsule),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.width(FilterLabelWidth),
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.Medium,
        color = TextSecondary,
        maxLines = 1,
    )
}

@Composable
private fun LocationHint(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
    ) {
        CenteredHint(text)
    }
}

private fun weekdayShortLabel(day: Int): String =
    listOf("一", "二", "三", "四", "五", "六", "日")
        .getOrNull(day - 1)
        ?: "一"

private fun blockLabel(block: IntRange, lastPeriod: Int): String {
    val end = block.last.coerceAtMost(lastPeriod)
    return if (end > block.first) "${block.first}-$end" else block.first.toString()
}

private const val DaysPerWeek = 7

private val WeekDayGap = 6.dp
private val WeekNavigatorHeight = 36.dp
private val WeekButtonHeight = 36.dp
private val WeekStepButtonSize = 32.dp
private val WeekStepIconSize = 17.dp
private val SelectorIconSize = 13.dp

private val WeekDayRailHeight = 48.dp
private val DayUnderlineWidth = 18.dp
private val DayUnderlineHeight = 2.dp

/** 星期条底部为下划线让出的高度：字不与线相贴。 */
private val DayUnderlineGap = 4.dp

private val FilterLabelWidth = 28.dp
private val SectionRailHeight = 36.dp

private val LocationWellHeight = 40.dp

private val CampusRailHeight = 44.dp
private val CampusTabMinWidth = 72.dp
private val CampusUnderlineWidth = 22.dp
private val CampusUnderlineHeight = 2.dp

private val BuildingListMaxHeight = 320.dp
private val BuildingRowHeight = 44.dp
private val CheckIconSize = 16.dp

/** 地点面板内容区的固定高度：校区轨 + 间距 + 楼栋列表上限，切换校区时面板不忽高忽低。 */
private val LocationSheetBodyHeight = CampusRailHeight + AppSpacing.Xs + BuildingListMaxHeight
