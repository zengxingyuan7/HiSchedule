package com.hischedule.app.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.EmptyRoomOption
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlin.math.roundToInt
import java.time.LocalDate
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
 * 设计上把三个问题按人的查询顺序排成三组：
 * 「哪一天」→「哪几节」→「哪里」。不再有展开 / 收起，改条件不需要先把结果推下去。
 *
 * 周次与星期只保留最直接的操作：「第 N 周」点开滚轮选周，星期七个字直接点选；
 * 不再放左右翻周箭头、日期数字和下划线，避免多套交互与多余信息堆在一起。
 *
 * @param selectedBlocks 已选大节的起始节次（1、3、5…）。
 */
@Composable
fun EmptyRoomFilterBar(
    week: Int,
    dayOfWeek: Int,
    date: LocalDate?,
    blocks: List<IntRange>,
    lastPeriod: Int,
    selectedBlocks: Set<Int>,
    campusName: String,
    buildingName: String?,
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
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Md)) {
                WeekRow(
                    week = week,
                    date = date,
                    onPickWeek = onPickWeek,
                )
                DayRow(
                    dayOfWeek = dayOfWeek,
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
                    .noRippleClick { onPick(building.id) }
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
                        tint = Accent,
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
private fun WeekRow(
    week: Int,
    date: LocalDate?,
    onPickWeek: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(PickerRowHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterLabel("周次")
        Spacer(Modifier.width(AppSpacing.Sm))
        Row(
            modifier = Modifier
                .height(PickerRowHeight)
                .clip(RoundedCornerShape(AppRadius.Chip))
                .clickable(
                    interactionSource = null,
                    indication = pressHighlight(RowPressed),
                    onClick = onPickWeek,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "第 $week 周",
                style = AppTabular,
                fontSize = AppType.Body,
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
        // 周次 + 星期换算出的具体日期：同一行靠右，选周 / 换星期时跟着变；
        // 开学日未知时不瞎编日期，整段留空（卡片下方已有「周次请手动确认」）。
        if (date != null) {
            Spacer(Modifier.weight(1f))
            Text(
                text = "${date.year}年${date.monthValue}月${date.dayOfMonth}日",
                style = AppTabular,
                fontSize = AppType.Footnote,
                color = TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DayRow(
    dayOfWeek: Int,
    onPickDay: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(PickerRowHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterLabel("星期")
        Spacer(Modifier.width(AppSpacing.Sm))
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Xs),
        ) {
            (1..DaysPerWeek).forEach { day ->
                val selected = day == dayOfWeek
                val fill by animateColorAsState(
                    targetValue = if (selected) Accent else Color.Transparent,
                    animationSpec = tween(AppMotion.Fade),
                    label = "dayFill",
                )
                val ink by animateColorAsState(
                    targetValue = if (selected) OnAccent else TextSecondary,
                    animationSpec = tween(AppMotion.Fade),
                    label = "dayInk",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(AppRadius.Chip))
                        .background(fill)
                        .noRippleClick { onPickDay(day) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = weekdayShortLabel(day),
                        fontSize = AppType.Body,
                        fontWeight = FontWeight.Medium,
                        color = ink,
                        maxLines = 1,
                    )
                }
            }
        }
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
        // 连续段合并：相邻选中的节次无缝连成一个胶囊，只在整段两端留圆角，
        // 中间不再出现两个圆角互相顶住的怪形状；单段选中就是一颗完整圆角胶囊。
        // 不铺轨道底色（未选中透明），按压也不叠矩形高亮（会闪），只靠选中色平滑淡入反馈。
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(AppRadius.Chip)),
        ) {
            blocks.forEachIndexed { index, block ->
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
                // 取消选中后、颜色淡出期间仍按圆角胶囊保持外轮廓，不先收成直角：
                // 只要还看得见（选中或还在淡出）且旁边没有紧接着的选中段，两端就保持圆角。
                // 只有完全透明后才结束圆角；与仍选中段相邻的接缝保持直角以无缝合并。
                val visible = selected || fill.alpha > 0f
                val leftJoined = index > 0 && blocks[index - 1].first in selectedBlocks
                val rightJoined = index < blocks.lastIndex && blocks[index + 1].first in selectedBlocks
                val roundStart = visible && !leftJoined
                val roundEnd = visible && !rightJoined
                val corner = AppRadius.Chip
                val cornerSpec = tween<Dp>(AppMotion.Fade)
                val topStart by animateDpAsState(
                    targetValue = if (roundStart) corner else 0.dp,
                    animationSpec = cornerSpec,
                    label = "sectionTopStart",
                )
                val bottomStart by animateDpAsState(
                    targetValue = if (roundStart) corner else 0.dp,
                    animationSpec = cornerSpec,
                    label = "sectionBottomStart",
                )
                val topEnd by animateDpAsState(
                    targetValue = if (roundEnd) corner else 0.dp,
                    animationSpec = cornerSpec,
                    label = "sectionTopEnd",
                )
                val bottomEnd by animateDpAsState(
                    targetValue = if (roundEnd) corner else 0.dp,
                    animationSpec = cornerSpec,
                    label = "sectionBottomEnd",
                )
                val shape = RoundedCornerShape(
                    topStart = topStart,
                    bottomStart = bottomStart,
                    topEnd = topEnd,
                    bottomEnd = bottomEnd,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .background(fill)
                        .noRippleClick { onToggleBlock(block.first) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = blockLabel(block, lastPeriod),
                        fontSize = AppType.BodySmall,
                        fontWeight = FontWeight.Medium,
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
                                .noRippleClick { onPick(campus.id) }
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

private val PickerRowHeight = 32.dp
private val SelectorIconSize = 13.dp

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
