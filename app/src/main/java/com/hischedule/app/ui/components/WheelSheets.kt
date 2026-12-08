package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 时长滚轮面板：单列滚轮列出所有分钟档位，滚到哪档点「确定」就是哪档。
 *
 * 时间表设置页（上课/课间时长）和课程提醒（课前提前分钟数）共用这一套。
 * 只负责内容和取值，外壳（玻璃、标题、两颗按钮）由 [GlassSheet] 提供。
 */
@Composable
fun DurationSheet(
    title: String,
    options: List<Int>,
    initialMinutes: Int,
    onClose: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var pickedIndex by remember {
        mutableIntStateOf(options.indexOf(initialMinutes).coerceAtLeast(0))
    }

    GlassSheet(
        title = title,
        onDismiss = onClose,
        onConfirm = { onConfirm(options[pickedIndex]) },
    ) {
        WheelFrame(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 64.dp),
            itemHeight = 52.dp,
        ) {
            WheelColumn(
                values = options.map { "$it 分钟" },
                initialIndex = pickedIndex,
                onSelect = { pickedIndex = it },
                modifier = Modifier.weight(1f),
                itemHeight = 52.dp,
                centerStyle = MaterialTheme.typography.titleLarge,
                sideStyle = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
