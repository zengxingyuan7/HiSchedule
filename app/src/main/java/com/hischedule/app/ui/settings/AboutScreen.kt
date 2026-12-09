package com.hischedule.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.ArrowCircleUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Science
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
        topBar = { PageTopBar(title = "关于 Hi 课表", onBack = onBack) },
        contentPadding = PaddingValues(top = GROUP_GAP, bottom = 28.dp),
        spacing = SettingsStyle.CardGap,
    ) {
        // 顶部只留图标 / 名字 / slogan：版本号和「检查更新」合并到下面同一行。
        HeroBlock()

        // 更新相关的四行合成一张卡：当前版本（检查更新）/ 更新日志 / 自动检测 / 更新渠道。
        // 它们本来就是同一件事的不同侧面，拆成「一张卡 + 一段游离文字 + 一张卡」时
        // 中间那段留白反而把更新日志读成了页脚，现在统一成一张卡里的四行。
        UpdateCard(
            version = versionLabel,
            checking = checking,
            upToDate = upToDate,
            downloadState = downloadState,
            autoCheck = settings.autoCheckUpdate,
            onAutoCheckChange = { vm.setAutoCheckUpdate(it) },
            channel = settings.releaseChannel,
            onChannelSelect = { vm.setReleaseChannel(it) },
            onVersionClick = {
                when (downloadState) {
                    is UpdateDownloadManager.State.Done -> UpdateDownloadManager.install(context)
                    // 下载中就让它安静下完：行尾有百分比，点它不该再发一次检查。
                    is UpdateDownloadManager.State.Downloading -> Unit
                    else -> onCheckUpdate()
                }
            },
            onOpenChangelog = onOpenChangelog,
        )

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
    }

    newRelease?.let { release ->
        UpdateAvailableDialog(release = release, onDismiss = { newRelease = null })
    }
}

/** 顶部居中的图标 + 名字 + 一行 slogan。版本号与检查更新不在这里，见 [VersionCard]。 */
@Composable
private fun HeroBlock() {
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
        Spacer(Modifier.height(6.dp))
        // 一行 slogan：说清这是个什么软件，灰色小字不抢名字的风头。
        Text(
            text = "简洁无广告的校园课表",
            fontSize = 12.sp,
            color = TextSecondary,
        )
    }
}

/**
 * 更新卡：一张卡里的四行，全是「和版本有关」的入口。
 *
 * 第一行「当前版本」既是信息也是动作——左边写我是什么版本，右边写状态
 * （检查更新 / 检查中… / 已是最新版本 / 下载中 42% / 点击安装），点整行即检查；
 * 第二行「更新日志」进 App 内的更新记录；后两行是自动检测开关和更新渠道。
 *
 * 下载完成后第一行行尾变「点击安装」，点整行直接进系统安装器（原来的安装圆钮已省掉）；
 * 下载中输入「下载中 x%」，行下补一条细进度条。
 */
@Composable
private fun UpdateCard(
    version: String,
    checking: Boolean,
    upToDate: Boolean,
    downloadState: UpdateDownloadManager.State,
    autoCheck: Boolean,
    onAutoCheckChange: (Boolean) -> Unit,
    channel: UpdateChannel,
    onChannelSelect: (UpdateChannel) -> Unit,
    onVersionClick: () -> Unit,
    onOpenChangelog: () -> Unit,
) {
    val downloading = downloadState as? UpdateDownloadManager.State.Downloading
    val downloaded = downloadState is UpdateDownloadManager.State.Done
    val status = when {
        downloading != null -> "下载中 ${downloading.progress}%"
        downloaded -> "点击安装"
        checking -> "检查中…"
        upToDate -> "已是最新版本"
        else -> "检查更新"
    }

    // 四行都带图标，所以分割线用默认缩进（让开图标、与标题左缘对齐）。
    SettingsCard {
        SettingsRow(
            title = "当前版本 $version",
            icon = Icons.Outlined.ArrowCircleUp,
            value = status,
            onClick = onVersionClick,
        )
        if (downloading != null) {
            LinearProgressIndicator(
                progress = { downloading.progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        // 从标题左缘起笔（跳过图标），进度条看起来是这个条目的附属信息，
                        // 而不是单独横穿整张卡。
                        start = SettingsStyle.DividerStart,
                        end = SettingsStyle.RowPaddingEnd,
                        bottom = 14.dp,
                    ),
                trackColor = Divider,
            )
        }
        SettingsDivider()
        SettingsRow(
            title = "更新日志",
            icon = Icons.AutoMirrored.Outlined.Article,
            onClick = onOpenChangelog,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "自动检测更新",
            icon = Icons.Outlined.Refresh,
            checked = autoCheck,
            onCheckedChange = onAutoCheckChange,
        )
        SettingsDivider()
        ChannelRow(
            channel = channel,
            onSelect = onChannelSelect,
        )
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
            // 同一个更新卡里前几行都有图标，这一行空着会显得少了一块。
            // Science（烧瓶）对应「预览版」的实验属性，正式版也是同一条渠道开关。
            icon = Icons.Outlined.Science,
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
