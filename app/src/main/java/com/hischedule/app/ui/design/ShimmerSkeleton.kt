package com.hischedule.app.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.hischedule.app.ui.theme.SurfaceContainer
import com.hischedule.app.ui.theme.SurfaceHigh

private const val SHIMMER_DURATION_MS = 1400
private const val SHIMMER_BAND_HALF = 0.28f

/**
 * 扫光骨架屏的共享光带位置，范围从 -1 扫到 1.4（0..1 是组件宽度）。
 * 同一块骨架里的所有条传同一个 [progress]，光带同步扫过，像一张卡片被一束光掠过；
 * 比每条各起一个无限动画更省，也避免各条亮暗错开。
 *
 * 系统「移除动画」（[MotionScale.isOff]）时固定在 -1：只留静态灰条，不播扫光
 * （HIG Reduce Motion 要求减少重复动画）。
 */
@Composable
fun rememberShimmerProgress(durationMs: Int = SHIMMER_DURATION_MS): Float {
    val sweep = remember { Animatable(-1f) }
    LaunchedEffect(sweep, durationMs) {
        if (MotionScale.isOff) {
            sweep.snapTo(-1f)
            return@LaunchedEffect
        }
        // 起止点都让光带完全落在组件外，Restart 跳回时看不见接缝。
        sweep.animateTo(
            targetValue = 1.4f,
            animationSpec = infiniteRepeatable(
                animation = tween(MotionScale.of(durationMs), easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
        )
    }
    return sweep.value
}

/**
 * 一条带扫光的骨架占位条。
 *
 * 底色走 [SurfaceContainer]（浅 #E5E5EA / 深 #2C2C2E，在白卡与深灰卡上都看得见），
 * 光带走 [SurfaceHigh]（浅 #D1D1D6 / 深 #3A3A3C）——都是主题语义色，深浅模式自动跟随，
 * 不另造灰阶。形状默认 HIG Fixed 小圆角，不含文字，尺寸由调用方的 `Modifier` 给。
 */
@Composable
fun ShimmerBar(
    progress: Float,
    modifier: Modifier = Modifier,
    shape: Shape = AppRadius.fixed(AppRadius.Tag),
    baseColor: Color = SurfaceContainer,
    highlightColor: Color = SurfaceHigh,
) {
    Box(
        modifier
            .clip(shape)
            .background(baseColor)
            .drawBehind {
                if (progress < -SHIMMER_BAND_HALF || progress > 1f + SHIMMER_BAND_HALF) {
                    return@drawBehind
                }
                val w = size.width
                val center = progress * w
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, highlightColor, Color.Transparent),
                        start = Offset(center - SHIMMER_BAND_HALF * w, 0f),
                        end = Offset(center + SHIMMER_BAND_HALF * w, 0f),
                    ),
                )
            },
    )
}

/**
 * 由真实文字排版驱动的骨架文本：先用同字号/字重/行高排一份透明文字，
 * 再按 [TextLayoutResult] 每一行的真实左右边界与行高画扫光条。
 *
 * 这样占位条的位置、宽度、换行和行距与正式文字用同一套排版引擎算出，
 * 2.0 倍字号下也不会出现「灰条太窄 / 太高 / 对不上文字」的错位；
 * 只把墨迹高度压到行高的 72% 居中，保留文字行间的呼吸感。
 */
@Composable
fun ShimmerText(
    sweep: Float,
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    softWrap: Boolean = true,
    baseColor: Color = SurfaceContainer,
    highlightColor: Color = SurfaceHigh,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val cornerPx = with(LocalDensity.current) { AppRadius.Tag.toPx() }
    Box(modifier) {
        BasicText(
            text = text,
            style = style.copy(color = Color.Transparent),
            maxLines = maxLines,
            softWrap = softWrap,
            onTextLayout = { layout = it },
        )
        val result = layout
        if (result != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val w = size.width
                        val center = sweep * w
                        val bandOn = sweep >= -SHIMMER_BAND_HALF && sweep <= 1f + SHIMMER_BAND_HALF
                        for (i in 0 until result.lineCount) {
                            val left = result.getLineLeft(i)
                            val right = result.getLineRight(i)
                            val lineW = right - left
                            if (lineW <= 0f) continue
                            val top = result.getLineTop(i)
                            val bottom = result.getLineBottom(i)
                            val lineH = bottom - top
                            val barH = lineH * 0.72f
                            val topLeft = Offset(left, top + (lineH - barH) / 2f)
                            val barSize = Size(lineW, barH)
                            val radius = CornerRadius(cornerPx.coerceAtMost(barH / 2f))
                            drawRoundRect(baseColor, topLeft, barSize, radius)
                            if (bandOn) {
                                drawRoundRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(Color.Transparent, highlightColor, Color.Transparent),
                                        start = Offset(center - SHIMMER_BAND_HALF * w, 0f),
                                        end = Offset(center + SHIMMER_BAND_HALF * w, 0f),
                                    ),
                                    topLeft = topLeft,
                                    size = barSize,
                                    cornerRadius = radius,
                                )
                            }
                        }
                    },
            )
        }
    }
}
