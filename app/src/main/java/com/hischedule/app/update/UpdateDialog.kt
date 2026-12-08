package com.hischedule.app.update

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.components.GlassDialog
import com.hischedule.app.ui.components.ReleaseNotes
import com.hischedule.app.ui.settings.displayVersion
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.TextSecondary

/** 打开外部链接（GitHub 项目地址 / Release 网页）：交给系统浏览器。 */
fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

/**
 * 「发现新版本」卡片：版本号 + 更新说明（可滚动）+ 稍后 / 下载。
 *
 * 下载由 [UpdateDownloadManager] 接管（进程级，不随卡片销毁）：点「下载更新」原地
 * 显示进度，此时关掉卡片下载继续，完成有 Toast 提示，回关于页即可安装；
 * 卡片内下载完成直接变「立即安装」。没有 APK 资产时退回 Release 网页。
 */
@Composable
fun UpdateAvailableDialog(release: Updater.ReleaseInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val downloadState by UpdateDownloadManager.state.collectAsState()

    val downloading = downloadState is UpdateDownloadManager.State.Downloading
    val downloaded = downloadState is UpdateDownloadManager.State.Done
    val failed = downloadState is UpdateDownloadManager.State.Failed
    val progress = (downloadState as? UpdateDownloadManager.State.Downloading)?.progress ?: 0

    GlassDialog(
        title = "发现新版本",
        onDismiss = onDismiss,
        // 次按钮在下载中变成「取消下载」：同一个位置，说的是「不装了」；
        // 不在下载时只是关掉卡片，下载管理器是进程级的，关卡片不影响它。
        secondaryLabel = if (downloading) "取消下载" else "稍后再说",
        onSecondary = {
            if (downloading) UpdateDownloadManager.cancel() else onDismiss()
        },
        primaryLabel = when {
            downloaded -> "立即安装"
            downloading -> "下载中…"
            failed -> "重试"
            else -> "下载更新"
        },
        onPrimary = {
            when {
                downloaded -> UpdateDownloadManager.install(context)
                downloading -> Unit
                else -> UpdateDownloadManager.start(context, release)
            }
        },
    ) {
        Text(
            text = "v${displayVersion(release.versionName)}",
            fontSize = 14.sp,
            color = TextSecondary,
        )

        if (release.notes.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            // 说明是 Markdown（`## 标题` / `- 条目` / `**加粗**`），和更新日志页走同一份渲染，
            // 否则这里会把 # 和 * 原样打出来。
            ReleaseNotes(
                notes = release.notes,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
            )
        }

        if (downloading) {
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "下载中 $progress%（关掉卡片也会继续下载）",
                fontSize = 12.sp,
                color = TextSecondary,
            )
        } else if (failed) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = (downloadState as UpdateDownloadManager.State.Failed).message,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = DangerInk,
            )
        }
    }
}
