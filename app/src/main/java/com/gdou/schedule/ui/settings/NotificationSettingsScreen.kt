package com.gdou.schedule.ui.settings

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import com.gdou.schedule.ui.components.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gdou.schedule.notification.CourseReminder
import com.gdou.schedule.ui.ScheduleViewModel
import com.gdou.schedule.ui.components.MinutesWheelSheet
import com.gdou.schedule.ui.components.PageTopBar
import com.gdou.schedule.ui.components.SheetHeader
import com.gdou.schedule.ui.components.WheelColumn
import com.gdou.schedule.ui.components.WheelFrame
import com.gdou.schedule.ui.theme.Divider
import com.gdou.schedule.ui.theme.InteractionInk
import com.gdou.schedule.ui.theme.TextPrimary
import com.gdou.schedule.ui.theme.TextSecondary
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private val CHEVRON = Color(0xFFB8BEC7)
private val GROUP_GAP = 16.dp

/** 「课前提醒时间」的可选提前分钟数。 */
private val CLASS_MINUTE_OPTIONS = listOf(5, 10, 15, 20, 30)
private val DAILY_DAY_OPTIONS = listOf(0, 1, 2, 3)

/**
 * 消息与提醒：上课提醒从这里统一配置。
 *
 * 版式参考主流课表 App：通栏白底分组 + 组间灰缝 + 组内细分割线；
 * 标题下方一行灰色说明，右侧开关；「提醒时间」行右侧显示当前值与箭头。
 * 时间调整走 app 统一的「底部面板 + 滚轮」，不再有 Material 弹窗。
 */
@Composable
fun NotificationSettingsScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    var dailyTimeSheet by remember { mutableStateOf(false) }
    var classTimeSheet by remember { mutableStateOf(false) }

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

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "消息与提醒", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(GROUP_GAP),
        ) {
            item {
                Text(
                    text = "课程消息设置",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
            }

            item {
                Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SwitchRow(
                            title = "每日提醒",
                            subtitle = "开启后，可提前收到每日课程的提醒",
                            checked = settings.dailyReminderEnabled,
                            onCheckedChange = { on ->
                                if (on) enableReminder("daily") else vm.setDailyReminder(false)
                            },
                        )
                        ValueRow(
                            title = "提醒时间",
                            value = dailyTimeLabel(settings.dailyReminderDaysBefore, settings.dailyReminderTime),
                            onClick = { dailyTimeSheet = true },
                        )
                    }
                }
            }

            item {
                Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SwitchRow(
                            title = "课前提醒",
                            subtitle = "开启后，每节课上课前都会收到1次提醒",
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { on ->
                                if (on) enableReminder("class") else vm.setNotifications(false)
                            },
                        )
                        ValueRow(
                            title = "提醒时间",
                            value = "课前 ${settings.classReminderMinutes}分钟",
                            onClick = { classTimeSheet = true },
                        )
                    }
                }
            }
        }
    }

    // 每日提醒：提前天数（快捷胶囊）+ 提醒时刻（时 / 分滚轮），一个面板改完。
    if (dailyTimeSheet) {
        DailyReminderSheet(
            daysBefore = settings.dailyReminderDaysBefore,
            time = settings.dailyReminderTime,
            onDismiss = { dailyTimeSheet = false },
            onConfirm = { days, picked ->
                vm.setDailyReminderTime(days, picked)
                dailyTimeSheet = false
            },
        )
    }

    // 课前提前分钟数：单列时长滚轮，与时间表编辑页同一套。
    if (classTimeSheet) {
        MinutesWheelSheet(
            title = "课前提醒时间",
            options = CLASS_MINUTE_OPTIONS,
            initialMinutes = settings.classReminderMinutes,
            onDismiss = { classTimeSheet = false },
            onConfirm = {
                vm.setClassReminderMinutes(it)
                classTimeSheet = false
            },
        )
    }
}

private fun dailyTimeLabel(daysBefore: Int, time: LocalTime): String {
    val prefix = if (daysBefore == 0) "当天" else "前${daysBefore}天"
    return "$prefix ${time.format(TIME_FORMAT)}"
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Spacer(Modifier.width(12.dp))
        AppSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ValueRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = CHEVRON,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 每日提醒时间面板：顶部「提前天数」给一行快捷胶囊（当天 / 前1-3天），
 * 下面「提醒时刻」是时 / 分两列滚轮——原来这里是 Material 弹窗 + 时钟盘 + FilterChip。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailyReminderSheet(
    daysBefore: Int,
    time: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (Int, LocalTime) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var days by remember { mutableIntStateOf(daysBefore) }
    var hour by remember { mutableIntStateOf(time.hour) }
    var minute by remember { mutableIntStateOf(time.minute) }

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
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        ) {
            SheetHeader(
                title = "每日提醒时间",
                onCancel = onDismiss,
                onConfirm = { onConfirm(days, LocalTime.of(hour, minute)) },
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = "提前天数",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DAILY_DAY_OPTIONS.forEach { option ->
                    PresetChip(
                        text = if (option == 0) "当天" else "前${option}天",
                        active = days == option,
                        onClick = { days = option },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "提醒时刻",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
            )
            WheelFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                itemHeight = 46.dp,
            ) {
                WheelColumn(
                    values = (0..23).map { "$it 时" },
                    initialIndex = hour,
                    onSelect = { hour = it },
                    modifier = Modifier.weight(1f),
                )
                WheelColumn(
                    values = (0..59).map { "$it 分" },
                    initialIndex = minute,
                    onSelect = { minute = it },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 快捷项胶囊：选中黑底白字，与周次面板、添加课程页同一语言。 */
@Composable
private fun PresetChip(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = 50),
        color = if (active) InteractionInk else Color.Transparent,
        contentColor = if (active) Color.White else TextSecondary,
        border = if (active) null else BorderStroke(1.dp, Divider),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}
