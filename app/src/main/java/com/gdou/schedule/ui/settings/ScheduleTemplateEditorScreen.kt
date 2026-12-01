package com.gdou.schedule.ui.settings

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gdou.schedule.domain.DEFAULT_PERIOD_TIMES
import com.gdou.schedule.domain.DEFAULT_TEMPLATE_ID
import com.gdou.schedule.domain.PeriodTime
import com.gdou.schedule.domain.ScheduleTemplate
import com.gdou.schedule.ui.ScheduleViewModel
import com.gdou.schedule.ui.components.InlineTextField
import com.gdou.schedule.ui.components.MinutesWheelSheet
import com.gdou.schedule.ui.components.PageTopBar
import com.gdou.schedule.ui.components.SheetHeader
import com.gdou.schedule.ui.components.WheelColumn
import com.gdou.schedule.ui.components.WheelFrame
import com.gdou.schedule.ui.theme.TextPrimary
import com.gdou.schedule.ui.theme.TextSecondary
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private val CLASS_MINUTES = listOf(30, 40, 45, 50, 55, 60)
private val BREAK_MINUTES = listOf(0, 5, 10, 15, 20)

private data class PeriodGroup(val label: String, val index: Int, val icon: ImageVector)

/** 上午=日出、下午=当顶的太阳、晚上=月亮，比「早/午/晚」两个字更好认。 */
private val PERIOD_GROUPS = listOf(
    PeriodGroup("上午课程节数", 0, Icons.Outlined.WbTwilight),
    PeriodGroup("下午课程节数", 1, Icons.Outlined.WbSunny),
    PeriodGroup("晚上课程节数", 2, Icons.Outlined.DarkMode),
)

/**
 * 新建 / 编辑时间表：作息拆成「上课时长 + 课间时长 + 上午/下午/晚上节数」，
 * 每节时间点开改起止。所有调整一律用 app 统一的「底部面板 + 滚轮」，
 * 不再出现 Material 弹窗（时钟盘 / 单选框）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleTemplateEditorScreen(
    vm: ScheduleViewModel,
    templateId: String?,
    onBack: () -> Unit,
) {
    val templates by vm.templates.collectAsState(initial = emptyList())
    val existing = templates.firstOrNull { it.id == templateId }
    // 内置的「广海时间表」是课表兜底的作息：只能看，不能改名、改时长、改节次，也删不掉。
    val locked = templateId == DEFAULT_TEMPLATE_ID

    var name by remember { mutableStateOf("") }
    var classMinutes by remember { mutableStateOf(45) }
    var breakMinutes by remember { mutableStateOf(5) }
    var periods by remember { mutableStateOf<List<PeriodTime>>(DEFAULT_PERIOD_TIMES) }
    var groupSizes by remember { mutableStateOf(listOf(4, 4, 2)) }
    // 时长选择面板：true=上课时长 false=课间时长。
    var durationSheet by remember { mutableStateOf<Boolean?>(null) }
    // 正在改起止时间的节次下标；一个面板里同时调开始和结束，不再连弹两轮。
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(existing?.id) {
        val t = existing ?: return@LaunchedEffect
        name = t.name
        classMinutes = t.classMinutes
        breakMinutes = t.breakMinutes
        groupSizes = t.groupSizes
        periods = t.periodTimes
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = when {
                templateId == null -> "新建时间表"
                locked -> "查看时间表"
                else -> "编辑时间表"
            },
            onBack = onBack,
            // 内置那套不给保存，右上角干脆不留动作，省得点了没反应。
            actionText = if (locked) null else "保存并使用",
            onAction = {
                vm.saveTemplate(
                    ScheduleTemplate(
                        id = existing?.id ?: "custom-${System.currentTimeMillis()}",
                        name = name.trim().ifBlank { "自定义时间表" },
                        createdAt = existing?.createdAt ?: java.time.LocalDateTime.now(),
                        classMinutes = classMinutes,
                        breakMinutes = breakMinutes,
                        groupSizes = groupSizes,
                        periodTimes = periods,
                    ),
                    activate = true,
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
            if (locked) {
                item {
                    Text(
                        text = "内置时间表只能查看，不能修改或删除；需要自己的作息请回到上一页点「创建」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 2.dp),
                    )
                }
            }

            item {
                EditorCard {
                    if (locked) {
                        EditorValueRow("时间表名称", name, onClick = {}, enabled = false)
                    } else {
                        TemplateNameRow(name) { name = it }
                    }
                    EditorValueRow("设置每节课上课时长", "$classMinutes 分钟", enabled = !locked) {
                        durationSheet = true
                    }
                    EditorValueRow("课间休息时长", "$breakMinutes 分钟", enabled = !locked) {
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
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = group.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            val count = groupSizes[group.index]
                            if (!locked) {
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
                        }
                        groupIndices(groupSizes, group.index).forEach { index ->
                            val slot = periods[index]
                            EditorValueRow(
                                title = "第${slot.period}节课",
                                value = "${slot.start.format(TIME_FORMAT)} - ${slot.end.format(TIME_FORMAT)}",
                                enabled = !locked,
                            ) { editingIndex = index }
                        }
                    }
                }
            }

            // 内置那套永远不给删：它是课表兜底的作息，删掉只会被 ensureDefaultTemplate 原样建回来。
            val deletable = templateId != null && !locked
            if (deletable) {
                item {
                    DeleteTemplateButton(onClick = {
                        vm.deleteTemplate(templateId)
                        onBack()
                    })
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
            title = "第${slot.period}节课时间",
            initialStart = slot.start,
            initialEnd = slot.end,
            onDismiss = { editingIndex = null },
            onConfirm = { start, end ->
                // 结束没调到开始之后时，按当前上课时长补出一节课，保证存进去的作息合法。
                val fixedEnd = if (!end.isAfter(start)) start.plusMinutes(classMinutes.toLong()) else end
                periods = periods.toMutableList().also {
                    it[target] = slot.copy(start = start, end = fixedEnd)
                }
                editingIndex = null
            },
        )
    }
}

/**
 * 节次时间滚轮面板：上面一组「开始」滚轮（时 / 分），下面一组「结束」滚轮，
 * 同屏一次改完，不再分两轮弹窗。确认时由调用方负责把结束收敛到开始之后。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeWheelSheet(
    title: String,
    initialStart: LocalTime,
    initialEnd: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime, LocalTime) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var startHour by remember { mutableIntStateOf(initialStart.hour) }
    var startMinute by remember { mutableIntStateOf(initialStart.minute) }
    var endHour by remember { mutableIntStateOf(initialEnd.hour) }
    var endMinute by remember { mutableIntStateOf(initialEnd.minute) }

    val hours = remember { (0..23).toList() }
    val minutes = remember { (0..59).toList() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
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

            WheelSectionLabel("开始")
            WheelFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                itemHeight = 46.dp,
            ) {
                WheelColumn(
                    values = hours.map { "$it 时" },
                    initialIndex = startHour,
                    onSelect = { startHour = it },
                    modifier = Modifier.weight(1f),
                )
                WheelColumn(
                    values = minutes.map { "$it 分" },
                    initialIndex = startMinute,
                    onSelect = { startMinute = it },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(16.dp))

            WheelSectionLabel("结束")
            WheelFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                itemHeight = 46.dp,
            ) {
                WheelColumn(
                    values = hours.map { "$it 时" },
                    initialIndex = endHour,
                    onSelect = { endHour = it },
                    modifier = Modifier.weight(1f),
                )
                WheelColumn(
                    values = minutes.map { "$it 分" },
                    initialIndex = endMinute,
                    onSelect = { endMinute = it },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 面板里每组滚轮上方的小标签：浅灰小字，标明这组是开始还是结束。 */
@Composable
private fun WheelSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = TextSecondary,
        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
    )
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
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) { Column { content() } }
}

@Composable
private fun EditorValueRow(
    title: String,
    value: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
}

/** 时间表名称就在卡片第一行改，不用再点开弹窗——新建时这里是空的，让用户自己起名。 */
@Composable
private fun TemplateNameRow(value: String, onValueChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "时间表名称",
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            modifier = Modifier.padding(end = 16.dp),
        )
        InlineTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = "例如：冬季作息",
            modifier = Modifier.weight(1f),
            imeAction = ImeAction.Done,
        )
    }
}

/** 分组图标：不再用「早/午/晚」两个字，直接画太阳、正午的太阳和月亮。 */
@Composable
private fun GroupIcon(icon: ImageVector) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(8.dp),
    ) {
        Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                // 图标要当「图标」看，不能像淡淡的水印——直接用正文色。
                tint = TextPrimary,
                modifier = Modifier.size(17.dp),
            )
        }
    }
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

/** 删除时间表：浅红底通栏按钮，与整页的白色卡片 / 黑白灰区分开。 */
@Composable
private fun DeleteTemplateButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
        contentColor = MaterialTheme.colorScheme.error,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "删除时间表",
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
        )
    }
}
