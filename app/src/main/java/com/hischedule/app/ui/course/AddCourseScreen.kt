package com.hischedule.app.ui.course

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.findCourseConflicts
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.FormRow
import com.hischedule.app.ui.components.InlineTextField
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.SheetHeader
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.courseColor
import kotlinx.coroutines.delay

private val DAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 未选中的格子 / 胶囊底色：中性浅灰，和设置页、详情卡是同一档。 */
private val CellIdle = Color(0xFFF3F4F6)

/** 冲突提醒的浅暖底与字色：比错误红温和，又能在纯白表单里被一眼看到。 */
private val WarnBg = Color(0xFFFDF4E3)
private val WarnInk = Color(0xFF8A5B12)

/**
 * 一个上课时间：星期 + 起止节次。
 * 「增加上课时间」加出来的额外时间段还可以有自己的周次 / 地点 / 老师；
 * 留空时保存会继承主表单里的对应值。
 */
private data class TimeSlot(
    val day: Int = 0,
    val start: Int = 0,
    val end: Int = 0,
    val weeksExpr: String = "",
    val location: String = "",
    val teacher: String = "",
)

/** 节数还没选过：新增时段的初始状态，day / start / end 都是 0。 */
private val TimeSlot.isUnset: Boolean
    get() = day == 0 || start == 0 || end == 0

private fun TimeSlot.label(): String {
    val from = minOf(start, end)
    val to = maxOf(start, end)
    return if (from == to) "${DAY_LABELS[day - 1]} 第${from}节"
    else "${DAY_LABELS[day - 1]} 第${from}-${to}节"
}

/**
 * 手动添加 / 修改课程：整页表单，顶部「保存」。
 *
 * 两个字段用底部面板选：
 * - 课程周期 → 周次多选面板（单周 / 双周 / 全选三个快捷项 + 逐周点选），
 *   选中集合写成 `1-16周(单)` 这种表达式，任意跳周都能存下来；
 * - 课程节数 → 三列滚轮（星期 / 开始节 / 结束节），和开学日页同一套滚轮组件。
 *
 * [editingId] 不为空时进入「课程详情」模式：同名课的全部时段都取出来逐段展示，
 * 字段预填，可删时段、可加时段、可删整门课；保存时按行 id 对齐更新 / 新增 / 删除。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCourseScreen(
    vm: ScheduleViewModel,
    editingId: Long? = null,
    onBack: () -> Unit,
) {
    val semester by vm.currentSemester.collectAsState(initial = null)
    val settings by vm.settings.collectAsState()
    // 打开任何底部面板前先收键盘、清焦点：
    // - 键盘还开着时面板和输入法窗口同时做动画，页面每帧都在重排，非常卡；
    // - 不清焦点的话，面板「取消」后焦点还在输入框上，键盘又会弹出来。
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    fun closeIme() {
        keyboard?.hide()
        focusManager.clearFocus(force = true)
    }
    val totalWeeks = semester?.totalWeeks ?: DEFAULT_SEMESTER_WEEKS
    // 节次上限跟着当前作息表走：换了一套 12 节的作息，滚轮也能选到第 12 节。
    val periodCount = settings.periodTimes.size.coerceAtLeast(1)

    val courses by vm.courses.collectAsState()
    val editingCourse = remember(courses, editingId) {
        editingId?.let { id -> courses.firstOrNull { it.id == id } }
    }
    // 同一门课的多个时段是同名多行：修改时把整叠都取出来，按时间排序后逐段展示，
    // 和添加页的时段列表是同一套结构——每个时段都能看全、能删。
    val editingRows = remember(courses, editingId) {
        editingCourse?.let { base ->
            courses
                .filter { it.semesterId == base.semesterId && it.name == base.name }
                .sortedWith(compareBy({ it.dayOfWeek }, { it.startPeriod }))
        }.orEmpty()
    }

    // 从详情卡进来时只编辑点中的那一段：其他时段不进表单，但保存时要原样带回，
    // 少带一段就等于静默删掉（saveCourseSlots 会清掉不在保留名单里的同名行）。
    val focusIndex = remember(editingRows, editingId) {
        editingRows.indexOfFirst { it.id == editingId }
    }
    val hiddenRows = remember(editingRows, focusIndex) {
        editingRows.filterIndexed { index, _ -> index != focusIndex }
    }

    var name by remember(editingId) { mutableStateOf(editingCourse?.name.orEmpty()) }
    // 每个时段自带周次 / 节数 / 教室 / 老师；默认只有一个时段，点底部横幅增加。
    val slots = remember(editingId, editingRows) {
        mutableStateListOf<TimeSlot>().apply {
            val focus = editingRows.getOrNull(focusIndex)
            when {
                focus != null -> add(
                    TimeSlot(focus.dayOfWeek, focus.startPeriod, focus.endPeriod, focus.weeksExpr, focus.location, focus.teacher),
                )
                editingRows.isEmpty() -> add(TimeSlot())
                else -> editingRows.forEach {
                    add(TimeSlot(it.dayOfWeek, it.startPeriod, it.endPeriod, it.weeksExpr, it.location, it.teacher))
                }
            }
        }
    }
    // 每个时段对应的数据库行 id：null 表示这轮新加的时段，保存时按插入处理。
    // 与 [slots] 同步增删，索引一一对应。
    val slotIds = remember(editingId, editingRows) {
        mutableStateListOf<Long?>().apply {
            val focus = editingRows.getOrNull(focusIndex)
            when {
                focus != null -> add(focus.id)
                editingRows.isEmpty() -> add(null)
                else -> editingRows.forEach { add(it.id) }
            }
        }
    }
    // 时段号按「整门课的第几段」算，不按页面里的第几个块：
    // 只展示点中的那一段时，标题仍然要说出它在整门课里的位置。
    val slotNumbers = remember(editingId, editingRows) {
        mutableStateListOf<Int>().apply {
            val focus = editingRows.getOrNull(focusIndex)
            when {
                focus != null -> add(focusIndex + 1)
                editingRows.isEmpty() -> add(1)
                else -> editingRows.indices.forEach { add(it + 1) }
            }
        }
    }
    // 删除整门课要走确认：所有时段一次清空，别让手滑直接删没。
    var confirmDeleteCourse by remember { mutableStateOf(false) }
    // 删除单个时段同样先确认：记下要删的时段下标，确认后才从列表里移除。
    var pendingDeleteSlot by remember { mutableStateOf<Int?>(null) }
    // 保存前撞课确认：有冲突时不直接落库，先弹一张卡问一句。
    var pendingConflictSave by remember { mutableStateOf(false) }

    // 课表里已经用过的地点 / 老师：出现次数多的排前面。点候选直接填进输入框，不用每次手打。
    // 候选只来自当前学期的课程：删掉某门课，它的地点和老师也就跟着消失。
    val knownNames = remember(courses) { orderedValues(courses.map { it.name }) }
    val knownLocations = remember(courses) { orderedValues(courses.map { it.location }) }
    val knownTeachers = remember(courses) { orderedValues(courses.map { it.teacher }) }
    // 哪个时段的地点 / 老师候选展开了（同一时间只开一个，互斥）。
    var locationHintsFor by remember { mutableStateOf<Int?>(null) }
    var teacherHintsFor by remember { mutableStateOf<Int?>(null) }
    // 课程名称的候选：名称是整张表单共用的，一个开关就够。
    var showNameHints by remember { mutableStateOf(false) }

    // 哪个时段正在弹周数 / 节数选择面板（null = 没有面板）。
    var pickWeeksFor by remember { mutableStateOf<Int?>(null) }
    var pickSlotFor by remember { mutableStateOf<Int?>(null) }

    // 与已有课程时间冲突：同一天 + 节次相交 + 周次有交集。表单里不再常驻提示，
    // 只在点保存时弹一次确认——录课过程中反复弹出反而吵。
    // 教务排课本来就允许重叠（比如重修插班），所以只确认、不拦死。
    // 修改模式下同一门课的全部时段都从对比里排除：自己和自己不算冲突。
    val conflictSlots = slots.toList()
    val editedIds = slotIds.filterNotNull().toSet()
    val conflicts = remember(courses, conflictSlots, semester, editingId, totalWeeks, editedIds) {
        if (semester == null || conflictSlots.isEmpty()) {
            emptyList()
        } else {
            conflictSlots.flatMapIndexed { index, slot ->
                // 空表达式在 parse 里会兜底成「全部周」，没选周次的时段先不算冲突。
                val slotWeeks = if (slot.weeksExpr.isBlank()) {
                    emptySet()
                } else {
                    WeekExpression.parse(slot.weeksExpr, totalWeeks)
                }
                if (slot.isUnset || slotWeeks.isEmpty()) {
                    emptyList()
                } else {
                    findCourseConflicts(
                        courses = courses,
                        dayOfWeek = slot.day,
                        startPeriod = slot.start,
                        endPeriod = slot.end,
                        weeks = slotWeeks,
                        totalWeeks = totalWeeks,
                        excludeId = editingId,
                        excludeIds = editedIds,
                    ).map { index to it }
                }
            }.distinctBy { it.second.course.id }
        }
    }

    // 每个时段都得选好周次和节数才能存：空周次的课保存后任何一周都不显示，
    // 没选节数的时段则连「哪天上课」都没有。
    // 不要求已有学期：还没导入课表时也能手动添加，保存时由 ViewModel 自动建兜底学期。
    // 详情卡进来时可以把当前时段删掉，剩下的隐藏时段仍要原样带回，
    // 所以表单空了但还有别的时段时也允许保存（manual 添加仍要求至少一个时段）。
    val canSave = name.isNotBlank() &&
        (slots.isNotEmpty() || hiddenRows.isNotEmpty()) &&
        slots.all { !it.isUnset && it.weeksExpr.isNotBlank() }

    fun saveNow() {
        if (editingCourse != null) {
            // 修改模式：表单里只有被点中的那一段（或用户新加的段）。
            // 其他时段不展示、也不能丢：从库里原样带回，一起交给 ViewModel 对齐。
            val edited = slots.map { s ->
                editingCourse.copy(
                    name = name.trim(),
                    teacher = s.teacher.trim(),
                    location = s.location.trim(),
                    colorArgb = courseColor(name.trim()),
                    weeksExpr = s.weeksExpr,
                    dayOfWeek = s.day,
                    startPeriod = s.start,
                    endPeriod = s.end,
                )
            }
            val untouched = hiddenRows.filter { row -> slotIds.none { it == row.id } }
            vm.saveCourseSlots(
                originalName = editingCourse.name,
                originalIds = slotIds.toList() + untouched.map { it.id },
                courses = edited + untouched,
            ) { onBack() }
            return
        }
        // 学期可能还不存在（没导入过课表）：semesterId 先传空串，
        // ViewModel 保存时会自动建一个兜底学期并写入正确的 id。
        vm.addCourses(slots.map { slot ->
            Course(
                semesterId = semester?.id ?: "",
                name = name.trim(),
                teacher = slot.teacher.trim(),
                location = slot.location.trim(),
                colorArgb = courseColor(name.trim()),
                weeksExpr = slot.weeksExpr,
                dayOfWeek = slot.day,
                startPeriod = slot.start,
                endPeriod = slot.end,
            )
        })
        onBack()
    }

    // 撞课时不直接落库：先弹一张确认卡把冲突摆到眼前，用户点「仍然保存」才真写进去。
    // 只靠表单里那行暖色提示不够——它在时段卡下方，手指在右上角点保存时很容易整条错过。
    fun save() {
        if (conflicts.isNotEmpty()) {
            pendingConflictSave = true
        } else {
            saveNow()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = if (editingCourse != null) "课程详情" else "添加课程",
            onBack = onBack,
            actionText = "保存",
            actionEnabled = canSave,
            onAction = { save() },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .imePadding(),
        ) {
            FormRow(label = "课程名称") {
                InlineTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "请输入添加的课程名称",
                    valueColor = TextSecondary,
                    // 聚焦输入框（键盘弹起）就收起候选，和展开候选先收键盘互为反向。
                    modifier = Modifier.weight(1f).onFocusChanged {
                        if (it.isFocused) showNameHints = false
                    },
                )
                HintArrow(expanded = showNameHints) {
                    showNameHints = !showNameHints
                    if (showNameHints) {
                        // 展开已有课程候选就收键盘：用户点箭头是去选，不是继续打字。
                        closeIme()
                        locationHintsFor = null
                        teacherHintsFor = null
                    }
                }
            }
            if (showNameHints) {
                SuggestionChips(
                    items = knownNames.filter { it != name.trim() },
                    emptyHint = if (knownNames.isEmpty()) "课表里还没有课程，直接输入即可"
                    else "没有匹配的课程，直接输入即可",
                    onPick = {
                        name = it
                        showNameHints = false
                    },
                )
            }

            Spacer(Modifier.height(12.dp))
            GroupDivider()
            Spacer(Modifier.height(12.dp))

            // 每个时段一块：周期 / 节数 / 教室 / 老师，块之间一条分割线。
            // 只有一段时不需要「时段1」这种编号，整块时段头都不画。
            slots.forEachIndexed { index, slot ->
                if (index > 0) {
                    Spacer(Modifier.height(12.dp))
                    GroupDivider()
                    Spacer(Modifier.height(12.dp))
                }

                // 多段（或编辑时只展示一段、其余被折叠）才需要时段头。
                if (slots.size > 1 || hiddenRows.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
                            // 时段头高度定死：删除胶囊比文字行高，多段时每行的标题高度一致。
                            .heightIn(min = SLOT_HEADER_HEIGHT),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 详情卡进来的课程只展示点中的那一段，标成「当前时段」而不说它是第几段；
                        // 手动添课的多段编号不变，详情卡里另加的时段也不冒充「当前」。
                        val showSlotLabel = editingCourse == null || slotIds.getOrNull(index) == editingId
                        if (showSlotLabel) {
                            Text(
                                text = if (editingCourse == null) {
                                    "时段${slotNumbers.getOrElse(index) { index + 1 }}"
                                } else {
                                    "当前时段"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = TextSecondary,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        // 只留一段时不给删（那该用「删除课程」）；详情卡模式下隐藏的时段也算在内，
                        // 所以当前这段即使表单里只有它一个也能删。右端占位保证行宽行高一致。
                        Box(
                            modifier = Modifier.size(SLOT_DELETE_WIDTH, SLOT_HEADER_HEIGHT),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            if (slots.size + hiddenRows.size > 1) {
                                SlotDeletePill(
                                    onClick = {
                                        closeIme()
                                        // 先确认再删：删除不可顺手就来。
                                        pendingDeleteSlot = index
                                    },
                                )
                            }
                        }
                    }
                }

                FormRow(
                    label = "课程周期",
                    chevron = true,
                    onClick = { closeIme(); pickWeeksFor = index },
                ) {
                    Text(
                        // display() 会还原「1-16周(单)」这种写法，任意跳周也不会被拍平成区间。
                        // 空表达式在 display 里会兜底成「1-20周」，所以空态要拦在前面。
                        text = if (slot.weeksExpr.isBlank()) "请选择课程周期"
                        else WeekExpression.display(slot.weeksExpr, totalWeeks),
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                }

                FormRow(
                    label = "课程节数",
                    chevron = true,
                    onClick = { closeIme(); pickSlotFor = index },
                ) {
                    Text(
                        text = if (slot.isUnset) "请选择课程节数" else slot.label(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                }

                FormRow(label = "教室地点") {
                    InlineTextField(
                        value = slot.location,
                        onValueChange = { slots[index] = slots[index].copy(location = it) },
                        placeholder = "请输入教室地点",
                        valueColor = TextSecondary,
                        modifier = Modifier.weight(1f).onFocusChanged {
                            if (it.isFocused) locationHintsFor = null
                        },
                    )
                    // 箭头常驻：课表里还没有地点时也要能点开，展开后给一句「直接输入即可」。
                    HintArrow(expanded = locationHintsFor == index) {
                        locationHintsFor = if (locationHintsFor == index) null else index
                        if (locationHintsFor != null) {
                            closeIme()
                            teacherHintsFor = null
                        }
                    }
                }
                if (locationHintsFor == index) {
                    SuggestionChips(
                        items = knownLocations.filter { it != slot.location.trim() },
                        emptyHint = if (knownLocations.isEmpty()) "课表里还没有地点，直接输入即可"
                        else "没有匹配的地点，直接输入即可",
                        onPick = {
                            slots[index] = slots[index].copy(location = it)
                            locationHintsFor = null
                        },
                    )
                }

                FormRow(label = "任课老师") {
                    InlineTextField(
                        value = slot.teacher,
                        onValueChange = { slots[index] = slots[index].copy(teacher = it) },
                        placeholder = "请输入任课老师",
                        valueColor = TextSecondary,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        modifier = Modifier.weight(1f).onFocusChanged {
                            if (it.isFocused) teacherHintsFor = null
                        },
                    )
                    HintArrow(expanded = teacherHintsFor == index) {
                        teacherHintsFor = if (teacherHintsFor == index) null else index
                        if (teacherHintsFor != null) {
                            closeIme()
                            locationHintsFor = null
                        }
                    }
                }
                if (teacherHintsFor == index) {
                    SuggestionChips(
                        items = knownTeachers.filter { it != slot.teacher.trim() },
                        emptyHint = if (knownTeachers.isEmpty()) "课表里还没有老师，直接输入即可"
                        else "没有匹配的老师，直接输入即可",
                        onPick = {
                            slots[index] = slots[index].copy(teacher = it)
                            teacherHintsFor = null
                        },
                    )
                }
            }

            // 只有手动添课页能继续加时段；详情卡进来的修改页只管当前这一段，
            // 其余同名时段原样带回，不再提供「添加新时段」入口。
            if (editingCourse == null) {
                AddSlotBanner(onClick = {
                    closeIme()
                    slots.add(TimeSlot())
                    slotIds.add(null)
                    slotNumbers.add(maxOf(slotNumbers.maxOrNull() ?: 0, editingRows.size) + 1)
                })
            }

            if (editingCourse != null) {
                Spacer(Modifier.height(24.dp))
                DeleteCourseButton(onClick = { confirmDeleteCourse = true })
            }

            Spacer(Modifier.height(28.dp))
        }
    }

    pickWeeksFor?.let { idx ->
        WeekPickerSheet(
            totalWeeks = totalWeeks,
            initial = if (slots[idx].weeksExpr.isBlank()) {
                emptySet()
            } else {
                WeekExpression.parse(slots[idx].weeksExpr, totalWeeks)
            },
            onConfirm = { picked ->
                val formatted = WeekExpression.format(picked, totalWeeks)
                if (picked.isNotEmpty() && formatted.isNotBlank()) {
                    slots[idx] = slots[idx].copy(weeksExpr = formatted)
                }
                pickWeeksFor = null
            },
            onDismiss = { pickWeeksFor = null },
        )
    }

    pickSlotFor?.let { idx ->
        SlotPickerSheet(
            periodCount = periodCount,
            // 未选过节数的时段给滚轮一个默认站位（周一 第1-2节），确认后才会真正写入。
            initial = if (slots[idx].isUnset) {
                TimeSlot(day = 1, start = 1, end = 2.coerceAtMost(periodCount))
            } else {
                slots[idx]
            },
            onConfirm = { slot ->
                slots[idx] = slots[idx].copy(day = slot.day, start = slot.start, end = slot.end)
                pickSlotFor = null
            },
            onDismiss = { pickSlotFor = null },
        )
    }

    if (confirmDeleteCourse && editingCourse != null) {
        // 删除整门课的自绘确认卡：白底圆角 + 取消描边胶囊 / 删除红胶囊，与学期删除同一套。
        Dialog(onDismissRequest = { confirmDeleteCourse = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = TextPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                    Text(
                        text = "删除「${name.trim().ifBlank { editingCourse.name }}」？",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "所有上课时间会一并移除，且不可恢复。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(20.dp))
                    ConfirmButtons(
                        onCancel = { confirmDeleteCourse = false },
                        onDelete = {
                            confirmDeleteCourse = false
                            vm.deleteCourseEntirely(editingCourse) { onBack() }
                        },
                    )
                }
            }
        }
    }

    pendingDeleteSlot?.let { index ->
        // 删除单个时段的确认卡：与整门删除同一套样式。
        Dialog(onDismissRequest = { pendingDeleteSlot = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = TextPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                    Text(
                        text = if (editingCourse != null) "删除这个时段？" else "删除时段${index + 1}？",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "保存后这个上课时间会从课表中移除。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(20.dp))
                    ConfirmButtons(
                        onCancel = { pendingDeleteSlot = null },
                        onDelete = {
                            pendingDeleteSlot = null
                            slots.removeAt(index)
                            slotIds.removeAt(index)
                            slotNumbers.removeAt(index)
                            // 修改页删完时段直接落库退出，不用再手动点右上角保存。
                            // 手动添课页仍只从表单移除，留在本页继续编辑。
                            if (editingCourse != null) saveNow()
                        },
                    )
                }
            }
        }
    }

    if (pendingConflictSave && conflicts.isNotEmpty()) {
        // 保存前的撞课确认：把撞上的课一条条摆出来，别让「保存成功」变成一次静默的事故。
        // 表单里那行提示照旧保留，但真正拦住手快的是这张卡。
        Dialog(onDismissRequest = { pendingConflictSave = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = TextPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Warning,
                            contentDescription = null,
                            tint = WarnInk,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "时间与已有课程冲突",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    conflicts.take(3).forEach { (index, conflict) ->
                        val slot = conflictSlots.getOrNull(index)
                        val time = slot?.label().orEmpty()
                        val weeks = WeekExpression.format(conflict.weeks, totalWeeks)
                        Text(
                            text = "「${conflict.course.name}」$time" +
                                if (weeks.isNotBlank()) " · $weeks" else "",
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 19.sp,
                        )
                    }
                    if (conflicts.size > 3) {
                        Text(
                            text = "还有 ${conflicts.size - 3} 门课也在这个时间",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "保存后课表同一格里只显示一门课，右下角标出这格共有几门，点开可以分别查看。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            onClick = { pendingConflictSave = false },
                            shape = RoundedCornerShape(percent = 50),
                            color = Color.Transparent,
                            contentColor = TextSecondary,
                            border = BorderStroke(1.dp, Divider),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "取消",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                        Surface(
                            onClick = {
                                pendingConflictSave = false
                                saveNow()
                            },
                            shape = RoundedCornerShape(percent = 50),
                            color = InteractionInk,
                            contentColor = Color.White,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "仍然保存",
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

/** 确认卡底部的一对按钮：左「取消」描边胶囊、右「删除」红胶囊。 */
@Composable
private fun ConfirmButtons(onCancel: () -> Unit, onDelete: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            onClick = onCancel,
            shape = RoundedCornerShape(percent = 50),
            color = Color.Transparent,
            contentColor = TextSecondary,
            border = BorderStroke(1.dp, Divider),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = "取消",
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        Surface(
            onClick = onDelete,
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

/**
 * 时段头的固定高度：删除胶囊按它来排，只剩一段时也留同样高的空位，
 * 加时段前后时段1 的标题行高度不变。
 */
private val SLOT_HEADER_HEIGHT = 24.dp

/** 时段头右端删除胶囊的固定宽度：胶囊出不出现都占这么宽，行宽不会变。 */
private val SLOT_DELETE_WIDTH = 44.dp

/** 危险操作的浅红底 / 红字：时段删除胶囊与「删除课程」共用同一套。 */
private val DangerSoftBg = Color(0xFFFDECEC)
private val DangerSoftInk = Color(0xFFB3402F)

/**
 * 删除这一段：浅红底 + 红字胶囊，和「删除课程」同一套颜色，只是写成两个字。
 *
 * 宽高写死不跟文字走——它是时段头右端的一块固定占位，加时段时不能靠它改变行宽行高。
 * 点击热区由 clickable 自己往四周扩，不占布局。
 */
@Composable
private fun SlotDeletePill(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(SLOT_DELETE_WIDTH, SLOT_HEADER_HEIGHT - 2.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(DangerSoftBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "删除",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            letterSpacing = 0.sp,
            color = DangerSoftInk,
        )
    }
}

/** 「删除课程」：浅红底红字幽灵胶囊，整门课（含全部时段）的删除入口，先确认再动手。 */
@Composable
private fun DeleteCourseButton(onClick: () -> Unit) {
    // 只包住内容、整行居中：满宽的红色长条太抢眼，危险操作该低调。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(percent = 50),
            color = DangerSoftBg,
            contentColor = DangerSoftInk,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "删除课程",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * 「添加上课时段」按钮：和「更改」「使用」同语言的白底描边胶囊，居中放一行文字。
 * 去掉了原来圆形按钮的投影，视觉上和扁平的表单卡片连成一体。
 */
@Composable
private fun AddSlotBanner(onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(percent = 50),
            color = Color.White,
            contentColor = TextPrimary,
            border = BorderStroke(1.dp, Divider),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "添加上课时段",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                )
            }
        }
    }
}

/**
 * 行尾的下箭头：点它才展开「课表里已有的地点 / 老师」，不点就是普通输入框。
 * 展开时箭头翻成向上，和面板的开合状态对得上。
 */
@Composable
private fun HintArrow(expanded: Boolean, onClick: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "hintArrow",
    )
    Box(
        modifier = Modifier
            .padding(start = 2.dp)
            .size(30.dp)
            .clip(RoundedCornerShape(percent = 50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = if (expanded) "收起已有选项" else "展开已有选项",
            tint = TextSecondary,
            modifier = Modifier
                .size(20.dp)
                .rotate(rotation),
        )
    }
}

/**
 * 候选胶囊：把课表里已经存在的地点 / 老师铺在输入行下面，点一下直接填进去。
 *
 * 这块出现在输入行下方，键盘一弹就会被盖住，所以组合出来之后主动滚到可见位置。
 */
@Composable
private fun SuggestionChips(
    items: List<String>,
    emptyHint: String,
    onPick: (String) -> Unit,
) {
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) {
        // 等键盘起来、可滚动区域缩完再滚，否则滚到的位置是键盘弹之前的。
        delay(280)
        runCatching { bringIntoView.bringIntoView() }
    }

    if (items.isEmpty()) {
        Text(
            text = emptyHint,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary.copy(alpha = 0.8f),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoView)
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        )
        return
    }

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            Surface(
                onClick = { onPick(item) },
                shape = RoundedCornerShape(10.dp),
                color = CellIdle,
                contentColor = TextPrimary,
            ) {
                Text(
                    text = item,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }
        }
    }
}

/** 课表里出现过的地点 / 老师：出现次数多的排前面，次数相同按字典序。 */
private fun orderedValues(values: List<String>): List<String> =
    values.map { it.trim() }
        .filter { it.isNotEmpty() }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .map { it.key }

/** 两组字段之间的唯一一条线：整页只留它，行与行之间靠留白分开。 */
@Composable
private fun GroupDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

/** 底部面板统一的头在 components/SheetHeader.kt：取消 / 标题 / 完成，全 app 通用。 */

/**
 * 周次面板：先给「单周 / 双周 / 全选」三个快捷项，再按 5 列排全部周次，点一下切换选中。
 * 允许任意跳周（1,3,8 这种），写回时由 [WeekExpression.format] 压成 `1-8周` 或 `1,3,8周`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeekPickerSheet(
    totalWeeks: Int,
    initial: Set<Int>,
    onConfirm: (Set<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selected by remember { mutableStateOf(initial) }

    val allWeeks = remember(totalWeeks) { (1..totalWeeks).toSet() }
    val oddWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 1 }.toSet() }
    val evenWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 0 }.toSet() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        // 面板自己有「取消 / 完成」的头，不再叠一条拖拽横条。
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        ) {
            SheetHeader(
                title = "周数",
                confirmEnabled = selected.isNotEmpty(),
                onCancel = onDismiss,
                onConfirm = { onConfirm(selected) },
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                PresetChip("单周", active = selected == oddWeeks) { selected = oddWeeks }
                Spacer(Modifier.width(8.dp))
                PresetChip("双周", active = selected == evenWeeks) { selected = evenWeeks }
                Spacer(Modifier.width(8.dp))
                PresetChip("全选", active = selected == allWeeks) { selected = allWeeks }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "已选 ${selected.size} 周",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
            }

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (1..totalWeeks).chunked(5).forEach { rowWeeks ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowWeeks.forEach { week ->
                            WeekCell(
                                week = week,
                                active = week in selected,
                                onClick = {
                                    selected = if (week in selected) selected - week else selected + week
                                },
                            )
                        }
                        // 最后一行不满 5 个时补空位，格子宽度才和上面几行对齐。
                        repeat(5 - rowWeeks.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** 快捷项胶囊：选中时黑底白字，和页面的黑白灰一致。 */
@Composable
private fun PresetChip(text: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = 50),
        color = if (active) InteractionInk else Color.Transparent,
        contentColor = if (active) Color.White else TextSecondary,
        border = if (active) null else BorderStroke(1.dp, Divider),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

/** 周次格子：等宽，选中黑底白字。 */
@Composable
private fun RowScope.WeekCell(week: Int, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (active) InteractionInk else CellIdle,
        contentColor = if (active) Color.White else TextPrimary,
        modifier = Modifier
            .weight(1f)
            .height(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "$week",
                style = MaterialTheme.typography.labelLarge,
                fontSize = 13.sp,
            )
        }
    }
}

/**
 * 节次面板：三列滚轮「星期 / 开始节 / 结束节」，中间一行是选中项。
 *
 * 三列各滚各的，不互相拖拽；「结束早于开始」这种不一致在确认时收敛成
 * 小的当开始、大的当结束，滚轮下方那行预览就是最终会保存的结果。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlotPickerSheet(
    periodCount: Int,
    initial: TimeSlot,
    onConfirm: (TimeSlot) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var day by remember { mutableIntStateOf(initial.day) }
    var start by remember { mutableIntStateOf(initial.start.coerceIn(1, periodCount)) }
    var end by remember { mutableIntStateOf(initial.end.coerceIn(1, periodCount)) }

    val periods = remember(periodCount) { (1..periodCount).map { "第${it}节" } }
    val from = minOf(start, end)
    val to = maxOf(start, end)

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
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 44.dp),
        ) {
            SheetHeader(
                title = "请选择课程节数",
                onCancel = onDismiss,
                onConfirm = { onConfirm(TimeSlot(day, from, to)) },
            )

            Spacer(Modifier.height(18.dp))

            WheelFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                itemHeight = 46.dp,
            ) {
                WheelColumn(
                    values = DAY_LABELS,
                    initialIndex = day - 1,
                    onSelect = { day = it + 1 },
                    modifier = Modifier.weight(1f),
                )
                WheelColumn(
                    values = periods,
                    initialIndex = start - 1,
                    onSelect = { start = it + 1 },
                    modifier = Modifier.weight(1f),
                )
                // 开始节和结束节之间的短横线，示意「从第几节到第几节」。
                Text(
                    text = "-",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
                WheelColumn(
                    values = periods,
                    initialIndex = end - 1,
                    onSelect = { end = it + 1 },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
