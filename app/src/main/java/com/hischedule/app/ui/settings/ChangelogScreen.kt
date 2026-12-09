package com.hischedule.app.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.update.Updater
import com.hischedule.app.update.openUrl
import com.hischedule.app.ui.components.Chevron
import com.hischedule.app.ui.components.ChevronDirection
import com.hischedule.app.ui.components.ChevronStyle
import com.hischedule.app.ui.components.ExpandReveal
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ReleaseNotes
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AccentPale
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.InteractionMuted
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
 * 版式是「当前版本展开 + 历史版本折叠」：一个 Release 的正文动辄二十来行，
 * 六个版本全铺开就是四屏，用户最想看的「这一版改了什么」和半年前的版本一样重。
 * 所以首卡固定当前版本、始终展开，其余压成一行版本号，点开才长出正文。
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
    // 手风琴：同一时刻只允许一行展开。放开成多选的话，用户连点三行页面又回到四屏，
    // 折叠就白做了。存版本号而不是下标，列表刷新后展开的还是同一版。
    var expandedVersion by remember { mutableStateOf<String?>(null) }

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
        // 左右留白不交给 ScrollPage：历史版本那块用 SettingsCard，它自己带 16dp 缩进，
        // 两边都加就会变成 32dp。所以卡片各自带内边距，这里只管上下。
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
                // 当前版本排最前、始终展开；找不到（比如本地开发包没发 Release）就退回最新一版。
                val current = list.firstOrNull { it.versionName == currentVersion } ?: list.first()
                val history = list.filterNot { it.versionName == current.versionName }

                ReleaseCard(
                    release = current,
                    isCurrent = current.versionName == currentVersion,
                    modifier = Modifier.padding(horizontal = SettingsStyle.ScreenPadding),
                )

                if (history.isNotEmpty()) {
                    // 折叠行不用一叠小卡，改成一张卡里多行 + 发丝分割线：
                    // 六块浮起的卡片叠在一起太重，行式列表才像「一个目录」。
                    SettingsCard(
                        title = "历史版本",
                        dividerStart = SettingsStyle.DividerStartNoIcon,
                    ) {
                        history.forEachIndexed { index, release ->
                            HistoryEntry(
                                release = release,
                                expanded = expandedVersion == release.versionName,
                                onToggle = {
                                    expandedVersion =
                                        if (expandedVersion == release.versionName) null
                                        else release.versionName
                                },
                            )
                            if (index != history.lastIndex) SettingsDivider()
                        }
                    }
                }

                // 少数说明里带图片和链接，这里只渲染文字；要原样看就去网页。
                // 历史折叠之后这是唯一的「看全部」出口，所以居中，不再贴在左边缘当脚注。
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "在 GitHub 上查看全部版本",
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

/**
 * 历史版本的一行：版本号 + 预发布标签 + 日期 + 箭头，点一下在原地展开正文。
 *
 * 行本身直接复用 [SettingsRow]：按压灰、行高、图标槽、箭头尺寸全都和其它设置页一致，
 * 不用在这里再写一套「按下变灰」的手感。箭头换成可旋转的自绘版本，展开时转 90°。
 */
@Composable
private fun HistoryEntry(
    release: Updater.ReleaseInfo,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    // 说明为空的版本没什么可展开的：不给箭头、也不可点，免得点出一片空白。
    val hasNotes = release.notes.isNotEmpty()
    val date = releaseDateLabel(release.publishedAt)

    Column {
        SettingsRow(
            title = "v${displayVersion(release.versionName)}",
            tags = if (Updater.isStableVersion(release.versionName)) {
                emptyList()
            } else {
                listOf("预发布")
            },
            value = date.ifEmpty { null },
            showChevron = false,
            trailing = if (hasNotes) {
                { ExpandArrow(expanded = expanded) }
            } else {
                null
            },
            onClick = if (hasNotes) onToggle else null,
        )
        // 展开动画走 [ExpandReveal]：手动添课的候选行也是这一套，时长和方向统一。
        ExpandReveal(visible = expanded && hasNotes) {
            ReleaseNotes(
                notes = release.notes,
                modifier = Modifier.padding(
                    start = SettingsStyle.RowPaddingStart,
                    end = SettingsStyle.RowPaddingEnd,
                    bottom = 14.dp,
                ),
            )
        }
    }
}

/** 折叠行的箭头：收起时指向右，展开时转 90° 指向下。 */
@Composable
private fun ExpandArrow(expanded: Boolean) {
    val angle by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(180),
        label = "changelog-arrow",
    )
    Chevron(
        direction = ChevronDirection.Right,
        tint = ChevronStyle.Tint,
        modifier = Modifier
            .size(SettingsStyle.ChevronSize)
            .rotate(angle),
    )
}

/** 一版一张卡：版本号 + 标记 + 日期，下面是说明。 */
@Composable
private fun ReleaseCard(
    release: Updater.ReleaseInfo,
    isCurrent: Boolean,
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
                ReleaseNotes(notes = release.notes)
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

/**
 * 提示语（加载中 / 空 / 失败）在滚动容器里的落脚处：给一段固定高度再居中。
 * 它在 ScrollPage 的内容列里，父级高度是无界的，`fillMaxSize` 撑不开，
 * 所以这里显式定高，让 [CenteredHint] / [LoadFailed] 的居中有个参照。
 */
@Composable
private fun HintSlot(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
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
