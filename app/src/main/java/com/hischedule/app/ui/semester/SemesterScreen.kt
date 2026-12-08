package com.hischedule.app.ui.semester

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.CardActionDock
import com.hischedule.app.ui.components.CreateSemesterSheet
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.PillButton
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.OnInteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.YearMonth

/**
 * 课表页（数据层仍是一「学期」一条）：按学年分组列出所有课表，点整行切换，「管理」里可以删除。
 *
 * 新建走底部「新建课表」面板，建完自动切过去。同一个学期只能有一张课表：
 * 选中的学期已经有了就不创建，弹一张卡片让用户先把旧的删掉——
 * 不替用户「重建」，因为重建会连带删掉整张课表的课程，那一步必须由用户自己走。
 */
@Composable
fun SemesterScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
) {
    // 学期列表为 null 表示还在从库里读；这一页是用户点进来的二级页，读的这会儿已经过了，
    // 兜底当成空列表处理即可（列表本身是响应式的，读到后自然会刷新）。
    val semesters by vm.semesters.collectAsState()
    val semesterList = semesters.orEmpty()
    val semester by vm.currentSemester.collectAsState(initial = null)
    var managing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Semester?>(null) }
    // 管理模式下点「设置」的目标学期：开学日期与教学周数都在这个弹窗里改。
    var pendingSettings by remember { mutableStateOf<Semester?>(null) }
    // 点「新建课表」直接弹选择面板：只建空课表，不再有「教务 / 手动」二选一。
    var showCreateDialog by remember { mutableStateOf(false) }
    // 点「创建」时撞上已存在的学期：记下它的名字，弹卡片说明（空则表示不弹）。
    var existingSemesterName by remember { mutableStateOf<String?>(null) }
    // 课程数只在删除确认 / 覆盖提示里用（卡片上不再显示有几门课）。
    // 直接订阅响应式 Flow：删课、重建学期后数字立即刷新，不会停在旧值。
    val counts by vm.courseCounts.collectAsState(initial = emptyMap())

    // 把最后一个学期也删掉后，管理模式没有对象可管，顶栏还挂着「完成」很奇怪——
    // 这时自动收回来。除此之外都停在管理模式里，方便连删。
    LaunchedEffect(semesterList.isEmpty()) {
        if (semesterList.isEmpty()) managing = false
    }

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
                    top = 8.dp,
                    bottom = 24.dp,
                ),
            ) {
                if (semesterList.isEmpty()) {
                    item {
                        // 空态收进一张白卡：原来是裸文字浮在浅灰底上，和下面的卡片语言断开了。
                        SettingsCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "还没有课表",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "点下方「新建课表」先建一张空课表，" +
                                        "课程可以手动添加，也可以在课表页从教务导入。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp,
                                )
                            }
                        }
                        Spacer(Modifier.height(SettingsStyle.CardGap))
                    }
                }

                val groups = semesterGroups(semesterList)
                groups.forEach { (year, list) ->
                    // 一学年一张卡：学年当卡外的小标题，学期是卡内的一行，行间一条发丝线。
                    // 之前是两列半宽卡，只有一个学期时右边半屏全空，且卡内塞不下第二行信息。
                    item(key = "card-$year") {
                        SettingsCard(title = "${year}学年") {
                            list.forEachIndexed { index, item ->
                                if (index > 0) SettingsDivider()
                                SemesterRow(
                                    semester = item,
                                    isCurrent = item.id == semester?.id,
                                    managing = managing,
                                    onSwitch = {
                                        if (!managing && item.id != semester?.id) vm.switchSemester(item.id)
                                    },
                                    onDelete = { pendingDelete = item },
                                    onEditSettings = { pendingSettings = item },
                                )
                            }
                        }
                        Spacer(Modifier.height(SettingsStyle.CardGap))
                    }
                }
            }

        // 底部「新建课表」：和卡片同宽的白卡按钮（顶栏之外唯一的行动入口），
        // 下面那道渐变让内容从按钮背后淡出，和添加课程页同一颗。
        //
        // 管理模式里收起来：这时页面上的动作是「删」「改设置」，留着这颗新建按钮，
        // 既和行内的按钮抢视线，也容易被当成「管理」的一部分误点。
        // 进出用同一条短滑淡，跟页面里其他二级动作一致，不做突兀的硬切。
        AnimatedVisibility(
            visible = !managing,
            enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 3 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { it / 3 },
        ) {
            CardActionDock(
                text = "新建课表",
                icon = Icons.Outlined.Add,
                onClick = { showCreateDialog = true },
            )
        }
    }

    val target = pendingDelete
    if (target != null) {
        val isCurrentTarget = target.id == semester?.id
        val remain = semesterList.filter { it.id != target.id }
        val nextName = remain.firstOrNull()?.name
        val courseCount = counts[target.id]
        // app 自绘确认卡：白底圆角 + 黑/红胶囊按钮，不再用 Material 的 AlertDialog。
        Dialog(onDismissRequest = { pendingDelete = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = AppSurface,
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
                            courseCount == null || courseCount == 0 -> "这张课表下还没有课程。"
                            else -> "这张课表下的 $courseCount 门课程会一并删除，且不可恢复。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            nextName == null && isCurrentTarget ->
                                "这是最后一张课表，删除后课表会变空，需要重新创建。"
                            nextName == null -> "这是最后一张课表，删除后需要重新创建。"
                            isCurrentTarget -> "这是当前课表，删除后会自动切换到「$nextName」。"
                            else -> "当前课表不受影响。"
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
                                // 只关弹窗，不退出管理模式：删学期常常是连删几个，
                                // 每删一张就得重新点「管理」太啰嗦。要退出自己点「完成」。
                                pendingDelete = null
                            },
                            shape = RoundedCornerShape(percent = 50),
                            color = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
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
        CreateSemesterSheet(
            onCreate = { name, start ->
                val existing = semesterList.firstOrNull { it.name == name }
                if (existing != null) {
                    // 已存在的学期不能创建、也不能偷偷重建：面板留着，用户可以先换个学期，
                    // 或者退出面板去「管理」里删掉旧的。
                    existingSemesterName = existing.name
                } else {
                    showCreateDialog = false
                    vm.addSemester(name, start)
                }
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    // 创建按钮撞到已存在学期时的说明卡：只解释、不提供「重建」，删除入口在「管理」里。
    val blockedName = existingSemesterName
    if (blockedName != null) {
        Dialog(onDismissRequest = { existingSemesterName = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = AppSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                    // 整张卡只留两句居中的话：说清「已经有了」和「先删再建」，
                    // 不再补一行小字解释删除会连带删课——那个确认在删除弹窗里已经说过一次。
                    Text(
                        text = "课表已存在",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "「$blockedName」已经存在，请先删除后再创建。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(20.dp))
                    Surface(
                        onClick = { existingSemesterName = null },
                        shape = RoundedCornerShape(percent = 50),
                        color = InteractionInk,
                        contentColor = OnInteractionInk,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "知道了",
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

    // 年份范围与「创建学期」「开学日期」保持一致：当前年份前后各 10 年。
    val baseYear = LocalDate.now().year
    val years = remember(baseYear) { (baseYear - 10..baseYear + 10).toList() }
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
            color = AppSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                Text(
                    text = "课表设置",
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
                        contentColor = OnInteractionInk,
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
 * 课表行：一张按学年分组的卡里，一个学期（也就是一张课表）占一行。
 *
 * 左边两行字（学期名 + 「X月X日开学 · 共N周」），右边一颗 32dp 圆钮。
 * 点整行切换课表，点圆钮进课表设置；顶栏「管理」之后圆钮原地变红垃圾桶，
 * 同一颗、同一个位置 —— 手不用为「改」和「删」记两处。
 *
 * 当前课表的标记改成课名后面那枚小黑胶囊：比原来压在卡角的黑角块轻得多，
 * 也不会挡住描边拐角。
 */
@Composable
private fun SemesterRow(
    semester: Semester,
    isCurrent: Boolean,
    managing: Boolean,
    onSwitch: () -> Unit,
    onDelete: () -> Unit,
    onEditSettings: () -> Unit,
) {
    val deleting = managing
    val actionColor = if (deleting) MaterialTheme.colorScheme.error else CardInk

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SemesterRowMinHeight)
            // 管理模式下点行不再切学期：和圆钮抢手势，容易误切。
            .clickable(enabled = !managing, onClick = onSwitch)
            .padding(start = SettingsStyle.RowPaddingStart, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = semesterLabel(semester.name),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = CardInk,
                    maxLines = 1,
                )
                if (isCurrent) {
                    Spacer(Modifier.width(6.dp))
                    CurrentSemesterBadge()
                }
            }
            Spacer(Modifier.height(3.dp))
            // 全宽之后日期和周数能并回一行；原来半宽卡放不下，只能拆成两行。
            Text(
                text = "${semester.startDate.monthValue}月${semester.startDate.dayOfMonth}日开学" +
                    " · 共${semester.totalWeeks}周",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        // 圆钮用 Box + clickable 而不是 Surface(onClick)：后者会把触控区撑到 48dp，
        // 行高会被它顶开，圆也不再是 32dp。
        Box(
            modifier = Modifier
                .size(CardActionSize)
                .clip(RoundedCornerShape(percent = 50))
                .background(AppSurface)
                .border(1.dp, actionColor, RoundedCornerShape(percent = 50))
                .clickable(onClick = if (deleting) onDelete else onEditSettings),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (deleting) Icons.Outlined.DeleteOutline else Icons.Outlined.Edit,
                contentDescription = if (deleting) "删除课表" else "课表设置",
                tint = actionColor,
                modifier = Modifier.size(CardActionIconSize),
            )
        }
    }
}

/** 「当前」小标：黑底白字，和课程详情卡的性质标签同一档大小。 */
@Composable
private fun CurrentSemesterBadge() {
    Box(
        modifier = Modifier
            .height(18.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(CardInk)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = "当前",
            fontSize = 11.sp,
            // 只写 fontSize 会继承正文的 24sp 行高，胶囊变成 28dp，比标题行还高，
            // 把当前学期那行（连同卡片）顶高 4dp。显式给一行紧的行高，和其它行齐平。
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            color = AppSurface,
        )
    }
}

/** 行最小高度：16sp 标题 + 11sp 副信息 + 上下各 12dp，够两行字站稳。 */
private val SemesterRowMinHeight = 62.dp

/** 卡片里的重色：标题、当前标记、圆钮描边共用，和全局 ink 同值。 */
private val CardInk: Color
    @Composable get() = InteractionInk

/** 行尾圆钮的直径与图标尺寸。 */
private val CardActionSize = 32.dp
private val CardActionIconSize = 16.dp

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

