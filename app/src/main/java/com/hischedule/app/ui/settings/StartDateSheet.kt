package com.hischedule.app.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.startYear
import com.hischedule.app.ui.components.WheelPickerSheet
import com.hischedule.app.ui.components.WheelSpec
import java.time.LocalDate
import java.time.YearMonth

/**
 * 开学日期：年份钉死，只滚月、日；选完实时推算「现在是第几周」，确定后写回当前课表。
 *
 * 年份由「学年 + 第几学期」唯一确定（9 月到次年 8 月为一个学年，第 2 学期在后一年），
 * 所以它照旧显示在最左边，但不可滚动——留一格能滑的年份，用户滑两下就能把开学日
 * 设到十年前后，周次和提醒全跟着算飞。
 */
@Composable
fun StartDateSheet(
    semester: Semester?,
    onClose: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val initial = semester?.startDate ?: LocalDate.now()
    // 开学年份：跟着学期走；没有学期可参照（还没建课表）就退回今年。
    val fixedYear = semester?.startYear ?: initial.year
    var month by remember { mutableIntStateOf(initial.monthValue) }
    var day by remember { mutableIntStateOf(initial.dayOfMonth) }

    val daysInMonth = YearMonth.of(fixedYear, month).lengthOfMonth()
    if (day > daysInMonth) day = daysInMonth
    val selected = LocalDate.of(fixedYear, month, day)
    val previewWeek = semester?.copy(startDate = selected)?.let { currentTeachingWeek(it) }

    // 换月（31 天 → 28 天）时「日」列会重建，超出范围的下标由面板夹回；
    // note 里的预览周次必须按夹过之后的日期算，否则会写着「第 N 周」而滚轮停在 28 日。
    WheelPickerSheet(
        title = "开学日期",
        note = if (previewWeek == null) {
            "按这个日期算，还没开学"
        } else {
            "按这个日期算，现在是第 $previewWeek 周"
        },
        columns = listOf(
            // 年份只有一格，且拖不动：固定列不参与取值。
            WheelSpec(values = listOf("${fixedYear}年"), fixed = true),
            WheelSpec(values = (1..12).map { "${it}月" }, initialIndex = month - 1),
            // 天数跟着月份走，长度一变面板内部就会重建这一列（按 values.size 做 key）。
            WheelSpec(
                values = (1..daysInMonth).map { "${it}日" },
                initialIndex = (day - 1).coerceIn(0, daysInMonth - 1),
            ),
        ),
        onSelect = { idx ->
            val m = idx[1] + 1
            val maxDay = YearMonth.of(fixedYear, m).lengthOfMonth()
            month = m
            day = (idx[2] + 1).coerceAtMost(maxDay)
        },
        onDismiss = onClose,
        onConfirm = { idx ->
            val m = idx[1] + 1
            val maxDay = YearMonth.of(fixedYear, m).lengthOfMonth()
            onConfirm(LocalDate.of(fixedYear, m, (idx[2] + 1).coerceIn(1, maxDay)))
        },
    )
}
