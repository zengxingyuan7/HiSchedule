package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.ShimmerText
import com.hischedule.app.ui.theme.SurfaceLow
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * Release 说明正文：标题、圆点列表、段落三种块，行内认 `**加粗**` 与 `` `代码` ``。
 *
 * 更新日志页和「发现新版本」弹窗共用这一份渲染——两处读的是同一段 Markdown，
 * 各写一遍就会出现「一处排好了、另一处还在裸奔 `##`」这种不一致。
 *
 * 尺寸可调：【弹窗】比页面略大一档更好读，所以字号/行高做成参数而不是写死。
 *
 * [sweep] 非空时进入骨架模式：同样的分块、同样的间距、同样的字号/行高/圆点列，
 * 只是把文字换成 [ShimmerText] 的扫光灰条——更新日志的骨架屏直接借这份排版，
 * 不再另抄一套占位样式，就不会出现「占位比真字小一档 / 间距对不上」的错位。
 */
@Composable
fun ReleaseNotes(
    notes: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 13.sp,
    lineHeight: TextUnit = 21.sp,
    sweep: Float? = null,
) {
    val blocks = remember(notes) { parseNoteBlocks(notes) }
    Column(modifier = modifier) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is NoteBlock.Heading -> {
                    if (index > 0) Spacer(Modifier.height(12.dp))
                    if (sweep != null) {
                        ShimmerText(
                            sweep = sweep,
                            text = block.text,
                            style = TextStyle(fontSize = fontSize, fontWeight = FontWeight.SemiBold),
                        )
                    } else {
                        Text(
                            text = block.text,
                            fontSize = fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                        )
                    }
                }
                is NoteBlock.Bullet -> {
                    if (index > 0) Spacer(Modifier.height(6.dp))
                    Row {
                        // 圆点单独一列并固定宽度，换行的第二行才会和第一行文字对齐。
                        // 最小宽度：1.0 字号仍是 12dp，大字号下圆点按实际宽度撑开，不裁字。
                        val dotModifier = Modifier.widthIn(min = 12.dp)
                        if (sweep != null) {
                            ShimmerText(
                                sweep = sweep,
                                text = "•",
                                style = TextStyle(fontSize = fontSize, lineHeight = lineHeight),
                                modifier = dotModifier,
                            )
                            ShimmerText(
                                sweep = sweep,
                                text = block.text,
                                style = TextStyle(fontSize = fontSize, lineHeight = lineHeight),
                            )
                        } else {
                            Text(
                                text = "•",
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                color = TextSecondary,
                                modifier = dotModifier,
                            )
                            Text(
                                text = inlineStyled(block.text, TextPrimary, SurfaceLow),
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                color = TextSecondary,
                            )
                        }
                    }
                }
                is NoteBlock.Paragraph -> {
                    if (index > 0) Spacer(Modifier.height(8.dp))
                    if (sweep != null) {
                        ShimmerText(
                            sweep = sweep,
                            text = block.text,
                            style = TextStyle(fontSize = fontSize, lineHeight = lineHeight),
                        )
                    } else {
                        Text(
                            text = inlineStyled(block.text, TextPrimary, SurfaceLow),
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

private sealed interface NoteBlock {
    data class Heading(val text: String) : NoteBlock
    data class Bullet(val text: String) : NoteBlock
    data class Paragraph(val text: String) : NoteBlock
}

/**
 * 极简 Markdown 分块：只认三种行。
 *
 * 不做通用 Markdown 解析器——Release 说明是自己写的，格式就 `## 标题` / `- 条目` / 段落三样，
 * 引入一个完整解析器反而要处理图片、表格、HTML 一堆在这里没人用的东西。
 */
private fun parseNoteBlocks(notes: String): List<NoteBlock> = buildList {
    notes.lines().forEach { line ->
        val trimmed = line.trim()
        when {
            trimmed.isEmpty() -> Unit
            // `---` 这类分隔线不单独成块，免得正文里冒出一条横杠。
            trimmed.all { it == '-' || it == '*' || it == '_' } -> Unit
            trimmed.startsWith("#") -> add(NoteBlock.Heading(trimmed.trimStart('#').trim()))
            trimmed.startsWith("- ") || trimmed.startsWith("* ") ->
                add(NoteBlock.Bullet(trimmed.drop(2).trim()))
            else -> add(NoteBlock.Paragraph(trimmed))
        }
    }
}

/**
 * 行内样式：`**加粗**` 提到正文黑，`` `代码` `` 换成等宽 + 浅底。
 *
 * 其它颜色交给 Text 的 color 参数统一给，这里只覆盖需要区分的那两种。
 */
private val INLINE_TOKEN = Regex("""\*\*(.+?)\*\*|`([^`]+)`""")

private fun inlineStyled(
    raw: String,
    ink: Color,
    codeBackground: Color,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_TOKEN.findAll(raw)) {
        if (match.range.first > cursor) append(raw.substring(cursor, match.range.first))
        val bold = match.groupValues[1]
        if (bold.isNotEmpty()) {
            withStyle(SpanStyle(color = ink, fontWeight = FontWeight.SemiBold)) {
                append(bold)
            }
        } else {
            withStyle(
                SpanStyle(
                    color = ink,
                    fontFamily = FontFamily.Monospace,
                    background = codeBackground,
                )
            ) {
                append(match.groupValues[2])
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) append(raw.substring(cursor))
}
