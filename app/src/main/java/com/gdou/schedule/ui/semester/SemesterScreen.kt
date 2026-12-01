package com.gdou.schedule.ui.semester

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gdou.schedule.domain.Semester
import com.gdou.schedule.ui.ScheduleViewModel
import com.gdou.schedule.ui.components.PageTopBar
import com.gdou.schedule.ui.components.PillButton
import com.gdou.schedule.ui.components.WheelColumn
import com.gdou.schedule.ui.components.WheelFrame
import com.gdou.schedule.ui.theme.AppBackground
import com.gdou.schedule.ui.theme.Divider
import com.gdou.schedule.ui.theme.InteractionInk
import com.gdou.schedule.ui.theme.TextPrimary
import com.gdou.schedule.ui.theme.TextSecondary
import java.time.LocalDate

/**
 * 学期页：按学年分组列出所有学期，点卡片切换，「管理」里可以删除。
 * 新建学期单独一页，保存后自动切换过去。
 */
@Composable
fun SemesterScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onCreateSemester: () -> Unit,
) {
    val semesters by vm.semesters.collectAsState(initial = emptyList())
    val semester by vm.currentSemester.collectAsState(initial = null)
    var managing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Semester?>(null) }
    // 点「创建新学期」先弹方式选择：教务自动识别 or 手动建空白课表。
    var showCreateDialog by remember { mutableStateOf(false) }
    // 课程数一直要显示在卡片上：直接订阅响应式 Flow，删课/重建学期后数字立即刷新。
    // 之前是 LaunchedEffect(semesters) 手动拉一次，但「删除并重建」前后学期列表 equals 相等，
    // effect 不会重启，数字就停在旧值了。
    val counts by vm.courseCounts.collectAsState(initial = emptyMap())

    Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(
                title = "课表管理",
                onBack = onBack,
                actionText = if (managing) "完成" else "管理",
                onAction = { managing = !managing },
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 16.dp,
                    bottom = 24.dp,
                ),
            ) {
                if (semesters.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "还没有学期",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "点下方「创建新学期」登录教务，识别后会自动建好对应学期。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                val groups = semesterGroups(semesters)
                groups.forEach { (year, list) ->
                    item(key = "head-$year") {
                        Text(
                            text = "${year}学年",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
                        )
                    }
                    items(list.chunked(2), key = { row -> row.joinToString("|") { it.id } }) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            row.forEach { item ->
                                SemesterCard(
                                    semester = item,
                                    isCurrent = item.id == semester?.id,
                                    managing = managing,
                                    courseCount = counts[item.id],
                                    onSwitch = {
                                        if (!managing && item.id != semester?.id) vm.switchSemester(item.id)
                                    },
                                    onDelete = { pendingDelete = item },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

        // 悬浮创建按钮：黑底白字胶囊 + 加号图标，居中悬浮而不是压在一条白色底栏里；
        // 按钮下方内容用向上渐隐收尾，列表滚到底时在按钮后自然淡出，不出现生硬的截断。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.6f to AppBackground,
                        1f to AppBackground,
                    ),
                )
                .navigationBarsPadding()
                .padding(top = 28.dp, start = 20.dp, end = 20.dp, bottom = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                onClick = { showCreateDialog = true },
                shape = RoundedCornerShape(percent = 50),
                color = InteractionInk,
                contentColor = Color.White,
                shadowElevation = 14.dp,
            ) {
                Row(
                    modifier = Modifier.padding(start = 26.dp, end = 28.dp, top = 15.dp, bottom = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(9.dp))
                    Text("创建新学期", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }

    val target = pendingDelete
    if (target != null) {
        val isCurrentTarget = target.id == semester?.id
        val remain = semesters.filter { it.id != target.id }
        val nextName = remain.firstOrNull()?.name
        val courseCount = counts[target.id]
        // app 自绘确认卡：白底圆角 + 黑/红胶囊按钮，不再用 Material 的 AlertDialog。
        Dialog(onDismissRequest = { pendingDelete = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                    Text(
                        text = "删除「${target.name}」？",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = when {
                            courseCount == null || courseCount == 0 -> "该学期下还没有课程。"
                            else -> "该学期下的 $courseCount 门课程会一并删除，且不可恢复。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            nextName == null && isCurrentTarget ->
                                "这是唯一的学期，删除后课表会变空，需要重新创建学期。"
                            nextName == null -> "这是最后一个学期，删除后需要重新创建学期。"
                            isCurrentTarget -> "这是当前学期，删除后会自动切换到「$nextName」。"
                            else -> "当前学期不受影响。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCurrentTarget && nextName == null)
                            MaterialTheme.colorScheme.error
                        else TextSecondary,
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(
                            text = "取消",
                            container = Color.Transparent,
                            content = TextSecondary,
                            border = BorderStroke(1.dp, Divider),
                            onClick = { pendingDelete = null },
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            onClick = {
                                vm.deleteSemester(target.id)
                                pendingDelete = null
                                // 删完退出管理模式，避免留在「每张卡片都带删除」的状态里误点。
                                managing = false
                            },
                            shape = RoundedCornerShape(percent = 50),
                            color = MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "删除",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateSemesterDialog(
            semesters = semesters,
            courseCount = { id -> counts[id] },
            onCreateViaJw = {
                showCreateDialog = false
                onCreateSemester()
            },
            onCreateManual = { name, start ->
                showCreateDialog = false
                vm.recreateSemester(name, start)
            },
            onDismiss = { showCreateDialog = false },
        )
    }
}

/**
 * 创建新学期弹窗：先选方式——「教务系统自动识别」直接走导入流程；
 * 「手动创建空白课表」展开学年滚轮 + 学期胶囊，确定后建一个空课表并切换过去。
 * 选中的学期如果已经存在，就地提示将删除原课表，确认按钮变成「删除并重建」。
 * 与删除确认卡同一套视觉：白底 20dp 圆角卡 + 黑胶囊确认。
 */
@Composable
private fun CreateSemesterDialog(
    semesters: List<Semester>,
    courseCount: (String) -> Int?,
    onCreateViaJw: () -> Unit,
    onCreateManual: (name: String, startDate: LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var manual by remember { mutableStateOf(false) }
    val baseYear = LocalDate.now().year
    val years = remember(baseYear) { (baseYear - 4..baseYear + 4).toList() }
    var pickYear by remember { mutableStateOf(baseYear) }
    var pickTerm by remember { mutableStateOf(1) }
    val startDate =
        if (pickTerm == 1) LocalDate.of(pickYear, 9, 1) else LocalDate.of(pickYear + 1, 3, 1)
    val name = "$pickYear-${pickYear + 1} 第${pickTerm}学期"
    // 同名学期已存在 → 本次创建等于覆盖，要明确告诉用户原课表会被删掉。
    val existing = semesters.firstOrNull { it.name == name }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                if (!manual) {
                    Text(
                        text = "创建新学期",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "选择一种创建方式",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(16.dp))
                    CreateOption(
                        title = "教务系统自动识别",
                        subtitle = "登录教务系统，自动导入该学期的课表",
                        onClick = onCreateViaJw,
                    )
                    Spacer(Modifier.height(10.dp))
                    CreateOption(
                        title = "手动创建空白课表",
                        subtitle = "选择学年与学期，先建一个空课表",
                        onClick = { manual = true },
                    )
                } else {
                    Text(
                        text = "选择学期",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "学年",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    // 学年用滚轮（与开学日期页同款），学期保留胶囊。
                    WheelFrame(itemHeight = 44.dp) {
                        WheelColumn(
                            values = years.map { "${it}-${it + 1}学年" },
                            initialIndex = years.indexOf(baseYear),
                            onSelect = { pickYear = years[it] },
                            modifier = Modifier.fillMaxWidth(),
                            itemHeight = 44.dp,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "学期",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectChip(
                            text = "第1学期",
                            selected = pickTerm == 1,
                            onClick = { pickTerm = 1 },
                        )
                        SelectChip(
                            text = "第2学期",
                            selected = pickTerm == 2,
                            onClick = { pickTerm = 2 },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    // 固定高度的提示位：默认提示一行、覆盖警告两行，都在同一格子里垂直居中，
                    // 切学期时提示内容变化不会把弹窗高度撑来撑去。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (existing == null) {
                            Text(
                                text = "开学日期默认 $startDate，创建后可在「开学日期」里调整。",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        } else {
                            val n = courseCount(existing.id)
                            Text(
                                text = if (n != null && n > 0) {
                                    "「${existing.name}」已存在，含 $n 门课；创建空白课表会删除原有课表，且不可恢复。"
                                } else {
                                    "「${existing.name}」已存在（空课表），确认后将重建该学期。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(
                            text = "返回",
                            container = Color.Transparent,
                            content = TextSecondary,
                            border = BorderStroke(1.dp, Divider),
                            onClick = { manual = false },
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            onClick = { onCreateManual(name, startDate) },
                            shape = RoundedCornerShape(percent = 50),
                            color = if (existing == null) InteractionInk else MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = if (existing == null) "创建空白课表" else "删除并重建",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 创建方式选项行：浅灰底圆角卡，一行标题一行灰字说明。 */
@Composable
private fun CreateOption(title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF3F4F6),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

/** 弹窗里的选择胶囊：选中黑底白字，未选中浅灰底描边。 */
@Composable
private fun SelectChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = 50),
        color = if (selected) InteractionInk else Color(0xFFF9FAFB),
        contentColor = if (selected) Color.White else TextPrimary,
        border = if (selected) null else BorderStroke(1.dp, Divider),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}

/** 一张学期卡片：浅灰底 + 右下角文件夹图案，左上「第N学期」+ 开学信息，左下课程数，右上「当前学期」黑标；管理模式右下角出现红色删除圆钮。 */
@Composable
private fun SemesterCard(
    semester: Semester,
    isCurrent: Boolean,
    managing: Boolean,
    courseCount: Int?,
    onSwitch: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .height(108.dp)
            .clip(shape)
            .background(Color(0xFFF3F4F6))
            .then(
                if (isCurrent) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                else Modifier,
            )
            // 管理模式下点卡片不再切学期，避免和右上角「删除」抢手势、误切。
            .clickable(enabled = !managing, onClick = onSwitch),
    ) {
        // 右下角的文件夹图案：比旧版纯白贴片深两档的浅灰线稿，
        // 在浅灰底上能看清轮廓，点明「每个学期是一个文件夹」。
        // 管理模式下这个位置让给红色删除圆钮，图案先收起来。
        if (!managing) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                tint = Color(0xFFC7CDD6),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 10.dp)
                    .size(54.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 14.dp, end = 14.dp, top = 14.dp),
        ) {
            Text(
                text = semesterLabel(semester.name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF17191D),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${semester.startDate.monthValue}月${semester.startDate.dayOfMonth}日开学 · 共${semester.totalWeeks}周",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                color = TextSecondary,
                maxLines = 1,
            )
        }

        // 当前学期挂黑底白字小标，两种模式都显示；删除按钮已经挪去右下角，不再和它抢位置。
        if (isCurrent) {
            Surface(
                shape = RoundedCornerShape(percent = 50),
                color = InteractionInk,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 10.dp, top = 12.dp),
            ) {
                Text(
                    text = "当前学期",
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
        }

        // 课程数：白底小胶囊压在左下角，一直显示，进页面就能看出哪个学期有课。
        Surface(
            shape = RoundedCornerShape(percent = 50),
            color = Color.White.copy(alpha = 0.9f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 12.dp),
        ) {
            Text(
                // counts 里只有「有课」的学期，取不到就是 0 门。
                text = "${courseCount ?: 0} 门课",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }

        if (managing) {
            // 右下角的删除：红色实心圆 + 白色垃圾桶图标，危险操作一眼可辨。
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 10.dp)
                    .size(34.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.error)
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "删除学期",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun semesterLabel(name: String): String {
    val index = name.indexOf("第")
    return if (index >= 0) name.substring(index).trim() else name
}

/** 按「2026-2027」这样的学年分组，组内保持传入顺序（新→旧）。 */
private fun semesterGroups(semesters: List<Semester>): List<Pair<String, List<Semester>>> {
    val map = LinkedHashMap<String, MutableList<Semester>>()
    semesters.forEach { item ->
        map.getOrPut(academicYear(item)) { mutableListOf() }.add(item)
    }
    return map.map { (year, list) -> year to list.toList() }
}

private fun academicYear(semester: Semester): String {
    Regex("(\\d{4})\\s*[-–—]\\s*(\\d{4})").find(semester.name)?.let {
        return "${it.groupValues[1]}-${it.groupValues[2]}"
    }
    val year = semester.startDate.year
    val start = if (semester.startDate.monthValue >= 8) year else year - 1
    return "$start-${start + 1}"
}

