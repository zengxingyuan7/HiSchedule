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
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gdou.schedule.domain.MAX_SEMESTER_WEEKS
import com.gdou.schedule.domain.Semester
import com.gdou.schedule.domain.currentTeachingWeek
import com.gdou.schedule.ui.ScheduleViewModel
import com.gdou.schedule.ui.components.CreateSemesterDialog
import com.gdou.schedule.ui.components.CurrentBadge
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
    val previewWeek = currentTeachingWeek(semester.copy(startDate = pickDate))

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
                    text = semesterLabel(semester.name),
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

                Spacer(Modifier.height(12.dp))
                // 固定高度提示位：日期推算结果和周数警告都放这里，文案切换不会把弹窗撑来撑去。
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = if (previewWeek == null) "按这个开学日期，今天还没开学。"
                        else "按这个开学日期，今天是第 $previewWeek 周。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    if (pickWeeks < semester.totalWeeks) {
                        Text(
                            text = "超出 $pickWeeks 周的课程会看不到。",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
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
 * 文件夹「标签」的高度、本体圆角，以及标签左右两肩的圆弧半径。
 * 标签两肩用同一个半径（左肩也走 [FolderShoulderRadius]），标签自己左右对称；
 * 本体四个角仍是 [FolderRadius]。
 */
private val FolderTabHeight = 16.dp
private val FolderRadius = 16.dp
private val FolderShoulderRadius = 8.dp

/** 标签占卡片宽度的比例：经典文件夹的标签大约占左边一半。 */
private const val FolderTabWidthRatio = 0.55f

/** 文件夹描边：当前学期画粗一档，其余细一档，都是黑色描边 + 白色卡面。 */
private val FolderOutlineCurrent = 2.dp
private val FolderOutlineDefault = 1.2.dp

/** 卡片总高：标签 16 + 文件夹本体；本体里要放下「第N学期 / 开学日期 / 共N周」三行。 */
private val FolderCardHeight = 116.dp

/**
 * 一张学期卡片：整体就是一枚文件夹——顶部左侧伸出「耳朵」，下面是本体，文字写在本体里。
 *
 * 卡面是白色，只有一圈黑色描边；当前学期描边更粗一档，其余更细。
 * 管理模式下右上角出现圆形「设置」（改开学日期与教学周数），右下角是同样样式的删除钮，两者同为 32dp。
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
    val outlineWidth = if (isCurrent) FolderOutlineCurrent else FolderOutlineDefault
    val titleColor = Color(0xFF17191D)
    val subColor = TextSecondary

    Box(
        modifier = modifier
            .height(FolderCardHeight)
            // 把卡片裁成文件夹形状：点击时的灰色反馈也只在卡片里亮，
            // 不会在标签右侧的空白处渲成一块方角灰。
            .clip(FolderShape)
            // 文件夹轮廓是一条连续路径：白底 + 黑描边，不像两个形状拼起来。
            .drawBehind {
                val outline = outlineWidth.toPx()
                val folder = folderPath(
                    width = size.width,
                    height = size.height,
                    // 描边压在线中心，轮廓整体内收半个线宽，避免边缘被裁掉一半。
                    inset = outline / 2f,
                    radius = FolderRadius.toPx(),
                    shoulderRadius = FolderShoulderRadius.toPx(),
                    tabHeight = FolderTabHeight.toPx(),
                    tabWidth = size.width * FolderTabWidthRatio,
                )
                drawPath(folder, Color.White)
                drawPath(folder, Color(0xFF17191D), style = Stroke(width = outline))
            }
            // 管理模式下点卡片不再切学期，避免和右上角按钮抢手势、误切。
            .clickable(enabled = !managing, onClick = onSwitch),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, end = 12.dp, top = FolderTabHeight + 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = semesterLabel(semester.name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // 光靠描边粗一档分不出「当前」，直接在名字后面挂个黑底小胶囊：
                // 管理模式下右上角是齿轮，那颗标签就收起来免得撞在一起。
                if (isCurrent && !managing) {
                    Spacer(Modifier.width(6.dp))
                    CurrentBadge()
                }
            }
            Spacer(Modifier.height(5.dp))
            // 开学日期与周数分行写：窄卡片里挤成一行会折行，两行各自完整。
            Text(
                text = "${semester.startDate.monthValue}月${semester.startDate.dayOfMonth}日开学",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                color = subColor,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "共${semester.totalWeeks}周",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                color = subColor,
                maxLines = 1,
            )
        }

        if (managing) {
            // 右上角圆形「设置」：白底描边，点开教学周数（上限 25 周）。与删除钮同尺寸 32dp。
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 10.dp, top = FolderTabHeight + 10.dp)
                    .size(ManageButtonSize)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color.White)
                    .border(1.dp, Divider, RoundedCornerShape(percent = 50))
                    .clickable(onClick = onEditWeeks),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "学期设置",
                    tint = TextPrimary,
                    modifier = Modifier.size(ManageIconSize),
                )
            }

            // 右下角的删除：与设置钮同一套样式（白底 + 描边），只把图标换成红色，危险感由颜色给。
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 10.dp)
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

/**
 * 文件夹外轮廓，一条连续路径（顺时针）：左肩 → 标签顶边 → 右肩（两段同半径反向圆弧）→
 * 本体顶边 → 本体四角（[radius]）→ 沿左侧回到起点。
 *
 * 左右两肩同半径，标签自己是对称的；凸起只比本体顶边高出一点点，
 * 看上去是一块卡片上沿轻轻起了一道折，而不是两个形状拼在一起。
 */
private fun folderPath(
    width: Float,
    height: Float,
    inset: Float,
    radius: Float,
    shoulderRadius: Float,
    tabHeight: Float,
    tabWidth: Float,
): Path {
    val left = inset
    val top = inset
    val right = width - inset
    val bottom = height - inset
    val tabRight = left + tabWidth
    val r = radius
    val s = shoulderRadius
    val baseTop = top + tabHeight
    return Path().apply {
        moveTo(left, bottom - r)
        lineTo(left, top + r)
        // 左肩与本体同半径（16dp），左上角和左下、右下保持同一套圆角语言。
        quadraticTo(left, top, left + r, top)
        lineTo(tabRight - s, top)
        quadraticTo(tabRight, top, tabRight, top + s)
        lineTo(tabRight, baseTop - s)
        quadraticTo(tabRight, baseTop, tabRight + s, baseTop)
        lineTo(right - r, baseTop)
        quadraticTo(right, baseTop, right, baseTop + r)
        lineTo(right, bottom - r)
        quadraticTo(right, bottom, right - r, bottom)
        lineTo(left + r, bottom)
        quadraticTo(left, bottom, left, bottom - r)
        close()
    }
}

/**
 * 文件夹形状的剪裁器：和 [folderPath] 画出来的轮廓完全一致。
 * 卡片先用它 clip 再挂 clickable，点击反馈才会服帖在文件夹里，而不是铺满整个矩形。
 */
private object FolderShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = with(density) {
            folderPath(
                width = size.width,
                height = size.height,
                inset = 0f,
                radius = FolderRadius.toPx(),
                shoulderRadius = FolderShoulderRadius.toPx(),
                tabHeight = FolderTabHeight.toPx(),
                tabWidth = size.width * FolderTabWidthRatio,
            )
        }
        return Outline.Generic(path)
    }
}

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

