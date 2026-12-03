package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.YearMonth

/**
 * 开学日期：三列可手势滑动的滚轮选年月日，选完实时预览当前教学周数，确认后写回当前学期。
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
    // 只给当前年份前后各 4 年：学期不会早推 30 年，太长的列表又把 1996 这种无效选项露出来。
    val baseYear = LocalDate.now().year
    val years = remember(baseYear) { (baseYear - 4..baseYear + 4).toList() }
    val yearIndex = (year - years.first()).coerceIn(years.indices)
    val previewWeek = semester?.copy(startDate = selected)
        ?.let { currentTeachingWeek(it) }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "开学日期", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(44.dp))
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
                    .height(68.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (previewWeek == null) "尚未开学" else "第${previewWeek}周",
                    fontSize = if (previewWeek == null) 34.sp else 52.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(48.dp))
            Text(
                text = "选择${semester?.name ?: "当前学期"}的开学日期:",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
            )
            Spacer(Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.padding(horizontal = 28.dp),
            ) {
                WheelFrame(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    itemHeight = 52.dp,
                ) {
                    WheelColumn(
                        values = years.map { "${it}年" },
                        initialIndex = yearIndex,
                        onSelect = { year = years[it] },
                        modifier = Modifier.weight(1f),
                        itemHeight = 52.dp,
                    )
                    WheelColumn(
                        values = (1..12).map { "${it}月" },
                        initialIndex = month - 1,
                        onSelect = { month = it + 1 },
                        modifier = Modifier.weight(1f),
                        itemHeight = 52.dp,
                    )
                    // 换月后天数会变，重建「日」这一列就好，不打断年月两列。
                    key(daysInMonth) {
                        WheelColumn(
                            values = (1..daysInMonth).map { "${it}日" },
                            initialIndex = day - 1,
                            onSelect = { day = it + 1 },
                            modifier = Modifier.weight(1f),
                            itemHeight = 52.dp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(48.dp))
            // 确认按钮：黑底白字大胶囊（正圆角），与「创建新学期」悬浮按钮同一套语言；
            // 没有学期时压成浅灰胶囊并锁死点击，一眼能分出可点/不可点。
            Surface(
                onClick = {
                    vm.setStartDate(selected)
                    onBack()
                },
                enabled = semester != null,
                shape = RoundedCornerShape(percent = 50),
                color = if (semester != null) com.hischedule.app.ui.theme.InteractionInk
                else com.hischedule.app.ui.theme.TextSecondary.copy(alpha = 0.22f),
                contentColor = Color.White,
                shadowElevation = if (semester != null) 10.dp else 0.dp,
                modifier = Modifier
                    .width(220.dp)
                    .height(52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "确认",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                    )
                }
            }
        }
    }
}
