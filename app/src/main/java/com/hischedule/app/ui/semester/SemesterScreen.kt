package com.hischedule.app.ui.semester

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AnimatedListRow
import com.hischedule.app.ui.components.CreateSemesterSheet
import com.hischedule.app.ui.components.LIST_ROW_EXIT_MS
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.GlassDock
import com.hischedule.app.ui.components.DockPillWidth
import com.hischedule.app.ui.components.GlassDockSlot
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.OnInteractionInk
import com.hischedule.app.ui.theme.Outline
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 课表页（数据层仍是一「学期」一条）：按学年分组列出所有课表，点整行切换。
 * 顶栏「管理」进入选择模式后，整行变成勾选框，勾几张之后从底部一并删掉。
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
    // 选择模式：顶栏「管理」进入。进入后行尾的「编辑」胶囊原地收成方形勾选框，
    // 整行点击也从「切换课表」变成「勾 / 取消勾」——这时切课表反而是误触。
    var selecting by remember { mutableStateOf(false) }
    // 勾中的课表 id。存 id 而不是 Semester 对象：列表会因为改开学日、导入课程而刷新，
    // 勾选状态要跟着新数据走，不能停在旧快照上。
    var selected by remember { mutableStateOf(emptySet<String>()) }
    // 行尾那颗「编辑」（课表设置）：开学日期与教学周数都在同一张玻璃面板里改（见下面的 Sheet）。
    // 新建课表的面板由 AppRoot 的玻璃宿主画，这里只持有它的引用。
    val glassSheet = LocalGlassSheetHost.current
    // 点「创建」时撞上已存在的学期：记下它的名字，弹卡片说明（空则表示不弹）。
    var existingSemesterName by remember { mutableStateOf<String?>(null) }
    // 课程数只在删除确认里用（卡片上不显示有几门课）。
    // 直接订阅响应式 Flow：删课、重建学期后数字立即刷新，不会停在旧值。
    val counts by vm.courseCounts.collectAsState(initial = emptyMap())

    // 勾中的课表实体（按列表顺序，不是勾选顺序）：删除确认里按这个顺序列名字。
    // 已删掉的 id 自然会被过滤掉，不需要再单独清理一遍 selected。
    val picked = semesterList.filter { it.id in selected }
    val pickedCourseCount = picked.sumOf { counts[it.id] ?: 0 }

    // 删除动画：先让这几行在原位收起，播完再真的从库里删。收起期间数据没动，行不会先弹回去。
    var leavingIds by remember { mutableStateOf(emptySet<String>()) }
    // 上一次组合时见过的课表 id（null = 还没拿到过列表）：新增了谁靠它算。
    var knownIds by remember { mutableStateOf<Set<String>?>(null) }
    val currentIds = semesterList.map { it.id }.toSet()
    // 新增的课表必须在「数据刚变」的那一帧就算出来：行第一次组合时就要带上
    // appearing = true，放到 LaunchedEffect 里再更新已经晚了一帧，行会以「已显示」
    // 的状态建好，展开动画根本不会播。
    val enteringNow = knownIds?.let { currentIds - it }.orEmpty()
    // 登记新状态、清掉已经不存在的收起标记，都放到组合之后做（组合期不写状态）。
    SideEffect {
        knownIds = currentIds
        leavingIds = leavingIds intersect currentIds
    }
    val scope = rememberCoroutineScope()

    // 删除：先播收起动画，再落库。时长与 AnimatedListRow 的收起一致，接得上。
    fun deleteWithAnimation(ids: List<String>) {
        if (ids.isEmpty()) return
        leavingIds = ids.toSet()
        scope.launch {
            delay(LIST_ROW_EXIT_MS.toLong())
            vm.deleteSemesters(ids)
        }
    }

    // 把最后一张课表也删掉后，选择模式没有对象可管，顶栏还挂着「取消」很奇怪——
    // 这时自动收回来。除此之外都停在里面，方便连着再勾一张。
    LaunchedEffect(semesterList.isEmpty()) {
        if (semesterList.isEmpty()) {
            selecting = false
            selected = emptySet()
        }
    }

    // 选择模式里，系统返回手势先退出选择（和顶栏右侧那颗「取消」一致），
    // 而不是直接把这一页关掉——勾选还在手上时一次误滑就全丢了。
    // 左上角「返回」不受影响：它永远是「离开这一页」。
    BackHandler(enabled = selecting) {
        selecting = false
        selected = emptySet()
    }

    ScrollPage(
        topBar = {
            PageTopBar(
                title = "课表管理",
                // 左上角永远是「返回」：离开这一页。选择模式的退出交给右边那颗「取消」，
                // 一颗按钮只做一件事，滑到左边找出口时不会担心顺手把页面关了。
                onBack = onBack,
                // 没有课表时连「管理」都不给：没有东西可勾，按钮摆在那儿只会被人点一下。
                // 进入选择模式后「管理」原地变成「取消」——同一颗按钮负责进、出。
                // 不再提供「全选 / 取消全选」：这一页最多也就几张课表，逐个点比先全选再
                // 取消掉不想要的那张更省事，顶栏也不必为此在两个功能之间反复换字。
                actionText = when {
                    selecting -> "取消"
                    semesterList.isEmpty() -> null
                    else -> "管理"
                },
                // 「管理 / 取消」都是两个字，宽度本来就一样；仍然传进来定宽，
                // 免得哪天改文案（或系统字体缩放）时胶囊又跟着文字收放、换字时滑一段。
                actionTextVariants = listOf("管理", "取消"),
                onAction = {
                    if (!selecting) {
                        selecting = true
                    } else {
                        // 退出选择模式：勾选一并清掉，下次进来是干净的一张列表。
                        selecting = false
                        selected = emptySet()
                    }
                },
            )
        },
        // 底部留白要把那颗浮层胶囊（64 + 离底 18 + 手势条）算进去，
        // 否则最后一张卡永远停在胶囊背后，滚到底也读不全。
        contentPadding = PaddingValues(top = 8.dp, bottom = 160.dp),
        spacing = SettingsStyle.CardGap,
        bottomBar = {
            // 底部只有一颗胶囊，两个状态互相顶替：平时是「新建」，选择模式里变成「删除」。
            // 两态**尺寸完全一样**（都是窄胶囊、图标在上文字在下的竖排）：2026-12-09 用户
            // 要求「新建也别做成一根通栏横条」，所以不再按文案补间宽度，只补内容色 + 换字。
            //
            // **是一颗玻璃在变，不是两颗在交叉**：原来用两个 AnimatedVisibility 各播
            // fade+slide，切换那 200ms 里两块玻璃、两层阴影、两个 lens 叠在同一处，
            // 看着就是糊成一团。现在玻璃自己的 alpha 恒为 1（对玻璃做透明度动画会建离屏层，
            // 自绘阴影首帧会画成方角，dock 和「回到本周」胶囊都踩过）。
            //
            // 不再铺一道「透明 → 页面底色」的渐变：玻璃本身就该让
            // 背后的课表行透出来，底下再垫一层实色渐变，等于把它糊回一张白卡。
            GlassDockSlot {
                val dockTint by animateColorAsState(
                    targetValue = if (selecting) MaterialTheme.colorScheme.error else InteractionInk,
                    animationSpec = tween(180),
                    label = "dockTint",
                )
                GlassDock(
                    text = "",
                    icon = Icons.Outlined.Add,
                    onClick = {
                        if (!selecting) {
                            // 面板由 AppRoot 的玻璃宿主来画（面板必须落在页面录制层外面，见 GlassSheet.kt），
                            // 这里只负责把内容塞进去；打开动作必须在事件回调里。
                            glassSheet?.show { close ->
                                CreateSemesterSheet(
                                    onCreate = { name, start ->
                                        val existing = semesterList.firstOrNull { it.name == name }
                                        if (existing != null) {
                                            // 已存在的学期不能创建、也不能偷偷重建：面板留着，
                                            // 用户可以先换个学期，或者退出面板去删掉旧的。
                                            existingSemesterName = existing.name
                                        } else {
                                            close()
                                            vm.addSemester(name, start)
                                        }
                                    },
                                    onDismiss = close,
                                )
                            }
                        } else {
                            // 勾选快照在这里取一次：面板是独立于列表画的一份内容，
                            // 之后列表刷新不该让面板里的数字悄悄变。
                            val targets = picked
                            if (targets.isEmpty()) return@GlassDock
                            glassSheet?.show { close ->
                                DeleteSemestersSheet(
                                    targets = targets,
                                    isCurrentIncluded = targets.any { it.id == semester?.id },
                                    nextName = semesterList.firstOrNull { it.id !in selected }?.name,
                                    courseCount = pickedCourseCount,
                                    onDismiss = close,
                                    onConfirm = {
                                        close()
                                        // 删完退回普通模式：勾选的对象已经不在了，
                                        // 留在选择模式里只会面对一串没勾的东西。
                                        selecting = false
                                        selected = emptySet()
                                        deleteWithAnimation(targets.map { it.id })
                                    },
                                )
                            }
                        }
                    },
                    // 一个都没勾时留在原地、只是变淡：让它消失会让「删除」这件事
                    // 看起来没发生过，勾上之后又突然从底下冒出来。
                    enabled = if (selecting) picked.isNotEmpty() else true,
                    contentColor = dockTint,
                    modifier = Modifier.width(DockWidth),
                    content = { tint ->
                        Crossfade(
                            targetState = selecting,
                            animationSpec = tween(180),
                            label = "dockContent",
                        ) { isSelecting ->
                            // 图标在上、文字在下，随选择态切换；内边距已在
                            // GlassDock 里给过，这里只排竖排内容。
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = if (isSelecting) {
                                        Icons.Outlined.DeleteOutline
                                    } else {
                                        Icons.Outlined.Add
                                    },
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (isSelecting) "删除" else "新建",
                                    fontSize = 14.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tint,
                                    maxLines = 1,
                                )
                            }
                        }
                    },
                )
            }
        },
    ) {
        if (semesterList.isEmpty()) {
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
                        text = "点下方「新建」先建一张空课表，" +
                            "课程可以手动添加，也可以在课表页从教务导入。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp,
                    )
                }
            }
        }

        val groups = semesterGroups(semesterList)
        groups.forEach { (year, list) ->
            // 一学年一张卡：学年当卡外的小标题，学期是卡内的一行，行间一条发丝线。
            // 之前是两列半宽卡，只有一个学期时右边半屏全空，且卡内塞不下第二行信息。
            SettingsCard(title = "${year}学年") {
                list.forEachIndexed { index, item ->
                    // 每行按课表 id 定身份：AnimatedListRow 的收起状态挂在组合位置上，
                    // 只按下标渲染的话，删掉中间一张课表，它后面那张会顶到这个「已收起」
                    // 的位置上、跟着一起消失（添加课程页的时段行踩过同一个坑）。
                    key(item.id) {
                        // 分割线和行一起长出来 / 收回去：线留在外面的话，
                        // 删掉某一行会先看到一条没有内容的细线挂在那里。
                        AnimatedListRow(
                            appearing = item.id in enteringNow,
                            disappearing = item.id in leavingIds,
                        ) {
                            if (index > 0) SettingsDivider()
                            SemesterRow(
                                semester = item,
                                isCurrent = item.id == semester?.id,
                                selecting = selecting,
                                isSelected = item.id in selected,
                                onToggleSelect = {
                                    selected = if (item.id in selected) {
                                        selected - item.id
                                    } else {
                                        selected + item.id
                                    }
                                },
                                onSwitch = { if (item.id != semester?.id) vm.switchSemester(item.id) },
                                onEditSettings = {
                                    glassSheet?.show { close ->
                                        SemesterSettingsSheet(
                                            semester = item,
                                            onSave = { startDate, weeks ->
                                                vm.updateSemesterSettings(item.id, startDate, weeks)
                                                close()
                                            },
                                            onDismiss = close,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // 创建按钮撞到已存在学期时的说明卡：只解释、不提供「重建」，要删得先勾掉旧的。
    // 整张卡只留两句话：说清「已经有了」和「先删再建」，不再补一行小字解释删除会连带删课——
    // 那个确认在删除面板里已经说过一次。
    val blockedName = existingSemesterName
    if (blockedName != null) {
        AppConfirmDialog(
            title = "课表已存在",
            icon = Icons.Outlined.Info,
            onDismiss = { existingSemesterName = null },
            primaryLabel = "知道了",
            onPrimary = { existingSemesterName = null },
        ) {
            Text(
                text = "「$blockedName」已经存在，请先删除后再创建。",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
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
private fun SemesterSettingsSheet(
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

    GlassSheet(
        title = "课表设置",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = { onSave(pickDate, pickWeeks) },
    ) {
        Text(
            // 学年 + 第几学期一起给全：只写「第1学期」看不出是哪一年。
            text = "${academicYear(semester)}学年 ${semesterLabel(semester.name)}",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )

        Spacer(Modifier.height(12.dp))
        FieldLabel("开学日期")
        Spacer(Modifier.height(8.dp))
        WheelFrame(itemHeight = 46.dp) {
            WheelColumn(
                values = years.map { "${it}年" },
                initialIndex = years.indexOf(pickYear),
                onSelect = { pickYear = years[it] },
                modifier = Modifier.weight(1f),
                itemHeight = 46.dp,
            )
            WheelColumn(
                values = (1..12).map { "${it}月" },
                initialIndex = pickMonth - 1,
                onSelect = { pickMonth = it + 1 },
                modifier = Modifier.weight(1f),
                itemHeight = 46.dp,
            )
            // 换月后天数会变，只重建「日」这一列，不打断年、月两列。
            key(daysInMonth) {
                WheelColumn(
                    values = (1..daysInMonth).map { "${it}日" },
                    initialIndex = pickDay - 1,
                    onSelect = { pickDayRaw = it + 1 },
                    modifier = Modifier.weight(1f),
                    itemHeight = 46.dp,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        FieldLabel("教学周数")
        Spacer(Modifier.height(8.dp))
        WheelFrame(itemHeight = 46.dp) {
            WheelColumn(
                values = weeks.map { "$it 周" },
                initialIndex = pickWeeks - 1,
                onSelect = { pickWeeks = weeks[it] },
                modifier = Modifier.fillMaxWidth(),
                itemHeight = 46.dp,
            )
        }
    }
}

/** 面板里的小节标题：开学日期 / 教学周数。左对齐，和下面那排滚轮同宽。 */
@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = TextPrimary,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * 删除确认面板：说清「删的是哪几张」「连带删掉多少门课」「删完当前课表会怎样」。
 *
 * 单张和多张共用一张面板：多选时只靠顶栏的数字记不住勾了哪几行，
 * 所以第一行把名字列出来（超过三张就折成「等 N 张」）。
 */
@Composable
private fun DeleteSemestersSheet(
    targets: List<Semester>,
    isCurrentIncluded: Boolean,
    nextName: String?,
    courseCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val single = targets.size == 1
    val names = targets.take(3).joinToString("、") { it.name } +
        if (targets.size > 3) " 等 ${targets.size} 张" else ""

    GlassSheet(
        // 单张用行上那四个字（「第1学期」），和用户刚点的那一行一字不差，也不至于把标题挤成两行；
        // 多张就把总数报出来，具体哪几张在下面一行列。
        title = if (single) {
            "删除「${semesterLabel(targets.first().name)}」？"
        } else {
            "删除 ${targets.size} 张课表？"
        },
        onDismiss = onDismiss,
        confirmText = "删除",
        cancelText = "取消",
        confirmDestructive = true,
        onConfirm = onConfirm,
    ) {
        if (!single) {
            Text(
                text = names,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
        }
        Text(
            text = when {
                courseCount == 0 ->
                    if (single) "这张课表下还没有课程。" else "这些课表下还没有课程。"
                single -> "这张课表下的 $courseCount 门课程会一并删除，且不可恢复。"
                else -> "这些课表下的 $courseCount 门课程会一并删除，且不可恢复。"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                !isCurrentIncluded -> "当前课表不受影响。"
                // 最后一张被删掉是最坏结果，用 error 提醒：这一步没有回头路。
                nextName == null -> "删完后就没有课表了，需要重新创建。"
                single -> "这是当前课表，删除后会自动切换到「$nextName」。"
                else -> "当前课表也在其中，删除后会自动切换到「$nextName」。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (isCurrentIncluded && nextName == null) {
                MaterialTheme.colorScheme.error
            } else {
                TextSecondary
            },
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 课表行：一张按学年分组的卡里，一个学期（也就是一张课表）占一行。
 *
 * 左边两行字（学期名 + 「X月X日开学 · 共N周」），右边一颗小号玻璃胶囊「编辑」。
 * 点整行切换课表，点胶囊进课表设置。
 *
 * 顶栏「管理」之后，那颗胶囊**原地**收成方形勾选框：尺寸、圆角、位置都跟着过渡，
 * 手不用为「改」和「勾」记两处。这时的整行点击不再切课表，而是勾 / 取消勾——
 * 选择模式下切课表是误触，且每点一行就跳走一张课表，根本没法多选。
 *
 * 当前课表的标记改成课名后面那枚小黑胶囊：比原来压在卡角的黑角块轻得多，
 * 也不会挡住描边拐角。
 */
@Composable
private fun SemesterRow(
    semester: Semester,
    isCurrent: Boolean,
    selecting: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onSwitch: () -> Unit,
    onEditSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SemesterRowMinHeight)
            // 勾中的行**不换底色**（2026-12-09 用户要求）：选中与否只由行尾那颗勾选框表示，
            // 整行垫墨色会把白卡切成一条条深浅不一的横带，扫读时反而更花。
            .clickable(onClick = if (selecting) onToggleSelect else onSwitch)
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
        // 行尾这颗「编辑」是扁平的文字按钮：没有底色、没有描边，只有两个字。
        // 一列行、每行都挂同一枚铅笔图标，扫下来只看见一排一样的物件；
        // 写成字才读得出「点它进设置」，也不会在一屏里多出 N 个「按钮」抢视线。
        RowAction(
            selecting = selecting,
            isSelected = isSelected,
            onClick = if (selecting) onToggleSelect else onEditSettings,
        )
    }
}

/**
 * 行尾那颗「编辑」：扁平的文字按钮 + 选择模式下的方形勾选框。
 *
 * 两种状态共用一块固定大小的位置（44×30），所以从「编辑」切到勾选框时，
 * 文字右边缘和方块中心落在同一处，行宽不会跳一下。
 * 勾选框是「记号」，不该看起来像能按的按钮，所以它只有描边和实心块，没有玻璃。
 */
@Composable
private fun RowAction(
    selecting: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = RowActionWidth, height = RowActionHeight)
            // 选择模式下这颗方块只是「记号」，点击交给整行：再挂一次 clickable 会在
            // 26dp 的方框外面多出一块 44×30 的按压灰块，比框本身大一圈，看着像点错了地方。
            // 去掉之后，按压反馈只剩整行那一层淡墨，也就和「点一行勾一行」对上了。
            .then(
                if (selecting) {
                    Modifier
                } else {
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button, onClick = onClick)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 进/出选择模式时「编辑」两个字和方框在同一处交叉淡入：原来直接 if/else 换子项，
        // 文字是瞬间消失、方框瞬间出现的，眼睛会看到一次闪。
        //
        // 两个状态都必须铺满这块 44×30 的占位再自己居中：`Crossfade` 内部是个默认
        // `TopStart` 的 Box，尺寸取「两份内容里更宽的那个」。「编辑」比 22dp 的方框宽，
        // 换形那 150ms 里方框会被摆在容器左上角（比正中偏左半截字宽），等文字淡完、
        // 容器收窄到 22dp 才跳回正中——用户看到的就是「编辑变成正方形后又向右移动了一段」
        // （2026-12-09 反馈）。铺满 + 居中之后容器尺寸恒定，方框一出现就在最终位置上。
        Crossfade(
            targetState = selecting,
            animationSpec = tween(150),
            label = "rowAction",
        ) { isSelecting ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelecting) {
                    val shape = RoundedCornerShape(7.dp)
                    Box(
                        modifier = Modifier
                            .size(CheckBoxSize)
                            .clip(shape)
                            .background(if (isSelected) CardInk else AppSurface)
                            .border(
                                width = 1.25.dp,
                                color = if (isSelected) CardInk else Outline,
                                shape = shape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "已选择",
                                tint = OnInteractionInk,
                                modifier = Modifier.size(CheckIconSize),
                            )
                        }
                    }
                } else {
                    Text(
                        text = "编辑",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = CardInk,
                        maxLines = 1,
                    )
                }
            }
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

/** 卡片里的重色：标题、「当前」标记、勾选框实心块共用，和全局 ink 同值。 */
private val CardInk: Color
    @Composable get() = InteractionInk

/** 行尾动作的固定占位：「编辑」两个字和勾选框都落在这块地方，切换时不跳。 */
private val RowActionWidth = 44.dp
private val RowActionHeight = 30.dp

/**
 * 选择模式下的方形勾选框：比占位小一圈（30 → 22）。
 *
 * 勾选框读起来是「一个标记」，和 16sp 的标题同高反而像另一颗要点的按钮；
 * 22dp 之后它在这一行里的分量正好等于一个记号，也不会被误当成行尾的第二颗按钮。
 */
private val CheckBoxSize = 22.dp
private val CheckIconSize = 13.dp

/**
 * 底部胶囊的宽度：「新建」和「删除」共用 [DockPillWidth] 那一档（两颗字的文案，留足两边呼吸的余量）。
 * 2026-12-09 用户要求新建也做成这颗窄胶囊、别再是一根通栏横条，所以两态同宽、不再补间宽度。
 */
private val DockWidth = DockPillWidth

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

