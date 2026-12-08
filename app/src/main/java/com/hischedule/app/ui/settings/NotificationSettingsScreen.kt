package com.hischedule.app.ui.settings

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import com.hischedule.app.ui.components.FeatureBadge
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hischedule.app.notification.CourseReminder
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.DurationSheet
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsNavRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.settings.SettingsSwitchRow
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

/** 「课前提醒时间」的可选提前分钟数。 */
private val CLASS_MINUTE_OPTIONS = listOf(5, 10, 15, 20, 30)

/**
 * 课程提醒：上课提醒从这里统一配置。
 *
 * 版式与设置页一致：圆角卡片分组 + 卡片之间留浅灰缝 + 组内两端缩进的细分割线；
 * 标题下方一行灰色说明，右侧开关；「提醒时间」行右侧显示当前值与箭头。
 * 时间调整走 app 统一的「底部面板 + 滚轮」，不再有 Material 弹窗。
 */
@Composable
fun NotificationSettingsScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    // 面板由 AppRoot 的玻璃面板宿主来画（必须在页面录制层外面才采得到背景，见 GlassSheet.kt）。
    val glassSheet = LocalGlassSheetHost.current

    val context = LocalContext.current
    // 正在等系统权限回应的开关：null / "class" / "daily"。
    var awaitingPermission by remember { mutableStateOf<String?>(null) }
    // 提醒默认关闭，只有用户自己打开开关时才申请通知权限；
    // 拒绝就保持关闭状态，并告诉他为什么没有生效。
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val target = awaitingPermission
        awaitingPermission = null
        if (granted) {
            when (target) {
                "class" -> vm.setNotifications(true)
                "daily" -> vm.setDailyReminder(true)
            }
        } else {
            Toast.makeText(
                context,
                "没有通知权限，提醒不会生效。可在系统设置里允许「Hi 课表」发送通知",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    // 打开某个提醒开关：先看权限，缺权限才去申请，申请通过后再真正写设置。
    fun enableReminder(kind: String) {
        val needPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !CourseReminder.canNotify(context)
        if (needPermission) {
            awaitingPermission = kind
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            when (kind) {
                "class" -> vm.setNotifications(true)
                else -> vm.setDailyReminder(true)
            }
        }
    }

    // 顶栏固定、内容滚进状态栏后变模糊（见 ScrollPage）：这一页只有两张卡，
    // 短屏或大字号下才滚得动，有模糊也不影响静止时的观感。
    ScrollPage(
        topBar = { PageTopBar(title = "课程提醒", onBack = onBack) },
        contentPadding = PaddingValues(
            top = 16.dp,
            bottom = 28.dp,
        ),
        spacing = SettingsStyle.CardGap,
    ) {
        // 这一整块还在打磨：进页面先给个明确标记，别让人以为是稳定功能。
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FeatureBadge()
            Spacer(Modifier.width(8.dp))
            Text(
                text = "提醒与通知仍在完善，可能不稳定",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
            )
        }

        SettingsCard(
            title = "课程消息设置",
            dividerStart = SettingsStyle.DividerStartNoIcon,
        ) {
            SettingsSwitchRow(
                title = "每日提醒",
                subtitle = "每天固定时刻，提醒第二天的课程",
                checked = settings.dailyReminderEnabled,
                onCheckedChange = { on ->
                    if (on) enableReminder("daily") else vm.setDailyReminder(false)
                },
            )
            SettingsDivider()
            SettingsNavRow(
                title = "提醒时间",
                value = dailyTimeLabel(settings.dailyReminderTime),
                onClick = {
                    // 每日提醒：只调提醒时刻（时 / 分滚轮）——汇总的永远是第二天的课，
                    // 提前天数不可调。从事件回调里打开，不在组合期写状态。
                    val current = settings.dailyReminderTime
                    glassSheet?.show { close ->
                        DailyReminderSheet(
                            time = current,
                            onClose = close,
                            onConfirm = {
                                vm.setDailyReminderTime(it)
                                close()
                            },
                        )
                    }
                },
            )
        }

        SettingsCard(dividerStart = SettingsStyle.DividerStartNoIcon) {
            SettingsSwitchRow(
                title = "课前提醒",
                subtitle = "开启后，每节课上课前都会收到提醒",
                checked = settings.notificationsEnabled,
                onCheckedChange = { on ->
                    if (on) enableReminder("class") else vm.setNotifications(false)
                },
            )
            SettingsDivider()
            SettingsNavRow(
                title = "提醒时间",
                value = "课前 ${settings.classReminderMinutes}分钟",
                onClick = {
                    // 课前提前分钟数：单列时长滚轮，与时间表设置页同一套。
                    val current = settings.classReminderMinutes
                    glassSheet?.show { close ->
                        DurationSheet(
                            title = "课前提醒时间",
                            options = CLASS_MINUTE_OPTIONS,
                            initialMinutes = current,
                            onClose = close,
                            onConfirm = {
                                vm.setClassReminderMinutes(it)
                                close()
                            },
                        )
                    }
                },
            )
        }
    }

}

/**
 * 每日提醒时刻面板：只有「提醒时刻」的时 / 分两列滚轮。
 * 提前天数固定为 1 天（提醒明天的课），不再给选项——这里选的只是推送时刻。
 */
@Composable
private fun DailyReminderSheet(
    time: LocalTime,
    onClose: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
) {
    var hour by remember { mutableIntStateOf(time.hour) }
    var minute by remember { mutableIntStateOf(time.minute) }

    GlassSheet(
        title = "每日提醒时间",
        onDismiss = onClose,
        onConfirm = { onConfirm(LocalTime.of(hour, minute)) },
    ) {
        WheelFrame(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            itemHeight = 52.dp,
        ) {
            WheelColumn(
                values = (0..23).map { "$it 时" },
                initialIndex = hour,
                onSelect = { hour = it },
                modifier = Modifier.weight(1f),
                itemHeight = 52.dp,
                centerStyle = MaterialTheme.typography.titleLarge,
                sideStyle = MaterialTheme.typography.bodyLarge,
            )
            WheelColumn(
                values = (0..59).map { "$it 分" },
                initialIndex = minute,
                onSelect = { minute = it },
                modifier = Modifier.weight(1f),
                itemHeight = 52.dp,
                centerStyle = MaterialTheme.typography.titleLarge,
                sideStyle = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** 每日提醒的当前值：只显示时刻，语义固定是「提醒明天」。 */
private fun dailyTimeLabel(time: LocalTime): String = "每天 ${time.format(TIME_FORMAT)}"

