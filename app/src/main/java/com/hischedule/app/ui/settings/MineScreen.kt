package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.glass.rememberGlassHaptics
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsNavRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.settings.SettingsSwitchRow

/**
 * 「我的」页：一个大标题 + 圆角卡片分组。
 *
 * 顶部只有「我的」三个字，不放头像、昵称、周次摘要——这一页的职责就是把设置项
 * 摆整齐，额外的信息都会抢走第一行卡片的注意力。
 *
 * 每一块是独立的圆角白卡（[SettingsCard]），卡片内每两项之间插一条两端都缩进的细线
 * （[SettingsDivider]），卡片之间露出页面浅灰底，形成「一块一块」的观感。
 * 行本身（图标 + 标题 + 右侧灰字/开关 + 箭头）全部来自公共组件，新页面照抄即可。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MineScreen(
    vm: ScheduleViewModel,
    onOpenSemester: () -> Unit = {},
    onOpenStartDate: () -> Unit = {},
    onOpenWeeks: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenTimetable: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
) {
    val settings by vm.settings.collectAsState()
    val semester by vm.currentSemester.collectAsState(initial = null)

    // 通知入口右侧摘要：哪些提醒开着就显示哪几项；全关时右侧留空——
    // 原来写一句灰字「已关闭」，看着像又一条状态，其实是把「没有」也摆出来。
    val notificationSummary = buildList {
        if (settings.dailyReminderEnabled) add("每日")
        if (settings.notificationsEnabled) add("课前")
    }.joinToString(" · ").ifEmpty { null }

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

    // 顶上留一句「我的」大标题：列表原来紧贴状态栏，手指要够到最边缘才好点，
    // 现在标题把列表整体下推，同时页面也有了层级。
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(top = 10.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap),
    ) {
        item {
            Text(
                text = "我的",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                // 显式绑语义前景色：默认的 LocalContentColor 在这一带可能被上层
                // Surface 固定成浅色模式的黑，切深色后这两个字就留着黑字不跟着变。
                color = TextPrimary,
                modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 8.dp),
            )
        }

        // 课表与它的几个参数：决定「今天第几周、上哪些课」的一组，放在第一块。
        item {
            SettingsCard {
                SettingsNavRow(
                    icon = Icons.Outlined.DateRange,
                    // 入口名与课表页顶栏保持一字不差：外面叫什么，进去还是什么。
                    title = "课表管理",
                    // 还没有课表时右侧给个灰色「未创建」，和下面「未设置」一个待遇。
                    value = semester?.name ?: "未创建",
                    onClick = { onOpenSemester() },
                )
                SettingsDivider()
                // 开学日从「课表管理」里独立出来：它决定整个课表是哪一周，
                // 属于跨课表都要看一眼的设置项，放在这一页一步可达。
                SettingsNavRow(
                    // 用旗子而不是日历：上面「课表管理」已经是日历图标，两枚日历挨在一起分不清。
                    icon = Icons.Outlined.Flag,
                    title = "开学日期",
                    // 显示用中文年月日（2026年9月1日），不暴露 LocalDate 的 2026-09-01 横杠写法。
                    value = semester?.startDate?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" }
                        ?: "未设置",
                    onClick = { onOpenStartDate() },
                )
                SettingsDivider()
                // 周数和开学日一起决定「今天是第几周」：一个定起点，一个定全长。
                // 挨着放，改完日期顺手就能调周数，不用绕去学期管理的弹窗里。
                SettingsNavRow(
                    icon = Icons.Outlined.ViewWeek,
                    title = "教学周数",
                    value = semester?.let { "共 ${it.totalWeeks} 周" } ?: "未设置",
                    onClick = { onOpenWeeks() },
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.Schedule,
                    title = "上课时间",
                    // 只有一套作息，没有名字可显示；这里报节数，和「教学周数 共 20 周」同一种读法。
                    value = "共 ${settings.periodTimes.size} 节",
                    onClick = { onOpenTimetable() },
                )
                SettingsDivider()
                // 课表显示：开关本身说明一切，右侧就放一枚开关，不再挂箭头。
                // 只有点开关才切换：行本身不挂 onClick，点文字不会误触。
                SettingsSwitchRow(
                    icon = Icons.Outlined.Visibility,
                    title = "显示非本周课程",
                    checked = showOtherChecked,
                    onCheckedChange = { toggleShowOther() },
                )
            }
        }

        item {
            SettingsCard {
                SettingsNavRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "课程提醒",
                    badge = "测试功能",
                    value = notificationSummary,
                    onClick = { onOpenNotifications() },
                )
            }
        }

        // 震动反馈独立成块（与「课程提醒」同级）：它控制的是全局的触感体验，
        // 不是课表显示类的小偏好，单独一块更符合它的分量。
        // 震感由 toggleHaptics 自己给（开启响、关闭静音），开关这里不再走通用路径。
        item {
            SettingsCard {
                SettingsSwitchRow(
                    icon = Icons.Outlined.Vibration,
                    title = "震动反馈",
                    badge = "测试功能",
                    checked = hapticsChecked,
                    onCheckedChange = { toggleHaptics() },
                    haptic = false,
                )
            }
        }

        item {
            SettingsCard {
                SettingsNavRow(
                    icon = Icons.Outlined.Info,
                    title = "关于 Hi 课表",
                    onClick = { onOpenAbout() },
                )
            }
        }
    }
}
