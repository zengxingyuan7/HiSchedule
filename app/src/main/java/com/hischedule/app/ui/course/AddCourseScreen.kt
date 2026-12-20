package com.hischedule.app.ui.course

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseOrigin
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.domain.findCourseConflicts
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AnimatedListRow
import com.hischedule.app.ui.components.Chevron
import com.hischedule.app.ui.components.ChevronDirection
import com.hischedule.app.ui.components.ChevronStyle
import com.hischedule.app.ui.components.noRippleClick
import com.hischedule.app.ui.components.GlassDock
import com.hischedule.app.ui.components.DockPillWidth
import com.hischedule.app.ui.components.GlassDockSlot
import com.hischedule.app.ui.components.ConfirmDialog
import com.hischedule.app.ui.components.ExpandReveal
import com.hischedule.app.ui.components.FormRow
import com.hischedule.app.ui.components.InlineTextField
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.design.DialogNote
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.WeekPickerGrid
import com.hischedule.app.ui.components.WeekPickStyle
import com.hischedule.app.ui.components.WeekPresetTabs
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelDash
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.components.confirm
import com.hischedule.app.ui.components.rememberWheelRangeState
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.IdleCell
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.WarningInk
import com.hischedule.app.ui.theme.courseColor


private val DAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 未选中的格子 / 胶囊底色：和设置页、详情卡是同一档。 */
private val CellIdle: Color
    @Composable get() = IdleCell

/** 冲突提醒的字色：比错误红温和，又能在表单里被一眼看到。 */
private val WarnInk: Color
    @Composable get() = WarningInk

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

/**
 * 这一时段一个字都没填：只是「添加时段」按出来的一副空壳。
 *
 * 删它不必再问一次——里面没有能丢的东西，弹一张「删除时段2？」的卡片只是把人拦下来。
 * 只要动过任何一处（选了节次、勾了周次、填了地点或老师），就退回二次确认。
 */
private val TimeSlot.isBlankDraft: Boolean
    get() = isUnset && weeksExpr.isBlank() && location.isBlank() && teacher.isBlank()

/**
 * 时段行的稳定身份发号器。
 *
 * 为什么需要：Compose 的增删动画状态（[AnimatedListRow] 里的 `MutableTransitionState`）
 * 挂在**组合位置**上，不是挂在数据上。只按下标渲染时，删掉中间一段后，后一段会顶到
 * 那个刚刚收起的组合位置上、继承「已隐藏」的状态——表现就是删第 2 段，第 3 段跟着消失，
 * 再添加一段时编号还从缺掉的那个继续（2026-12-09 用户反馈）。
 * 每段发一个自增 key、渲染时用 `key()` 包住，状态就跟着这一段走。
 */
private class SlotKeySource(private var next: Long = 0L) {
    fun next(): Long = next++

    /** 当前发到第几号：进程重建后要继续往后发，否则新段会撞上已恢复的 key。 */
    fun snapshot(): Long = next
}

/**
 * 表单状态的「救人」工具：`remember` 在进程被系统回收后一律清零，
 * 用户填了半天的课名、周次、教室会一起白填。下面是给四张平行列表和发号器用的 Saver。
 *
 * 都存成扁平的基本类型数组（Bundle 只接受这些），不用 JSON 字符串：
 * 少一次序列化解析，也不用担心分隔符出现在用户输入里。
 */
private const val TIME_SLOT_FIELDS = 6

/** 时段列表 → 每段 6 个字段（星期 / 起 / 止 / 周次 / 地点 / 老师）依次摊平。 */
private val SlotsSaver: Saver<SnapshotStateList<TimeSlot>, ArrayList<Any>> = Saver(
    save = { slots ->
        ArrayList<Any>(slots.size * TIME_SLOT_FIELDS).apply {
            slots.forEach {
                add(it.day)
                add(it.start)
                add(it.end)
                add(it.weeksExpr)
                add(it.location)
                add(it.teacher)
            }
        }
    },
    restore = { flat ->
        mutableStateListOf<TimeSlot>().apply {
            flat.chunked(TIME_SLOT_FIELDS).forEach { chunk ->
                add(
                    TimeSlot(
                        day = chunk[0] as Int,
                        start = chunk[1] as Int,
                        end = chunk[2] as Int,
                        weeksExpr = chunk[3] as String,
                        location = chunk[4] as String,
                        teacher = chunk[5] as String,
                    ),
                )
            }
        }
    },
)

/** 时段行 id：`null`（本轮新加的段）用 -1 代替——Bundle 里没有可空 Long。 */
private const val NO_SLOT_ID = -1L

private val SlotIdsSaver: Saver<SnapshotStateList<Long?>, ArrayList<Long>> = Saver(
    save = { ids -> ArrayList<Long>(ids.size).apply { ids.forEach { add(it ?: NO_SLOT_ID) } } },
    restore = { raw ->
        mutableStateListOf<Long?>().apply { raw.forEach { add(if (it == NO_SLOT_ID) null else it) } }
    },
)

private val LongListSaver: Saver<SnapshotStateList<Long>, ArrayList<Long>> = Saver(
    save = { list -> ArrayList<Long>(list.size).apply { addAll(list) } },
    restore = { raw -> mutableStateListOf<Long>().apply { addAll(raw) } },
)

private val IntListSaver: Saver<SnapshotStateList<Int>, ArrayList<Int>> = Saver(
    save = { list -> ArrayList<Int>(list.size).apply { addAll(list) } },
    restore = { raw -> mutableStateListOf<Int>().apply { addAll(raw) } },
)

private val SlotKeySourceSaver: Saver<SlotKeySource, Long> = Saver(
    save = { it.snapshot() },
    restore = { SlotKeySource(it) },
)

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
 *
 * [allSlots] 为 true 时（从「课程管理」进来）表单里直接铺开整门课的全部时段，每段都能改；
 * 从课表格子点进来仍然是只展开点中的那一段，其余时段折叠着原样带回。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCourseScreen(
    vm: ScheduleViewModel,
    editingId: Long? = null,
    allSlots: Boolean = false,
    /**
     * 画布排课带上来的时段（长按课表空白格拖选后跳到这里）。
     *
     * 只填「第几天、第几节到第几节」，课名 / 周次 / 教室仍由用户填：画布能选的只有时间，
     * 剩下的信息它不知道。三个都为 null 时就是原来的「从零填表」。
     */
    initialDay: Int? = null,
    initialStart: Int? = null,
    initialEnd: Int? = null,
    /**
     * 画布排课带上来的周次（在课表上画这一段时正看的那一周）。
     *
     * 直接写进第一个时段的周次表达式（「8周」）：用户是在第 8 周那张表上画的，
     * 加完就该落在第 8 周。想改成整学期，点开周次面板重选即可。
     */
    initialWeek: Int? = null,
    onBack: () -> Unit,
) {
    // 加课 / 改课都落在当前课表上：用户选中哪张，就在这里改哪张。
    val semester by vm.selectedSemester.collectAsState()
    val settings by vm.settings.collectAsState()
    // 有落库任务在跑：顶栏「保存」置灰，落库结束（成功则页面已关）再恢复。
    val saving by vm.saving.collectAsState()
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

    val courses by vm.selectedCourses.collectAsState()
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
    // 从课程管理进来（[allSlots]）不聚焦任何一段，-1 表示「全部时段都铺在表单里」。
    val focusIndex = remember(editingRows, editingId, allSlots) {
        if (allSlots) -1 else editingRows.indexOfFirst { it.id == editingId }
    }
    val hiddenRows = remember(editingRows, focusIndex) {
        if (focusIndex < 0) {
            emptyList()
        } else {
            editingRows.filterIndexed { index, _ -> index != focusIndex }
        }
    }

    // 进程被系统回收再回来时这些状态要原样还在（`rememberSaveable` + 下面几个 Saver）：
    // 课名、时段、行 id、编号、动画 key 是一组平行列表，必须同一批存同一批恢复。
    var name by rememberSaveable(editingId) { mutableStateOf(editingCourse?.name.orEmpty()) }
    // 每个时段自带周次 / 节数 / 教室 / 老师；默认只有一个时段，点底部横幅增加。
    val slots = rememberSaveable(
        editingId, editingRows, initialDay, initialStart, initialEnd, initialWeek, saver = SlotsSaver,
    ) {
        mutableStateListOf<TimeSlot>().apply {
            val focus = editingRows.getOrNull(focusIndex)
            when {
                focus != null -> add(
                    TimeSlot(focus.dayOfWeek, focus.startPeriod, focus.endPeriod, focus.weeksExpr, focus.location, focus.teacher),
                )
                // 画布排课：时段已经在课表上拖好了，周次就是当时看的那一周，表单只差课名 / 教室。
                initialDay != null && initialStart != null && initialEnd != null -> add(
                    TimeSlot(
                        day = initialDay,
                        start = minOf(initialStart, initialEnd),
                        end = maxOf(initialStart, initialEnd),
                        weeksExpr = initialWeek?.takeIf { it > 0 }?.let { "${it}周" }.orEmpty(),
                    ),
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
    val slotIds = rememberSaveable(editingId, editingRows, saver = SlotIdsSaver) {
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
    val slotNumbers = rememberSaveable(editingId, editingRows, saver = IntListSaver) {
        mutableStateListOf<Int>().apply {
            val focus = editingRows.getOrNull(focusIndex)
            when {
                focus != null -> add(focusIndex + 1)
                editingRows.isEmpty() -> add(1)
                else -> editingRows.indices.forEach { add(it + 1) }
            }
        }
    }
    // 每个时段的稳定身份（配合下面的 `key()`）：与 [slots] 同步增删，索引一一对应。
    // 必须是「每段唯一且不随位置变」，所以用自增号而不是下标或内容（内容会重复、下标会变）。
    val slotKeySource = rememberSaveable(editingId, editingRows, saver = SlotKeySourceSaver) {
        SlotKeySource()
    }
    val slotKeys = rememberSaveable(editingId, editingRows, saver = LongListSaver) {
        mutableStateListOf<Long>().apply {
            val focus = editingRows.getOrNull(focusIndex)
            val count = when {
                focus != null -> 1
                editingRows.isEmpty() -> 1
                else -> editingRows.size
            }
            repeat(count) { add(slotKeySource.next()) }
        }
    }
    // 删除确认分两种载体，按**触发点在哪**选（同 ConfirmSheet.kt 的说明）：
    // - 表单底部的「删除课程」卡片 → 贴底面板，`glassSheet.confirm()` 一句话开（同「退出登录」）；
    // - 时段行尾那一行（屏幕中部）→ 居中卡片，`ConfirmDialog`。
    //   面板贴底时确认键反而离手指更远，要多倒一手，所以按不下去。
    // 两个状态：要删的时段下标 / 是否要删整门课（只剩一段时行尾那颗删除就是删整门课）。
    var pendingDeleteSlot by remember { mutableStateOf<Int?>(null) }
    var pendingDeleteWhole by remember { mutableStateOf(false) }
    // 正在收起动画里的时段下标（-1 = 没有）：先让它从画面上矮下去，播完才真的从表单里划掉。
    // 修改页删完时段直接落库退出，看不到动画，所以那边不经过这一步。
    var leavingSlot by remember { mutableStateOf(-1) }
    // 刚点「添加上课时段」加出来的那一段（-1 = 没有）：只有它从 0 高度撑开。
    var enteringSlot by remember { mutableStateOf(-1) }

    // 真正把一段从表单里划掉：四条平行列表（内容 / 行 id / 时段号 / 身份 key）同步删，
    // 后面的编号往前接。删除动画播完才调到这里，所以它只管数据、不管视觉。
    fun removeSlotAt(index: Int) {
        if (index !in slots.indices) return
        slots.removeAt(index)
        if (index in slotIds.indices) slotIds.removeAt(index)
        if (index in slotNumbers.indices) slotNumbers.removeAt(index)
        if (index in slotKeys.indices) slotKeys.removeAt(index)
        // 手动添课页时段号就是画面上的次序：删掉中间一段后，后面的编号要跟着往前接，
        // 否则删 2 会留下「时段1 / 时段3」。修改页的编号代表整门课里的原始位置，不动；
        // 课程管理（全部时段铺开）也是照着画面数，跟着往前接。
        if (editingCourse == null || allSlots) {
            for (i in slotNumbers.indices) slotNumbers[i] = i + 1
        }
        leavingSlot = -1
        enteringSlot = -1
    }
    // 保存前撞课确认：有冲突时不直接落库，先弹一张卡问一句。
    var pendingConflictSave by remember { mutableStateOf(false) }

    // 课表里已经用过的地点 / 老师：出现次数多的排前面。点候选直接填进输入框，不用每次手打。
    // 候选只来自当前学期的课程：删掉某门课，它的地点和老师也就跟着消失。
    val knownLocations = remember(courses) { orderedValues(courses.map { it.location }) }
    val knownTeachers = remember(courses) { orderedValues(courses.map { it.teacher }) }
    // 哪个时段的地点 / 老师候选展开了（同一时间只开一个，互斥）。
    var locationHintsFor by remember { mutableStateOf<Int?>(null) }
    var teacherHintsFor by remember { mutableStateOf<Int?>(null) }

    // 哪个时段正在弹周数 / 节数选择面板（null = 没有面板）。
    // 周次 / 节次面板都由 AppRoot 的玻璃宿主来画（必须在页面录制层外面，见 GlassSheet.kt）。
    val glassSheet = LocalGlassSheetHost.current

    /**
     * 删整门课的标题：两处入口必须报同一个名字——
     * 表单底部的「删除课程」卡片、以及只剩一段时行尾那颗「删除」。
     */
    fun deleteCourseTitle(): String =
        "删除「${name.trim().ifBlank { editingCourse?.name.orEmpty() }}」？"

    /**
     * 删整门课的说明。教务来的课删了也可能被下次导入带回来——用户以为删干净了，
     * 一同步又冒出来，所以这句必须提前说，不能只写「不可恢复」。
     */
    fun deleteCourseNote(): String =
        if (editingCourse?.origin == CourseOrigin.JW) {
            "所有上课时间会一并移除，且不可恢复。\n这门课来自教务，下次导入可能又出现。"
        } else {
            "所有上课时间会一并移除，且不可恢复。"
        }

    /**
     * 删整门课（**贴底面板**版）：只在表单底部那张「删除课程」卡片上用，
     * 和学生账号页「退出登录」同一套卡片 + 确认逻辑。
     *
     * 行尾那颗「删除」虽然也是删整门课，但触发点在屏幕中部，走的是居中卡片
     * （[ConfirmDialog]，见页面末尾）——载体跟着手指的位置走，动作不变。
     */
    fun confirmDeleteWholeCourseInSheet() {
        val course = editingCourse ?: return
        glassSheet?.confirm(
            title = deleteCourseTitle(),
            onConfirm = { vm.deleteCourseEntirely(course) { done -> if (done) onBack() } },
        ) {
            DialogNote(deleteCourseNote())
        }
    }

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
            val edited = slots.mapIndexed { index, s ->
                // 每一段都用**它自己那一行**做基准：同名课的时段可能来自不同来源
                // （教务同步 / 手动添加），id、颜色、备注都在各自行上；拿别的行 copy
                // 会把它们一起写坏（整行覆盖，不是只改这六个字段）。
                val base = slotIds.getOrNull(index)
                    ?.let { rowId -> editingRows.firstOrNull { it.id == rowId } }
                    ?: editingCourse
                base.copy(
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
                // 落库成功才关页面：失败时 ViewModel 已经弹了一句提示，这里留在原地让人重试。
            ) { saved -> if (saved) onBack() }
            return
        }
        // 学期可能还不存在（没导入过课表）：semesterId 先传空串，
        // ViewModel 找不到可落的学期时会提示「先建一张课表」，不会静默丢数据。
        vm.addCourses(
            slots.map { slot ->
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
            },
        ) { saved -> if (saved) onBack() }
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

    /**
     * 表单里加一段空白时段：添课页的「添加时段」和课程详情页右侧那颗「添加时段」都走这里。
     *
     * 新段只进表单，点「保存」才落库——课程详情页也一样，和这一页其他字段同一个生效时机。
     */
    fun appendSlot() {
        closeIme()
        slots.add(TimeSlot())
        slotIds.add(null)
        slotKeys.add(slotKeySource.next())
        slotNumbers.add(maxOf(slotNumbers.maxOrNull() ?: 0, editingRows.size) + 1)
        // 新加的是最后一段：让它从 0 高度撑开，上面的卡不会被顶得一顿。
        enteringSlot = slots.lastIndex
    }

    // imePadding 挂在整页最外层：键盘弹起时内容区被压缩，输入框才滚得上来
    // （TextField 的 bringIntoView 只认布局里真的变矮的区域）。
    //
    // 顶栏固定、表单滑进状态栏后变模糊（见 ScrollPage）；底部那颗玻璃胶囊是浮层，
    // 内容从它背后穿过（与课表管理页同一套材质，不再垫一层渐变幕）。
    ScrollPage(
        modifier = Modifier.imePadding(),
        topBar = {
            PageTopBar(
                title = if (editingCourse != null) "课程详情" else "添加课程",
                onBack = onBack,
                actionText = "保存",
                // 写库期间禁用「保存」：连点会再来一次落库（ViewModel 那边也有闸门，这里是明面上的反馈）。
                actionEnabled = canSave && !saving,
                onAction = { save() },
            )
        },
        // 与设置页子页同口径：顶栏下方定距 16dp 起排，返回键到第一张卡的距离一致。
        // 底部留白要给那颗浮层胶囊让位（胶囊 64 + 离底 18 + 手势条），和课表管理页的 160dp 同值。
        // 两个状态都只有一颗居中的「添加时段」；删除整门课改成表单底部的卡片（见 content 末尾）。
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            bottom = 160.dp,
        ),
        bottomBar = {
            // 添加课程页与课程详情页共用同一颗「添加时段」，钉在底部居中：
            // 补齐一门课剩下的上课时间正是这一页最常做的事，不该只能回列表重新加一门同名的课。
            // 删除整门课不再占底栏——它属于低频危险操作，改放在表单最底部，和「退出登录」同一套卡片。
            val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
            GlassDockSlot(modifier = Modifier.offset(y = imeBottom)) {
                GlassDock(
                    text = "添加时段",
                    icon = AppIcons.Plus,
                    contentColor = InteractionInk,
                    modifier = Modifier.width(DockPillWidth),
                    onClick = { appendSlot() },
                )
            }
        },
    ) {
        FormCard {
            FormRow(
                label = "课程名称",
                inputRow = true,
                horizontalPadding = FormCardRowPadding,
            ) {
                InlineTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.weight(1f),
                    placeholder = "请输入课程名称",
                )
            }
        }

        // 每个时段一张白卡：周期 / 节数 / 教室 / 老师，行与行之间用卡片内那条发丝线断开。
        // 每段都带一行时段头，第一段就叫「时段1」。
        slots.forEachIndexed { index, slot ->
            // 每个时段是「时段头 + 一张卡」，整块一起长出来 / 收回去：
            // 只包卡片的话，删一段时标题会先没了、卡才慢慢矮下去。
            key(slotKeys.getOrElse(index) { index.toLong() }) {
                AnimatedListRow(
                    appearing = index == enteringSlot,
                    disappearing = index == leavingSlot,
                    onDisappeared = { removeSlotAt(index) },
                ) {
                    // 时段头一直画：手动添课第一段也露出「时段1」，让人知道这一块是可编号的时段。
                    // 右端那颗「删除」只在后面还有别的时段时才出现——只有一段时删掉等于空表单，
                    // 没有意义；编辑一门只有一段的课仍然画它，那是删整门课的入口。
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            // 标题比卡片边缩进 4dp（和设置页的分组标题同一口径），
                            // 右侧删除胶囊对齐卡片边缘。
                            .padding(
                                start = SettingsStyle.ScreenPadding + 4.dp,
                                end = SettingsStyle.ScreenPadding,
                                top = 4.dp,
                                bottom = 8.dp,
                            )
                            // 时段头高度定死：删除胶囊比文字行高，多段时每行的标题高度一致。
                            .heightIn(min = SLOT_HEADER_HEIGHT),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 详情卡进来的课程只展示点中的那一段，标成「当前时段」而不说它是第几段；
                        // 手动添课与课程管理（全部时段）都照着画面编号。
                        val showSlotLabel = editingCourse == null || allSlots ||
                            slotIds.getOrNull(index) == editingId
                        if (showSlotLabel) {
                            Text(
                                text = if (editingCourse == null || allSlots) {
                                    "时段${slotNumbers.getOrElse(index) { index + 1 }}"
                                } else {
                                    "当前时段"
                                },
                                // 和设置页分组标题同一档，比表单标签轻，不和删除按钮抢视线。
                                style = MaterialTheme.typography.labelLarge,
                                color = TextSecondary,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        // 详情卡模式下隐藏的时段也算在内，所以当前这段即使表单里只有它一个也画出来。
                        // **只剩一段时这颗「删除」删的是整门课**（它下面那套「只删这一段时间」的
                        // 文案会说谎），确认卡片见页面末尾。
                        // 新建页只有一段时不画：那里删了等于空表单，没有意义。
                        // 右端占位保证行宽行高一致。
                        Box(
                            modifier = Modifier.size(SLOT_DELETE_WIDTH, SLOT_HEADER_HEIGHT),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            if (slots.size + hiddenRows.size > 1 || editingCourse != null) {
                                SlotDeletePill(
                                    onClick = {
                                        closeIme()
                                        // 先确认再删：删除不可顺手就来。唯一例外是这一时段
                                        // 还是副空壳（见 isBlankDraft），那时没有东西可丢。
                                        // 触发点在这一行（屏幕中部），用居中卡片；面板贴底反而
                                        // 让确认键离手指更远。只剩这一段时点它是删整门课——
                                        // 卡片会写明，别让「只删这一段时间」骗人。
                                        if (slots.size + hiddenRows.size <= 1) {
                                            pendingDeleteWhole = true
                                        } else if (slots[index].isBlankDraft) {
                                            // 空时段没有可丢的东西，直接收起，不再弹确认。
                                            leavingSlot = index
                                        } else {
                                            pendingDeleteSlot = index
                                        }
                                    },
                                )
                            }
                        }
                    }

                    FormCard {
                    FormRow(
                        label = "课程周期",
                        chevron = true,
                        onClick = {
                            closeIme()
                            val initialWeeks = if (slot.weeksExpr.isBlank()) {
                                emptySet()
                            } else {
                                WeekExpression.parse(slot.weeksExpr, totalWeeks)
                            }
                            glassSheet?.show { close ->
                                WeekPickerSheet(
                                    totalWeeks = totalWeeks,
                                    initial = initialWeeks,
                                    onConfirm = { picked ->
                                        val formatted = WeekExpression.format(picked, totalWeeks)
                                        if (picked.isNotEmpty() && formatted.isNotBlank()) {
                                            slots[index] = slots[index].copy(weeksExpr = formatted)
                                        }
                                        close()
                                    },
                                    onDismiss = close,
                                )
                            }
                        },
                        horizontalPadding = FormCardRowPadding,
                    ) {
                        if (slot.weeksExpr.isNotBlank()) {
                            // display() 会还原「1-16周(单)」这种写法，任意跳周也不会被拍平成区间。
                            // 空表达式在 display 里会兜底成「1-20周」，所以空态要拦在前面。
                            Text(
                                text = WeekExpression.displayEach(slot.weeksExpr, totalWeeks),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                            )
                        } else {
                            RowHint("请选择课程周期")
                        }
                    }

                    CardDivider()
                    FormRow(
                        label = "课程节数",
                        chevron = true,
                        onClick = {
                            closeIme()
                            // 未选过节数的时段给滚轮一个默认站位（周一 第1-2节），确认后才会真正写入。
                            val current = if (slot.isUnset) {
                                TimeSlot(day = 1, start = 1, end = 2.coerceAtMost(periodCount))
                            } else {
                                slots[index]
                            }
                            glassSheet?.show { close ->
                                SlotPickerSheet(
                                    periodCount = periodCount,
                                    initial = current,
                                    onConfirm = { pickedSlot ->
                                        slots[index] = slots[index].copy(
                                            day = pickedSlot.day,
                                            start = pickedSlot.start,
                                            end = pickedSlot.end,
                                        )
                                        close()
                                    },
                                    onDismiss = close,
                                )
                            }
                        },
                        horizontalPadding = FormCardRowPadding,
                    ) {
                        if (!slot.isUnset) {
                            Text(
                                text = slot.label(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                            )
                        } else {
                            RowHint("请选择课程节数")
                        }
                    }

                    CardDivider()
                    FormRow(
                        label = "教室地点",
                        inputRow = true,
                        horizontalPadding = FormCardRowPadding,
                        // 行尾向下箭头：点一下展开课表里已有的地点，展开后转 180°。
                        // 打字不再自动弹候选——输入和「挑一个已有的」是两件事，分开触发。
                        trailing = {
                            SuggestionArrow(
                                expanded = locationHintsFor == index,
                                description = "展开已有教室",
                                onClick = {
                                    locationHintsFor = if (locationHintsFor == index) null else index
                                    teacherHintsFor = null
                                },
                            )
                        },
                    ) {
                        InlineTextField(
                            value = slot.location,
                            onValueChange = { slots[index] = slots[index].copy(location = it) },
                            modifier = Modifier.weight(1f),
                            placeholder = "请输入教室地点",
                        )
                    }
                    ExpandReveal(visible = locationHintsFor == index) {
                        SuggestionChips(
                            items = knownLocations.filter { it != slot.location.trim() },
                            horizontalPadding = FormCardRowPadding,
                            emptyHint = "暂无，可直接输入",
                            // 选完不收起：候选本来就是「边填边换一个」，收起再想改就得再点一次箭头。
                            // 选中的那一项会从列表里消失。
                            onPick = { slots[index] = slots[index].copy(location = it) },
                        )
                    }

                    CardDivider()
                    FormRow(
                        label = "任课老师",
                        inputRow = true,
                        horizontalPadding = FormCardRowPadding,
                        trailing = {
                            SuggestionArrow(
                                expanded = teacherHintsFor == index,
                                description = "展开已有老师",
                                onClick = {
                                    teacherHintsFor = if (teacherHintsFor == index) null else index
                                    locationHintsFor = null
                                },
                            )
                        },
                    ) {
                        InlineTextField(
                            value = slot.teacher,
                            onValueChange = { slots[index] = slots[index].copy(teacher = it) },
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                            modifier = Modifier.weight(1f),
                            placeholder = "请输入任课老师",
                        )
                    }
                    ExpandReveal(visible = teacherHintsFor == index) {
                        SuggestionChips(
                            items = knownTeachers.filter { it != slot.teacher.trim() },
                            horizontalPadding = FormCardRowPadding,
                            emptyHint = "暂无，可直接输入",
                            // 同「教室地点」：选完不收起，选中的那一项从列表里消失。
                            onPick = { slots[index] = slots[index].copy(teacher = it) },
                        )
                    }
                    }
                }
            }
        }

        // 删除整门课：改成表单最底部的一张卡片，和学生账号页的「退出登录」同一套样式与确认方式。
        // 不再放进底栏和「添加时段」并排——低频危险操作不占拇指区，误触风险也更低。
        if (editingCourse != null) {
            SettingsCard {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SettingsStyle.RowHeight)
                        .clickable(
                            interactionSource = null,
                            indication = pressHighlight(RowPressed),
                        ) {
                            closeIme()
                            confirmDeleteWholeCourseInSheet()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "删除课程",
                        fontSize = AppType.Title,
                        fontWeight = FontWeight.Medium,
                        color = DangerInk,
                    )
                }
            }
        }
    }

    // 删单个时段：触发点是时段行尾那两个字，在屏幕中部，所以确认用居中卡片
    // （贴底面板的确认键反而要往下够）。标题优先报时间（「周一 第3-4节」）——比「时段2」
    // 这种编号好认，也不会长到折行；正文按两种情境分开写：修改页是立即落库、
    // 添加页只是从表单里划掉，两种情况的生效时机正好相反。
    pendingDeleteSlot?.let { index ->
        val slotLabel = slots.getOrNull(index)?.takeIf { !it.isUnset }?.label()
        val slotNo = slotNumbers.getOrElse(index) { index + 1 }
        val editing = editingCourse != null
        val deletingCurrent = editing && slotIds.getOrNull(index) == editingId
        ConfirmDialog(
            title = when {
                slotLabel != null -> "删除$slotLabel？"
                deletingCurrent -> "删除当前时段？"
                else -> "删除时段$slotNo？"
            },
            onDismiss = { pendingDeleteSlot = null },
            onConfirm = {
                pendingDeleteSlot = null
                if (editing && !allSlots) {
                    // 从课表格子进来的修改页删完即落库退出，这一页马上就不在了，直接删、不播动画。
                    removeSlotAt(index)
                    saveNow()
                } else {
                    // 手动添课页 / 课程管理：先让这一段原地收起，播完（onDisappeared）再从表单里划掉。
                    // 课程管理的删除也只改表单，等用户点「保存」才写库——和这一页其他字段一致。
                    leavingSlot = index
                }
            },
        ) {
            DialogNote(
                // 手动断行：让折行落在句号后，别把「保存后」这种词拆到两行。
                if (editing && !allSlots) {
                    "只删这一段时间，其他时段保留。\n删除后立即生效，无法撤销。"
                } else {
                    "只从这次表单里划掉，其余时段照旧。\n保存后才会写进课表。"
                },
            )
        }
    }

    // 只剩一段时，行尾那颗「删除」删的是整门课：入口同样在屏幕中部，用居中卡片。
    // 底部胶囊的「删除课程」走的是贴底面板——两处动作相同、载体不同，
    // 因为用户的手指停在不同的位置（见 ConfirmSheet.kt 的分工说明）。
    if (pendingDeleteWhole) {
        ConfirmDialog(
            title = deleteCourseTitle(),
            onDismiss = { pendingDeleteWhole = false },
            onConfirm = {
                pendingDeleteWhole = false
                editingCourse?.let { vm.deleteCourseEntirely(it) { done -> if (done) onBack() } }
            },
        ) {
            DialogNote(deleteCourseNote())
        }
    }

    if (pendingConflictSave && conflicts.isNotEmpty()) {
        // 保存前的撞课确认：把撞上的课一条条摆出来，别让「保存成功」变成一次静默的事故。
        // 表单里那行提示照旧保留，但真正拦住手快的是这张卡。
        AppConfirmDialog(
            title = "时间与已有课程冲突",
            icon = AppIcons.AlertTriangle,
            iconTint = WarnInk,
            onDismiss = { pendingConflictSave = false },
            primaryLabel = "仍然保存",
            onPrimary = {
                pendingConflictSave = false
                saveNow()
            },
            secondaryLabel = "取消",
            onSecondary = { pendingConflictSave = false },
        ) {
            conflicts.take(3).forEach { (index, conflict) ->
                val slot = conflictSlots.getOrNull(index)
                val time = slot?.label().orEmpty()
                val weeks = WeekExpression.format(conflict.weeks, totalWeeks)
                Text(
                    text = "「${conflict.course.name}」$time" +
                        if (weeks.isNotBlank()) " · $weeks" else "",
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (conflicts.size > 3) {
                DialogNote("还有 ${conflicts.size - 3} 门课也在这个时间")
            }
            Spacer(Modifier.height(10.dp))
            DialogNote("保存后课表同一格里只显示一门课，右下角标出这格共有几门，点开可以分别查看。")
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

/** 危险操作的红字：时段删除与「删除课程」共用同一套，不上底色。 */
private val DangerSoftInk: Color
    @Composable get() = DangerInk

/**
 * 删除这一段：和卡尾「删除课程」同一套无底色红字，只是写成两个字。
 *
 * 宽高写死不跟文字走——它是时段头右端的一块固定占位，加时段时不能靠它改变行宽行高。
 * 点击热区由 clickable 自己往四周扩，不占布局。
 */
@Composable
private fun SlotDeletePill(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(SLOT_DELETE_WIDTH, SLOT_HEADER_HEIGHT)
            // 按下反馈与整行同一套（整块浅灰、无涟漪），只是裁成胶囊：
            // 以前这里铺的是 Material 涟漪，一张卡里两种反馈语言。
            .clip(RoundedCornerShape(percent = 50))
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "删除",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = DangerSoftInk,
        )
    }
}

/**
 * 行尾灰色提示：那一行还空着时露一句示例，填进内容后自动让位。
 *
 * 右对齐、和已填的值同一列，但灰比值的灰再浅一档——用户扫一眼就知道这行要填什么，
 * 又不会把提示当成已经填好的内容。
 */
@Composable
private fun RowHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary.copy(alpha = 0.7f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.End,
    )
}

/**
 * 候选行的展开箭头：收起朝下、展开转 180° 朝上。
 *
 * 和 [Chevron] 家族共用一套几何与色阶（[ChevronStyle]），不自己画三角；点一次切换展开。
 * 用 [noRippleClick]：它是行尾一颗小符号，不是整行，铺一块底色会把行读断。
 */
@Composable
private fun SuggestionArrow(
    expanded: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val angle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "suggestion-arrow",
    )
    Chevron(
        direction = ChevronDirection.Down,
        tint = ChevronStyle.Tint,
        contentDescription = description,
        modifier = Modifier.rotate(angle).noRippleClick(onClick),
    )
}

/**
 * 候选胶囊：把课表里已经存在的地点 / 老师铺在输入行下面，点一下直接填进去。
 *
 * 由行尾那颗 [SuggestionArrow] 点开，打字不再触发——输入和「挑一个已有的」是两件事。
 * 展开后**不主动滚动**：用户点开候选时视角该停在他手指按的位置；
 * 自动滚到候选处会把上半张表单拽走，填到一半的字段突然换位。
 */
@Composable
private fun SuggestionChips(
    items: List<String>,
    emptyHint: String,
    horizontalPadding: Dp = 20.dp,
    onPick: (String) -> Unit,
) {
    if (items.isEmpty()) {
        Text(
            text = emptyHint,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary.copy(alpha = 0.8f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = horizontalPadding, end = horizontalPadding, bottom = 16.dp),
        )
        return
    }

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = horizontalPadding, end = horizontalPadding, bottom = 16.dp),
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

/**
 * 卡片内每一行的左右留白。卡外还留 16dp（[SettingsStyle.ScreenPadding]），
 * 所以文字最终距屏幕边 32dp —— 和设置页的分组列表同一口径。
 */
private val FormCardRowPadding = 16.dp

/**
 * 表单分组卡片：直接复用设置页那套 [SettingsCard]（纯白、20dp 圆角、左右 16dp 留白），
 * 行与行之间插一条 [CardDivider]。整页因此和设置页是同一套「一组一卡」的语言，
 * 不再是平铺的行 + 贯穿整页的分割线。
 */
@Composable
private fun FormCard(content: @Composable ColumnScope.() -> Unit) {
    SettingsCard(
        // 卡与卡之间留 12dp，和设置页的分组间距一致。
        modifier = Modifier.padding(bottom = SettingsStyle.CardGap),
        // 表单行没有前置图标，分割线从文字左缘起笔。
        dividerStart = SettingsStyle.DividerStartNoIcon,
        content = content,
    )
}

/** 卡片内行间的发丝线：粗细微一个物理像素，颜色与设置页同一条。 */
@Composable
private fun CardDivider() {
    SettingsDivider()
}

/**
 * 周次面板：先给「单周 / 双周 / 全选」三个文字动作，再按 5 列排全部周次，点一下切换选中。
 * 允许任意跳周（1,3,8 这种），写回时由 [WeekExpression.format] 压成 `1-8周` 或 `1,3,8周`。
 *
 * 快捷项是**开关**：点「双周」= 把选择整体换成双周，再点一次则全部取消。这是唯一的
 * 一键清空入口——否则想撤掉二十个周次得挨个点。三个预设都不命中（手点成 1,3,8 这种
 * 混合）时，上面那条横杠原地淡出：它表示「当前整体落在哪个预设上」，不是「按钮被按过」。
 */
@Composable
private fun WeekPickerSheet(
    totalWeeks: Int,
    initial: Set<Int>,
    onConfirm: (Set<Int>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(initial) }

    val allWeeks = remember(totalWeeks) { (1..totalWeeks).toSet() }
    val oddWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 1 }.toSet() }
    val evenWeeks = remember(allWeeks) { allWeeks.filter { it % 2 == 0 }.toSet() }

    GlassSheet(
        title = "请选择课程周期",
        confirmEnabled = selected.isNotEmpty(),
        onDismiss = onDismiss,
        onConfirm = { onConfirm(selected) },
    ) {
        // 三个文字动作等分铺满，和下方网格共用一个左右缘；选中只靠一条 2dp 横杠，
        // 面板里因此没有第二个「面」和空心环抢注意力。
        // 已生效的那一项**再点一次就清空**（开关），这是唯一的一键清空入口——否则想把
        // 二十个周次全去掉得挨个点一遍。清空时横杠原地淡出，不是滑回第一项。
        WeekPresetTabs(
            labels = listOf("单周", "双周", "全选"),
            activeIndex = when {
                selected == allWeeks -> 2
                selected == oddWeeks -> 0
                selected == evenWeeks -> 1
                else -> null
            },
            onPick = { index ->
                val preset = when (index) {
                    0 -> oddWeeks
                    1 -> evenWeeks
                    else -> allWeeks
                }
                selected = if (selected == preset) emptySet() else preset
            },
        )

        Spacer(Modifier.height(10.dp))

        // 与「选择周次」共用同一套周次圆，但这里画空心环（[WeekPickStyle.Ring]）：
        // 添课的周期经常一选十几周，实心圆排成三行就是一堵蓝墙；环只留轮廓，
        // 「这一周被选中」仍然闭合可辨，墨水量却降下来。
        // **这里绝对不标本周**（2026-12-09 用户明确要求，并且不许再加）：添课选周期
        // 关心的是「这门课第几周上」，不是「现在第几周」；多选连片时多一圈蓝反而干扰。
        WeekPickerGrid(
            totalWeeks = totalWeeks,
            isSelected = { it in selected },
            onPick = { week ->
                selected = if (week in selected) selected - week else selected + week
            },
            style = WeekPickStyle.Ring,
            modifier = Modifier
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
        )
    }
}

/**
 * 节次面板：三列滚轮「星期 / 开始节 / 结束节」，中间一行是选中项。
 *
 * 让路规则两侧不同（见 [rememberWheelRangeState]）：开始节滚过结束时**结束节让开一格**，
 * 两列不会粘成同一节；结束节则可以收到和开始节同一节，「只上第 2 节」= 2–2。让开只是
 * 临时位移，两列各自记着用户定下的值，滚回来就复原，不会一层层往上叠。
 */
@Composable
private fun SlotPickerSheet(
    periodCount: Int,
    initial: TimeSlot,
    onConfirm: (TimeSlot) -> Unit,
    onDismiss: () -> Unit,
) {
    // 先把初始值归一：起止倒置的旧数据要在这里理顺，滚轮一进来就该是合法的一对。
    var day by remember { mutableIntStateOf(initial.day) }
    val range = rememberWheelRangeState(
        start = initial.start,
        end = initial.end,
        // 开始节滚过结束时结束节让开一格（两列不粘在一起）；结束节可以收到和开始节同一节，
        // 「只上第 2 节」= 2–2。教务课表里本来就有一节一上的课。
        gapForStart = 1,
        gapForEnd = 0,
        lo = 1,
        hi = periodCount,
    )

    val periods = remember(periodCount) { (1..periodCount).map { "第${it}节" } }

    GlassSheet(
        title = "请选择课程节数",
        onDismiss = onDismiss,
        onConfirm = { onConfirm(TimeSlot(day, range.start, range.end)) },
    ) {
        WheelFrame(
            modifier = Modifier.fillMaxWidth(),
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
                // initialIndex 只在首次组合时被 LazyListState 读一次，之后由 syncIndex 驱动。
                initialIndex = range.start - 1,
                // 滚轮回调给的是 0 基下标，状态收的是节号。
                onSelect = { range.onStartPicked(it + 1) },
                syncIndex = range.start - 1,
                modifier = Modifier.weight(1f),
            )
            // 开始节和结束节之间的短横线，示意「从第几节到第几节」。
            WheelDash(modifier = Modifier.padding(horizontal = 2.dp))
            WheelColumn(
                values = periods,
                initialIndex = range.end - 1,
                onSelect = { range.onEndPicked(it + 1) },
                syncIndex = range.end - 1,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
