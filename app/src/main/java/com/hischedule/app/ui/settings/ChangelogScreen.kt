package com.hischedule.app.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.hischedule.app.update.Updater
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ReleaseNotes
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.StateTransition
import com.hischedule.app.ui.components.noRippleClick
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTag
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.ShimmerBar
import com.hischedule.app.ui.design.ShimmerText
import com.hischedule.app.ui.design.scaledByFontScale
import com.hischedule.app.ui.design.rememberShimmerProgress
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AccentPale
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.CardHairline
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
 * 六个版本全铺开就是四屏，半年前的改动和这一版一样重。所以页内不再另造版本目录。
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
        val startedAt = System.currentTimeMillis()
        val result = Updater.fetchReleases()
        // 命中缓存或网络很快时，骨架会一闪而过、根本看不出扫光；给一段最短展示时间，
        // 让「加载中 → 内容」有可感知的交接触发点。系统关闭动画时直接跳过等待。
        if (!MotionScale.isOff) {
            val remain = MIN_SKELETON_MS - (System.currentTimeMillis() - startedAt)
            if (remain > 0) delay(MotionScale.of(remain.toInt()).toLong())
        }
        releases = result
        failed = result == null
        loading = false
    }

    // 只找「当前装着的这一版」，不退回最新一版：拿别人的版本顶上来，
    // 等于把另一版的改动说成你这一版的。
    val current = releases?.firstOrNull { it.versionName == currentVersion }
    val phase = when {
        loading -> ChangelogPhase.Loading
        failed -> ChangelogPhase.Failed
        releases.isNullOrEmpty() -> ChangelogPhase.Empty
        current == null -> ChangelogPhase.NoNotes
        else -> ChangelogPhase.Content
    }

    // 外层页面级「粗状态」：加载中与有内容共用同一张卡——骨架 ↔ 正文只在卡片内部融接，
    // 外框不参与淡入淡出，高度伸缩也由内容决定。失败 / 空 / 无说明才换成提示位。
    val cardModel = when {
        loading -> ChangelogCardModel.Skeleton
        current != null -> ChangelogCardModel.Ready(current)
        else -> null
    }
    val stage = when (phase) {
        ChangelogPhase.Loading, ChangelogPhase.Content -> ChangelogStage.Card
        ChangelogPhase.Failed -> ChangelogStage.Failed
        ChangelogPhase.Empty -> ChangelogStage.Empty
        ChangelogPhase.NoNotes -> ChangelogStage.NoNotes
    }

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
        StateTransition(state = stage, label = "changelogState") { target ->
            when (target) {
                ChangelogStage.Card -> ChangelogCard(
                    // 退场（如加载中 → 失败）时外层 phase 已走、cardModel 变 null：兜底留骨架，不闪空。
                    model = cardModel ?: ChangelogCardModel.Skeleton,
                    modifier = Modifier.padding(horizontal = SettingsStyle.ScreenPadding),
                )
                // 三种「不成列表」的状态都占一条固定高度的槽位：滚动容器里 fillMaxSize 拿不到
                // 视口高度，直接放它会挤在左上角；给一段固定高度，居中才有依据。
                ChangelogStage.Failed -> HintSlot { LoadFailed(onRetry = { attempt++ }) }
                ChangelogStage.Empty -> HintSlot { CenteredHint("还没有发布记录") }
                ChangelogStage.NoNotes -> HintSlot { CenteredHint("这一版还没有发布说明") }
            }
        }
    }
}

/** 骨架最短展示时长：让扫光至少被看清一次，不会在快速响应时「一闪全出来」。 */
private const val MIN_SKELETON_MS = 700L

private enum class ChangelogPhase { Loading, Failed, Empty, NoNotes, Content }

/** 外层页面级状态：加载中与有内容合成同一个 [Card]，骨架 → 正文只在卡片内部发生。 */
private enum class ChangelogStage { Card, Failed, Empty, NoNotes }

/** 卡片里当前画什么：骨架占位，或某一版的真实内容。 */
private sealed interface ChangelogCardModel {
    data object Skeleton : ChangelogCardModel
    data class Ready(val release: Updater.ReleaseInfo) : ChangelogCardModel
}

/** 卡内「骨架 → 正文」融接（正文进场 / 灰块退场）与高度伸缩的时长。 */
private const val CardContentInMs = 260
private const val CardSkeletonOutMs = 180
private const val CardResizeMs = 260

/**
 * 版本卡外壳：骨架与正式内容共用同一枚 Shape、深色细边与内边距，
 * 保证「加载中 → 内容」切换时外框位置和大小一分不差。
 */
@Composable
private fun ReleaseCardShell(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hairline = CardHairline
    Surface(
        color = AppSurface,
        shape = AppRadius.card(),
        border = if (hairline != Color.Transparent) BorderStroke(0.5.dp, hairline) else null,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp), content = content)
    }
}

/** 与 [ReleaseCard] 共用的行尺寸，占位与真实文字对齐。 */
private val SkeletonBarHeight = 14.dp
private val SkeletonTagWidth = 56.dp
private val TitleRowHeight = 22.dp
private val DateRowHeight = 16.dp
private val DateGap = 4.dp
private val NotesGap = 10.dp
private val NotesLineGap = 6.dp
private val ParagraphGap = 8.dp

/**
 * 加载中与有内容时画的同一张版本卡。
 *
 * 外框（[ReleaseCardShell]：Surface / 圆角 / 细边 / 内边距）全程不动，只有卡片里面在
 * 骨架和正文之间交叉融接：灰块淡出、正文在相同位置淡入，看起来就是「内容从灰色块里浮出来」。
 * 两边的过渡**不做任何位移**（旧版沿用状态转场的 8dp 上浮，就是「弹一下」的来源）；
 * 正文和骨架高度对不上时由 [SizeTransform] 平滑延长 / 缩短卡片高度，外框底色一直实着，
 * 不会出现两张白卡各自半透明叠在页面底色上的闪动。
 */
@Composable
private fun ChangelogCard(
    model: ChangelogCardModel,
    modifier: Modifier = Modifier,
) {
    ReleaseCardShell(modifier = modifier) {
        AnimatedContent(
            targetState = model,
            transitionSpec = {
                fadeIn(
                    animationSpec = tween(
                        MotionScale.of(CardContentInMs),
                        easing = FastOutSlowInEasing,
                    ),
                ) togetherWith fadeOut(
                    // 灰块先一步让位，正文再浮出来，读起来像灰块化成字而不是整块替换。
                    animationSpec = tween(
                        MotionScale.of(CardSkeletonOutMs),
                        easing = FastOutSlowInEasing,
                    ),
                ) using SizeTransform(
                    clip = false,
                    sizeAnimationSpec = { _, _ ->
                        tween(MotionScale.of(CardResizeMs), easing = FastOutSlowInEasing)
                    },
                )
            },
            label = "changelogCard",
        ) { target ->
            when (target) {
                ChangelogCardModel.Skeleton -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clearAndSetSemantics { contentDescription = "正在获取更新日志" },
                ) {
                    SkeletonCardContent()
                }
                is ChangelogCardModel.Ready -> Column(modifier = Modifier.fillMaxWidth()) {
                    ReleaseCardContent(target.release)
                }
            }
        }
    }
}

/**
 * 扫光骨架屏的卡内内容：用与 [ReleaseCardContent] / [ReleaseNotes] 完全相同的字号、行高、
 * 圆点列与间距排一份透明占位文本，由 [ShimmerText] 按逐行排版结果画扫光条，
 * 因此版本号高度、日期宽度、条目换行和行距都与实际内容对齐。
 *
 * 所有占位共用一束扫光（[rememberShimmerProgress]）。
 */
@Composable
private fun SkeletonCardContent() {
    val sweep = rememberShimmerProgress()
    Row(
        modifier = Modifier.heightIn(min = TitleRowHeight.scaledByFontScale()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShimmerText(
            sweep,
            text = "v1.5.4",
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(8.dp))
        ShimmerBar(
            sweep,
            Modifier
                .width(SkeletonTagWidth.scaledByFontScale())
                .height(SkeletonBarHeight.scaledByFontScale()), // fixed-size-ok: 骨架标签占位不含文字
        )
    }
    Spacer(Modifier.height(DateGap))
    Box(
        modifier = Modifier.heightIn(min = DateRowHeight.scaledByFontScale()),
        contentAlignment = Alignment.Center,
    ) {
        ShimmerText(
            sweep,
            text = "2026年12月16日",
            style = TextStyle(fontSize = 12.sp),
            maxLines = 1,
            softWrap = false,
        )
    }
    Spacer(Modifier.height(NotesGap))
    SkeletonNotes(sweep)
}

/** 按 [ReleaseNotes] 的段落 + 圆点列表结构铺占位，间距同为 8dp / 6dp。 */
@Composable
private fun SkeletonNotes(sweep: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(ParagraphGap)) {
        SkeletonParagraph(sweep, "界面")
        SkeletonBullets(
            sweep,
            listOf(SkeletonBulletSample1, SkeletonBulletSample2, SkeletonBulletSample3),
        )
        SkeletonParagraph(sweep, "性能")
        SkeletonBullets(sweep, listOf(SkeletonBulletSample4, SkeletonBulletSample5))
        SkeletonParagraph(sweep, "说明")
        SkeletonBullets(sweep, listOf(SkeletonBulletSample6))
    }
}

@Composable
private fun SkeletonParagraph(sweep: Float, text: String) {
    ShimmerText(
        sweep,
        text = text,
        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    )
}

@Composable
private fun SkeletonBullets(sweep: Float, samples: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(NotesLineGap)) {
        samples.forEach { sample ->
            Row {
                ShimmerText(
                    sweep,
                    text = "•",
                    style = TextStyle(fontSize = 13.sp, lineHeight = 21.sp),
                    modifier = Modifier.widthIn(min = (12.dp).scaledByFontScale()),
                )
                ShimmerText(
                    sweep,
                    text = sample,
                    style = TextStyle(fontSize = 13.sp, lineHeight = 21.sp),
                )
            }
        }
    }
}

/** 占位文案长度贴近正式更新日志的一条说明，让排版引擎在任意字号下折出相近行数。 */
private const val SkeletonBulletSample1 =
    "按 Apple HIG 规范重调整套配色，纯黑底、卡片、浮层逐档提亮，层级更分明，卡片与玻璃面板加细高光边"
private const val SkeletonBulletSample2 =
    "底部液态玻璃 dock 竖起来立在左侧，材质、折射、水滴动画与竖屏完全一致，内容区自动让开安全区"
private const val SkeletonBulletSample3 =
    "日历刊头改版、空态统一线稿；聚焦卡主视觉随上课状态切换开始与结束时刻，大字号下不再裁字"
private const val SkeletonBulletSample4 =
    "系统启动页保持到首屏数据读完才撤，第一眼就是完整页面；旋转屏幕不再重建 Activity"
private const val SkeletonBulletSample5 =
    "按日常使用路线重新采集预热清单，冷启动与首次进入二级页更快"
private const val SkeletonBulletSample6 =
    "覆盖安装即可，数据不迁移、不清空；versionCode 41"

/** 一版一张卡：版本号 + 标记 + 日期，下面是说明。给调试页单独预览时用完整外壳。 */
@Composable
internal fun ReleaseCard(
    release: Updater.ReleaseInfo,
    modifier: Modifier = Modifier,
) {
    ReleaseCardShell(modifier = modifier) {
        ReleaseCardContent(release)
    }
}

/** 一版卡的正文内容（不含外壳），由 [ReleaseCard] 与 [ChangelogCard] 共用。 */
@Composable
private fun ReleaseCardContent(release: Updater.ReleaseInfo) {
    Row(
        modifier = Modifier.heightIn(min = TitleRowHeight.scaledByFontScale()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
        Spacer(Modifier.height(DateGap))
        Box(
            modifier = Modifier.heightIn(min = DateRowHeight.scaledByFontScale()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date,
                fontSize = 12.sp,
                color = TextSecondary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
    if (release.notes.isNotEmpty()) {
        Spacer(Modifier.height(NotesGap))
        ReleaseNotes(notes = release.notes)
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

/** 拉取失败（通常是断网）：线稿图标 + 一句说明 + 「重试」；只原地重拉，页面内不做任何跳转。 */
@Composable
internal fun LoadFailed(onRetry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyHint(
            icon = AppIcons.WifiOff,
            text = "网络不可用，获取不到更新日志",
        )
        Spacer(Modifier.height(AppSpacing.Sm))
        Text(
            text = "重试",
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            color = Accent,
            modifier = Modifier.noRippleClick(onRetry),
        )
    }
}
