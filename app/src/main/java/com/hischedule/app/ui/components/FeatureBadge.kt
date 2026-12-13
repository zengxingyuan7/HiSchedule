package com.hischedule.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.IdleCell
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 功能标记小胶囊：给还没定型的小功能打一个「测试功能」的戳。
 *
 * 刻意做得克制——浅灰底 + 次级灰字，不抢主标题的注意力，
 * 但又足够让用户在上手前知道这块功能还在打磨。
 */
@Composable
fun FeatureBadge(
    text: String = "测试功能",
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = TextSecondary,
        maxLines = 1,
        // 标签被外层限宽时出省略号，不要硬裁掉半个字；宽度上限在 SettingsStyle.TagMaxWidth。
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(IdleCell, RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
