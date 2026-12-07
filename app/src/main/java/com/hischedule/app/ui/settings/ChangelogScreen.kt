package com.hischedule.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.update.Updater
import com.hischedule.app.update.openUrl
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AccentPale
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.InteractionMuted
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.SurfaceLow
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 更新日志：在 App 内直接看，不再跳到浏览器。
 *
 * 数据就是 GitHub Releases 的 body（发版时写的那段 Markdown），所以这里不另存一份文案：
 * 日志只有一处事实来源，改版说明在发 Release 时写一次，App 和网页看到的是同一段字。
 *
 * 为什么值得做成页面而不是一个链接：这是「我这一版多了什么」的常用入口，
 * 跳浏览器要等首页、Cookie 提示、可能被墙的图片，回来还得再点一次返回。
 */
@Composable
fun ChangelogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val currentVersion = remember(context) { Updater.currentVersionName(context) }

    var releases by remember { mutableStateOf<List<Updater.ReleaseInfo>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    // 点「重试」时 +1，LaunchedEffect 以它为 key 重跑一次请求。
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        loading = true
        failed = false
        val result = Updater.fetchReleases()
        releases = result
        failed = result == null
        loading = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "更新日志", onBack = onBack)

        val list = releases
        when {
            loading -> CenteredHint("正在获取…")
            failed -> LoadFailed(
                onRetry = { attempt++ },
                onOpenWeb = { openUrl(context, "${Updater.REPO_URL}/releases") },
            )
            list.isNullOrEmpty() -> CenteredHint("还没有发布记录")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = SettingsStyle.ScreenPadding,
                    end = SettingsStyle.ScreenPadding,
                    top = SettingsStyle.FirstCardGap,
                    bottom = 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap),
            ) {
                items(items = list, key = { it.tagName }) { release ->
                    ReleaseCard(
                        release = release,
                        isCurrent = release.versionName == currentVersion,
                    )
                }
                item {
                    // 少数说明里带图片和链接，这里只渲染文字；要原样看就去网页。
                    Text(
                        text = "在 GitHub 上查看全部版本",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .noRippleClick { openUrl(context, "${Updater.REPO_URL}/releases") }
                            .padding(vertical = 6.dp),
                    )
                }
            }
        }
    }
}

/** 一版一张卡：版本号 + 标记 + 日期，下面是说明。 */
@Composable
private fun ReleaseCard(release: Updater.ReleaseInfo, isCurrent: Boolean) {
    Surface(
        color = AppSurface,
        shape = RoundedCornerShape(SettingsStyle.CardCorner),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "v${displayVersion(release.versionName)}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                if (isCurrent) {
                    Spacer(Modifier.width(8.dp))
                    Tag(text = "当前版本", container = AccentPale, content = Accent)
                }
                if (!Updater.isStableVersion(release.versionName)) {
                    Spacer(Modifier.width(6.dp))
                    Tag(text = "预发布", container = InteractionPale, content = InteractionMuted)
                }
                Spacer(Modifier.weight(1f))
                val date = releaseDateLabel(release.publishedAt)
                if (date.isNotEmpty()) {
                    Text(text = date, fontSize = 12.sp, color = TextSecondary)
                }
            }
            if (release.notes.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Notes(notes = release.notes)
            }
        }
    }
}

/** 版本号右边的小标签：10sp 细体，底浅、字也浅，只用来区分状态。 */
@Composable
private fun Tag(text: String, container: Color, content: Color) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        color = content,
        modifier = Modifier
            .background(container, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** 说明正文：标题、圆点列表、段落三种块，行内认 `**加粗**` 与 `` `代码` ``。 */
@Composable
private fun Notes(notes: String) {
    val blocks = remember(notes) { parseNoteBlocks(notes) }
    Column {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is NoteBlock.Heading -> {
                    if (index > 0) Spacer(Modifier.height(12.dp))
                    Text(
                        text = block.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    )
                }
                is NoteBlock.Bullet -> {
                    if (index > 0) Spacer(Modifier.height(6.dp))
                    Row {
                        // 圆点单独一列并固定宽度，换行的第二行才会和第一行文字对齐。
                        Text(
                            text = "•",
                            fontSize = 13.sp,
                            lineHeight = 21.sp,
                            color = TextSecondary,
                            modifier = Modifier.width(12.dp),
                        )
                        Text(
                            text = inlineStyled(block.text),
                            fontSize = 13.sp,
                            lineHeight = 21.sp,
                            color = TextSecondary,
                        )
                    }
                }
                is NoteBlock.Paragraph -> {
                    if (index > 0) Spacer(Modifier.height(8.dp))
                    Text(
                        text = inlineStyled(block.text),
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                        color = TextSecondary,
                    )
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
            // `---` 这类分隔线、以及待办勾选框行，都不需要单独成块。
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

private fun inlineStyled(raw: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_TOKEN.findAll(raw)) {
        if (match.range.first > cursor) append(raw.substring(cursor, match.range.first))
        val bold = match.groupValues[1]
        if (bold.isNotEmpty()) {
            withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.SemiBold)) {
                append(bold)
            }
        } else {
            withStyle(
                SpanStyle(
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    background = SurfaceLow,
                )
            ) {
                append(match.groupValues[2])
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) append(raw.substring(cursor))
}

/** `2026-12-07T06:27:29Z` → `2026年12月7日`。解析不了就返回空串，整行日期不显示。 */
private fun releaseDateLabel(publishedAt: String): String {
    val date = publishedAt.substringBefore('T')
    val parts = date.split('-')
    if (parts.size != 3) return ""
    val month = parts[1].toIntOrNull() ?: return ""
    val day = parts[2].toIntOrNull() ?: return ""
    val year = parts[0].toIntOrNull() ?: return ""
    return "${year}年${month}月${day}日"
}

/** 居中的一行提示：加载中 / 没有记录。 */
@Composable
private fun CenteredHint(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = text, fontSize = 13.sp, color = TextSecondary)
    }
}

/**
 * 无涟漪点击：这里全是文字级入口（日期行、「查看全部版本」、「重试」），
 * 按下不该铺一块 Material 水波——和关于页「更新日志」那一行保持一致。
 */
@Composable
private fun Modifier.noRippleClick(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

/** 拉取失败：说明 + 重试 + 退路（浏览器看）。 */
@Composable
private fun LoadFailed(onRetry: () -> Unit, onOpenWeb: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "没能获取更新日志", fontSize = 14.sp, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "检查网络后重试，或到 GitHub 上看",
                fontSize = 12.sp,
                color = TextSecondary,
            )
            Spacer(Modifier.height(14.dp))
            Row {
                Text(
                    text = "重试",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Accent,
                    modifier = Modifier
                        .background(AccentPale, RoundedCornerShape(10.dp))
                        .noRippleClick(onRetry)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "在浏览器打开",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    modifier = Modifier
                        .background(InteractionPale, RoundedCornerShape(10.dp))
                        .noRippleClick(onOpenWeb)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}
