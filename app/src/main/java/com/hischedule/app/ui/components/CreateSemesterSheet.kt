package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/**
 * 创建新学期面板：底部弹出，左「学年」右「学期」两列滚轮分开挑。
 *
 * 学年列选项多、学期列只有两档，拆开两列各管各的，改学期时不用滚过长串学年。
 *
 * 只会建**空课表**，课程之后在课表页手动添加或从教务导入。
 * 面板里不预先判断学期存不存在：滚轮转一圈会变十几次提示，反而吵。
 * 点「创建」之后如果撞上已有学期，由调用方弹一张卡片说清楚（见 SemesterScreen）。
 */
@Composable
internal fun CreateSemesterSheet(
    onCreate: (name: String, startDate: LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {

    val now = LocalDate.now()
    // 学年范围：前后各 10 年，翻旧学期、提前排课都够用。滚轮是懒加载，列表变长不影响滑动。
    val years = remember(now.year) { (now.year - 10..now.year + 10).toList() }

    // 默认落在「现在正处在的学期」：8 月到次年 1 月是第1学期，2 到 7 月是第2学期。
    val (defaultYear, defaultTerm) = remember(now.monthValue) {
        val year = if (now.monthValue >= 8) now.year else now.year - 1
        val term = if (now.monthValue in 2..7) 2 else 1
        year to term
    }
    var pickedYearIndex by remember { mutableIntStateOf(years.indexOf(defaultYear)) }
    var pickedTermIndex by remember { mutableIntStateOf(defaultTerm - 1) }

    val picked = SemesterOption(
        year = years[pickedYearIndex.coerceIn(years.indices)],
        term = pickedTermIndex + 1,
    )
    StableBottomSheet(
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        ) {
            SheetHeader(
                title = "选择学期",
                confirmText = "创建",
                onCancel = onDismiss,
                onConfirm = { onCreate(picked.name, picked.startDate) },
            )

            Spacer(Modifier.height(14.dp))

            // 左边学年一列往后排 20 年，只露三行时挑远处的学年全靠盲滑；
            // 放宽到五行，前后各露两届，滚到哪一目了然。学期列跟着同一高度，两项居中。
            WheelFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                itemHeight = 46.dp,
                visibleRows = 5,
            ) {
                WheelColumn(
                    values = years.map { "${it}-${it + 1}学年" },
                    initialIndex = pickedYearIndex,
                    onSelect = { pickedYearIndex = it },
                    modifier = Modifier.weight(1.3f),
                    visibleRows = 5,
                )
                WheelColumn(
                    values = listOf("第1学期", "第2学期"),
                    initialIndex = pickedTermIndex,
                    onSelect = { pickedTermIndex = it },
                    modifier = Modifier.weight(1f),
                    visibleRows = 5,
                )
            }
        }
    }
}

/** 两列滚轮选中值的组合：算出学期全名和默认开学日。 */
private data class SemesterOption(val year: Int, val term: Int) {
    val name: String get() = "$year-${year + 1} 第${term}学期"

    /** 第1学期 9 月 1 日开学，第2学期次年 3 月 1 日——创建后可在「学期设置」里改。 */
    val startDate: LocalDate
        get() = if (term == 1) LocalDate.of(year, 9, 1) else LocalDate.of(year + 1, 3, 1)
}
