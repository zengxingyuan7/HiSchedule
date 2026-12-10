package com.hischedule.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.components.WheelPickerSheet
import com.hischedule.app.ui.components.WheelSpec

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
    val current = (semester?.totalWeeks ?: 20).coerceIn(1, MAX_SEMESTER_WEEKS)

    WheelPickerSheet(
        title = "教学周数",
        // 「数据保留」不能省——否则用户会以为改小周数会删课。
        // 13sp 下这句一行放得下，不会把滚轮往下挤。
        note = "调小后超出范围的课暂不显示，数据保留",
        columns = listOf(
            WheelSpec(values = weeks.map { "${it}周" }, initialIndex = weeks.indexOf(current)),
        ),
        // 单列收窄到 64dp，否则一列滚轮横铺整张卡，像一根空管子。
        padH = 64.dp,
        onDismiss = onClose,
        onConfirm = { onConfirm(weeks[it[0]]) },
    )
}
