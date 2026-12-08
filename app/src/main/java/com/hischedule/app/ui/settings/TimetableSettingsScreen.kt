package com.hischedule.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.MinutesWheelSheet
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.StableBottomSheet
import com.hischedule.app.ui.components.SheetHeader
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private val CLASS_MINUTES = listOf(30, 40, 45, 50, 55, 60)
private val BREAK_MINUTES = listOf(0, 5, 10, 15, 20)

/**
 * 起止时刻的联动校正：正在滚的一侧说了算，另一侧按上课时长让开，保证结束 > 开始。
 * 用当天的分钟数（0..1439）比较和收敛，避免 LocalTime.plusMinutes 在 23 点后绕回次日。
 * 只剩最后一分钟时没有更晚的时刻可让，边界上允许相等。
 */
internal fun normalizeTimeRange(
    startTotal: Int,
    endTotal: Int,
    classMinutes: Int,
    changedStart: Boolean,
): Pair<Int, Int> {
    if (endTotal > startTotal) return startTotal to endTotal
    return if (changedStart) {
        val fixed = minOf(startTotal + classMinutes, 1439)
        startTotal to maxOf(fixed, startTotal)
    } else {
        val fixed = maxOf(endTotal - classMinutes, 0)
        minOf(fixed, endTotal) to endTotal
    }
}

private data class PeriodGroup(
    val label: String,
    val index: Int,
    val icon: ImageVector,
)

/** 上午=日出、下午=当顶的太阳、晚上=月亮，比「早/午/晚」两个字更好认。 */
private val PERIOD_GROUPS = listOf(
    PeriodGroup("上午课程节数", 0, Icons.Outlined.WbTwilight),
    PeriodGroup("下午课程节数", 1, Icons.Outlined.WbSunny),
    PeriodGroup("晚上课程节数", 2, Icons.Outlined.DarkMode),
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
    // 时长选择面板：true=上课时长 false=课间时长。
    var durationSheet by remember { mutableStateOf<Boolean?>(null) }
    // 正在改起止时间的节次下标；一个面板里同时调开始和结束，不再连弹两轮。
    var editingIndex by remember { mutableStateOf<Int?>(null) }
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

    Column(modifier = Modifier.fillMaxSize()) {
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

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                EditorCard {
                    EditorValueRow("每节课时长", "$classMinutes 分钟") {
                        focusManager.clearFocus()
                        durationSheet = true
                    }
                    RowDivider()
                    EditorValueRow("课间休息时长", "$breakMinutes 分钟") {
                        focusManager.clearFocus()
                        durationSheet = false
                    }
                }
            }

            PERIOD_GROUPS.forEach { group ->
                item {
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
                            CircleIconButton(Icons.Filled.Remove, "减少") {
                                val result = removeFromGroup(periods, groupSizes, group.index)
                                periods = result.first
                                groupSizes = result.second
                            }
                            Spacer(Modifier.width(14.dp))
                            Text("$count", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Spacer(Modifier.width(14.dp))
                            CircleIconButton(Icons.Filled.Add, "增加") {
                                val result = addToGroup(periods, groupSizes, group.index, classMinutes, breakMinutes)
                                periods = result.first
                                groupSizes = result.second
                            }
                        }
                        // 组头（图标 / 名称 / 加减）和它下面的节次之间也补一条：
                        // 卡片里原来一条线都没有，整块白面糊成一片，分不清哪几行同属一组。
                        RowDivider()
                        groupIndices(groupSizes, group.index).forEachIndexed { i, index ->
                            if (i > 0) RowDivider()
                            val slot = periods[index]
                            EditorValueRow(
                                title = "第${slot.period}节",
                                value = "${slot.start.format(TIME_FORMAT)} - ${slot.end.format(TIME_FORMAT)}",
                            ) {
                                focusManager.clearFocus()
                                editingIndex = index
                            }
                        }
                    }
                }
            }
        }
    }

    // 时长面板：一列滚轮列完所有档位，滚到哪档点「完成」就是哪档。
    durationSheet?.let { isClass ->
        val options = if (isClass) CLASS_MINUTES else BREAK_MINUTES
        val current = if (isClass) classMinutes else breakMinutes
        MinutesWheelSheet(
            title = if (isClass) "每节课上课时长" else "课间休息时长",
            options = options,
            initialMinutes = current,
            onDismiss = { durationSheet = null },
            onConfirm = { picked ->
                if (isClass) classMinutes = picked else breakMinutes = picked
                durationSheet = null
            },
        )
    }

    // 节次时间面板：开始 / 结束两组滚轮同屏调整，一次「完成」写回，不再先开始后结束连弹两次。
    val target = editingIndex
    if (target != null && target < periods.size) {
        val slot = periods[target]
        TimeWheelSheet(
            title = "第${slot.period}节时间",
            initialStart = slot.start,
            initialEnd = slot.end,
            classMinutes = classMinutes,
            onDismiss = { editingIndex = null },
            onConfirm = { start, end ->
                // 结束没调到开始之后时，按当前上课时长补出一节课，保证存进去的作息合法。
                val (s, e) = normalizeTimeRange(
                    start.hour * 60 + start.minute,
                    end.hour * 60 + end.minute,
                    classMinutes,
                    changedStart = true,
                )
                periods = periods.toMutableList().also {
                    it[target] = slot.copy(
                        start = LocalTime.of(s / 60, s % 60),
                        end = LocalTime.of(e / 60, e % 60),
                    )
                }
                editingIndex = null
            },
        )
    }
}

/**
 * 节次时间滚轮面板：开始和结束各两列纯数字滚轮同排（08 : 10 - 08 : 55），
 * 一屏一次改完。开始滚过结束时结束列立刻自动往后让，反之亦然；
 * 确认时再按同一规则兜底一次。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeWheelSheet(
    title: String,
    initialStart: LocalTime,
    initialEnd: LocalTime,
    classMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime, LocalTime) -> Unit,
) {
    // 先归一初始值：各列首次组合都会上报一次选中项，若原始数据起止倒置，
    // 两个初始回调会互相校正，滚轮还没碰就已经跳了。
    val initialRange = normalizeTimeRange(
        initialStart.hour * 60 + initialStart.minute,
        initialEnd.hour * 60 + initialEnd.minute,
        classMinutes,
        changedStart = true,
    )
    var startHour by remember { mutableIntStateOf(initialRange.first / 60) }
    var startMinute by remember { mutableIntStateOf(initialRange.first % 60) }
    var endHour by remember { mutableIntStateOf(initialRange.second / 60) }
    var endMinute by remember { mutableIntStateOf(initialRange.second % 60) }
    // 被联动列的滚动目标：-1 = 无。时刻由两列拼成，所以校正时要同时给出时和分。
    var startHourSync by remember { mutableIntStateOf(-1) }
    var startMinuteSync by remember { mutableIntStateOf(-1) }
    var endHourSync by remember { mutableIntStateOf(-1) }
    var endMinuteSync by remember { mutableIntStateOf(-1) }

    fun applyStart(hour: Int, minute: Int) {
        startHour = hour
        startMinute = minute
        val (_, e) = normalizeTimeRange(
            hour * 60 + minute, endHour * 60 + endMinute, classMinutes, changedStart = true,
        )
        val currentEnd = endHour * 60 + endMinute
        if (e != currentEnd) {
            endHour = e / 60
            endMinute = e % 60
            endHourSync = endHour
            endMinuteSync = endMinute
        }
    }

    fun applyEnd(hour: Int, minute: Int) {
        endHour = hour
        endMinute = minute
        val (s, _) = normalizeTimeRange(
            startHour * 60 + startMinute, hour * 60 + minute, classMinutes, changedStart = false,
        )
        val currentStart = startHour * 60 + startMinute
        if (s != currentStart) {
            startHour = s / 60
            startMinute = s % 60
            startHourSync = startHour
            startMinuteSync = startMinute
        }
    }

    // 只撤掉「正在报值这一列」的待同步目标：另一列可能还在联动动画里，
    // 连带撤掉会把它半路取消，两指同时滚时状态又会对不上滚轮。
    fun onStartHourPicked(hour: Int) {
        startHourSync = -1
        applyStart(hour, startMinute)
    }

    fun onStartMinutePicked(minute: Int) {
        startMinuteSync = -1
        applyStart(startHour, minute)
    }

    fun onEndHourPicked(hour: Int) {
        endHourSync = -1
        applyEnd(hour, endMinute)
    }

    fun onEndMinutePicked(minute: Int) {
        endMinuteSync = -1
        applyEnd(endHour, minute)
    }

    // 滚轮只显示两位纯数字（08 : 10），时分之间用冒号，起止之间用短横线。
    val hours = remember { (0..23).map { it.toString().padStart(2, '0') } }
    val minutes = remember { (0..59).map { it.toString().padStart(2, '0') } }

    StableBottomSheet(
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        ) {
            SheetHeader(
                title = title,
                onCancel = onDismiss,
                onConfirm = {
                    onConfirm(LocalTime.of(startHour, startMinute), LocalTime.of(endHour, endMinute))
                },
            )

            Spacer(Modifier.height(14.dp))

            // 开始 / 结束并排：08 : 10 - 08 : 55，时分之间冒号，起止之间短横线。
            WheelFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                itemHeight = 46.dp,
            ) {
                WheelColumn(
                    values = hours,
                    initialIndex = startHour,
                    onSelect = ::onStartHourPicked,
                    syncIndex = startHourSync.takeIf { it >= 0 },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = ":",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                )
                WheelColumn(
                    values = minutes,
                    initialIndex = startMinute,
                    onSelect = ::onStartMinutePicked,
                    syncIndex = startMinuteSync.takeIf { it >= 0 },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "-",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                WheelColumn(
                    values = hours,
                    initialIndex = endHour,
                    onSelect = ::onEndHourPicked,
                    syncIndex = endHourSync.takeIf { it >= 0 },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = ":",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                )
                WheelColumn(
                    values = minutes,
                    initialIndex = endMinute,
                    onSelect = ::onEndMinutePicked,
                    syncIndex = endMinuteSync.takeIf { it >= 0 },
                    modifier = Modifier.weight(1f),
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

@Composable
private fun EditorCard(content: @Composable () -> Unit) {
    Surface(
        color = AppSurface,
        shape = RoundedCornerShape(16.dp),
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
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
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
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = TextSecondary)
    }
}
