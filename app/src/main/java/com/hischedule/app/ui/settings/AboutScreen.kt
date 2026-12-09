package com.hischedule.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.PopupMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.R
import com.hischedule.app.domain.UpdateChannel
import com.hischedule.app.glass.rememberGlassHaptics
import com.hischedule.app.update.Updater
import com.hischedule.app.update.UpdateAvailableDialog
import com.hischedule.app.update.UpdateDownloadManager
import com.hischedule.app.update.openUrl
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.settings.SettingsSwitchRow
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.Outline
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** 顶部文案区与第一张卡片之间的留白。 */
private val GROUP_GAP = 16.dp

/**
 * 关于页：与「课程提醒」同一套版式——PageTopBar + 圆角卡片分组 + 组内缩进细线。
 *
 * 顶部居中放图标和名字；下面第一张卡是「更新」四行——当前版本（版本号 + 检查更新 +
 * 状态，点整行真实请求 GitHub Releases，有新版弹卡片）、更新日志、自动检测更新、更新渠道。
 * 再往下是项目 / 问题反馈两条外链。
 */
@Composable
fun AboutScreen(vm: ScheduleViewModel, onBack: () -> Unit, onOpenChangelog: () -> Unit) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val scope = rememberCoroutineScope()

    val version = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifEmpty { "1.0.0" }
    }
    // 版本号里的渠道后缀统一用英文（Alpha / Beta / RC），和 gradle 里的写法对齐。
    val versionLabel = remember(version) { displayVersion(version) }

    // 手动检查更新的三态：检查中 / 已最新（行尾文字）/ 有更新（弹卡片）。
    var checking by remember { mutableStateOf(false) }
    // 上次检查确认没有新版：结果显示在「当前版本」那一行的行尾，不再弹 Toast ——
    // 信息就落在刚才点的地方，比屏幕下方的飘条更容易对上。
    var upToDate by remember { mutableStateOf(false) }
    var newRelease by remember { mutableStateOf<Updater.ReleaseInfo?>(null) }
    // 后台下载更新包的全局状态：卡片关了也继续下，这里随时显示进度 / 安装入口。
    val downloadState by UpdateDownloadManager.state.collectAsState()
    // 动作行里那颗胶囊的文案就是当前状态，五种取值在下面这一处算清。
    val downloading = downloadState as? UpdateDownloadManager.State.Downloading
    val downloaded = downloadState is UpdateDownloadManager.State.Done
    val updateStatus = when {
        downloading != null -> "下载中 ${downloading.progress}%"
        downloaded -> "点击安装"
        checking -> "检查中…"
        upToDate -> "已是最新版本"
        else -> "检查更新"
    }

    fun onCheckUpdate() {
        if (checking) return
        checking = true
        scope.launch {
            val result = Updater.fetchLatestRelease(settings.releaseChannel)
            checking = false
            when (result) {
                is Updater.FetchResult.Found ->
                    if (Updater.isNewer(result.release.versionName, version)) {
                        upToDate = false
                        newRelease = result.release
                    } else {
                        // 已经是最新：行尾换成「已是最新版本」即可，不再弹 Toast。
                        upToDate = true
                    }
                // 选了正式版但仓库还没发过正式版：这是通道为空，不是网络挂了。
                Updater.FetchResult.NoRelease -> {
                    upToDate = true
                    Toast.makeText(
                        context,
                        if (settings.releaseChannel == UpdateChannel.STABLE) {
                            "正式版还没有发布过，已是最新"
                        } else {
                            "当前已是最新版本 v$versionLabel"
                        },
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                Updater.FetchResult.Failed ->
                    Toast.makeText(context, "检查失败，请检查网络后重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    ScrollPage(
        // 顶栏只写「关于」：正文里已经有一遍「Hi 课表」，两处都写等于把同一句话说两次。
        topBar = { PageTopBar(title = "关于", onBack = onBack) },
        contentPadding = PaddingValues(top = GROUP_GAP, bottom = 28.dp),
        spacing = SettingsStyle.CardGap,
    ) {
        // 顶部只剩图标 / 名字 / 版本号：slogan 已删（2026-12-09 用户要求），
        // 版本号从原来的「当前版本 X」那一行搬到这里，成为身份信息而不是一个设置项。
        HeroBlock(version = versionLabel)

        // 版本动作从卡片里搬出来，排成一颗白底胶囊 + 右边一颗灰字按钮：
        // 卡片从此只装设置项（开关 / 下拉 / 跳转），执行动作不再和它们挤在同一列。
        UpdateActions(
            status = updateStatus,
            progress = downloading?.progress,
            onCheck = {
                when (downloadState) {
                    is UpdateDownloadManager.State.Done -> UpdateDownloadManager.install(context)
                    // 下载中就让它安静下完：胶囊上已经有百分比，点它不该再发一次检查。
                    is UpdateDownloadManager.State.Downloading -> Unit
                    else -> onCheckUpdate()
                }
            },
            onOpenChangelog = onOpenChangelog,
        )

        // 更新设置：没有图标，分割线和下一张卡同一个起笔位置（都是 16dp）。
        SettingsCard(dividerStart = SettingsStyle.DividerStartNoIcon) {
            SettingsSwitchRow(
                title = "自动检测更新",
                checked = settings.autoCheckUpdate,
                onCheckedChange = { vm.setAutoCheckUpdate(it) },
            )
            SettingsDivider()
            ChannelRow(
                channel = settings.releaseChannel,
                onSelect = { vm.setReleaseChannel(it) },
            )
        }

        // 项目主页与问题反馈：都是「点出去看一眼」的外链，合成一块两行。
        SettingsCard(dividerStart = SettingsStyle.DividerStartNoIcon) {
            // 项目主页：点击直达 GitHub 仓库，看源码 / 下载 Release。
            // 行尾只写仓库名（课表的英文名），不挂 owner：那一串账号名是给开发者看的，
            // 对用户没有信息量，还把这行撑得很长。
            SettingsRow(
                title = "项目地址",
                value = Updater.REPO_NAME,
                onClick = { openUrl(context, Updater.REPO_URL) },
            )
            SettingsDivider()
            // 问题反馈：直达仓库 Issues，报错 / 提需求都在这里，不需要另开渠道。
            SettingsRow(
                title = "问题反馈",
                value = "GitHub Issues",
                onClick = { openUrl(context, "${Updater.REPO_URL}/issues") },
            )
        }

        // 页脚：两张外链卡之后给一行收尾，页面不至于以一块白卡硬生生结束。
        Text(
            text = "© 2026 Hi 课表",
            fontSize = 11.sp,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        )
    }

    newRelease?.let { release ->
        UpdateAvailableDialog(release = release, onDismiss = { newRelease = null })
    }
}

/** 顶部居中的图标 + 名字 + 版本号。 */
@Composable
private fun HeroBlock(version: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 桌面图标的同一张前景图：透明底，系统裁形那套在这里用不上，
        // 所以自己给一层白色圆角底，再放大让 Hi 的字面尺寸和参考图一致。
        Box(
            modifier = Modifier
                .size(72.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = Outline.copy(alpha = 0.16f),
                    spotColor = Outline.copy(alpha = 0.20f),
                )
                .clip(RoundedCornerShape(20.dp))
                .background(AppSurface),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                // 矢量描边写死成深色（桌面图标的浅色底需要它）。这里按前景色重染：
                // 浅色模式仍是原来的黑字，深色模式翻成亮字，才不会和深色卡片糊在一起。
                // 不改 drawable 本身，桌面图标保持原样。
                colorFilter = ColorFilter.tint(InteractionInk),
                // 前景是 108dp 视口的矢量。桌面 launcher 显示自适应图标时，是把画布
                // 中间 72dp 的可视区放大铺满整个图标（108/72 = 1.5 倍裁边显示），
                // 所以这里同样放大 1.5 倍，Hi 的字面占比才和桌面图标一致。
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.5f
                        scaleY = 1.5f
                    },
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Hi 课表",
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = TextPrimary,
        )
        Spacer(Modifier.height(4.dp))
        // 只留版本号：原来那行 slogan 已按用户要求删掉，名字下面这行现在只回答
        // 「这是哪个版本」，不再兼任宣传语。
        Text(
            text = "v$version",
            fontSize = 12.sp,
            color = TextSecondary,
        )
    }
}

/** 动作行的高度：白底胶囊和灰字按钮同高，并排放着才不一个高一个矮。 */
private val UpdateActionHeight = 40.dp

/** 白底胶囊的左右内边距。 */
private val UpdatePillPaddingH = 20.dp

/**
 * 版本动作行：「检查更新」一颗白底胶囊 + 右边一颗灰字「更新日志」。
 *
 * 为什么从卡片里搬出来：原来这一行既是信息（我是什么版本）又是动作（点它检查），
 * 右侧还要在五种状态文案之间切换，和下面三行「设置项」混在同一列，四种交互
 * （执行 / 跳转 / 开关 / 下拉）长得一模一样。现在动作留在卡外，卡片里只剩设置。
 *
 * 胶囊宽度按最宽的一串状态文案定死（`已是最新版本` / `下载中 100%` 那一档），
 * 换字时胶囊和右边的「更新日志」都不动——这和顶栏动作胶囊是同一条规矩，
 * 不按文案收放，就不会出现「文字和邻居一起横移」。
 */
@Composable
private fun UpdateActions(
    status: String,
    progress: Int?,
    onCheck: () -> Unit,
    onOpenChangelog: () -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val textStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
    )
    val pillWidth = remember(textStyle, density) {
        val widest = UpdateStatusVariants.maxOf { text ->
            measurer.measure(text = text, style = textStyle, maxLines = 1).size.width
        }
        with(density) { widest.toDp() } + UpdatePillPaddingH * 2
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsStyle.ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UpdateActionButton(
                text = status,
                onClick = onCheck,
                primary = true,
                modifier = Modifier.width(pillWidth),
            )
            UpdateActionButton(
                text = "更新日志",
                onClick = onOpenChangelog,
                primary = false,
                modifier = Modifier,
            )
        }
        // 下载中在胶囊下面补一条细进度条：宽度跟胶囊走，读起来是这颗按钮自己的进度，
        // 而不是横穿整页的一条线。
        if (progress != null) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .width(pillWidth)
                    .height(2.dp),
                trackColor = Divider,
            )
        }
    }
}

/**
 * 动作行里的一颗按钮。
 *
 * 主按钮是白底胶囊（和卡片同色，落在页面灰底上自然浮起来一层），次按钮只有灰字、
 * 没有底——一眼就能分出「这是动作」和「这是次要入口」，不必再给它们配图标。
 * 反馈沿用全局规矩：按下 0.6 透明度 + 一记轻触感，没有涟漪。
 */
@Composable
private fun UpdateActionButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = rememberGlassHaptics()
    LaunchedEffect(pressed) {
        if (pressed) haptics.press()
    }

    Box(
        modifier = modifier
            .height(UpdateActionHeight)
            .then(
                if (primary) {
                    Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(AppSurface)
                } else {
                    Modifier
                },
            )
            .graphicsLayer { alpha = if (pressed) 0.6f else 1f }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (primary) UpdatePillPaddingH else 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (primary) InteractionInk else TextSecondary,
            maxLines = 1,
        )
    }
}

/** 胶囊可能出现的那几串状态文案：取最宽的一串定宽，换字时按钮不横移。 */
private val UpdateStatusVariants = listOf(
    "检查更新",
    "检查中…",
    "已是最新版本",
    "下载中 100%",
    "点击安装",
)

/**
 * 更新渠道行：左侧标题，右侧当前渠道 + 上下双三角，点整行弹出菜单二选一。
 *
 * 以前只有右侧「文字 + 三角」那一小块可点，标题区域点了没反应，
 * 和同页其它「整行可点」的入口不一致；现在整行按下就有一层浅灰，菜单也从行尾展开。
 * 三角沿用 UnfoldMore（紧挨着的上下双三角，表示「这里可以展开选一个」），
 * 颜色与右侧渠道文字完全一致——两者是一句话，不该一个深一个浅。
 */
@Composable
private fun ChannelRow(
    channel: UpdateChannel,
    onSelect: (UpdateChannel) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // 渠道文字的灰：三角取同一个值，读起来是「预览版 ⌄」一整块。
    val valueColor = TextSecondary

    Box {
        // 直接复用设置行：整行可点、按压灰、行高与其它行由同一份规范决定，
        // 不再手写一套「只有右半边能点」的布局。
        SettingsRow(
            title = "更新渠道",
            value = channelLabel(channel),
            valueColor = valueColor,
            showChevron = false,
            trailing = {
                Icon(
                    imageVector = Icons.Filled.UnfoldMore,
                    contentDescription = null,
                    tint = valueColor,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = { expanded = true },
        )

        if (expanded) {
            ChannelMenuPopup(
                channel = channel,
                onDismiss = { expanded = false },
                onSelect = { selected ->
                    // 震动交给公共菜单统一处理（按下 press + 换行 tick），
                    // 这里不再 confirm，避免切换渠道时震两次。
                    if (selected != channel) onSelect(selected)
                },
            )
        }
    }
}

/**
 * 渠道菜单：复用课表页的通用弹出菜单——同一套从点扩散动画 + 拖动跟随灰胶囊 +
 * 动画收起后才关闭。只有两个三字选项 + 一个勾，卡片收窄到 120dp。
 */
@Composable
private fun ChannelMenuPopup(
    channel: UpdateChannel,
    onDismiss: () -> Unit,
    onSelect: (UpdateChannel) -> Unit,
) {
    AnimatedPopupMenu(
        items = listOf(
            PopupMenuItem(
                label = "正式版",
                checked = channel == UpdateChannel.STABLE,
                showCheck = true,
            ) { onSelect(UpdateChannel.STABLE) },
            PopupMenuItem(
                label = "预览版",
                checked = channel == UpdateChannel.PRE_RELEASE,
                showCheck = true,
            ) { onSelect(UpdateChannel.PRE_RELEASE) },
        ),
        onDismiss = onDismiss,
        // 之前收窄到 120dp，两个三字选项挤在一起显得很袖珍；给到 160dp、行高 44dp，
        // 和整页 54dp 的设置行排在一起才不显小。
        width = 160.dp,
        rowHeight = 44.dp,
        // 锚点现在是整行（行高 54dp）：往下让开一整行，菜单才不会压在行上。
        // 右边缘本来就和卡片内容右缘对齐，不用再补 offsetX。
        offsetY = SettingsStyle.RowHeight,
    )
}

private fun channelLabel(channel: UpdateChannel): String =
    if (channel == UpdateChannel.STABLE) "正式版" else "预览版"

/**
 * 把 versionName 的渠道后缀整理成统一写法：
 * `1.0.0-alpha01` → `1.0.0 Alpha1`，`1.0.0-beta02` → `1.0.0 Beta2`，
 * 正式版（没有后缀）原样返回。全部保持英文，和 gradle 里的命名一致。
 */
internal fun displayVersion(raw: String): String {
    val dash = raw.indexOf('-')
    if (dash <= 0) return raw
    val base = raw.substring(0, dash)
    val tail = raw.substring(dash + 1)
    val (channel, label) = when {
        tail.startsWith("alpha") -> "alpha" to "Alpha"
        tail.startsWith("beta") -> "beta" to "Beta"
        tail.startsWith("rc") -> "rc" to "RC"
        else -> return raw
    }
    val number = tail.removePrefix(channel).trimStart('.', '-', '_', '0')
    return "$base $label$number"
}
