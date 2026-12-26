package com.hischedule.app.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.TabularDigits
import com.hischedule.app.ui.components.AnimatedListRow
import com.hischedule.app.ui.components.DurationSheet
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.WheelColon
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelDash
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.components.rememberWheelRangeState
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private val CLASS_MINUTES = listOf(30, 40, 45, 50, 55, 60)
private val BREAK_MINUTES = listOf(0, 5, 10, 15, 20)

/** 节数数字滚动的时长与曲线：比整行展开（220ms）略快，数字先到位、行再长完。 */
private val COUNT_SPEC = tween<IntOffset>(180, easing = FastOutSlowInEasing)
private val COUNT_FADE_SPEC = tween<Float>(180, easing = FastOutSlowInEasing)

private data class PeriodGroup(
    val label: String,
    val index: Int,
    val icon: ImageVector,
)

/** 上午=日出、下午=当顶的太阳、晚上=月亮，比「早/午/晚」两个字更好认。 */
private val PERIOD_GROUPS = listOf(
    PeriodGroup("上午课程节数", 0, AppIcons.Sunrise),
    PeriodGroup("下午课程节数", 1, AppIcons.Sun),
    PeriodGroup("晚上课程节数", 2, AppIcons.Moon),
)

/**
 * 上课时间：全 App 只有一套作息，这里就是它的全部内容。
 *
 * 以前是个「列表页 + 编辑页」的两级结构（多套时间表、起名、切换使用、删除），
 * 现在只有一套，列表页没有存在的意义，直接进这里改：
 * 上课时长、课间时长、上午/下午/晚上各几节，每节的起止时间。
 * 没有名字——一套作息不需要名字来区分。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableSettingsScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
) {
    val timetable by vm.timetable.collectAsState()

    var classMinutes by remember { mutableStateOf(45) }
    var breakMinutes by remember { mutableStateOf(5) }
    var periods by remember { mutableStateOf<List<PeriodTime>>(DEFAULT_PERIOD_TIMES) }
    var groupSizes by remember { mutableStateOf(listOf(4, 4, 2)) }
    // 所有选择面板都由 AppRoot 那张玻璃面板宿主来画：面板必须落在页面录制层外面，
    // 否则玻璃采样会读到自己（见 GlassSheet.kt）。这里只负责按需 show 一个内容进去。
    val glassSheet = LocalGlassSheetHost.current
    // 键盘和底部滚轮面板会互相抢 ime 空间：面板出现前先把输入焦点摘掉，键盘随之下收。
    val focusManager = LocalFocusManager.current

    // 旧库还没收敛成一行时先补上，再把当前值读进来。
    LaunchedEffect(Unit) { vm.ensureTimetable() }
    LaunchedEffect(timetable?.id) {
        val t = timetable ?: return@LaunchedEffect
        classMinutes = t.classMinutes
        breakMinutes = t.breakMinutes
        groupSizes = t.groupSizes
        periods = t.periodTimes
    }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "上课时间",
                onBack = onBack,
                // 不再是黑胶囊：与学期管理页「管理 / 完成」、开学日期页「保存」同一颗白胶囊，
                // 顶栏上只留「一块白色圆润方」，标题才是这行的主角。
                actionText = "保存",
                onAction = {
                    vm.saveTimetable(
                        classMinutes = classMinutes,
                        breakMinutes = breakMinutes,
                        groupSizes = groupSizes,
                        periodTimes = periods,
                    )
                    onBack()
                },
            )
        },
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp,
        ),
        spacing = 12.dp,
    ) {
        EditorCard {
            EditorValueRow("每节课时长", "$classMinutes 分钟") {
                focusManager.clearFocus()
                glassSheet?.show { close ->
                    DurationSheet(
                        title = "每节课时长",
                        options = CLASS_MINUTES,
                        initialMinutes = classMinutes,
                        onClose = close,
                        onConfirm = {
                            classMinutes = it
                            close()
                        },
                    )
                }
            }
            RowDivider()
            EditorValueRow("课间休息时长", "$breakMinutes 分钟") {
                focusManager.clearFocus()
                glassSheet?.show { close ->
                    DurationSheet(
                        title = "课间休息时长",
                        options = BREAK_MINUTES,
                        initialMinutes = breakMinutes,
                        onClose = close,
                        onConfirm = {
                            breakMinutes = it
                            close()
                        },
                    )
                }
            }
        }

        PERIOD_GROUPS.forEach { group ->
            // 这一组「刚加进来」的节次编号：只有它们播展开动画，页面初次进来时已有的行不动。
            var entering by remember { mutableStateOf(emptySet<Int>()) }
            // 这一组正在塌陷退场的「影子行」：数据已经删掉，但仍占着一行高度把收起动画播完。
            var leaving by remember { mutableStateOf(emptyList<LeavingRow>()) }
            var leavingId by remember { mutableStateOf(0L) }

            EditorCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GroupIcon(group.icon)
                    // 图标底托去掉后从 28dp 缩到 20dp，间距补 8dp 让标题位置不动。
                    Spacer(Modifier.width(18.dp))
                    Text(
                        text = group.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    val count = groupSizes[group.index]
                    CircleIconButton(AppIcons.Minus, "减少") {
                        // 删的永远是这一组的最后一节：先把这一行交给「影子行」去塌陷，
                        // 数据这边立刻更新——剩下的行不用等动画播完才重排。
                        val last = groupIndices(groupSizes, group.index).lastOrNull()
                        if (last != null && groupSizes[group.index] > 1) {
                            leaving = leaving + LeavingRow(leavingId, periods[last])
                            leavingId += 1
                        }
                        val result = removeFromGroup(periods, groupSizes, group.index)
                        periods = result.first
                        groupSizes = result.second
                    }
                    Spacer(Modifier.width(14.dp))
                    // 节数跟着加减滚动：加一节数字从下往上顶，减一节从上往下退，
                    // 数字变化和下面那一行的展开/收起是同一个动作。
                    AnimatedContent(
                        targetState = count,
                        transitionSpec = {
                            (slideInVertically(COUNT_SPEC) { it / 2 } + fadeIn(COUNT_FADE_SPEC)) togetherWith
                                (slideOutVertically(COUNT_SPEC) { -it / 2 } + fadeOut(COUNT_FADE_SPEC))
                        },
                        label = "periodCount",
                    ) { value ->
                        Text(
                            text = "$value",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    CircleIconButton(AppIcons.Plus, "增加") {
                        val result = addToGroup(periods, groupSizes, group.index, classMinutes, breakMinutes)
                        periods = result.first
                        groupSizes = result.second
                        // 新加的那一节是这一组的最后一节：编号 = 各组节数累加到这一组为止。
                        // 只有它播展开动画，其它行位置不变、也不重播。
                        entering = entering + groupSizes.take(group.index + 1).sum()
                    }
                }
                // 组头（图标 / 名称 / 加减）和它下面的节次之间也补一条：
                // 卡片里原来一条线都没有，整块白面糊成一片，分不清哪几行同属一组。
                RowDivider()
                groupIndices(groupSizes, group.index).forEachIndexed { i, index ->
                    val slot = periods[index]
                    // 分割线放进同一个动画容器：新行从 0 高度撑开时线跟着一起出来，
                    // 不然会先看到一条悬空的细线，再看到行慢慢长出来。
                    AnimatedListRow(appearing = slot.period in entering) {
                        if (i > 0) RowDivider()
                        EditorValueRow(
                            title = "第${slot.period}节",
                            value = "${slot.start.format(TIME_FORMAT)} - ${slot.end.format(TIME_FORMAT)}",
                        ) {
                            focusManager.clearFocus()
                            glassSheet?.show { close ->
                                TimeWheelSheet(
                                    title = "第${slot.period}节课",
                                    initialStart = slot.start,
                                    initialEnd = slot.end,
                                    classMinutes = classMinutes,
                                    onClose = close,
                                    onConfirm = { start, end ->
                                        // 面板保证交出来的这一对一定「结束不早于开始」，
                                        // 这里直接落库，不再二次收敛（收敛会让看到的和存的不一样）。
                                        periods = periods.toMutableList().also {
                                            it[index] = slot.copy(start = start, end = end)
                                        }
                                        close()
                                    },
                                )
                            }
                        }
                    }
                }
                // 正在退场的行排在真实行后面：位置就在它原来的地方（每组只删最后一节）。
                leaving.forEach { shadow ->
                    key(shadow.id) {
                        AnimatedListRow(
                            disappearing = true,
                            onDisappeared = { leaving = leaving.filterNot { it.id == shadow.id } },
                        ) {
                            RowDivider()
                            ShadowRow(slot = shadow.slot)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 起止时刻面板：开始和结束各两列纯数字滚轮同排（08 : 10 - 08 : 55），一屏一次改完。
 * 开始滚过结束时结束列让开一节，反之亦然；让开是临时位移，滚回来就跟着回来
 * （规则在 [rememberWheelRangeState]）。用当天的分钟数（0..1439）作比较，避免
 * `LocalTime.plusMinutes` 在 23 点后绕回次日。
 *
 * 开始、结束各用一个 [WheelFrame]：分割线因此分成两段、中间断开，
 * 「—」正好落在断口里，一眼能看出这是两个时刻而不是四个数字并排。
 */
@Composable
private fun TimeWheelSheet(
    title: String,
    initialStart: LocalTime,
    initialEnd: LocalTime,
    classMinutes: Int,
    onClose: () -> Unit,
    onConfirm: (LocalTime, LocalTime) -> Unit,
) {
    // 起止各两列（时 / 分），合成一天内的分钟数交给联动状态；两列都只是它的显示形式。
    val range = rememberWheelRangeState(
        start = initialStart.hour * 60 + initialStart.minute,
        end = initialEnd.hour * 60 + initialEnd.minute,
        // 两端各让一节课的时长：整堂课不会短于一节课，也不会被拖成 0 分钟。
        gapForStart = classMinutes,
        gapForEnd = classMinutes,
        lo = 0,
        hi = 1439,
    )
    val startHour = range.start / 60
    val startMinute = range.start % 60
    val endHour = range.end / 60
    val endMinute = range.end % 60

    // 滚轮只显示两位纯数字（08 : 10），时分之间用冒号，起止之间用短横线。
    val hours = remember { (0..23).map { it.toString().padStart(2, '0') } }
    val minutes = remember { (0..59).map { it.toString().padStart(2, '0') } }

    GlassSheet(
        title = title,
        onDismiss = onClose,
        onConfirm = { onConfirm(LocalTime.of(startHour, startMinute), LocalTime.of(endHour, endMinute)) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelFrame(
                itemHeight = 52.dp,
                centerStyle = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            ) {
                WheelColumn(
                    values = hours,
                    initialIndex = startHour,
                    // 一列只报「时」，另一半从当前显示值补：两边合起来才是联动要的那一个数。
                    // 联动动画停下后的回声也因此和显示值相等，被状态过滤掉。
                    onSelect = { hour -> range.onStartPicked(hour * 60 + range.start % 60) },
                    syncIndex = startHour,
                    modifier = Modifier.weight(1f),
                    itemHeight = 52.dp,
                    centerStyle = MaterialTheme.typography.titleLarge,
                    sideStyle = MaterialTheme.typography.bodyLarge,
                )
                WheelColon()
                WheelColumn(
                    values = minutes,
                    initialIndex = startMinute,
                    onSelect = { minute -> range.onStartPicked(range.start / 60 * 60 + minute) },
                    syncIndex = startMinute,
                    modifier = Modifier.weight(1f),
                    itemHeight = 52.dp,
                    centerStyle = MaterialTheme.typography.titleLarge,
                    sideStyle = MaterialTheme.typography.bodyLarge,
                )
            }
            // 短横用自绘：字符连字符和冒号一样对不上滚轮中线。
            WheelDash(modifier = Modifier.padding(horizontal = 9.dp))
            WheelFrame(
                itemHeight = 52.dp,
                centerStyle = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            ) {
                WheelColumn(
                    values = hours,
                    initialIndex = endHour,
                    onSelect = { hour -> range.onEndPicked(hour * 60 + range.end % 60) },
                    syncIndex = endHour,
                    modifier = Modifier.weight(1f),
                    itemHeight = 52.dp,
                    centerStyle = MaterialTheme.typography.titleLarge,
                    sideStyle = MaterialTheme.typography.bodyLarge,
                )
                WheelColon()
                WheelColumn(
                    values = minutes,
                    initialIndex = endMinute,
                    onSelect = { minute -> range.onEndPicked(range.end / 60 * 60 + minute) },
                    syncIndex = endMinute,
                    modifier = Modifier.weight(1f),
                    itemHeight = 52.dp,
                    centerStyle = MaterialTheme.typography.titleLarge,
                    sideStyle = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

/** 分组边界由各组自己的节数决定，不再写死「上午1-4 / 下午5-8 / 晚上9-」。 */
private fun groupIndices(sizes: List<Int>, groupIndex: Int): List<Int> {
    val start = sizes.take(groupIndex).sum()
    return (start until start + sizes[groupIndex]).toList()
}

private fun reindex(list: List<PeriodTime>): List<PeriodTime> =
    list.mapIndexed { index, item -> item.copy(period = index + 1) }

private fun addToGroup(
    periods: List<PeriodTime>,
    sizes: List<Int>,
    groupIndex: Int,
    classMinutes: Int,
    breakMinutes: Int,
): Pair<List<PeriodTime>, List<Int>> {
    val list = periods.toMutableList()
    val indices = groupIndices(sizes, groupIndex)
    val insertAt = indices.lastOrNull()?.plus(1) ?: sizes.take(groupIndex).sum()
    val prev = list.getOrNull(insertAt - 1)
    val start = prev?.end?.plusMinutes(breakMinutes.toLong()) ?: LocalTime.of(8, 10)
    list.add(insertAt, PeriodTime(0, start, start.plusMinutes(classMinutes.toLong())))
    val newSizes = sizes.toMutableList().also { it[groupIndex] += 1 }
    return reindex(list) to newSizes
}

private fun removeFromGroup(
    periods: List<PeriodTime>,
    sizes: List<Int>,
    groupIndex: Int,
): Pair<List<PeriodTime>, List<Int>> {
    val indices = groupIndices(sizes, groupIndex)
    // 每组至少留一节，避免把全天删空。
    if (indices.isEmpty() || sizes[groupIndex] <= 1) return periods to sizes
    val newSizes = sizes.toMutableList().also { it[groupIndex] -= 1 }
    return reindex(periods.toMutableList().also { it.removeAt(indices.last()) }) to newSizes
}

/** 已从数据里删掉、但还要占着一行高度把收起动画播完的「影子行」。 */
private data class LeavingRow(val id: Long, val slot: PeriodTime)

/**
 * 影子行：和 [EditorValueRow] 同一套版式与行高，只是不可点——它对应的那一节已经从数据里删了。
 * 行高必须完全一致，收起动画才会从「正好一行」平滑收到 0，不会先跳一下。
 */
@Composable
private fun ShadowRow(slot: PeriodTime) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "第${slot.period}节",
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${slot.start.format(TIME_FORMAT)} - ${slot.end.format(TIME_FORMAT)}",
            // 起止时刻成列逐行往下排，等宽数字让冒号与短横上下对齐。
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TabularDigits),
            color = TextSecondary,
        )
    }
}

@Composable
private fun EditorCard(content: @Composable () -> Unit) {
    Surface(
        color = AppSurface,
        shape = AppRadius.card(),
        modifier = Modifier.fillMaxWidth(),
    ) { Column { content() } }
}

/**
 * 卡片内行间的发丝线：左右各让开 16dp，与这一页行内的 16dp 内边距对齐，
 * 两端都不碰卡片边（与设置页、添加课程页同一条线的画法，粗细也走同一个密度换算）。
 */
@Composable
private fun RowDivider() {
    SettingsDivider(start = 16.dp, end = 16.dp)
}

/**
 * 卡片里的一行「标题 + 值」：点整行改这个值。
 *
 * 值用 14sp 次级灰，比左侧标题（16sp 正文黑）轻一档——这一列是「已经设好的内容」
 * （45 分钟、08:10 - 08:55），扫视时先看左侧在改什么，右侧是结果。
 * 这是用户定的口径，与添加课程页右侧填入的内容同一套；不要再改回正文黑。
 */
@Composable
private fun EditorValueRow(
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 按压反馈全 App 统一成「整块浅灰」（pressHighlight），不铺涟漪。
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, modifier = Modifier.weight(1f))
        // 这一列是「08:10 - 08:55」这类成列读数：等宽数字让各行冒号、短横上下对齐。
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TabularDigits),
            color = TextSecondary,
        )
    }
}

/** 分组图标：日出 / 当顶太阳 / 月亮，直接落在白卡片上，不套底色块。 */
@Composable
private fun GroupIcon(icon: ImageVector) {
    // 去掉 surfaceContainerHighest 的圆角灰块，图标直接贴白卡片，放大到 20dp 补回视觉分量。
    // 图标要当「图标」看，不能像淡淡的水印——直接用正文色。
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = TextPrimary,
        modifier = Modifier.size(20.dp),
    )
}

/** 节数加减按钮：圆底 + 可点的 Box，不再用 Material IconButton。 */
@Composable
private fun CircleIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(percent = 50))
            // 和同一张卡里的行用同一种反馈：整块浅灰垫在圆里，不铺涟漪。
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = TextSecondary)
    }
}
