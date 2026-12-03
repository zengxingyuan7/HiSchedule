package com.hischedule.app.ui.semester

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
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.CreateSemesterDialog
import com.hischedule.app.ui.components.CurrentBadge
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.PillButton
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.YearMonth

/**
 * 学期页：按学年分组列出所有学期，点卡片切换，「管理」里可以删除。
 * 新建学期单独一页，保存后自动切换过去。
 */
@Composable
fun SemesterScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
) {
    val semesters by vm.semesters.collectAsState(initial = emptyList())
    val semester by vm.currentSemester.collectAsState(initial = null)
    var managing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Semester?>(null) }
    // 管理模式下点「设置」的目标学期：开学日期与教学周数都在这个弹窗里改。
    var pendingSettings by remember { mutableStateOf<Semester?>(null) }
    // 点「创建新学期」直接弹「选择学期」：只建空课表，不再有「教务 / 手动」二选一。
    var showCreateDialog by remember { mutableStateOf(false) }
    // 课程数只在删除确认 / 覆盖提示里用（卡片上不再显示有几门课）。
    // 直接订阅响应式 Flow：删课、重建学期后数字立即刷新，不会停在旧值。
    val counts by vm.courseCounts.collectAsState(initial = emptyMap())

    Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(
                title = "学期管理",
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
                                text = "点下方「创建新学期」先建一个空课表，课程可以手动添加，也可以在课表页从教务导入。",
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
                                    onSwitch = {
                                        if (!managing && item.id != semester?.id) vm.switchSemester(item.id)
                                    },
                                    onDelete = { pendingDelete = item },
                                    onEditWeeks = { pendingSettings = item },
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

    val settingsTarget = pendingSettings
    if (settingsTarget != null) {
        SemesterSettingsDialog(
            semester = settingsTarget,
            onSave = { startDate, weeks ->
                vm.updateSemesterSettings(settingsTarget.id, startDate, weeks)
                pendingSettings = null
            },
            onDismiss = { pendingSettings = null },
        )
    }

    if (showCreateDialog) {
        CreateSemesterDialog(
            semesters = semesters,
            courseCount = { id -> counts[id] },
            onCreate = { name, start ->
                showCreateDialog = false
                vm.recreateSemester(name, start)
            },
            onDismiss = { showCreateDialog = false },
        )
    }
}

/**
 * 学期设置卡：一次改两件事——开学日期（年/月/日三列滚轮）和教学周数（1..[MAX_SEMESTER_WEEKS]）。
 *
 * 逐学期设而不是全局一个默认值：秋季学期常常排到 21-25 周，春季学期 20 周就够，
 * 学期之间不该互相迁就。课程数据不动——周次表达式按新周数重新求值即可。
 * 开学日期只影响「今天是第几周」的推算，同样不动课程。
 */
@Composable
private fun SemesterSettingsDialog(
    semester: Semester,
    onSave: (startDate: LocalDate, weeks: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val weeks = remember { (1..MAX_SEMESTER_WEEKS).toList() }
    var pickWeeks by remember { mutableStateOf(semester.totalWeeks.coerceIn(1, MAX_SEMESTER_WEEKS)) }

    // 年份范围与「开学日期」页保持一致：当前年份前后各 4 年。
    val baseYear = LocalDate.now().year
    val years = remember(baseYear) { (baseYear - 4..baseYear + 4).toList() }
    var pickYear by remember { mutableStateOf(semester.startDate.year.coerceIn(years.first(), years.last())) }
    var pickMonth by remember { mutableStateOf(semester.startDate.monthValue) }
    var pickDayRaw by remember { mutableStateOf(semester.startDate.dayOfMonth) }
    // 换月后 31 号可能不存在：滚轮按当月天数截断，不回头改 state（否则会在重组里反复写值）。
    val daysInMonth = YearMonth.of(pickYear, pickMonth).lengthOfMonth()
    val pickDay = pickDayRaw.coerceIn(1, daysInMonth)
    val pickDate = LocalDate.of(pickYear, pickMonth, pickDay)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                Text(
                    text = "学期设置",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    // 学年 + 第几学期一起给全：只写「第1学期」看不出是哪一年。
                    text = "${academicYear(semester)}学年 ${semesterLabel(semester.name)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )

                Spacer(Modifier.height(16.dp))
                FieldLabel("开学日期")
                Spacer(Modifier.height(8.dp))
                WheelFrame(itemHeight = 44.dp) {
                    WheelColumn(
                        values = years.map { "${it}年" },
                        initialIndex = years.indexOf(pickYear),
                        onSelect = { pickYear = years[it] },
                        modifier = Modifier.weight(1f),
                        itemHeight = 44.dp,
                    )
                    WheelColumn(
                        values = (1..12).map { "${it}月" },
                        initialIndex = pickMonth - 1,
                        onSelect = { pickMonth = it + 1 },
                        modifier = Modifier.weight(1f),
                        itemHeight = 44.dp,
                    )
                    // 换月后天数会变，只重建「日」这一列，不打断年、月两列。
                    key(daysInMonth) {
                        WheelColumn(
                            values = (1..daysInMonth).map { "${it}日" },
                            initialIndex = pickDay - 1,
                            onSelect = { pickDayRaw = it + 1 },
                            modifier = Modifier.weight(1f),
                            itemHeight = 44.dp,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                FieldLabel("教学周数")
                Spacer(Modifier.height(8.dp))
                WheelFrame(itemHeight = 44.dp) {
                    WheelColumn(
                        values = weeks.map { "$it 周" },
                        initialIndex = pickWeeks - 1,
                        onSelect = { pickWeeks = weeks[it] },
                        modifier = Modifier.fillMaxWidth(),
                        itemHeight = 44.dp,
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(
                        text = "取消",
                        container = Color.Transparent,
                        content = TextSecondary,
                        border = BorderStroke(1.dp, Divider),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        onClick = { onSave(pickDate, pickWeeks) },
                        shape = RoundedCornerShape(percent = 50),
                        color = InteractionInk,
                        contentColor = Color.White,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "保存",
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

/** 弹窗里的小节标题：开学日期 / 教学周数。 */
@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = TextPrimary,
    )
}

/**
 * 学期卡片视觉参数：参考「圆角描边卡片 + 角标」款式，配色保持 app 的黑白灰。
 * 描边压在卡边线上：当前学期粗一档，其余细一档。
 */
private val CardCorner = 22.dp
private val CardOutlineCurrent = 2.5.dp
private val CardOutlineDefault = 1.2.dp
private val CardInk = Color(0xFF17191D)

/** 卡片总高：标题 + 信息行 + 底部「更改」胶囊，角标叠在右下角。 */
private val SemesterCardHeight = 120.dp

/**
 * 一张学期卡片：大圆角 + 黑描边 + 白卡面。
 *
 * 左上学期名，信息行灰色小字；左下「更改」描边胶囊（铅笔图标）直达学期设置；
 * 当前学期在右下角叠一枚黑底白字角标（左上角大圆角，像折角标签一样贴住卡角），
 * 描边粗细也跟着差一档。管理模式下右上角出现圆形删除钮，点卡片不再切学期。
 */
@Composable
private fun SemesterCard(
    semester: Semester,
    isCurrent: Boolean,
    managing: Boolean,
    onSwitch: () -> Unit,
    onDelete: () -> Unit,
    onEditWeeks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val outlineWidth = if (isCurrent) CardOutlineCurrent else CardOutlineDefault

    Box(
        modifier = modifier
            .height(SemesterCardHeight)
            .clip(RoundedCornerShape(CardCorner))
            .background(Color.White)
            .border(outlineWidth, CardInk, RoundedCornerShape(CardCorner))
            // 管理模式下点卡片不再切学期，避免和右上角按钮抢手势、误切。
            .clickable(enabled = !managing, onClick = onSwitch),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 16.dp),
        ) {
            Text(
                text = semesterLabel(semester.name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = CardInk,
                maxLines = 1,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = "${semester.startDate.monthValue}月${semester.startDate.dayOfMonth}日开学 · 共${semester.totalWeeks}周",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 左下「更改」：描边胶囊 + 铅笔图标，任何模式都能进学期设置。
        Surface(
            onClick = onEditWeeks,
            shape = RoundedCornerShape(percent = 50),
            color = Color.Transparent,
            contentColor = CardInk,
            border = BorderStroke(1.dp, CardInk),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier.padding(start = 11.dp, end = 13.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "更改",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // 当前学期角标：黑底白字贴住右下角，左上角大圆角做出「折角标签」的样子；
        // 角标盖住描边拐角，与参考款式一致（标签与卡边融为一体）。管理模式下也常驻显示。
        if (isCurrent) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .clip(RoundedCornerShape(topStart = 16.dp))
                    .background(CardInk)
                    .padding(start = 13.dp, end = 12.dp, top = 6.dp, bottom = 7.dp),
            ) {
                Text(
                    text = "当前学期",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                )
            }
        }

        if (managing) {
            // 右上角圆形「删除」：白底描边，红色图标，危险感由颜色给。
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 10.dp, top = 10.dp)
                    .size(ManageButtonSize)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color.White)
                    .border(1.dp, Divider, RoundedCornerShape(percent = 50))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "删除学期",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(ManageIconSize),
                )
            }
        }
    }
}

/** 管理模式下两颗圆钮的尺寸与图标尺寸：必须一致，否则大小看着不齐。 */
private val ManageButtonSize = 32.dp
private val ManageIconSize = 16.dp

private fun semesterLabel(name: String): String {
    val index = name.indexOf("第")
    return if (index >= 0) name.substring(index).trim() else name
}

/**
 * 按「2026-2027」这样的学年分组：学年之间保持传入顺序（新→旧），
 * 同一学年内按第几学期升序——一行两张时第1学期在左、第2学期在右。
 */
private fun semesterGroups(semesters: List<Semester>): List<Pair<String, List<Semester>>> {
    val map = LinkedHashMap<String, MutableList<Semester>>()
    semesters.forEach { item ->
        map.getOrPut(academicYear(item)) { mutableListOf() }.add(item)
    }
    return map.map { (year, list) ->
        year to list.sortedWith(compareBy({ termIndex(it) }, { it.startDate }))
    }
}

/** 学期序号：优先认名字里的「第1/第2（一/二）学期」，认不出来再按开学月份推。 */
private fun termIndex(semester: Semester): Int {
    Regex("""第\s*([一二两12])\s*学期""").find(semester.name)?.let { match ->
        return when (match.groupValues[1]) {
            "二", "两", "2" -> 2
            else -> 1
        }
    }
    return if (semester.startDate.monthValue >= 8) 1 else 2
}

private fun academicYear(semester: Semester): String {
    Regex("(\\d{4})\\s*[-–—]\\s*(\\d{4})").find(semester.name)?.let {
        return "${it.groupValues[1]}-${it.groupValues[2]}"
    }
    val year = semester.startDate.year
    val start = if (semester.startDate.monthValue >= 8) year else year - 1
    return "$start-${start + 1}"
}

