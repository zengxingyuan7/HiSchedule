package com.gdou.schedule.update

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gdou.schedule.ui.components.PillButton
import com.gdou.schedule.ui.settings.displayVersion
import com.gdou.schedule.ui.theme.AppSurface
import com.gdou.schedule.ui.theme.TextPrimary
import com.gdou.schedule.ui.theme.TextSecondary

/** 打开外部链接（Release 页 / APK 下载）：交给系统浏览器或下载管理器。 */
fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

/**
 * 「发现新版本」卡片：版本号 + 更新说明（可滚动）+ 稍后 / 下载。
 * 下载按钮优先直跳 APK 资产（系统下载管理器接管），没有 APK 资产就退回 Release 网页。
 */
@Composable
fun UpdateAvailableDialog(release: Updater.ReleaseInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White, RoundedCornerShape(24.dp))
                .padding(24.dp),
        ) {
            Text(
                text = "发现新版本",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "v${displayVersion(release.versionName)}",
                fontSize = 14.sp,
                color = TextSecondary,
            )

            if (release.notes.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                // 说明是 Markdown 列表原样展示：等宽留白会难看，用普通体 + 可滚动。
                Text(
                    text = release.notes,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PillButton(
                    text = "稍后再说",
                    container = AppSurface,
                    content = TextPrimary,
                    border = null,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                PillButton(
                    text = "下载更新",
                    container = com.gdou.schedule.ui.theme.InteractionInk,
                    content = Color.White,
                    border = null,
                    onClick = {
                        onDismiss()
                        openUrl(context, release.downloadUrl ?: release.releasePageUrl)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
