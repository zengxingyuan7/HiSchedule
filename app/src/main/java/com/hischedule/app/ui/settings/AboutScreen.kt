package com.hischedule.app.ui.settings

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.PopupMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.R
import com.hischedule.app.domain.UpdateChannel
import com.hischedule.app.update.Updater
import com.hischedule.app.update.UpdateAvailableDialog
import com.hischedule.app.update.UpdateDownloadManager
import com.hischedule.app.update.openUrl
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.components.settings.SettingsSwitchRow
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.OnInteractionInk
import com.hischedule.app.ui.theme.Outline
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** 顶部文案区与第一张卡片之间的留白。 */
private val GROUP_GAP = 16.dp

/** 版本胶囊右侧的安装圆钮：直径，以及它和胶囊之间的间距。 */
private val INSTALL_BUTTON_SIZE = 28.dp
private val INSTALL_BUTTON_GAP = 8.dp

/**
 * 关于页：与「课程提醒」同一套版式——PageTopBar + 圆角卡片分组 + 组内缩进细线。
 *
 * 顶部居中放图标和名字，名字下方是版本号胶囊；下面两张卡片：第一张是自动检测更新开关；
 * GitHub 项目地址单独一组，点击直达仓库主页。
 * 「检查更新」按钮保留在顶部：真实请求 GitHub Releases，弹更新卡片。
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

    // 手动检查更新的三态：检查中 / 已最新（Toast）/ 有更新（弹卡片）。
    var checking by remember { mutableStateOf(false) }
    var newRelease by remember { mutableStateOf<Updater.ReleaseInfo?>(null) }
    // 后台下载更新包的全局状态：卡片关了也继续下，这里随时显示进度 / 安装入口。
    val downloadState by UpdateDownloadManager.state.collectAsState()

    fun onCheckUpdate() {
        if (checking) return
        checking = true
        scope.launch {
            val result = Updater.fetchLatestRelease(settings.releaseChannel)
            checking = false
            when (result) {
                is Updater.FetchResult.Found ->
                    if (Updater.isNewer(result.release.versionName, version)) {
                        newRelease = result.release
                    } else {
                        Toast.makeText(context, "当前已是最新版本 v$versionLabel", Toast.LENGTH_SHORT).show()
                    }
                // 选了正式版但仓库还没发过正式版：这是通道为空，不是网络挂了。
                Updater.FetchResult.NoRelease ->
                    Toast.makeText(
                        context,
                        if (settings.releaseChannel == UpdateChannel.STABLE) {
                            "正式版还没有发布过，已是最新"
                        } else {
                            "当前已是最新版本 v$versionLabel"
                        },
                        Toast.LENGTH_SHORT,
                    ).show()
                Updater.FetchResult.Failed ->
                    Toast.makeText(context, "检查失败，请检查网络后重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "关于 Hi 课表", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = GROUP_GAP),
            verticalArrangement = Arrangement.spacedBy(SettingsStyle.CardGap),
        ) {
            item {
                HeroBlock(
                    version = versionLabel,
                    checking = checking,
                    onCheckUpdate = { onCheckUpdate() },
                    // 更新日志现在在 App 内看（ChangelogScreen 拉 GitHub Releases 的正文），
                    // 不再跳浏览器：这是「我这一版多了什么」的常用入口，跳出去还得等网页。
                    onChangelog = onOpenChangelog,
                    downloadState = downloadState,
                    onInstallUpdate = { UpdateDownloadManager.install(context) },
                )
            }

            // 更新相关：自动检测开关 + 更新渠道，同一块卡片里两行。
            item {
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
            }

            // 项目主页与问题反馈：都是「点出去看一眼」的外链，合成一块两行。
            item {
                SettingsCard(dividerStart = SettingsStyle.DividerStartNoIcon) {
                    // 项目主页：点击直达 GitHub 仓库，看源码 / 下载 Release。
                    SettingsRow(
                        title = "项目",
                        value = "${Updater.REPO_OWNER}/${Updater.REPO_NAME}",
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
            }
        }
    }

    newRelease?.let { release ->
        UpdateAvailableDialog(release = release, onDismiss = { newRelease = null })
    }
}

/** 顶部居中的图标 + 名字 + 版本号胶囊 + 检查更新按钮。 */
@Composable
private fun HeroBlock(
    version: String,
    checking: Boolean,
    onCheckUpdate: () -> Unit,
    onChangelog: () -> Unit,
    downloadState: UpdateDownloadManager.State,
    onInstallUpdate: () -> Unit,
) {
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
                .size(84.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = Outline.copy(alpha = 0.16f),
                    spotColor = Outline.copy(alpha = 0.20f),
                )
                .clip(RoundedCornerShape(22.dp))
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

        Spacer(Modifier.height(12.dp))
        Text(
            text = "Hi 课表",
            fontSize = 22.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = TextPrimary,
        )
        // 版本号从设置分组挪到名字正下方：黑底白字胶囊，和「更改」「使用」等胶囊同款。
        Spacer(Modifier.height(8.dp))
        VersionPillRow(
            version = version,
            showInstall = downloadState is UpdateDownloadManager.State.Done,
            onInstall = onInstallUpdate,
        )
        Spacer(Modifier.height(6.dp))
        // 一行 slogan：说清这是个什么软件，灰色小字不抢名字的风头。
        Text(
            text = "简洁无广告的校园课表",
            fontSize = 12.sp,
            color = TextSecondary,
        )

        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = onCheckUpdate,
                shape = CircleShape,
                color = AppSurface,
                shadowElevation = 1.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (checking) "检查中…" else "检查更新",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            // 更新日志：就是一段可点的文字，不做按钮——比检查更新低一级的操作。
            Text(
                text = "更新日志",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = TextSecondary,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onChangelog,
                ),
            )
        }

        // 更新包在后台下载时，进度条还在原处接力；下载完成后安装入口换成胶囊右侧的圆钮。
        val downloading = downloadState as? UpdateDownloadManager.State.Downloading
        if (downloading != null) {
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { downloading.progress / 100f },
                modifier = Modifier.width(160.dp),
                trackColor = AppSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "更新包下载中 ${downloading.progress}%",
                fontSize = 12.sp,
                color = TextSecondary,
            )
        }
    }
}

/**
 * 版本胶囊，下载完成后右侧多一颗安装圆钮。
 *
 * 自己量、自己摆，而不是用 Row 或 Box 叠放：Row 会把行高撑到圆钮那么高，胶囊跟着
 * 竖直挪几像素；Box + offset 又会把圆钮挪到父容器边界外，点击事件收不到。这里让
 * 左侧和右侧各留出等宽的「间距 + 圆钮」空位，胶囊就永远停在这行的正中间（Reported
 * 高度也只按胶囊算），圆钮出现 / 消失都不会动胶囊一个像素。
 *
 * 单独抽成一个 composable（而不是写进 HeroBlock 的 Column）是因为 ColumnScope 也有
 * 一个 AnimatedVisibility 重载，会挡掉普通版本。
 */
@Composable
private fun VersionPillRow(
    version: String,
    showInstall: Boolean,
    onInstall: () -> Unit,
) {
    Layout(
        content = {
            Surface(
                shape = CircleShape,
                color = InteractionInk,
            ) {
                Text(
                    text = "v$version",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = OnInteractionInk,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            AnimatedVisibility(
                visible = showInstall,
                enter = fadeIn() + scaleIn(initialScale = 0.6f),
                exit = fadeOut() + scaleOut(targetScale = 0.6f),
            ) {
                InstallCircleButton(onClick = onInstall)
            }
        },
    ) { measurables, constraints ->
        val pill = measurables[0].measure(constraints)
        // 圆钮隐藏时 AnimatedVisibility 一个子节点都不产出，measurables 里就只剩胶囊一个，
        // 所以这里必须可空取；显示出来时它是个固定直径的方框。
        val button = measurables.getOrNull(1)?.measure(Constraints())
        val gap = INSTALL_BUTTON_GAP.roundToPx()
        // 左右对称的预留位，保证胶囊居中；高度只报胶囊的高度，下方内容不跟着跳。
        val slot = gap + (button?.width ?: 0)
        layout(pill.width + slot * 2, pill.height) {
            pill.place(slot, 0)
            button?.place(
                x = slot + pill.width + gap,
                y = (pill.height - button.height) / 2,
            )
        }
    }
}

/**
 * 安装更新圆钮：白底 + 黑色更新符号，只有胶囊那么大一颗，挂在版本号旁边。
 *
 * 白是本页的主色（白底白卡），黑是唯一的重色，所以这颗按钮不涂黑底——黑底会和
 * 旁边的版本胶囊抢同一个视觉层级；改用白底 + 细黑描边 + 黑图标，既点得出来，也
 * 不会盖过胶囊。点一下直接进系统安装器。
 */
@Composable
private fun InstallCircleButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = AppSurface,
        contentColor = InteractionInk,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, Outline.copy(alpha = 0.28f)),
        modifier = Modifier.size(INSTALL_BUTTON_SIZE),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdateAlt,
                contentDescription = "安装更新",
                tint = InteractionInk,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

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
