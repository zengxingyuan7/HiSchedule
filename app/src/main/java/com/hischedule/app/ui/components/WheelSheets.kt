package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 时长滚轮面板：单列滚轮列出所有分钟档位，滚到哪档点「完成」就是哪档。
 *
 * 时间表编辑页（上课/课间时长）和消息与提醒（课前提前分钟数）共用这一套，
 * 弹窗、单选框那类 Material 组件在这里没有生存空间。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MinutesWheelSheet(
    title: String,
    options: List<Int>,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickedIndex by remember {
        mutableIntStateOf(options.indexOf(initialMinutes).coerceAtLeast(0))
    }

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
                title = title,
                onCancel = onDismiss,
                onConfirm = { onConfirm(options[pickedIndex]) },
            )

            Spacer(Modifier.height(18.dp))

            WheelFrame(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 64.dp),
                itemHeight = 46.dp,
            ) {
                WheelColumn(
                    values = options.map { "$it 分钟" },
                    initialIndex = pickedIndex,
                    onSelect = { pickedIndex = it },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
