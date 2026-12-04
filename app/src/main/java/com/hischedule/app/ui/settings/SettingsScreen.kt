package com.hischedule.app.ui.settings

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.hischedule.app.glass.rememberGlassHaptics
import com.hischedule.app.ui.components.AppSwitch
import com.hischedule.app.ui.components.FeatureBadge
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.DEFAULT_TEMPLATE_NAME
import com.hischedule.app.ui.ScheduleViewModel
import kotlinx.coroutines.launch

/** 分组之间的留白。分组本身是通栏白底，留白处露出页面浅灰背景，形成「分块」。 */
private val GROUP_GAP = 14.dp
private val ROW_HEIGHT = 54.dp
private val ICON_SIZE = 21.dp
private val CHEVRON = Color(0xFFB8BEC7)
/** 设置行按下时的底色：比白底沉一档，和 iPhone 列表的按压灰同一感觉。 */
private val ROW_PRESSED = Color(0xFFEFF0F2)

/**
 * 设置页：模仿主流课表 App 的通栏分组列表。
 *
 * 不用「圆角卡片 + 蓝色分组标题」那一套，改成：白底通栏分组、组间留一条浅灰缝、
 * 每行是「图标 + 标题 + 右侧灰字/开关 + 细箭头」，行与行之间不画分隔线。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    vm: ScheduleViewModel,
    onOpenSemester: () -> Unit = {},
    onOpenStartDate: () -> Unit = {},
    onOpenWeeks: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
) {
    val settings by vm.settings.collectAsState()
    val semester by vm.currentSemester.collectAsState(initial = null)
    val templates by vm.templates.collectAsState()

    // 时间表设置右侧显示当前在用的那套名字；取不到就退回默认的「广海时间表」。
    val activeTemplateName = remember(settings.activeTemplateId, templates) {
        templates.firstOrNull { it.id == settings.activeTemplateId }?.name ?: DEFAULT_TEMPLATE_NAME
    }

    // 通知入口右侧摘要：哪些提醒开着就显示哪几项，全关时只显示「已关闭」。
    val notificationSummary = buildList {
        if (settings.dailyReminderEnabled) add("每日")
        if (settings.notificationsEnabled) add("课前")
    }.joinToString(" · ").ifEmpty { "已关闭" }

    // 开关用乐观更新：先本地翻转、写盘在后台追上。
    // 原来 checked 直接绑 settings，要等 DataStore 写完回流几十毫秒开关才动，
    // 手感就是「卡」；本地先行后开关当帧就翻，写盘完成后自动对齐（多半同值）。
    var showOtherOptimistic by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(settings.showOtherWeekCourses) { showOtherOptimistic = null }
    val showOtherChecked = showOtherOptimistic ?: settings.showOtherWeekCourses
    val toggleShowOther = {
        val next = !(showOtherOptimistic ?: settings.showOtherWeekCourses)
        showOtherOptimistic = next
        vm.setShowOtherWeekCourses(next)
        Unit
    }

    // 震动反馈开关同样乐观更新，默认关闭。
    var hapticsOptimistic by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(settings.hapticsEnabled) { hapticsOptimistic = null }
    val hapticsChecked = hapticsOptimistic ?: settings.hapticsEnabled
    val glassHaptics = rememberGlassHaptics()
    val toggleHaptics = {
        val next = !(hapticsOptimistic ?: settings.hapticsEnabled)
        hapticsOptimistic = next
        // 开启那一下必须响，且要绕过总开关（此刻 appHapticsEnabled 还是 false）：
        // 这是用户唯一能当场验证「马达可用、强度合适」的机会，无声等于没生效。
        // 关闭那一下保持安静——用户刚说「别震了」，再震一次会被当成没关掉。
        if (next) glassHaptics.confirm(bypassGate = true)
        vm.setHapticsEnabled(next)
        Unit
    }

    // 顶上留一句「设置」大标题：列表第一行原来紧贴状态栏，手指要够到最边缘才好点，
    // 现在标题把列表整体下推，同时页面也有了层级。
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(top = 10.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(GROUP_GAP),
    ) {
        item {
            Text(
                text = "设置",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 8.dp),
            )
        }

        item {
            SettingsGroup {
                SettingsRow(
                    icon = Icons.Outlined.DateRange,
                    // 入口名与学期页顶栏保持一字不差：外面叫什么，进去还是什么。
                    title = "学期管理",
                    // 还没有学期时右侧给个灰色「未创建」，和下面「未设置」一个待遇。
                    value = semester?.name ?: "未创建",
                    onClick = { onOpenSemester() },
                )
                // 开学日从「学期管理」里独立出来：它决定整个课表是哪一周，
                // 属于跨学期都要看一眼的设置项，放在设置页一步可达。
                SettingsRow(
                    // 用旗子而不是日历：上面「学期管理」已经是日历图标，两枚日历挨在一起分不清。
                    icon = Icons.Outlined.Flag,
                    title = "开学日期",
                    // 显示用中文年月日（2026年9月1日），不暴露 LocalDate 的 2026-09-01 横杠写法。
                    value = semester?.startDate?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" }
                        ?: "未设置",
                    onClick = { onOpenStartDate() },
                )
                // 周数和开学日一起决定「今天是第几周」：一个定起点，一个定全长。
                // 挨着放，改完日期顺手就能调周数，不用绕去学期管理的弹窗里。
                SettingsRow(
                    icon = Icons.Outlined.ViewWeek,
                    title = "教学周数",
                    value = semester?.let { "共 ${it.totalWeeks} 周" } ?: "未设置",
                    onClick = { onOpenWeeks() },
                )
                SettingsRow(
                    icon = Icons.Outlined.Schedule,
                    title = "时间表设置",
                    value = activeTemplateName,
                    onClick = { onOpenTemplates() },
                )
                // 课表显示：开关本身说明一切，右侧就放一枚开关，不再挂箭头。
                // 只有点开关才切换：行本身不挂 onClick，点文字不会误触。
                SettingsRow(
                    icon = Icons.Outlined.Visibility,
                    title = "显示非本周课程",
                    showChevron = false,
                    trailing = {
                        AppSwitch(
                            checked = showOtherChecked,
                            onCheckedChange = { toggleShowOther() },
                        )
                    },
                )
            }
        }

        // 震动反馈独立成块（与「课程提醒」同级）：它控制的是全局的触感体验，
        // 不是课表显示类的小偏好，单独一块更符合它的分量。
        // 震感由 toggleHaptics 自己给（开启响、关闭静音），开关这里不再走通用路径。
        item {
            SettingsGroup {
                SettingsRow(
                    icon = Icons.Outlined.Vibration,
                    title = "震动反馈",
                    showChevron = false,
                    trailing = {
                        AppSwitch(
                            checked = hapticsChecked,
                            onCheckedChange = { toggleHaptics() },
                            haptic = false,
                        )
                    },
                )
            }
        }

        item {
            SettingsGroup {
                SettingsRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "课程提醒",
                    badge = "测试功能",
                    value = notificationSummary,
                    onClick = { onOpenNotifications() },
                )
            }
        }

        item {
            SettingsGroup {
                SettingsRow(
                    icon = Icons.Outlined.Info,
                    title = "关于 Hi 课表",
                    onClick = { onOpenAbout() },
                )
            }
        }

    }
}

/** 通栏白色分组。 */
@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
        Column(content = content)
    }
}

/**
 * 一行设置项。左侧图标、中间标题、右侧可选灰字与开关，最右一枚细箭头。
 * 不可点的行（如「数据只存在本机」）不显示箭头，也不做点击反馈。
 */
@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    value: String? = null,
    valueColor: Color? = null,
    /** 标题后面的小胶囊，用来标「测试功能」这类状态。 */
    badge: String? = null,
    showChevron: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    // 按下状态驱动一层底色：以前用「collectIsPressedAsState → 重组 → animateColorAsState」，
    // 重组会让动画反复重启，长按时灰底闪跳不跟手。现在换成 draw 阶段的 Indication：
    // 按下/松开直接在绘制层生效，不经过重组——按住多久都稳稳地灰，松手立刻还原。
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = SettingsRowIndication,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            )
            .height(ROW_HEIGHT)
            .padding(start = 20.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
            modifier = Modifier.size(ICON_SIZE),
        )
        Spacer(Modifier.width(14.dp))
        // 标题吃掉剩余宽度：右侧数值再长也只会挤标题，不会把标题压成「学期与…」。
        // 徽章要贴着标题，所以标题自己不再占满整行，改成「标题 + 徽章」一起吃掉剩余宽度。
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (badge != null) {
                Spacer(Modifier.width(6.dp))
                FeatureBadge(badge)
            }
        }
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // 学期名可能很长，给个上限，别把标题挤没。
                modifier = Modifier.widthIn(max = 170.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        if (trailing != null) {
            trailing()
            Spacer(Modifier.width(4.dp))
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = CHEVRON,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 设置行的按压灰：draw 阶段的 Indication。
 *
 * 按下（Press）就画一层浅灰，松开/取消（Release/Cancel）立刻还原——状态用 snapshot
 * state 存、只被 draw() 读，变化只触发重绘不触发重组，长按期间不会因为动画重启而闪跳。
 * 灰底画在 drawContent() 之前：垫在文字底下，不是盖在文字上。
 */
private object SettingsRowIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): androidx.compose.ui.Modifier.Node =
        SettingsRowPressNode(interactionSource)

    // 单例 indication：所有行共用同一份绘制规则，equals 按引用比较即可。
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = "SettingsRowIndication".hashCode()
}

private class SettingsRowPressNode(
    private val interactionSource: InteractionSource,
) : androidx.compose.ui.Modifier.Node(), DrawModifierNode {

    private var pressed by mutableStateOf(false)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> pressed = true
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                    else -> Unit
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        if (pressed) drawRect(ROW_PRESSED)
        drawContent()
    }
}
