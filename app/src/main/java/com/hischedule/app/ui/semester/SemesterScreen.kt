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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.displayName
import com.hischedule.app.ui.DOCK_PILL_GAP
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.DOCK_PILL_ICON_SIZE
import com.hischedule.app.ui.DOCK_PILL_LABEL_SIZE
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AnimatedListRow
import com.hischedule.app.ui.components.CreateSemesterSheet
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.GlassDock
import com.hischedule.app.ui.components.DockPillWidth
import com.hischedule.app.ui.components.GlassDockSlot
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.confirm
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.DialogNote
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.Outline
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import com.hischedule.app.ui.theme.OnAccent
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AccentFill

/**
 * 课表页（数据层仍是一「学期」一条）：按学年分组列出所有课表，点整行设为当前。
 * 顶栏「管理」进入选择模式后，整行变成勾选框，勾几张之后从底部一并删掉。
 *
 * 一张课表最多只有一张「当前」：用户点哪张就是哪张；把当前那张删掉之后没有后备，
 * 课表页回到空态，等用户重新选一张。
 *
 * 新建走底部「新建课表」面板，建完设为当前。同一个学期只能有一张课表：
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
    // 「当前课表」只有用户自己点出来的这一种：点一行就是把它设为当前，
    // 课表页、开学日/周数、加课都跟着换过去。
    val selectedSemester by vm.selectedSemester.collectAsState()
    // 选择模式：顶栏「管理」进入。进入后行尾出现方形勾选框，
    // 整行点击也从「切换学期」变成「勾 / 取消勾」——这时切学期反而是误触。
    var selecting by remember { mutableStateOf(false) }
    // 勾中的课表 id。存 id 而不是 Semester 对象：列表会因为改开学日、导入课程而刷新，
    // 勾选状态要跟着新数据走，不能停在旧快照上。
    var selected by remember { mutableStateOf(emptySet<String>()) }
    // 新建课表的面板由 AppRoot 的玻璃宿主画，这里只持有它的引用。
    // 开学日期、教学周数不在这里改：这一页只管「选用 / 新建 / 删除」，
    // 那些参数统一在「我的」页里设置（见 MineScreen）。
    val glassSheet = LocalGlassSheetHost.current
    // 点「创建」时撞上已存在的学期：记下它的名字，弹卡片说明（空则表示不弹）。
    var existingSemesterName by remember { mutableStateOf<String?>(null) }
    // 删除确认不再是「先记一份 pendingDelete 状态、组合里再画卡片」：
    // 点「删除」那一刻直接把快照做成面板内容交给玻璃宿主（见 bottomBar 的 onClick）。
    // 快照仍然在这一刻定死，之后列表刷新不会让面板里的数字悄悄变。
    // 每张课表的门数（按课名去重）：行上要显示，删除确认里也要加总。
    // 直接订阅响应式 Flow：删课、重建学期后数字立即刷新，不会停在旧值。
    val counts by vm.courseCounts.collectAsState(initial = emptyMap())

    // 勾中的课表实体（按列表顺序，不是勾选顺序）：删除确认里按这个顺序列名字。
    // 已删掉的 id 自然会被过滤掉，不需要再单独清理一遍 selected。
    val picked = semesterList.filter { it.id in selected }
    val pickedCourseCount = picked.sumOf { counts[it.id] ?: 0 }

    // 上一次组合时见过的课表 id（null = 还没拿到过列表）：新增了谁靠它算。
    var knownIds by remember { mutableStateOf<Set<String>?>(null) }
    val currentIds = semesterList.map { it.id }.toSet()
    // 新增的课表必须在「数据刚变」的那一帧就算出来：行第一次组合时就要带上
    // appearing = true，放到 LaunchedEffect 里再更新已经晚了一帧，行会以「已显示」
    // 的状态建好，展开动画根本不会播。
    val enteringNow = knownIds?.let { currentIds - it }.orEmpty()
    // 登记新状态放到组合之后做（组合期不写状态）。
    SideEffect {
        knownIds = currentIds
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
            // 平时一颗「新建」。选择模式里换成一颗「删除」：勾选期间再加课表是误触。
            // 两个状态共用同一颗玻璃、只换图标与文字，切换时才不会出现两块玻璃叠在一起。
            GlassDockSlot {
                val dockTint by animateColorAsState(
                    targetValue = if (selecting) MaterialTheme.colorScheme.error else InteractionInk,
                    animationSpec = tween(MotionScale.of(180)),
                    label = "dockTint",
                )
                GlassDock(
                    text = "",
                    icon = AppIcons.Plus,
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
                            val pending = PendingDelete(
                                targets = targets,
                                isCurrentIncluded = targets.any { it.id == selectedSemester?.id },
                                noSemesterLeft = targets.size == semesterList.size,
                                courseCount = pickedCourseCount,
                            )
                            // 下面就是拇指刚点过「删除」的位置，确认面板直接从这里升起来，
                            // 不用再把手指挪到屏幕中段（见 ConfirmSheet 的注释）。
                            glassSheet?.confirm(
                                title = deleteSemestersTitle(pending),
                                onConfirm = {
                                    // 删完退回普通模式：勾选的对象已经不在了，
                                    // 留在选择模式里只会面对一串没勾的东西。
                                    selecting = false
                                    selected = emptySet()
                                    // 直接删，不再逐行播收起动画：
                                    // 多选时几张卡同时收缩，卡片先塌成一条只剩学年标题的空卡，
                                    // 200ms 后数据才删、空卡再突然消失；面板关闭动画、
                                    // 勾选框退场也挤在同一段时间里，看起来又乱又掉帧。
                                    vm.deleteSemesters(pending.targets.map { it.id })
                                },
                            ) {
                                DeleteSemestersNote(pending)
                            }
                        }
                    },
                    // 一个都没勾时留在原地、只是变淡：让它消失会让「删除」这件事
                    // 看起来没发生过，勾上之后又突然从底下冒出来。
                    enabled = if (selecting) picked.isNotEmpty() else true,
                    contentColor = dockTint,
                    modifier = Modifier.widthIn(min = DockWidth),
                    content = { tint ->
                        Crossfade(
                            targetState = selecting,
                            animationSpec = tween(MotionScale.of(180)),
                            label = "dockContent",
                        ) { isSelecting ->
                            // 图标在上、文字在下，随选择态切换；内边距已在
                            // GlassDock 里给过，这里只排竖排内容。
                            // 尺寸读 DockMetrics 的 DOCK_PILL_*：自绘内容如果另写一套，
                            // 这颗胶囊就是全 App 唯一一颗「图标比别人小、文字比别人大」的。
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = if (isSelecting) {
                                        AppIcons.Trash
                                    } else {
                                        AppIcons.Plus
                                    },
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(DOCK_PILL_ICON_SIZE),
                                )
                                Spacer(Modifier.height(DOCK_PILL_GAP))
                                Text(
                                    text = if (isSelecting) "删除" else "新建",
                                    fontSize = DOCK_PILL_LABEL_SIZE,
                                    lineHeight = (DOCK_PILL_LABEL_SIZE.value + 2).sp,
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
            // 空态是一条短句，不是一张白卡。
            //
            // 白卡（SettingsCard）是「正文内容」的容器：它暗示卡里有一组可读的行，
            // 而这里只有一个状态，卡壳比文字还重。原来卡里还写了两行说明
            //（「点下方新建先建一张空课表，课程可以手动添加，也可以在课表页从教务导入」），
            // 既解释了用户看得见的按钮，又把一句话拆成三件事，读起来很杂。
            // 按设计系统，空状态统一走 HintSlot + CenteredHint：一句「还没有课表」，
            // 动作交给底部那颗「新建」。
            HintSlot { CenteredHint("还没有课表") }
        }

        val groups = semesterGroups(semesterList)
        groups.forEach { (year, list) ->
            // 一学年一张卡：学年是这一页的一级信息（先认学年，再认学期），
            // 所以它是卡外那行**黑色中等字重**的标题，不再是 13sp 灰字——
            // 之前学年比行里的「第1学期」还轻，第一眼分不出这是哪一学年。
            Text(
                text = "${year}学年",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                modifier = Modifier.padding(start = SettingsStyle.ScreenPadding + 4.dp),
            )
            // 这组行没有行首图标，分割线要从行标题的左缘起笔（16dp）。
            // 不传的话用的是「让开图标」的 43dp 默认值，线前面空出一大截，
            // 看着不像在分隔内容，倒像是线短了一截。
            SettingsCard(dividerStart = SettingsStyle.DividerStartNoIcon) {
                list.forEachIndexed { index, item ->
                    // 每行按课表 id 定身份：AnimatedListRow 的收起状态挂在组合位置上，
                    // 只按下标渲染的话，删掉中间一张课表，它后面那张会顶到这个「已收起」
                    // 的位置上、跟着一起消失（添加课程页的时段行踩过同一个坑）。
                    key(item.id) {
                        // 分割线和行一起长出来 / 收回去：线留在外面的话，
                        // 删掉某一行会先看到一条没有内容的细线挂在那里。
                        AnimatedListRow(
                            appearing = item.id in enteringNow,
                        ) {
                            if (index > 0) SettingsDivider()
                            SemesterRow(
                                semester = item,
                                isCurrent = item.id == selectedSemester?.id,
                                selecting = selecting,
                                isSelected = item.id in selected,
                                courseCount = counts[item.id] ?: 0,
                                onToggleSelect = {
                                    selected = if (item.id in selected) {
                                        selected - item.id
                                    } else {
                                        selected + item.id
                                    }
                                },
                                // 点整行就是设为当前：课表页立刻换成这张。
                                onSwitch = {
                                    if (item.id != selectedSemester?.id) vm.selectSemester(item.id)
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
            icon = AppIcons.InfoCircle,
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
 * 删除面板的标题：单张用行上那四个字（「第1学期」），和用户刚点的那一行一字不差；
 * 多张就只报总数——再列一遍名字就是第二行小字，勾过哪几张用户自己刚点过。
 */
private fun deleteSemestersTitle(pending: PendingDelete): String =
    if (pending.targets.size == 1) {
        "删除「${semesterLabel(pending.targets.first())}」？"
    } else {
        "删除 ${pending.targets.size} 张课表？"
    }

/**
 * 面板正文只留一句：删掉多少门课、删完当前课表会怎样，合成一句话说。
 *
 * 以前是「列勾了哪几张」+「多少门课」+「当前课表会怎样」三行小字，读起来像免责声明；
 * 勾了哪几张用户刚刚点过，标题也报了数量，不需要再复述一遍。
 */
@Composable
private fun DeleteSemestersNote(pending: PendingDelete) {
    val single = pending.targets.size == 1
    val text = when {
        // 删光是最坏结果：这一句用 error 色。
        // 数字是几张课表加起来的，不能说「这是当前课表，N 门课」——
        // 当前那张可能是空课表，课全在其他几张里。
        pending.noSemesterLeft && pending.courseCount > 0 ->
            "所有课表都会删除，共 ${pending.courseCount} 门课程，删完就没有课表了。"
        pending.noSemesterLeft -> "所有课表都会删除，删完就没有课表了。"
        // 只有一张时课全归它，可以说「这是当前课表，N 门课程」。
        pending.isCurrentIncluded && pending.courseCount > 0 && single ->
            "这是当前课表，${pending.courseCount} 门课程会一并删除，删完需要重新选择一张。"
        pending.isCurrentIncluded && pending.courseCount > 0 ->
            "当前课表也在其中，共 ${pending.courseCount} 门课程会一并删除，删完需要重新选择一张。"
        pending.isCurrentIncluded && single -> "这是当前课表，删完需要重新选择一张。"
        pending.isCurrentIncluded -> "当前课表也在其中，删完需要重新选择一张。"
        pending.courseCount > 0 -> "${pending.courseCount} 门课程会一并删除，不可恢复。"
        // 空课表、又没删到当前那张：没有可提醒的损失，正文留一句空话不如不写。
        else -> null
    }
    if (text == null) return
    DialogNote(
        text = text,
        color = if (pending.noSemesterLeft) {
            MaterialTheme.colorScheme.error
        } else {
            TextPrimary
        },
    )
}

/** 待确认删除的课表快照：勾选数、删完还剩不剩课表都在点「删除」那一刻定死。 */
private data class PendingDelete(
    val targets: List<Semester>,
    val isCurrentIncluded: Boolean,
    val noSemesterLeft: Boolean,
    val courseCount: Int,
)

/**
 * 课表行：一张按学年分组的卡里，一个学期（也就是一张课表）占一行。
 *
 * 左边两行字（学期名 + 「X月X日开学 · 共N周 · 12门课」），行尾平时不放东西：
 * 点整行就是把它设为当前课表。开学日期、教学周数不在这一页改——统一到「我的」页里设置。
 *
 * 顶栏「管理」之后，行尾出现方形勾选框，整行点击也跟着从「设为当前」变成「勾 / 取消勾」——
 * 选择模式下切课表是误触，且每点一行就跳走一张课表，根本没法多选。
 *
 * 课名后面最多一枚「当前」小标：全 App 只有一张当前课表，用户点过哪张就是哪张。
 */
@Composable
private fun SemesterRow(
    semester: Semester,
    isCurrent: Boolean,
    selecting: Boolean,
    isSelected: Boolean,
    courseCount: Int,
    onToggleSelect: () -> Unit,
    onSwitch: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SemesterRowMinHeight)
            // 勾中的行**不换底色**（2026-12-09 用户要求）：选中与否只由行尾那颗勾选框表示，
            // 整行垫墨色会把白卡切成一条条深浅不一的横带，扫读时反而更花。
            // 按压反馈与设置行同一套：整块浅灰、无涟漪（松手淡出，轻点也看得见）。
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = if (selecting) onToggleSelect else onSwitch,
            )
            .padding(start = SettingsStyle.RowPaddingStart, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = semesterLabel(semester),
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
                text = (semester.startDate?.let {
                    "${it.monthValue}月${it.dayOfMonth}日开学 · 共${semester.totalWeeks}周"
                } ?: "开学日未设置 · 共${semester.totalWeeks}周") +
                    // 门数按课名去重（多时段只算一门），跟删除确认、课程管理页同一口径。
                    " · " + if (courseCount > 0) "${courseCount}门课" else "暂无课程",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 行尾平时什么都不放：这一页只剩「选哪张看」，参数设置已经收到「我的」页。
        // 选择模式下才出现一颗方形勾选框（与行同高、居中）。
        if (selecting) {
            Spacer(Modifier.width(10.dp))
            RowAction(isSelected = isSelected)
        }
    }
}

/**
 * 选择模式下的方形勾选框（[CheckBoxSize]）。
 *
 * 勾选框是「记号」，不该看起来像能按的按钮，所以它只有描边和实心块，没有玻璃；
 * 点击交给整行——再挂一次 clickable 会在 22dp 的方框外面多出一块按压灰块，
 * 比框本身大一圈，看着像点错了地方。
 */
@Composable
private fun RowAction(
    isSelected: Boolean,
) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier = Modifier
            .size(CheckBoxSize)
            .clip(shape)
            .background(if (isSelected) AccentFill else AppSurface)
            .border(
                width = 1.25.dp,
                color = if (isSelected) Accent else Outline,
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = "已选择",
                tint = OnAccent,
                modifier = Modifier.size(CheckIconSize),
            )
        }
    }
}

/** 「当前」小标：黑底白字，和课程详情卡的性质标签同一档大小。 */
@Composable
private fun CurrentSemesterBadge() {
    Box(
        modifier = Modifier
            // 「当前」小标含文字：大字号下按行高长高，不裁字；1.0 字号仍由 18dp 兜底。
            .heightIn(min = 18.dp)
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

private fun semesterLabel(semester: Semester): String {
    // 先按统一口径归一成「2026-2027 第1学期」，再只取「第N学期」半截：
    // AI / 教务写进来的「2026-2027学年第一学期」也统一显示成阿拉伯数字的「第1学期」。
    val normalized = semester.displayName
    val index = normalized.indexOf("第")
    return if (index >= 0) normalized.substring(index).trim() else normalized
}

/**
 * 按「2026-2027」这样的学年分组，并且**越新越靠前**：
 * - 学年从新到旧（学年区间是固定格式，直接比字符串）；
 * - 同一学年里第2学期在前、第1学期在后（第2学期 3 月开学，比上一年的 9 月新）；
 * - 开学日未知的排在该学年最后，不靠「开学日」也不靠 id 的字典序。
 *
 * 以前组内按学期序号升序、组间跟着数据库 id 降序：同一年第1学期压着第2学期，
 * 而开学日未知的学期 id 以 `unknown-…` 开头，降序时会跑到所有新学年前面。
 */
private fun semesterGroups(semesters: List<Semester>): List<Pair<String, List<Semester>>> {
    val map = LinkedHashMap<String, MutableList<Semester>>()
    semesters.forEach { item ->
        map.getOrPut(academicYear(item)) { mutableListOf() }.add(item)
    }
    return map.map { (year, list) ->
        year to list.sortedWith(
            compareByDescending<Semester> { termIndex(it) }
                .thenByDescending { it.startDate ?: LocalDate.MIN },
        )
    }.sortedByDescending { it.first }
}

/** 学期序号：优先认名字里的「第1/第2（一/二）学期」，认不出来再按开学月份推。 */
private fun termIndex(semester: Semester): Int {
    Regex("""第\s*([一二两12])\s*学期""").find(semester.name)?.let { match ->
        return when (match.groupValues[1]) {
            "二", "两", "2" -> 2
            else -> 1
        }
    }
    // 名字里认不出来时退回开学月份；开学日未知就按「第 1 学期」排（8 月后开学的惯例）。
    return if ((semester.startDate?.monthValue ?: 9) >= 8) 1 else 2
}

private fun academicYear(semester: Semester): String {
    Regex("(\\d{4})\\s*[-–—]\\s*(\\d{4})").find(semester.name)?.let {
        return "${it.groupValues[1]}-${it.groupValues[2]}"
    }
    // 名字里没有学年区间时按开学日推；开学日也未知就落到今年，纯属分组用的兜底。
    val year = semester.startDate?.year ?: LocalDate.now().year
    val start = if ((semester.startDate?.monthValue ?: 9) >= 8) year else year - 1
    return "$start-${start + 1}"
}

