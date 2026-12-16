package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.FadeAwayTitle
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsNavRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.settings.SettingsSwitchRow
import com.hischedule.app.ui.theme.InteractionInk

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
    onOpenTimetable: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onRestoreBackup: () -> Unit = {},
) {
    val settings by vm.settings.collectAsState()
    // 这一页的课表信息跟着「当前课表」走：上面三行（课表管理、开学日期、教学周数）
    // 显示的就是用户选中的那张，改也改在那张上。
    val semester = vm.selectedSemester.collectAsState().value
    val lastBackupAt = vm.lastBackupAt.collectAsState().value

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

    // 「我的」大标题跟着内容一起滚，不钉在顶栏、不压灰幕也不反白（用户指定）。
    // 上划时标题慢慢变小、变淡、往左上角偏移，最后消失（见 [FadeAwayTitle]）。
    val scrollState = rememberScrollState()
    ScrollPage(
        // 只要自然上翻，不要顶部模糊（用户指定）。
        topBlur = false,
        scrollState = scrollState,
        contentPadding = PaddingValues(top = AppSpacing.Lg, bottom = 112.dp),
        spacing = SettingsStyle.CardGap,
    ) {
        FadeAwayTitle(scrollState = scrollState) {
            Text(
                text = "我的",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = InteractionInk,
                modifier = Modifier
                    .padding(start = AppSpacing.Xl)
                    .fillMaxWidth(),
            )
        }

        // 课表与它的几个参数：决定「今天第几周、上哪些课」的一组，放在第一块。
        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.Calendar,
                // 入口名与课表页顶栏保持一字不差：外面叫什么，进去还是什么。
                title = "课表管理",
                // 还没有课表时右侧给个灰色「未创建」，和下面「未设置」一个待遇。
                value = semester?.name ?: "未创建",
                onClick = { onOpenSemester() },
            )
            SettingsDivider()
            // 开学日与教学周数都挂在某一节课表上：一张课表都没有时这两行无处可改，
            // 直接不显示（以前是点进去再弹一句「还没有课表」，属于看得见结果的提示）。
            if (semester != null) {
                // 开学日从「课表管理」里独立出来：它决定整个课表是哪一周，
                // 属于跨课表都要看一眼的设置项，放在这一页一步可达。
                SettingsNavRow(
                    // 日历 + 星标：仍是日历，一眼知道是日期；星标把它和上面「课表管理」的纯日历分开。
                    icon = AppIcons.CalendarStar,
                    title = "开学日期",
                    // 显示用中文年月日（2026年9月1日），不暴露 LocalDate 的 2026-09-01 横杠写法。
                    value = semester.startDate
                        ?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" }
                        ?: "未设置",
                    onClick = { onOpenStartDate() },
                )
                SettingsDivider()
                // 周数和开学日一起决定「今天是第几周」：一个定起点，一个定全长。
                // 挨着放，改完日期顺手就能调周数，不用绕去学期管理的弹窗里。
                SettingsNavRow(
                    // 纯数字：这一行讲的就是一个数（共 20 周），数字几何和右侧读数一致。
                    // 不用周视图——dock 上的「本周」tab 已经是日历周视图，同一屏两枚会读成同一件事。
                    icon = AppIcons.Numbers,
                    title = "教学周数",
                    value = "共 ${semester.totalWeeks} 周",
                    onClick = { onOpenWeeks() },
                )
                SettingsDivider()
            }
            SettingsNavRow(
                icon = AppIcons.Clock,
                title = "上课时间",
                // 只有一套作息，没有名字可显示；这里报节数，和「教学周数 共 20 周」同一种读法。
                value = "共 ${settings.periodTimes.size} 节",
                onClick = { onOpenTimetable() },
            )
            SettingsDivider()
            // 课表显示：开关本身说明一切，右侧就放一枚开关，不再挂箭头。
            // 只有点开关才切换：行本身不挂 onClick，点文字不会误触。
            SettingsSwitchRow(
                // 睁眼=显示、闭眼=不看，图标跟着开关状态走，和右侧开关读成同一件事。
                icon = if (showOtherChecked) AppIcons.Eye else AppIcons.EyeClosed,
                title = "显示非本周课程",
                checked = showOtherChecked,
                onCheckedChange = { toggleShowOther() },
            )
        }

        // 数据：整库搬家用。它比设置项重，但又不属于「关于这个 App」的自我描述。
        SettingsCard {
            SettingsNavRow(
                // 箭头朝上 = 把数据交出去；与下面「收回来」的循环箭头成对。
                icon = AppIcons.Upload,
                title = "导出备份",
                // 只显示日期：备份是「某一天的全部数据」，写到分钟反而像定时任务。
                value = lastBackupAt?.let(::formatBackupDate),
                onClick = onExportBackup,
            )
            SettingsDivider()
            SettingsNavRow(
                icon = AppIcons.Restore,
                title = "从备份恢复",
                onClick = onRestoreBackup,
            )
        }

        SettingsCard {
            SettingsNavRow(
                icon = AppIcons.InfoCircle,
                title = "关于 Hi 课表",
                onClick = { onOpenAbout() },
            )
        }

    }
}

/** `2026-12-14` → `2026年12月14日`：右侧灰字不暴露 ISO 的横杠写法。 */
private fun formatBackupDate(raw: String): String? {
    val parts = raw.split("-")
    if (parts.size != 3) return null
    val month = parts[1].toIntOrNull() ?: return null
    val day = parts[2].toIntOrNull() ?: return null
    return "${parts[0]}年${month}月${day}日"
}