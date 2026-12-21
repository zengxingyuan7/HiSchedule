package com.hischedule.app.ui.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary

/** [InlineEntryRow] 里的一项入口：图标 + 名字 + 点击动作。名字同时是稳定 key（同一页不会重名）。 */
data class InlineEntry(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
)

/**
 * 页头右侧的内联功能入口：图标 + 名字横排，不套壳、不分隔线。
 *
 * 今日页里它与 `周六` 同一行、靠右（2026-12-19 用户指定：日期下移、`周六` 与入口同行）。
 * 为什么是「内联一行」而不是单独一条工具条：只占一行 44dp，不铺满宽、不套框线；
 * 另起一条满宽带框线的三段条，读起来像页面顶上又多了一根 tab 栏，再叠上贴底
 * `GlassDock`，上下两条「三条」互相打架（2026-12-19 用户反馈「太乱」）。
 *
 * 存在感靠两处，不靠壳：
 * - 图标 18dp + 文字 13sp SemiBold（不是 12sp 次级灰的小字，和页眉元信息分得开）；
 * - 每个入口是 44dp 高的整块触控区（`pressHighlight` 按下反馈，不跑涟漪）。
 *
 * 颜色：默认 [TextPrimary]（入口与标题同墨色）。传 [tint] 可整体换色——今日页 2026-12-19
 * 方案 A 起传 `Accent`，按 iOS 导航栏按钮的做法让「控件看得出来是控件」；**别拿它按入口
 * 分色相**（三个入口是同级并列，不是三件不同性质的事）。
 *
 * 排布：条目之间 14dp 间距，最右一条贴内容右缘——和日期、议程卡的右缘在同一条竖线上。
 * 调用方放在 `Row` 右端（`End` 或 `SpaceBetween`）即可右对齐。
 *
 * 什么时候用：页头 / 区块头同一行里并列 2–4 个同级「跳去另一页」的入口（今日页「空教室 / 考试 / 成绩」）。
 * 什么时候别用：
 * - 页面正文阅读流里的入口 → [FlatIconAction]（竖排、64dp 格）；
 * - 页面内切换视图 / 有选中态 → 这条没有任何选中态，不能当 segmented control / tab；
 * - 全局主导航 → 底栏 `GlassDock`。
 *
 * 图标来自全 App 唯一的 `AppIcons`，18dp 裸描边图标（不套底框、不按入口分色相）。
 * 不另写 contentDescription：图标对读屏忽略，避免和文字念两遍。
 */
@Composable
fun InlineEntryRow(
    entries: List<InlineEntry>,
    modifier: Modifier = Modifier,
    tint: Color = TextPrimary,
) {
    if (entries.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(InlineEntryGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        entries.forEach { entry ->
            key(entry.label) {
                InlineEntryItem(entry = entry, tint = tint)
            }
        }
    }
}

@Composable
private fun InlineEntryItem(entry: InlineEntry, tint: Color) {
    Row(
        modifier = Modifier
            // 含文字：大字号下按内容长高，不裁字；1.0 字号仍由 44dp 兜底。
            .heightIn(min = InlineEntryHeight)
            .clip(RoundedCornerShape(AppRadius.Chip))
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                role = Role.Button,
                onClick = entry.onClick,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = entry.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(InlineEntryIconSize),
        )
        Spacer(Modifier.width(InlineEntryIconGap))
        Text(
            text = entry.label,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** 每个入口的触控高度：44dp，拇指按得中；横排时不再上下各套一截空行。 */
private val InlineEntryHeight = 44.dp

/** 图标 18dp：和 13sp 文字同重，不把文字压成图标注脚。 */
private val InlineEntryIconSize = 18.dp

/** 图标与文字间距 6dp：比 Xs(4) 松一点、比 Sm(8) 紧一点，两者读成一组。 */
private val InlineEntryIconGap = 6.dp

/** 条目间距 14dp：够看出是三件独立的事，又不把这一行拉散。 */
private val InlineEntryGap = 14.dp
