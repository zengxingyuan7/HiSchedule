package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 全 app 底部面板统一的入口：**禁用面板自身的拖拽手势**（`sheetGesturesEnabled = false`）。
 *
 * 「往下拖 = 关闭」和面板内容自己的下滑手势（滚轮、列表）经常抢在一起，
 * 选着选着就把面板拖没了。禁掉之后，关闭只剩两条路：点面板外的半透明遮罩、
 * 点面板上的按钮（取消 / 完成 / 选项等），系统返回键也照常关闭。
 *
 * 为什么不用 `confirmValueChange` 拦 Hidden：material3 里遮罩点击、返回手势的
 * 关闭路径内部同样走 `sheetState.hide()`，拦手势会连它们一起拦死。
 * `sheetGesturesEnabled` 只管拖拽，其余通道全部不受影响；面板内容里的
 * 滚轮 / 列表滚动是独立的内部手势，也不受影响。
 *
 * 面板样式（白底、无拖拽横条、展开即全高）也在这里统一，调用方不用各自传。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StableBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = false,
        containerColor = containerColor,
        dragHandle = null,
        content = content,
    )
}

/**
 * 时长滚轮面板：单列滚轮列出所有分钟档位，滚到哪档点「完成」就是哪档。
 *
 * 时间表设置页（上课/课间时长）和课程提醒（课前提前分钟数）共用这一套，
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
    var pickedIndex by remember {
        mutableIntStateOf(options.indexOf(initialMinutes).coerceAtLeast(0))
    }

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
