package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.YearMonth

/**
 * 开学日期：三列可手势滑动的滚轮选年月日，选完实时预览当前教学周数，确认后写回当前课表。
 */
@Composable
fun StartDateScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
    val semester by vm.currentSemester.collectAsState(initial = null)
    // 学期数据是异步到达的：用 id 作 key，等真实数据到了再整体建一次，
    // 直接用开学日初始化滚轮，不会先闪一下「今天」再跳过去。
    key(semester?.id) {
        StartDateContent(vm = vm, semester = semester, onBack = onBack)
    }
}

@Composable
private fun StartDateContent(
    vm: ScheduleViewModel,
    semester: Semester?,
    onBack: () -> Unit,
) {
    val initial = semester?.startDate ?: LocalDate.now()
    var year by remember { mutableStateOf(initial.year) }
    var month by remember { mutableStateOf(initial.monthValue) }
    var day by remember { mutableStateOf(initial.dayOfMonth) }

    val daysInMonth = YearMonth.of(year, month).lengthOfMonth()
    if (day > daysInMonth) day = daysInMonth
    val selected = LocalDate.of(year, month, day)
    // 固定年份范围，滚轮只滚动不改列表，避免选一年后列表重排把选中项跳回中间。
    // 前后各 10 年，与「新建课表」「课表设置」保持一致；滚轮懒加载，列表变长不影响滑动。
    val baseYear = LocalDate.now().year
    val years = remember(baseYear) { (baseYear - 10..baseYear + 10).toList() }
    val yearIndex = (year - years.first()).coerceIn(years.indices)
    val previewWeek = semester?.copy(startDate = selected)
        ?.let { currentTeachingWeek(it) }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "开学日期",
            onBack = onBack,
            // 保存收进顶栏右侧的白胶囊：和课表管理页的「管理 / 完成」同一颗，
            // 页面主体就只剩一张卡，不再有一块压在页底、和卡片争注意力的按钮。
            actionText = "保存",
            actionEnabled = semester != null,
            onAction = {
                vm.setStartDate(selected)
                onBack()
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
        ) {
            // 卡片从顶栏下方定距起排，不随内容高度在页面里上下漂：
            // 内容少时居中会让卡片悬在半空、翻页时还和另一页错位，视角找不到落点。
            Spacer(Modifier.height(SettingsStyle.FirstCardGap))
            // 一张白卡收住「推算结果 + 滚轮」。
            // 原来大号周次、那句「选择…的开学日期:」、滚轮托盘是三块各自裸在页底上的东西，
            // 中间悬着、谁也不算谁的一部分；收进同一张卡之后，这页就是一次完整的设置动作：
            // 上半部分告诉你「现在第几周」，下半部分直接改开学日。
            Surface(
                shape = RoundedCornerShape(SettingsStyle.CardCorner),
                color = AppSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsStyle.ScreenPadding),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "根据你选择的开学日期推算当前为",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    // 固定高度：滚动时预览值会在「尚未开学」（小字）和「第N周」（大字）之间切换，
                    // 若让文字高度撑开布局，下方滚轮会跟着上下跳、滚动位置就稳不住。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (previewWeek == null) "尚未开学" else "第${previewWeek}周",
                            fontSize = if (previewWeek == null) 34.sp else 52.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Spacer(Modifier.height(22.dp))
                    SettingsDivider(start = 20.dp, end = 20.dp)
                    Spacer(Modifier.height(22.dp))

                    Text(
                        text = "选择${semester?.name ?: "当前课表"}的开学日期",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    )
                    Spacer(Modifier.height(14.dp))

                    // 滚轮不再自己套一层白底托盘：卡已经是白的，再套一层只会多出一道边。
                    WheelFrame(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        itemHeight = 56.dp,
                    ) {
                        WheelColumn(
                            values = years.map { "${it}年" },
                            initialIndex = yearIndex,
                            onSelect = { year = years[it] },
                            modifier = Modifier.weight(1f),
                            itemHeight = 56.dp,
                        )
                        WheelColumn(
                            values = (1..12).map { "${it}月" },
                            initialIndex = month - 1,
                            onSelect = { month = it + 1 },
                            modifier = Modifier.weight(1f),
                            itemHeight = 56.dp,
                        )
                        // 换月后天数会变，重建「日」这一列就好，不打断年月两列。
                        key(daysInMonth) {
                            WheelColumn(
                                values = (1..daysInMonth).map { "${it}日" },
                                initialIndex = day - 1,
                                onSelect = { day = it + 1 },
                                modifier = Modifier.weight(1f),
                                itemHeight = 56.dp,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    // 与「教学周数」页对称收一行说明：右边那页说的是「改小周数会怎样」，
                    // 这页说的是「改开学日会怎样」——只重算周次，不动课程。
                    // 顺带把锚点规则写明白：开学日不是周一时，第 1 周从它之后的第一个周一起算。
                    Text(
                        text = "改完只重算周次：第 1 周从开学日之后的第一个周一算起，课程内容不变。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    )
                }
            }
        }
    }
}
