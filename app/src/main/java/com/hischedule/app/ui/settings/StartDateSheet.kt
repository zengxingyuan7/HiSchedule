package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.YearMonth

/**
 * 开学日期：三列滚轮选年月日，选完实时推算「现在是第几周」，确定后写回当前课表。
 *
 * 以前这是一整张二级页（顶栏 + 白卡 + 大号周次 + 滚轮 + 说明），
 * 现在收进底部玻璃面板：它只是一次「改一个值」的动作，没有需要长时间停留的内容，
 * 占满一屏反而让「改完就走」多走两步（进页、保存、返回）。
 * 面板里保留周次预览——调整日期时它是最直接的反馈，缺了就只能靠用户自己数。
 */
@Composable
fun StartDateSheet(
    semester: Semester?,
    onClose: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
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
    val previewWeek = semester?.copy(startDate = selected)?.let { currentTeachingWeek(it) }

    GlassSheet(
        title = "开学日期",
        onDismiss = onClose,
        onConfirm = { onConfirm(selected) },
    ) {
        // 固定的预览行：滚动时它在「尚未开学」和「第 N 周」之间切换，
        // 高度锁死一行，否则下方滚轮会跟着上下跳、滚动位置就稳不住。
        Text(
            text = if (previewWeek == null) "按这个日期算，还没开学" else "按这个日期算，现在是第 $previewWeek 周",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))

        WheelFrame(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            itemHeight = 52.dp,
        ) {
            WheelColumn(
                values = years.map { "${it}年" },
                initialIndex = yearIndex,
                onSelect = { year = years[it] },
                modifier = Modifier.weight(1f),
                itemHeight = 52.dp,
                centerStyle = MaterialTheme.typography.titleLarge,
                sideStyle = MaterialTheme.typography.bodyLarge,
            )
            WheelColumn(
                values = (1..12).map { "${it}月" },
                initialIndex = month - 1,
                onSelect = { month = it + 1 },
                modifier = Modifier.weight(1f),
                itemHeight = 52.dp,
                centerStyle = MaterialTheme.typography.titleLarge,
                sideStyle = MaterialTheme.typography.bodyLarge,
            )
            // 换月后天数会变，重建「日」这一列就好，不打断年月两列。
            key(daysInMonth) {
                WheelColumn(
                    values = (1..daysInMonth).map { "${it}日" },
                    initialIndex = day - 1,
                    onSelect = { day = it + 1 },
                    modifier = Modifier.weight(1f),
                    itemHeight = 52.dp,
                    centerStyle = MaterialTheme.typography.titleLarge,
                    sideStyle = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
