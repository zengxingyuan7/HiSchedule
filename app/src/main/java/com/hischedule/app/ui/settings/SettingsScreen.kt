package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.DownloadSource
import com.hischedule.app.domain.UpdateChannel
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.settings.SettingsSwitchRow
import com.hischedule.app.ui.design.AppHaptics
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.theme.SettingsValue

/**
 * 「设置」二级页：按苹果 HIG《Settings》把不常改的通用偏好集中到一处。
 *
 * 三条口径（2026-12-27 定稿）：
 * 1. **不做应用内暗色模式开关，也不放跳转系统设置的入口**：外观完全跟随系统，
 *    系统级选项交给系统自己管；本页只留 App 内可改的偏好（用户要求删去全部系统深链）。
 * 2. **触感反馈可关**：[AppHaptics] 的应用内总开关与系统「触感反馈」取交集，
 *    任一关闭即全 App 静默（HIG《Playing haptics》：Make haptics optional）。
 * 3. **只放跨页通用偏好**：「显示非本周课程」只作用于「课表」tab，已就地放在该页
 *    「+」菜单；课表管理 / 开学日期 / 周数 / 上课时间属于任务现场，留在「我的」页。
 *
 * 更新偏好（自动检测更新 / 更新渠道 / 下载源）从「关于」页迁来，原处删除，避免一份设置两个入口；
 * 下载源是新增的：安装包不再在下载前测速，由用户自己选 Gitee 或 GitHub。
 *
 * 行首不放图标（2026-12-27 用户按 HIG 指正）：iOS「设置」只有根页面行首有图标区分功能域，
 * 进入二级页面后各行都是纯文字行，靠分组标题 + 右侧值 / 开关 / 折角表达；这里与
 * 「关于」「学生账号」两个二级页保持一致，分割线走 `DividerStartNoIcon` 对齐文字左缘。
 */
@Composable
fun SettingsScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
) {
    val settings by vm.settings.collectAsState()

    // 开关乐观更新：先本地翻转，DataStore 写盘在后台追上，手感不卡一拍。
    var hapticsOptimistic by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(settings.hapticsEnabled) { hapticsOptimistic = null }
    val hapticsChecked = hapticsOptimistic ?: settings.hapticsEnabled
    val toggleHaptics = {
        val next = !(hapticsOptimistic ?: settings.hapticsEnabled)
        hapticsOptimistic = next
        // 立刻同步到 AppHaptics，不等 DataStore 异步回流：关掉的当次翻转与之后的
        // 手势都必须即时静默，打开时 AppSwitch 的 Impact 也能当次响。
        AppHaptics.setAppEnabled(next)
        vm.setHapticsEnabled(next)
        Unit
    }

    ScrollPage(
        topBar = { PageTopBar(title = "设置", onBack = onBack) },
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            bottom = 28.dp,
        ),
        spacing = SettingsStyle.CardGap,
    ) {
        SettingsCard(
            title = "触感",
            dividerStart = SettingsStyle.DividerStartNoIcon,
        ) {
            SettingsSwitchRow(
                title = "触感反馈",
                checked = hapticsChecked,
                onCheckedChange = { toggleHaptics() },
            )
        }

        SettingsCard(
            title = "更新",
            dividerStart = SettingsStyle.DividerStartNoIcon,
        ) {
            SettingsSwitchRow(
                title = "自动检测更新",
                checked = settings.autoCheckUpdate,
                onCheckedChange = { vm.setAutoCheckUpdate(it) },
            )
            SettingsDivider()
            ChannelRow(
                channel = settings.releaseChannel,
                onSelect = { vm.setReleaseChannel(it) },
            )
            SettingsDivider()
            DownloadSourceRow(
                source = settings.downloadSource,
                onSelect = { vm.setDownloadSource(it) },
            )
        }
    }
}

/**
 * 更新渠道行：从「关于」页原样迁来，仍用 App 统一的勾选弹出菜单二选一。
 */
@Composable
private fun ChannelRow(
    channel: UpdateChannel,
    onSelect: (UpdateChannel) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // 弹窗开着（含收起动画）期间原行保持按压灰底，选择结束、收起完成才一起松开。
    var pressed by remember { mutableStateOf(false) }
    val valueColor = SettingsValue

    Box {
        SettingsRow(
            title = "版本类型",
            value = channelLabel(channel),
            valueColor = valueColor,
            showChevron = false,
            pressed = pressed,
            trailing = {
                Icon(
                    imageVector = AppIcons.Selector,
                    contentDescription = null,
                    tint = valueColor,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = {
                pressed = true
                expanded = true
            },
        )

        if (expanded) {
            AnimatedPopupMenu(
                items = listOf(
                    PopupMenuItem(
                        label = "正式版",
                        checked = channel == UpdateChannel.STABLE,
                        showCheck = true,
                    ) { if (UpdateChannel.STABLE != channel) onSelect(UpdateChannel.STABLE) },
                    PopupMenuItem(
                        label = "预览版",
                        checked = channel == UpdateChannel.PRE_RELEASE,
                        showCheck = true,
                    ) { if (UpdateChannel.PRE_RELEASE != channel) onSelect(UpdateChannel.PRE_RELEASE) },
                ),
                onDismiss = {
                    expanded = false
                    pressed = false
                },
                width = 160.dp,
                rowHeight = 44.dp,
                // 面板顶边从触发行的中线开始（上移半行），只盖住该行下半截。
                offsetY = SettingsStyle.RowHeight / 2,
            )
        }
    }
}

private fun channelLabel(channel: UpdateChannel): String =
    if (channel == UpdateChannel.STABLE) "正式版" else "预览版"

/**
 * 下载源行：安装包不再下载前测速，由用户自己选 GitHub 或 Gitee 镜像（GitHub 排第一，默认 Gitee）。
 * 更新检测与更新日志仍然同时走两个来源，这里只决定 APK 从哪儿下。
 */
@Composable
private fun DownloadSourceRow(
    source: DownloadSource,
    onSelect: (DownloadSource) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    val valueColor = SettingsValue

    Box {
        SettingsRow(
            title = "下载来源",
            value = downloadSourceLabel(source),
            valueColor = valueColor,
            showChevron = false,
            pressed = pressed,
            trailing = {
                Icon(
                    imageVector = AppIcons.Selector,
                    contentDescription = null,
                    tint = valueColor,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = {
                pressed = true
                expanded = true
            },
        )

        if (expanded) {
            AnimatedPopupMenu(
                items = listOf(
                    PopupMenuItem(
                        label = downloadSourceLabel(DownloadSource.GITHUB),
                        checked = source == DownloadSource.GITHUB,
                        showCheck = true,
                    ) { if (DownloadSource.GITHUB != source) onSelect(DownloadSource.GITHUB) },
                    PopupMenuItem(
                        label = downloadSourceLabel(DownloadSource.GITEE),
                        checked = source == DownloadSource.GITEE,
                        showCheck = true,
                    ) { if (DownloadSource.GITEE != source) onSelect(DownloadSource.GITEE) },
                ),
                onDismiss = {
                    expanded = false
                    pressed = false
                },
                width = 160.dp,
                rowHeight = 44.dp,
                // 面板顶边从触发行的中线开始（上移半行），只盖住该行下半截。
                offsetY = SettingsStyle.RowHeight / 2,
            )
        }
    }
}

private fun downloadSourceLabel(source: DownloadSource): String =
    if (source == DownloadSource.GITEE) "Gitee" else "GitHub"
