package com.hischedule.app.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.InteractionMuted
import com.hischedule.app.ui.theme.InteractionPale

/**
 * 小标签：版本号旁边的「预发布」、标题旁的「测试功能」、「本周」之类的一枚浅底小字。
 *
 * 这类东西原来有六份各自实现（更新日志的 `Tag`、关于页的 `FeatureBadge`、
 * 我的页的「测试功能」、学期页的「当前学期」/「浏览中」、课程详情的「非本周」、
 * 节次小胶囊），字号 9/10/11sp、圆角 4/6/8dp 各不相同，并排放在一行里就露馅。
 * 现在统一走这一枚：11sp / 中黑 / 圆角 6dp / 左右 6dp 上下 2dp。
 * 字号是 [AppType.Caption]（2026-12-23 R2：原 10sp 低于 HIG 最小 11pt）。
 *
 * @param container 底色。默认取 `InteractionPale`（那枚浅灰），要强调时传 `AccentPale` 等。
 * @param content 文字色。默认 `InteractionMuted`，与浅底配对的灰。
 */
@Composable
fun AppTag(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = InteractionPale,
    content: Color = InteractionMuted,
) {
    Text(
        text = text,
        fontSize = AppType.Caption,
        fontWeight = FontWeight.Medium,
        color = content,
        modifier = modifier
            .background(container, RoundedCornerShape(AppRadius.Tag))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
