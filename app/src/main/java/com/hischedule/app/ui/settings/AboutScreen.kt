package com.hischedule.app.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.hischedule.app.update.UpdateCheckState
import com.hischedule.app.update.UpdateDownloadManager
import com.hischedule.app.update.UpdatePrompt
import com.hischedule.app.update.Updater
import com.hischedule.app.update.openUrl
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.PageFooterNote
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.Outline
import com.hischedule.app.ui.theme.SettingsValue
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/** 顶部文案区与第一张卡片之间的留白。 */
private val GROUP_GAP = 16.dp

/**
 * 关于页：与其它设置类二级页同一套版式——PageTopBar + 圆角卡片分组 + 组内缩进细线。
 *
 * 2026-12-29 卡片式重构（HIG 审查后的方案）：
 * - 顶部居中放图标、名字、版本号（`版本 1.7.0`，不再带工程味的 `v`）；
 * - 动作不再用页外的白胶囊 + 灰字，改成一张「更新」卡的两行：
 *   「检查更新」是动作不画箭头，结果就挂在行右侧值（已是最新版本 / 检查中… /
 *   下载中 42% / 发现新版本 / 安装更新），检查和下载期间整行禁用压淡；
 *   「更新日志」进更新日志页，保留 `›`；
 * - 下面「项目」卡两行：项目地址（跳浏览器，行尾保留 ›）与开源许可；
 * - 两张卡左上角各带 iOS 分组小标题「更新」「项目」，沿用 [SettingsCard] 的 title。
 *
 * 「自动检测更新 / 更新渠道」两项偏好按苹果 HIG 在「设置」页，本页不再有设置项。
 */
@Composable
fun AboutScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()

    val version = remember(context) {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifEmpty { "1.0.0" }
    }
    // 版本号里的渠道后缀统一用英文（Alpha / Beta / RC），和 gradle 里的写法对齐。
    val versionLabel = remember(version) { displayVersion(version) }

    // 手动检查更新的状态：检查中 / 已最新 / 当前渠道暂无发布 / 有新版。
    // 2026-12-29 提到 [UpdateCheckState]：关于页跳去更新日志会离开组合、回来重建，
    // 放 remember 会把这几次结果连同「发现新版本」的入口一起冲掉；现在同一次运行内保留，
    // 切渠道由 syncChannel 清空，App 重启清空（不落盘）。
    val channel = settings.releaseChannel
    LaunchedEffect(channel) { UpdateCheckState.syncChannel(channel) }
    val checkResult = UpdateCheckState.resultFor(channel)
    val checking = UpdateCheckState.isChecking(channel)
    val upToDate = checkResult is UpdateCheckState.Result.UpToDate
    // 请求成功但该渠道一条发布都没有：不能当成「已是最新版本」，两者含义不同。
    val noRelease = checkResult is UpdateCheckState.Result.NoRelease
    // 查到新版后留在行右侧的版本信息：更新卡片被关掉后点这一行还能再打开它，不用重新联网。
    val foundRelease = (checkResult as? UpdateCheckState.Result.Found)?.release
    // 后台下载更新包的全局状态：卡片关了也继续下，这里随时显示进度 / 安装入口。
    val downloadState by UpdateDownloadManager.state.collectAsState()
    val downloading = downloadState as? UpdateDownloadManager.State.Downloading
    val downloaded = downloadState is UpdateDownloadManager.State.Done

    fun onCheckUpdate() {
        UpdateCheckState.check(
            context = context,
            channel = channel,
            currentVersion = version,
            downloadSource = settings.downloadSource,
        )
    }

    // 点「检查更新」这一行：已下载好就安装、下载中不响应、查到过新版就重新弹更新卡片，否则重新检查。
    fun onCheckRowClick() {
        when (downloadState) {
            is UpdateDownloadManager.State.Done -> UpdateDownloadManager.install(context)
            is UpdateDownloadManager.State.Downloading -> Unit
            else -> {
                if (foundRelease != null) {
                    UpdatePrompt.show(foundRelease, settings.downloadSource)
                } else {
                    onCheckUpdate()
                }
            }
        }
    }

    val found = foundRelease
    val busy = checking || downloading != null
    val rowValue = when {
        downloaded -> "安装更新"
        downloading != null -> "下载中 ${downloading.progress}%"
        checking -> null // 状态改由行尾「转圈 + 检查中…」承担
        found != null -> "发现新版本 ${displayVersion(found.versionName)}"
        upToDate -> "已是最新版本"
        noRelease -> "暂无可更新版本"
        else -> null
    }
    // 已下载可安装、或查到新版可再打开卡片：值用强调色提示「这里能点」；其余保持中灰。
    val rowValueColor = if (downloaded || found != null) Accent else null

    // 行尾「转圈 + 检查中…」：字色与右侧值一致，检查中整行同时压淡（enabled = false）。
    val valueStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = SettingsStyle.RowValueSize,
        lineHeight = SettingsStyle.RowValueLineHeight,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.1).sp,
    )
    val checkingTrailing: (@Composable () -> Unit)? = if (checking) {
        {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 1.5.dp,
                    color = SettingsValue,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "检查中…",
                    style = valueStyle,
                    color = SettingsValue,
                    maxLines = 1,
                )
            }
        }
    } else {
        null
    }

    ScrollPage(
        // 顶栏只写「关于」：正文里已经有一遍「Hi 课表」，两处都写等于把同一句话说两次。
        topBar = { PageTopBar(title = "关于", onBack = onBack) },
        contentPadding = PaddingValues(top = GROUP_GAP, bottom = 28.dp),
        spacing = SettingsStyle.CardGap,
    ) {
        HeroBlock(version = versionLabel)

        // 更新卡：检查更新（动作，右侧值即状态，行尾保留 › 提示可点）+ 更新日志（进二级页）。
        SettingsCard(title = "更新", dividerStart = SettingsStyle.DividerStartNoIcon) {
            Box {
                SettingsRow(
                    title = "检查更新",
                    value = rowValue,
                    valueColor = rowValueColor,
                    tabularValue = downloading != null,
                    enabled = !busy,
                    trailing = checkingTrailing,
                    onClick = { onCheckRowClick() },
                )
                // 下载中在行底补一条 2dp 细进度条，两端与行内文字对齐；
                // 进度必须补间：下载只在整数百分比变化时上报一次，不补间就是每 1% 硬跳一格。
                // （R1 判定：这条不接 MotionScale——它平滑的是数据而非装饰。）
                val progress = downloading?.progress
                if (progress != null) {
                    val animated by animateFloatAsState(
                        targetValue = progress / 100f,
                        animationSpec = tween(durationMillis = 260),
                        label = "updateProgress",
                    )
                    LinearProgressIndicator(
                        progress = { animated },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(
                                start = SettingsStyle.RowPaddingStart,
                                end = SettingsStyle.RowPaddingEnd,
                            )
                            .height(2.dp), // fixed-size-ok: 进度条装饰细线，不含文字
                        color = Accent,
                        trackColor = Divider,
                    )
                }
            }
            SettingsDivider()
            SettingsRow(
                title = "更新日志",
                onClick = onOpenChangelog,
            )
        }

        // 项目主页与开源许可合成一块：前者跳浏览器、后者进 App 内的许可页（见 [LicenseScreen]），
        // 两行都保留 › ——用户习惯设置行右侧有箭头提示可点。
        SettingsCard(title = "项目", dividerStart = SettingsStyle.DividerStartNoIcon) {
            SettingsRow(
                title = "项目地址",
                value = Updater.REPO_NAME,
                onClick = { openUrl(context, Updater.REPO_URL) },
            )
            SettingsDivider()
            // 开源许可：点进 App 内的许可页，那里有 GPL-3.0 / Apache-2.0 / MIT 三份正文、
            // 本版本的源码入口和第三方组件清单。不跳 GitHub —— GPL 要求许可证正文随程序
            // 交付，一个外链做不到（断网、仓库改名都会让用户读不到自己的权利）。
            SettingsRow(
                title = "开源许可",
                value = "GPL-3.0",
                onClick = onOpenLicenses,
            )
        }

        // 页脚：只回答「这是谁的东西、哪一年」，长相统一走 [PageFooterNote]。
        PageFooterNote(text = "© 2026 Hi 课表")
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
        // 80dp 图标底，圆角按连续曲率超椭圆取 26dp（约 32%），和设置卡的弧度接近，
        // 比 iOS 桌面图标遮罩的 22% 更圆一些，在当前尺寸下观感更柔和。
        // shadow 与 clip 必须共用同一 Shape。
        val iconShape = AppRadius.continuous(26.dp)
        Box(
            modifier = Modifier
                .size(80.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = iconShape,
                    ambientColor = Outline.copy(alpha = 0.16f),
                    spotColor = Outline.copy(alpha = 0.20f),
                )
                .clip(iconShape)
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
            fontSize = AppType.Hero,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = TextPrimary,
        )
        Spacer(Modifier.height(4.dp))
        // 只留版本号：名字下面这行只回答「这是哪个版本」，加「版本」二字更像 iOS 关于页，
        // 不再用工程习惯的 `v` 前缀。
        Text(
            text = "版本 $version",
            fontSize = AppType.Footnote,
            color = TextSecondary,
        )
    }
}

/**
 * 检查更新胶囊的文案：抽成纯函数供 debug 演练台复用同一口径。
 * 正式关于页 2026-12-29 起改为卡片行、状态挂在行右侧值，这个函数只给演练台留档。
 */
internal fun updateStatusLabel(
    downloadState: UpdateDownloadManager.State,
    checking: Boolean,
    upToDate: Boolean,
    noRelease: Boolean,
): String = when {
    downloadState is UpdateDownloadManager.State.Downloading -> "下载中 ${downloadState.progress}%"
    downloadState is UpdateDownloadManager.State.Done -> "点击安装"
    checking -> "检查中…"
    upToDate -> "已是最新版本"
    noRelease -> "暂无可更新版本"
    else -> "检查更新"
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
