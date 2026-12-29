package com.hischedule.app.update

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.ReleaseNotes
import com.hischedule.app.ui.components.scrollEdgeFade
import com.hischedule.app.ui.settings.displayVersion
import com.hischedule.app.ui.theme.AppSurface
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
 * 与删除确认、撞课提醒等提示共用 [AppConfirmDialog]：玻璃卡片承正文，底部两枚
 * 文字按钮（避免玻璃叠玻璃）。下载由 [UpdateDownloadManager] 接管（进程级，不随卡片销毁）：
 * 点「下载更新」原地显示进度，此时关掉卡片（点遮罩 / 返回 / 主按钮「后台下载」）下载继续；
 * 点「取消下载」丢弃本次下载。下载完成关于页即可安装，卡片内完成直接变「立即安装」。
 * 没有 APK 资产时退回 Release 网页。
 */
@Composable
fun UpdateAvailableDialog(
    release: Updater.ReleaseInfo,
    onDismiss: () -> Unit,
    /**
     * 仅供 debug 状态演练台注入假下载状态，正式界面永远传 null（读真实进程级状态）。
     * 放在参数里而不是给下载器开后门：真下载状态机一行不改，演练也不碰网络与安装。
     */
    stateOverride: UpdateDownloadManager.State? = null,
    /**
     * 仅供 debug 状态演练台拦截按钮动作（传 "下载更新" / "重试" / "立即安装" / "取消下载"），
     * 避免演练点到真实下载器；正式界面传 null，行为完全不变。
     */
    onAction: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val actualState by UpdateDownloadManager.state.collectAsState()
    val downloadState = stateOverride ?: actualState

    val downloading = downloadState is UpdateDownloadManager.State.Downloading
    // 恢复回来的包可能是更早那一次下好的（下完没装就重启了）：卡片上写着 v1.1.0-beta8，
    // 点「立即安装」装下去却是 beta7。只有版本对得上才给装，对不上就退回「下载更新」
    // ——start() 会先清空缓存目录，把旧包换成这张卡对应的版本。
    val done = downloadState as? UpdateDownloadManager.State.Done
    val downloaded = done != null && done.versionName == release.versionName
    val failed = downloadState is UpdateDownloadManager.State.Failed

    AppConfirmDialog(
        title = "发现新版本",
        subtitle = "v${displayVersion(release.versionName)}",
        onDismiss = onDismiss,
        // 下载中不禁用次按钮：它是「取消下载」，比关卡片更有用；文案换掉即可，
        // 按钮位置和数量保持不变，操作区不会在下载过程中跳一下。
        secondaryLabel = if (downloading) "取消下载" else "稍后再说",
        onSecondary = {
            if (downloading) {
                if (onAction != null) onAction("取消下载") else UpdateDownloadManager.cancel()
            } else {
                onDismiss()
            }
        },
        // 下载中主按钮不再是一颗点不动的「下载中…」：它改成「后台下载」，点了隐藏卡片、
        // 下载继续，关于页行上照常显示进度条，随时能再点开这张卡看进度 / 取消。
        // （点遮罩 / 返回键隐藏卡片也是同一结果，只是这颗按钮把「可以收起」说清楚了。）
        primaryLabel = when {
            downloaded -> "立即安装"
            downloading -> "后台下载"
            failed -> "重试"
            else -> "下载更新"
        },
        onPrimary = {
            val action = when {
                downloaded -> "立即安装"
                downloading -> "后台下载"
                failed -> "重试"
                else -> "下载更新"
            }
            if (onAction != null) {
                onAction(action)
            } else {
                when (action) {
                    "立即安装" -> UpdateDownloadManager.install(context)
                    "后台下载" -> onDismiss()
                    else -> UpdateDownloadManager.start(context, release, UpdatePrompt.downloadSource)
                }
            }
        },
    ) {
        if (release.notes.isNotEmpty()) {
            // 说明是 Markdown（`## 标题` / `- 条目` / `**加粗**`），和更新日志页走同一份渲染，
            // 否则这里会把 # 和 * 原样打出来。实底卡片上正文用常规语义色即可，
            // 不用再靠自己的颜色去压背后的内容。
            //
            // 限高 220dp 之后要能翻，翻的时候上下沿会整行被视口硬切（「边界切割感」），
            // 所以挂一层边缘渐隐；scrollEdgeFade 必须在外层、verticalScroll 在内层。
            val notesScroll = rememberScrollState()
            ReleaseNotes(
                notes = release.notes,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .scrollEdgeFade(notesScroll)
                    .verticalScroll(notesScroll),
            )
        }

        // 这段内容在弹窗的独立组合里，上面捕获的 downloading / failed 可能是上一帧的旧值：
        // 失败时点「重试」的那一瞬间，start() 已把状态同步换成 Downloading，若还按旧
        // failed 去强转 (downloadState as Failed) 就会 ClassCastException 闪退。
        // 所以正文只认这一处实时读到的 downloadState，进度和失败文案都从它出。
        when (val state = downloadState) {
            is UpdateDownloadManager.State.Downloading -> {
                // 和关于页那条细进度条一样要补间：M3 的 determinate 进度条直接按值绘制，
                // 而百分比只在整数变化时上报，不补间就是每 1% 硬跳一格。
                val animated by animateFloatAsState(
                    targetValue = state.progress / 100f,
                    animationSpec = tween(durationMillis = 260),
                    label = "updateProgress",
                )
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { animated },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = AppSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "下载中 ${state.progress}%（关掉卡片也会继续下载）",
                    fontSize = 12.sp,
                    color = TextSecondary,
                )
            }
            is UpdateDownloadManager.State.Failed -> {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = state.message,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = DangerInk,
                )
            }
            else -> Unit
        }
    }
}
