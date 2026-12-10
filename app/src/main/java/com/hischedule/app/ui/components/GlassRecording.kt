package com.hischedule.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf

/**
 * 「这一页不要把我录进 backdrop」的开关，由 AppRoot 提供。
 *
 * 背景：底部 dock 的玻璃要真的折射页面内容，所以整屏内容每帧都会被重录进一个
 * `GraphicsLayer`（见 AppRoot 的 `layerBackdrop(glassBackdrop)`）。这对纯 Compose 的
 * 页面没影响，但导课页里放的是 **WebView** —— 一个自己带 RenderNode、由 RenderThread
 * 异步合成内容的真实 View。把它再录进另一层 RenderNode，在部分机型 / WebView 版本上
 * 会合成出撕裂与闪烁（用户反馈「别人的手机进入网页会不停闪屏」，我们自己的机器上正常）。
 *
 * 导课页本身不需要这份录制：那页只有顶栏的圆钮和「导入」胶囊，两者都用 `emptyBackdrop`
 * （空采样、只留高光阴影），dock 在二级页里本来就是收起状态；唯一的玻璃面板
 * （选择学期）也走空采样画（见 GlassSheetCard 的注释），不做折射。
 * 所以它只要在进入时把开关打开、离开时关掉，就能把 WebView 从录制范围里摘出去。
 */
val LocalGlassRecordingSuppressed = compositionLocalOf<MutableState<Boolean>?> { null }

/**
 * 在当前页禁用 backdrop 录制（离开时自动恢复）。
 *
 * 只在「页面里有 WebView / SurfaceView 这类自带图层的真实 View」时用：
 * 它们被重录进 `GraphicsLayer` 会在部分机型上闪屏。
 */
@Composable
fun SuppressGlassRecording() {
    val flag = LocalGlassRecordingSuppressed.current ?: return
    DisposableEffect(flag) {
        flag.value = true
        onDispose { flag.value = false }
    }
}

/**
 * 临时覆盖上面的抑制开关：网页导课页平时不能录 WebView（会撕裂闪屏），
 * 但「选择学期」面板走外层宿主时要用真 backdrop 才有和原生导课页一样的玻璃材质。
 * 只在面板打开期间置位，由 [com.hischedule.app.scraper.HostedTermSyncSheet] 管理。
 */
object GlassRecordingOverride {
    var active by mutableStateOf(false)
}
