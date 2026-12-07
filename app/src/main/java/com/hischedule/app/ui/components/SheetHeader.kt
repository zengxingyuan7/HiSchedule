package com.hischedule.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 底部选择面板统一的头：左「取消」、中标题、右「完成」，比底部再放一个确定按钮更省一屏。
 *
 * 全 app 的选择面板（周次 / 节数 / 时长 / 时间）都用这一个头，保持同一套手感。
 * 默认文案是「完成」；语义更具体的面板（比如建学期要「创建」还是「重建」）用
 * [confirmText] 覆盖，破坏性操作再把 [confirmColor] 换成红色。
 */
@Composable
fun SheetHeader(
    title: String,
    confirmEnabled: Boolean = true,
    confirmText: String = "完成",
    confirmColor: Color = InteractionInk,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    // 面板本身没有左右内边距，按钮若不缩进就会贴着屏幕两侧、被圆角切掉，
    // 看起来像「跑出去了」。20dp 与面板正文的常用边距一致。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 20.dp),
    ) {
        Text(
            text = "取消",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onCancel)
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.Center),
        )
        Text(
            text = confirmText,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = if (confirmEnabled) confirmColor
            else TextSecondary.copy(alpha = 0.4f),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = confirmEnabled, onClick = onConfirm)
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
}
