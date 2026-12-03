package com.hischedule.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hischedule.app.glass.rememberGlassHaptics

/**
 * 胶囊按钮：全 app 通用的按压入口。
 *
 * 选中/强调态黑底白字（container = InteractionInk），
 * 次要态白底描边（border = BorderStroke(1.dp, Divider)），
 * 危险态浅红底红字——只传颜色组合就能变出这三种样子，不再各写一套 Button。
 *
 * 按下时一档极轻的触感：指尖碰到按钮的瞬间就有反馈，不用等松手。
 */
@Composable
fun PillButton(
    text: String,
    container: Color,
    content: Color,
    border: BorderStroke?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val glassHaptics = rememberGlassHaptics()
    LaunchedEffect(pressed) {
        if (pressed) glassHaptics.press()
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = 50),
        color = container,
        contentColor = content,
        border = border,
        interactionSource = interactionSource,
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}
