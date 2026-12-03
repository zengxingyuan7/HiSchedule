package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 「使用中」小标：黑底白字胶囊。
 *
 * 学期卡和时间表卡都用它来标当前生效的那一条——比「描边粗一点」「副标题写句话」
 * 这种暗示直接得多，扫一眼就知道现在用的是哪个。
 */
@Composable
fun CurrentBadge(text: String = "使用中") {
    Surface(
        color = Color(0xFF17191D),
        contentColor = Color.White,
        shape = RoundedCornerShape(percent = 50),
    ) {
        Text(
            text = text,
            fontSize = 9.5.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
