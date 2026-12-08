package com.hischedule.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.OnInteractionInk
import com.hischedule.app.ui.theme.TextPrimary

/**
 * 居中提示卡：顶部一枚图标、一个标题、一段说明，底下一实一虚两个按钮。
 *
 * 空课表提示和导入后的开学日提醒都走这张卡，两处的圆角、留白、按钮排布不会再各自漂移。
 * 卡片与按钮都用 Surface / PillButton 拼，不再有 Material 的 Card 与 Button。
 * 次按钮可缺省：只有一个主入口时（如空课表的「创建新课表」）按钮行就不排第二枚。
 */
@Composable
fun PromptCard(
    icon: ImageVector,
    title: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    message: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = AppSurface,
        shadowElevation = 3.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = InteractionInk,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            message()
            Spacer(Modifier.height(16.dp))
            if (secondaryLabel != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(
                        text = primaryLabel,
                        container = InteractionInk,
                        content = OnInteractionInk,
                        border = null,
                        onClick = onPrimary,
                    )
                    PillButton(
                        text = secondaryLabel,
                        container = Color.Transparent,
                        content = TextPrimary,
                        border = BorderStroke(1.dp, Divider),
                        onClick = onSecondary,
                    )
                }
            } else {
                PillButton(
                    text = primaryLabel,
                    container = InteractionInk,
                    content = OnInteractionInk,
                    border = null,
                    onClick = onPrimary,
                )
            }
        }
    }
}
