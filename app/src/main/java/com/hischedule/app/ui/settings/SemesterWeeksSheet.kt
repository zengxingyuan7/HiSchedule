package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 教学周数：单列滚轮选 1..[MAX_SEMESTER_WEEKS]，确定后写回当前课表。
 *
 * 与「开学日期」同一套底部玻璃面板：这两个值一起决定「今天是第几周」，
 * 从相邻的两个入口进去，手感也该是同一个。
 * 改周数不动课程数据，但排到新范围之外的课会被裁掉——面板里没有地方写长说明，
 * 就压成滚轮上方的一句。
 */
@Composable
fun SemesterWeeksSheet(
    semester: Semester?,
    onClose: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val weeks = remember { (1..MAX_SEMESTER_WEEKS).toList() }
    var pick by remember {
        mutableStateOf((semester?.totalWeeks ?: 20).coerceIn(1, MAX_SEMESTER_WEEKS))
    }

    GlassSheet(
        title = "教学周数",
        onDismiss = onClose,
        onConfirm = { onConfirm(pick) },
    ) {
        Text(
            // 压成一行：面板里说明文字换行会把滚轮往下挤，滚轮才是这里的主体。
            // 「数据保留」不能省——否则用户会以为改小周数会删课。
            text = "调小后超出范围的课暂不显示，数据保留",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))

        WheelFrame(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 64.dp),
            itemHeight = 52.dp,
        ) {
            WheelColumn(
                values = weeks.map { "${it}周" },
                initialIndex = weeks.indexOf(pick),
                onSelect = { pick = weeks[it] },
                modifier = Modifier.fillMaxWidth(),
                itemHeight = 52.dp,
                centerStyle = MaterialTheme.typography.titleLarge,
                sideStyle = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
