package com.hischedule.app.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.SoftPillButton
import com.hischedule.app.ui.settings.LoadFailed
import com.hischedule.app.ui.settings.ReleaseCard
import com.hischedule.app.ui.settings.updateStatusLabel
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.update.UpdateAvailableDialog
import com.hischedule.app.update.UpdateDownloadManager
import com.hischedule.app.update.Updater
import java.io.File

private enum class UpdateScenario(val label: String) {
    IDLE("空闲"),
    DOWNLOADING_START("下载中 0%"),
    DOWNLOADING_MID("下载中 42%"),
    DOWNLOADING_END("下载中 99%"),
    DONE("已下载（版本匹配）"),
    STALE_DONE("旧包残留（版本不符）"),
    FAILED_VERIFY("校验失败"),
    FAILED_NETWORK("断网失败"),
}

private enum class ChangelogScenario(val label: String) {
    LOADING("加载中"),
    FAILED("网络失败"),
    EMPTY("没有发布记录"),
    NO_NOTES("当前版无说明"),
    CONTENT("有更新说明"),
}

/** 更新流程演练：注入假 ReleaseInfo 与假下载状态，驱动真实的 [UpdateAvailableDialog] 与日志卡。 */
@Composable
internal fun UpdateLabPage(env: DebugEnv) {
    val context = LocalContext.current
    var scenario by remember { mutableStateOf(UpdateScenario.IDLE) }
    var progress by remember { mutableIntStateOf(42) }
    var showDialog by remember { mutableStateOf(false) }
    var actionLog by remember { mutableStateOf<String?>(null) }
    var changelog by remember { mutableStateOf(ChangelogScenario.CONTENT) }

    val release = remember(env.sample) {
        Updater.ReleaseInfo(
            tagName = "9.9.9-beta1",
            versionName = "9.9.9-beta1",
            notes = if (env.sample == DebugSample.LONG) longDemoNotes else shortDemoNotes,
            downloadUrl = "https://example.invalid/HiSchedule-v9.9.9-beta1.apk",
            apkSha256 = null,
            apkSize = 8_452_608L,
            releasePageUrl = Updater.REPO_URL + "/releases/tag/v9.9.9-beta1",
            publishedAt = "2026-12-23T10:00:00Z",
            preRelease = true,
        )
    }
    val fakeFile = remember(context) { File(context.cacheDir, "HiSchedule-v9.9.9-beta1.apk") }
    val downloadState: UpdateDownloadManager.State = when (scenario) {
        UpdateScenario.IDLE -> UpdateDownloadManager.State.Idle
        UpdateScenario.DOWNLOADING_START -> UpdateDownloadManager.State.Downloading(0)
        UpdateScenario.DOWNLOADING_MID -> UpdateDownloadManager.State.Downloading(progress)
        UpdateScenario.DOWNLOADING_END -> UpdateDownloadManager.State.Downloading(99)
        UpdateScenario.DONE -> UpdateDownloadManager.State.Done(fakeFile, release.versionName)
        UpdateScenario.STALE_DONE -> UpdateDownloadManager.State.Done(fakeFile, "9.9.0-beta7")
        UpdateScenario.FAILED_VERIFY -> UpdateDownloadManager.State.Failed("更新包校验失败：SHA-256 不一致，请重新下载")
        UpdateScenario.FAILED_NETWORK -> UpdateDownloadManager.State.Failed("当前网络不可用，请检查网络后重试")
    }

    if (showDialog) {
        UpdateAvailableDialog(
            release = release,
            onDismiss = { showDialog = false },
            stateOverride = downloadState,
            onAction = { action ->
                actionLog = "已拦截「$action」：演练不触发真实下载、安装或网页跳转"
            },
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Xl),
    ) {
        Text(
            text = "关于页状态胶囊（与真页共用同一文案函数）",
            fontSize = AppType.RowTitle,
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
        )
        Text(
            text = updateStatusLabel(downloadState, checking = false, upToDate = false, noRelease = false),
            fontSize = AppType.Body,
            color = com.hischedule.app.ui.theme.TextPrimary,
        )

        ControlCard("下载状态机 · 打开真实更新弹窗观察按钮与进度") {
            PillGroup {
                UpdateScenario.entries.forEach { candidate ->
                    SoftPillButton(
                        text = candidate.label,
                        primary = scenario == candidate,
                        onClick = { scenario = candidate },
                    )
                }
                SoftPillButton(
                    text = "打开更新弹窗",
                    primary = true,
                    onClick = { showDialog = true },
                )
            }
            if (scenario == UpdateScenario.DOWNLOADING_MID) {
                Slider(
                    value = progress.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { progress = it.toInt() },
                    colors = SliderDefaults.colors(
                        activeTrackColor = Accent,
                        inactiveTrackColor = Divider,
                        thumbColor = Accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "拖动可观察进度条补间与百分比文案（弹窗内实时同步）",
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                )
            }
            if (actionLog != null) {
                Text(text = actionLog!!, fontSize = AppType.Footnote, color = TextSecondary)
            }
        }

        ControlCard("更新日志页 · 真实的 HintSlot / LoadFailed / ReleaseCard") {
            PillGroup {
                ChangelogScenario.entries.forEach { candidate ->
                    SoftPillButton(
                        text = candidate.label,
                        primary = changelog == candidate,
                        onClick = { changelog = candidate },
                    )
                }
            }
            when (changelog) {
                ChangelogScenario.LOADING -> HintSlot { CenteredHint("正在获取…") }
                ChangelogScenario.FAILED -> HintSlot { LoadFailed(onRetry = { changelog = ChangelogScenario.CONTENT }) }
                ChangelogScenario.EMPTY -> HintSlot { CenteredHint("还没有发布记录") }
                ChangelogScenario.NO_NOTES -> HintSlot { CenteredHint("这一版还没有发布说明") }
                ChangelogScenario.CONTENT -> ReleaseCard(release = release)
            }
        }
    }
}

private const val shortDemoNotes = """
## 聚焦卡主视觉随状态切换
- 课前显示开始时刻，上课中切换为结束时刻与「下课」
- 地点 · 老师提升到 14sp，大字号不再裁字

## 状态演练台
- debug 包专属入口，随时触发条件动画
""".trimIndent()

private const val longDemoNotes = """
## 9.9.9 演练用超长更新说明
- 这是一条刻意写得很长的更新说明，用来检验弹窗里 220dp 限高区域的滚动、上下边缘渐隐以及 2.0 字号下 Markdown 标题与列表项是否会被裁掉
- 聚焦卡主视觉在课前与课中之间切换时，会走 180ms 的淡切；系统「移除动画」开启时瞬时到位
- 地点与老师一行从 12sp 提升到 14sp，同时保持下方列表行 12sp，维持焦点与列表的层级差
- 状态行在 2.0 字号下从单行 Row 改为 FlowRow，倒计时自动折到第二行，与状态字左缘对齐
- 页头日期从 36sp 收敛到 22sp，主视觉让给议程卡的开始时间
- 这是一条刻意写得很长的更新说明，用来检验弹窗里 220dp 限高区域的滚动与边缘渐隐
- 更新下载状态机在进程级单例里维护，关闭弹窗后下载继续，冷启动还能接回已下好的包
- 三个更新源并行赛跑，谁先成功用谁；GitHub API 403 时 Atom 或 Gitee 镜像兜底
- 这是一条刻意写得很长的更新说明，用来检验弹窗里 220dp 限高区域的滚动与边缘渐隐
""".trimIndent()
