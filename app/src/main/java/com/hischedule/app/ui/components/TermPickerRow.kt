package com.hischedule.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 一个教务学期拆成的两段：学年 + 学期。
 *
 * 教务给的是「2026-2027 第1学期」一整串，拆开才能让两个下拉各管一段。
 * 成绩页和考试页共用这一个形状，两页的「学年 / 学期」才是同一个值。
 */
data class SplitTerm(
    val termKey: String,
    val termOrder: Int,
    val year: String,
    /** 只留学期号「1」「2」；小学期之类的照原文。 */
    val semester: String,
)

/**
 * 把 `"2026-2027 第1学期"` 拆成 [SplitTerm]。
 *
 * 学年里的连字符可能是半角 / en dash / 波浪号，统一成半角；学期只取那个数字——
 * 下拉里写「1」「2」比「第1学期」干净，也省出宽度给右边的结论数字。
 * 第三学期（小学期）之类的照原样留着，不硬塞成 1 或 2。
 * 对不上这个形状的老数据（自定义学期名之类）整串当学年、学期留空——那时只有一个下拉。
 */
fun splitTermKey(termKey: String, termOrder: Int): SplitTerm {
    val parts = TERM_KEY_PARTS.find(termKey) ?: return SplitTerm(termKey, termOrder, termKey, "")
    val ordinals = parts.groupValues[4]
    val semester = when (ordinals) {
        "一", "1" -> "1"
        "二", "2" -> "2"
        // 第三学期 / 小学期这类不常见，但也不能吞掉：原样显示，别把它谎报成某一学期。
        else -> parts.groupValues[3].replace(" ", "")
    }
    return SplitTerm(
        termKey = termKey,
        termOrder = termOrder,
        year = "${parts.groupValues[1]}-${parts.groupValues[2]}",
        semester = semester,
    )
}

private val TERM_KEY_PARTS =
    Regex("""^\s*(\d{4})\s*[-–—~]\s*(\d{4})\s*(第\s*([一二三四1-4])\s*学期.*)$""")

/**
 * 卡片上方那一行：「学年：2026-2027 ⌄  学期：1 ⌄ ……  绩点：3.71」。
 *
 * 为什么抽出来：成绩页和考试页都要在两个学年学期之间切，原来成绩页自己写了一份，
 * 考试页再抄一遍就是两份会走样的「同一个控件」。**两个下拉互不打架的秘密是只有一份状态**——
 * 学年由当前学期反推（换学年时落到那一届最新的一期），调用方只需持有一个 `termKey`。
 *
 * @param currentKey 当前选中的学期（[SplitTerm.termKey]），找不到时退回最新一项。
 * @param terms 全部可选学期，页面传自己那份（成绩传成绩里出现过的，考试传排过考的）。
 * @param onPick 选中某个学期后回调，调用方把它记下来即可。
 * @param trailingLabel 行尾那枚灰标签（如「绩点：」）；连同 [trailingValue] 一起给才显示。
 * @param trailingValue 行尾的主色数字。
 */
@Composable
fun TermPickerRow(
    currentKey: String,
    terms: List<SplitTerm>,
    onPick: (SplitTerm) -> Unit,
    modifier: Modifier = Modifier,
    trailingLabel: String? = null,
    trailingValue: String? = null,
) {
    if (terms.isEmpty()) return
    val current = terms.firstOrNull { it.termKey == currentKey } ?: terms.first()
    // 学年列表按出现顺序（调用方已从新到旧排好），去重即可。
    val years = terms.map { it.year }.distinct()
    // 学期只列当前学年下的：跨学年的「第1学期」同名不同届，混在一个列表里根本分不清。
    // 升序（1 在上、2 在下）符合「开学看第 1 学期」的直觉；选中项不跟列表顺序走。
    val semesters = terms.filter { it.year == current.year }.sortedBy { it.termOrder }

    var yearMenuExpanded by remember { mutableStateOf(false) }
    var termMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                // 与 SettingsCard 的自带标题同一份缩进，卡片上沿才齐。
                start = SettingsStyle.ScreenPadding + 4.dp,
                end = SettingsStyle.ScreenPadding + 4.dp,
                bottom = 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            PickerLabel(
                label = "学年：",
                value = current.year,
                onClick = { yearMenuExpanded = true },
            )
            if (yearMenuExpanded) {
                AnimatedPopupMenu(
                    items = years.map { year ->
                        PopupMenuItem(
                            label = year,
                            checked = year == current.year,
                            showCheck = true,
                        ) {
                            // 只按学年选时，该届取最新一学期：那一届的「现在」就是它。
                            terms.filter { it.year == year }
                                .maxByOrNull { it.termOrder }
                                ?.let(onPick)
                        }
                    },
                    onDismiss = { yearMenuExpanded = false },
                    // 「2026-2027」比学期名短，默认 172dp 会空出一大截。
                    width = 148.dp,
                    offsetY = 26.dp,
                )
            }
        }
        if (current.semester.isNotBlank()) {
            // 两个选择器是一组，间距只留 8dp：14dp 时它们读起来像两组独立的东西，
            // 而「学年 + 学期」其实共同指同一个学期。
            Spacer(Modifier.width(8.dp))
            Box {
                PickerLabel(
                    label = "学期：",
                    value = current.semester,
                    onClick = { termMenuExpanded = true },
                )
                if (termMenuExpanded) {
                    AnimatedPopupMenu(
                        items = semesters.map { term ->
                            PopupMenuItem(
                                label = term.semester,
                                checked = term.termKey == current.termKey,
                                showCheck = true,
                            ) { onPick(term) }
                        },
                        onDismiss = { termMenuExpanded = false },
                        // 选项只有「1」「2」一位数，124dp 会空出半屏。
                        width = 96.dp,
                        offsetY = 26.dp,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (trailingLabel != null && trailingValue != null) {
            Text(
                text = trailingLabel,
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
                maxLines = 1,
            )
        }
        if (trailingValue != null) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1,
            )
        }
    }
}

/**
 * 行里的一个选择器：灰标签 + 深色的值 + 一枚双尖角，点开是一个菜单。
 *
 * 字号照 [com.hischedule.app.ui.components.settings.SettingsCard] 自带标题那一行（`labelLarge`）、
 * 双尖角还是 14dp，所以把标题换成「学年：/ 学期：」两个选择器之后，这一行看起来还是原来那个标题行。
 * 标签灰、值深是设置行那套「标签 + 值」的读法：一眼能分清哪个是名字、哪个是当前选中的东西。
 * 按下用 [pressHighlight] 铺色而不是涟漪，和全 App 其它可点处一致；
 * 圆角 8dp 只为了给这块底色收个边，不影响文字位置。
 */
@Composable
private fun PickerLabel(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = TextSecondary,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
            maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = AppIcons.Selector,
            // 文字本身已经说清选的是哪一期，图标再报一次只会重复。
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(14.dp),
        )
    }
}
