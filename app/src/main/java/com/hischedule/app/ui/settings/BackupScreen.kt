package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsNavRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing

/**
 * 「备份与恢复」子页：整库导出与整库恢复的两个入口。
 *
 * 2026-12-18 用户要求：这两件事不要做成「一行点开菜单」，而要进一个子页，
 * 把原来「导出备份 / 从备份恢复」两行原样放进来。
 * —— 它们是两个会调起系统文件选择器的重操作，各占一行、各带一句说明，比塞进菜单更清楚；
 * 菜单适合「就地切换」，这里要的是「换一个地方做事」。
 *
 * 顺序沿用原来的：导出在前、恢复在后。恢复会**替换**本机数据（选完文件还会再弹一次确认），
 * 属于危险动作，压在下面对。
 *
 * 顶栏返回与系统返回都由 `AppRoot` 的导航栈处理（这一页是栈里的普通二级页）。
 */
@Composable
fun BackupScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    /** 导出：AppRoot 里那套「序列化 → 系统另存为」的现成流程。 */
    onExport: () -> Unit,
    /** 恢复：AppRoot 里那套「系统选文件 → 解析 → 确认后替换」的现成流程。 */
    onRestore: () -> Unit,
) {
    val lastBackupAt by vm.lastBackupAt.collectAsState()

    ScrollPage(
        topBar = { PageTopBar(title = "备份与恢复", onBack = onBack) },
        contentPadding = PaddingValues(top = SettingsStyle.FirstCardGap, bottom = AppSpacing.Xxl),
        spacing = SettingsStyle.CardGap,
    ) {
        SettingsCard {
            SettingsNavRow(
                // 上箭头：把整库「送出去」，是这一行一直在用的图标。
                icon = AppIcons.Upload,
                title = "导出备份",
                // 右侧只报「上次导出是哪天」：备份是「某一天的全部数据」，写到分钟反而像定时任务。
                value = lastBackupAt?.let(::formatBackupDate),
                onClick = onExport,
            )
            SettingsDivider()
            SettingsNavRow(
                // 逆时针箭头 + 时钟：从一份文件把状态倒回去。
                icon = AppIcons.Restore,
                title = "从备份恢复",
                onClick = onRestore,
            )
        }
    }
}

/**
 * `2026-12-14` → `2026年12月14日`：右侧灰字不暴露 ISO 的横杠写法。
 *
 * 我的页那一行和本页共用同一份格式化：两处显示的是同一个日期，写法不该出现两种。
 */
internal fun formatBackupDate(raw: String): String? {
    val parts = raw.split("-")
    if (parts.size != 3) return null
    val month = parts[1].toIntOrNull() ?: return null
    val day = parts[2].toIntOrNull() ?: return null
    return "${parts[0]}年${month}月${day}日"
}
