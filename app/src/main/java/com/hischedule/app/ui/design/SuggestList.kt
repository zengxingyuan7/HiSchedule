package com.hischedule.app.ui.design

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/** 一条候选：[title] 是主行（学号 / 课程名），[subtitle] 是副行（可空），[current] 标「当前用的就是它」。 */
data class SuggestItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val current: Boolean = false,
)

/**
 * 输入框下方的候选列表：**像搜索建议一样贴着那一行长出来**。
 *
 * 用来替代「一颗按钮 + 一整个弹窗」的做法（教务账号簿原来就是这样）：
 * 手指按进输入框，候选就在下方；边打字边筛；点一行即选中，行尾 × 直接删掉这一条。
 *
 * **为什么不做成 Popup**：菜单用的 [com.hischedule.app.ui.components.AnimatedPopupMenu]
 * 是 `focusable = true` 的独立窗口，一弹出来就把焦点抢走、键盘收起来，用户没法边打边筛。
 * 内联展开不抢焦点，也不受滚动裁切影响，代价是会把下面的内容往下推——列表只有几行，
 * 这个位移反而让人看清「多出来的东西是从这一行长出来的」。
 *
 * 放在白卡里时**自己带一圈发丝描边**（不用填充色）：卡面本身就是它要的颜色，
 * 再铺一层灰会像嵌进卡里的另一个输入框。缩进由调用方给（和卡内其它行同一档）。
 *
 * @param pendingRemoveId 已经点过一次 × 的那一条：行尾换成红字确认，再点才真删。
 *   密码这类删了就要重新找对方要验证码，误触的代价太大，所以保留两步。
 */
@Composable
fun SuggestList(
    items: List<SuggestItem>,
    onPick: (id: String) -> Unit,
    onRemove: (id: String) -> Unit,
    modifier: Modifier = Modifier,
    pendingRemoveId: String? = null,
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
                pendingRemove = item.id == pendingRemoveId,
                onPick = { onPick(item.id) },
                onRemove = { onRemove(item.id) },
            )
        }
    }
}

/** 单行候选：左主副两行文字，右「当前」勾 + × 删除。行高固定，有无副行都一样高。 */
@Composable
private fun SuggestRow(
    item: SuggestItem,
    pendingRemove: Boolean,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SUGGEST_ROW_HEIGHT)
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onPick,
            )
            // 右侧给 × 留 4dp：它自己是 40dp 的触摸区，再给 12dp 会把行挤窄。
            .padding(start = AppSpacing.Md, end = AppSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (item.current) FontWeight.SemiBold else FontWeight.Normal,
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
        if (item.current) {
            // 不用勾：整行本来就可点，一枚勾会让人以为「点它才切换」。
            // 这里只是陈述状态，所以换成一枚静态小标签，不给可点的暗示。
            AppTag(text = "当前使用")
            Spacer(Modifier.width(AppSpacing.Xs))
        }
        if (pendingRemove) {
            Text(
                text = "确认删除",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = DangerInk,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(AppRadius.Chip))
                    .clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                        onClick = onRemove,
                    )
                    .padding(horizontal = AppSpacing.Sm, vertical = AppSpacing.Xs),
            )
        } else {
            // 触摸区 40dp、叉号只有 18dp：删账号是低频动作，但不能小到点不着。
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
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "删除 ${item.title}",
                    tint = DangerInk,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** 候选行高 46dp：比设置行（54dp）矮一点，几条叠在一起才不像又把一张表单铺下来。 */
private val SUGGEST_ROW_HEIGHT = 46.dp

/** × 的触摸区，比图标大一圈。 */
private val SUGGEST_REMOVE_TOUCH = 40.dp
