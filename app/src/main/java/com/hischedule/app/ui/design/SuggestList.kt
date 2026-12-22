package com.hischedule.app.ui.design

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/** 一条候选：[title] 是主行（学号 / 课程名），[subtitle] 是副行（可空）。 */
data class SuggestItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
)

/**
 * 输入框下方的候选列表：**像搜索建议一样贴着那一行长出来**。
 *
 * 用来替代「一颗按钮 + 一整个弹窗」的做法（教务账号簿原来就是这样）：
 * 手指按进输入框，候选就在下方；边打字边筛；点一行即选中，行尾 × 删掉这一条。
 *
 * **为什么不做成 Popup**：菜单用的 [com.hischedule.app.ui.components.AnimatedPopupMenu]
 * 是 `focusable = true` 的独立窗口，一弹出来就把焦点抢走、键盘收起来，用户没法边打边筛。
 * 内联展开不抢焦点，也不受滚动裁切影响，代价是会把下面的内容往下推——列表只有几行，
 * 这个位移反而让人看清「多出来的东西是从这一行长出来的」。
 *
 * 放在白卡里时**自己带一圈发丝描边**（不用填充色）：卡面本身就是它要的颜色，
 * 再铺一层灰会像嵌进卡里的另一个输入框。缩进由调用方给（和卡内其它行同一档）。
 *
 * **不标「当前是哪一个」**：整行本来就可点，一枚勾、一枚「当前使用」标签都会被读成
 * 「点它才切换」。这一栏里「现在是谁」看输入框里的值就够了，列表只负责「还能换成谁」。
 *
 * @param onRemove 行尾 × 的回调。**删除确认不在这里做**：交给调用方的居中确认弹窗
 *   （删账号要连票据一起清，得让人看清删的是谁、再点一次）。
 */
@Composable
fun SuggestList(
    items: List<SuggestItem>,
    onPick: (id: String) -> Unit,
    onRemove: (id: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(AppRadius.Media)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(AppSpacing.Hairline, Divider, shape),
    ) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                SettingsDivider(start = AppSpacing.Md, end = AppSpacing.Md)
            }
            SuggestRow(
                item = item,
                onPick = { onPick(item.id) },
                onRemove = { onRemove(item.id) },
            )
        }
    }
}

/** 单行候选：左主副两行文字，右 × 删除。行高固定，有无副行都一样高。 */
@Composable
private fun SuggestRow(
    item: SuggestItem,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 主副两行文字：大字号下按内容长高，不裁字；1.0 字号仍由 46dp 兜底。
            .heightIn(min = SUGGEST_ROW_HEIGHT)
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onPick,
            )
            // 右侧给 × 留 4dp：它自己是 40dp 的触摸区，再给 12dp 会把行挤窄。
            .padding(start = AppSpacing.Md, end = AppSpacing.Xs, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle != null) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // 触摸区 40dp、叉号只有 18dp：删账号是低频动作，但不能小到点不着。
        // 红色只染这枚图标：整行是可点的「换人」，只有它是销毁动作。
        Box(
            modifier = Modifier
                .size(SUGGEST_REMOVE_TOUCH)
                .clip(RoundedCornerShape(AppRadius.Chip))
                .clickable(
                    interactionSource = null,
                    indication = pressHighlight(RowPressed),
                    onClick = onRemove,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AppIcons.Close,
                contentDescription = "删除 ${item.title}",
                tint = DangerInk,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 候选行高 46dp：比设置行（54dp）矮一点，几条叠在一起才不像又把一张表单铺下来。 */
private val SUGGEST_ROW_HEIGHT = 46.dp

/** × 的触摸区，比图标大一圈；44dp 对齐 HIG 控件默认尺寸（R3，2026-12-23）。 */
private val SUGGEST_REMOVE_TOUCH = 44.dp
