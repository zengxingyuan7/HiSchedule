package com.hischedule.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.hischedule.app.ui.components.AppSwitch
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.theme.InteractionPale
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.hischedule.app.R
import com.hischedule.app.domain.UpdateChannel
import com.hischedule.app.update.Updater
import com.hischedule.app.update.UpdateAvailableDialog
import com.hischedule.app.update.UpdateDownloadManager
import com.hischedule.app.update.openUrl
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.PillButton
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 组间灰缝宽度，与「课程提醒」一致。 */
private val GROUP_GAP = 16.dp

/**
 * 关于页：与「课程提醒」同一套版式——PageTopBar + 通栏白底分组 + 组内细分割线。
 *
 * 顶部居中放图标和名字，名字下方是版本号胶囊；下面两张白底分组：第一组是自动检测更新开关；
 * GitHub 项目地址单独一组，点击直达仓库主页。
 * 「检查更新」按钮保留在顶部：真实请求 GitHub Releases，弹更新卡片。
 */
@Composable
fun AboutScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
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
    // 删除安装包前先问一句：误触红字不该直接把包删掉。
    var confirmDiscard by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(GROUP_GAP),
        ) {
            item {
                HeroBlock(
                    version = versionLabel,
                    checking = checking,
                    onCheckUpdate = { onCheckUpdate() },
                    onChangelog = { openUrl(context, "${Updater.REPO_URL}/releases") },
                    downloadState = downloadState,
                    onInstallUpdate = { UpdateDownloadManager.install(context) },
                    onDiscardRequest = { confirmDiscard = true },
                )
            }

            item {
                Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SwitchRow(
                            title = "自动检测更新",
                            checked = settings.autoCheckUpdate,
                            onCheckedChange = { vm.setAutoCheckUpdate(it) },
                        )
                        ChannelRow(
                            channel = settings.releaseChannel,
                            onSelect = { vm.setReleaseChannel(it) },
                        )
                    }
                }
            }

            // 项目主页：点击直达 GitHub 仓库，看源码 / 下载 Release。
            item {
                Surface(
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { openUrl(context, Updater.REPO_URL) },
                ) {
                    LinkRow(title = "项目", value = "${Updater.REPO_OWNER}/${Updater.REPO_NAME}")
                }
            }

            // 问题反馈：直达仓库 Issues，报错 / 提需求都在这里，不需要另开渠道。
            item {
                Surface(
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { openUrl(context, "${Updater.REPO_URL}/issues") },
                ) {
                    LinkRow(title = "问题反馈", value = "GitHub Issues")
                }
            }
        }
    }

    newRelease?.let { release ->
        UpdateAvailableDialog(release = release, onDismiss = { newRelease = null })
    }

    // 删除安装包确认：与删除学期的确认卡同一套语言——白底圆角 + 黑/红胶囊。
    if (confirmDiscard) {
        Dialog(onDismissRequest = { confirmDiscard = false }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                    Text(
                        text = "删除已下载的安装包？",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "安装包会从缓存中删掉，下次要装得重新下载。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(
                            text = "取消",
                            container = Color.Transparent,
                            content = TextSecondary,
                            border = BorderStroke(1.dp, Divider),
                            onClick = { confirmDiscard = false },
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            onClick = {
                                confirmDiscard = false
                                UpdateDownloadManager.discard()
                            },
                            shape = RoundedCornerShape(percent = 50),
                            color = MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "删除",
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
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
    onDiscardRequest: () -> Unit,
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
                    ambientColor = Color(0x0F000000),
                    spotColor = Color(0x14000000),
                )
                .clip(RoundedCornerShape(22.dp))
                .background(AppSurface),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                contentScale = ContentScale.Fit,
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
        Surface(
            shape = CircleShape,
            color = InteractionInk,
        ) {
            Text(
                text = "v$version",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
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

        // 更新包后台下载状态：关掉「发现新版本」卡片后，进度和安装入口都在这里接力。
        when (val state = downloadState) {
            is UpdateDownloadManager.State.Downloading -> {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { state.progress / 100f },
                    modifier = Modifier.width(160.dp),
                    trackColor = AppSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "更新包下载中 ${state.progress}%",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
            }
            is UpdateDownloadManager.State.Done -> {
                Spacer(Modifier.height(12.dp))
                // 安装按钮 + 右侧红字「删除安装包」：后者与「更新日志」同款纯文字样式，
                // 不想装的话点一下就把包删掉，这行整体消失。
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = onInstallUpdate,
                        shape = CircleShape,
                        color = InteractionInk,
                    ) {
                        Text(
                            text = "安装更新 v${displayVersion(state.versionName)}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = "删除安装包",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDiscardRequest,
                        ),
                    )
                }
            }
            else -> Unit
        }
    }
}

/** 开关行：56dp 高、左右 20dp，右侧是开关本体。 */
@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            // 开关本身就是状态反馈，整行再闪一层灰色反而多余：去掉 ripple，只保留点击。
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        AppSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * 更新渠道行：左侧标题，右侧显示当前渠道，只点右侧的版本文字 + 上下三角弹出菜单二选一。
 *
 * 菜单式比按钮式分段选择器更轻：平时只占一行文字，展开才列出「正式版 / 预览版」，
 * 选中项右侧打勾，和课表页的下拉菜单是同一套白底圆角浮层。
 */
@Composable
private fun ChannelRow(
    channel: UpdateChannel,
    onSelect: (UpdateChannel) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // 点开菜单后 Popup 立即抢走焦点，按压态会瞬间结束、灰胶囊来不及看清。
    // 用独立的高亮状态在点击后保持一小段时间，确保反馈真的看得见。
    var highlight by remember { mutableStateOf(false) }
    LaunchedEffect(highlight) {
        if (highlight) {
            delay(160)
            highlight = false
        }
    }

    Box(modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "更新渠道",
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            // 只有右侧「版本文字 + 上下三角」这一小块可点开菜单，点左侧标题不响应。
            // 按下/点击后包一层灰胶囊反馈（无涟漪，避免和背景色叠加闪两下）：
            // 灰色和课表菜单项统一用 InteractionPale，并用 highlight 覆盖「弹窗抢焦点」的瞬间。
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (pressed || highlight) InteractionPale else Color.Transparent)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                    ) {
                        highlight = true
                        expanded = true
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = channelLabel(channel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(Modifier.width(2.dp))
                // UnfoldMore 本身就是紧挨着的上下双三角，比单独叠两个箭头更紧凑。
                Icon(
                    imageVector = Icons.Filled.UnfoldMore,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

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
        width = 120.dp,
        offsetY = 46.dp,
        // 卡片整体左移，抵消这一行的 20dp 右内边距，让菜单右边缘对齐到右侧符号处。
        offsetX = (-20).dp,
    )
}

private fun channelLabel(channel: UpdateChannel): String =
    if (channel == UpdateChannel.STABLE) "正式版" else "预览版"

/** 外链行：左标题 + 右灰值 + 箭头，供「项目」「问题反馈」共用。 */
@Composable
private fun LinkRow(title: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFFB8BEC7),
            modifier = Modifier.size(18.dp),
        )
    }
}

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
