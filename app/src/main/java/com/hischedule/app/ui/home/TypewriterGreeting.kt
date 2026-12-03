package com.hischedule.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * 逐字打出来的问候语（文案由 [greeting] 决定，组件不加工，也不再套固定前缀）。
 *
 * 两处细节：
 * - 等宽字体 + 固定行高：中英混排时行宽逐帧变化，用等宽字体文字才不会左右抖；
 * - 光标自己画：字体里的「▌」占满一个字符宽，怎么调都显粗，而且字形渲染
 *   在不同行框下高度会变。这里画一个按字号算尺寸的小竖条，形状完全可控。
 */
@Composable
fun TypewriterGreeting(
    /** null 表示还不知道说什么（偏好还没读出来），这时只画一个等待中的光标。 */
    greeting: String?,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 30.sp,
) {
    val text = greeting.orEmpty()
    val totalChars = text.length

    // 逐字进度：每次进入首页（即每次打开 App）从 0 开始重打。
    var typed by remember { mutableIntStateOf(0) }

    LaunchedEffect(greeting) {
        if (greeting == null) {
            typed = 0
            return@LaunchedEffect
        }
        // 换话时不直接清屏：先把旧句子逐字删掉（键盘删除的观感），再重打新句子。
        // 首次进来 typed 本来就是 0，删除段直接跳过。
        while (typed > 0) {
            typed -= 1
            delay(24L)
        }
        // 只等一帧：太短会和首屏绘制抢，太长会先看到一个空标题。
        // 这段空档里光标已经在那儿了，看起来是「等待输入」而不是「没加载出来」。
        withFrameNanos { }
        if (totalChars == 0) return@LaunchedEffect

        // 打字段用帧同步的节奏器，而不是一串 delay(78)：
        // delay 的唤醒点落在两次帧间隙的任意位置，长句会攒出肉眼可见的顿挫
        // （有时一帧蹦俩字、有时卡半拍）。逐帧累积时间、到点才翻字，
        // 每一步都正好压在屏幕刷新帧上，节奏绝对均匀。
        var lastFrame = withFrameNanos { it }
        // 开打前停一拍，像想好了才动笔，也避免和首屏其它内容抢同一个节拍。
        var extraPauseNs = 220_000_000L
        var index = 0
        while (index < totalChars) {
            val now = withFrameNanos { it }
            if (now - lastFrame + extraPauseNs >= 78_000_000L) {
                index++
                typed = index
                lastFrame = now
                extraPauseNs = 0
                // 逗号后面停久一点，句读上像真的在打字。
                if (text[index - 1] == '，') delay(300L)
            }
        }
    }

    val shown = text.take(typed)

    // 光标只在「等待数据」和「正在打字」时出现，打完直接消失；
    // Box 始终占位，消失只是不画出来，文字不会被推着挪动。
    val showCursor = greeting == null || typed < totalChars

    // 光标尺寸全部由字号推出来，跟字体度量无关。
    // 宽按字身 10%：30sp 下约 3dp，比字体自带字符块细一个数量级；
    // 但也别低于 2.6dp —— 再细在高密度屏上会被抗锯齿吃掉，闪起来像消失。
    val density = LocalDensity.current
    val cursorWidth = with(density) { (fontSize * 0.10f).toDp().coerceAtLeast(2.6.dp) }
    val cursorHeight = with(density) { (fontSize * 1.0f).toDp() }
    val cursorGap = with(density) { (fontSize * 0.16f).toDp() }
    // 光标比行框矮，居中的话偏下；上移一点让它咬住字身中线。
    val cursorLift = with(density) { (fontSize * 0.03f).toDp() }
    val cursorShape = RoundedCornerShape(0.7.dp)

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Text(
            text = shown,
            fontSize = fontSize,
            // 行高固定：否则中英混排时每一帧行框都不一样，文字会上下跳。
            lineHeight = fontSize * 1.25f,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        // 光标始终占位，只在显隐之间切换：宽度不变，文字不会被推着左右挪。
        Box(
            modifier = Modifier
                .padding(start = cursorGap)
                .width(cursorWidth)
                .height(cursorHeight)
                .offset(y = cursorLift)
                .alpha(if (showCursor) 1f else 0f)
                .background(MaterialTheme.colorScheme.onSurface, cursorShape),
        )
    }
}
