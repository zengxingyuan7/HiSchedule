package com.hischedule.app.ui.settings

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.update.Updater
import com.hischedule.app.update.openUrl
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ReleaseNotes
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.noRippleClick
import com.hischedule.app.ui.design.AppTag
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AccentPale
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.InteractionPale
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
 *
 * 版式只讲**当前版本**：装的是哪一版，就只显示这一版的说明，历史版本不在页内铺开。
 * 用户点进「更新日志」几乎只想确认「我这一版多了什么」，而一个 Release 的正文动辄二十来行，
 * 六个版本全铺开就是四屏，半年前的改动和这一版一样重。要翻历史就去 GitHub Releases，
 * 页尾留了一个出口，页内不再自己造第二个目录。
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

    val list = releases
    // 顶栏固定、列表滑进状态栏后变模糊（见 ScrollPage）：日志条目多，翻起来最需要这个。
    ScrollPage(
        topBar = { PageTopBar(title = "更新日志", onBack = onBack) },
        // 左右留白不交给 ScrollPage：版本卡自己带 [SettingsStyle.ScreenPadding] 缩进，
        // 两边都加就会变成双倍。所以卡片各自带内边距，这里只管上下。
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            bottom = 28.dp,
        ),
        spacing = SettingsStyle.CardGap,
    ) {
        when {
            // 三种「不成列表」的状态都占一条固定高度的槽位：滚动容器里 fillMaxSize 拿不到
            // 视口高度，直接放它会挤在左上角；给一段固定高度，居中才有依据。
            loading -> HintSlot { CenteredHint("正在获取…") }
            failed -> HintSlot {
                LoadFailed(
                    onRetry = { attempt++ },
                    onOpenWeb = { openUrl(context, "${Updater.REPO_URL}/releases") },
                )
            }
            list.isNullOrEmpty() -> HintSlot { CenteredHint("还没有发布记录") }
            else -> {
                // 只找「当前装着的这一版」，不退回最新一版：拿别人的版本顶上来，
                // 等于把另一版的改动说成你这一版的。
                val current = list.firstOrNull { it.versionName == currentVersion }

                if (current != null) {
                    ReleaseCard(
                        release = current,
                        modifier = Modifier.padding(horizontal = SettingsStyle.ScreenPadding),
                    )
                } else {
                    // 本地开发包，或者刚升了版本号还没发 Release：这一版没有说明可看。
                    HintSlot { CenteredHint("这一版还没有发布说明") }
                }

                // 少数说明里带图片和链接，这里只渲染文字；要原样看就去网页。
                // 页内只剩这一版，历史全在 GitHub，所以这是唯一的「看别的版本」出口，居中。
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "在 GitHub 上查看历史版本",
                        fontSize = 13.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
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
private fun ReleaseCard(
    release: Updater.ReleaseInfo,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = AppSurface,
        shape = RoundedCornerShape(SettingsStyle.CardCorner),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "v${displayVersion(release.versionName)}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
                // 页内只剩这一版，标签仍然留着：它回答「这是我正在用的那版，还是最新发布的那版」。
                Spacer(Modifier.width(8.dp))
                AppTag(text = "当前版本", container = AccentPale, content = Accent)
                if (!Updater.isStableVersion(release.versionName)) {
                    Spacer(Modifier.width(6.dp))
                    AppTag(text = "预发布")
                }
            }
            // 日期单独一行：版本号 + 两个标签（beta 版多一枚「预发布」）已经占满整行，
            // 再和日期挤在同一行会把「2026年12月16日」折成两行。日期固定单行、跟在标题行下方。
            val date = releaseDateLabel(release.publishedAt)
            if (date.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = date,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (release.notes.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                ReleaseNotes(notes = release.notes)
            }
        }
    }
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
