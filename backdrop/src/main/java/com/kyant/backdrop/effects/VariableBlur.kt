package com.kyant.backdrop.effects

import androidx.annotation.FloatRange
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.backdrop.internal.RuntimeShaderEffect
import org.intellij.lang.annotations.Language

/**
 * 可变半径的竖向渐变模糊（iOS 26 scroll edge effect / CAFilter variableBlur 的同款思路）：
 * 同一张图只糊一次，糊的程度随 y 连续变化 —— 不是把「糊图」按透明度盖回清晰图。
 *
 * 上段（[solidHeight] 以上）保持 [maxRadius]；从 [solidHeight] 到 [endHeight]（均为带内局部 px）
 * 按 smoothstep 把局部半径收到 0；到 0 时直接返回原像素，与下方清晰内容无缝相接。
 *
 * 采样算法对齐成熟实现（Haze 的 progressive blur shader）：
 * - 两遍可分离高斯（先竖后横）：`RenderEffect.createChainEffect` 串联两个 AGSL RuntimeShader；
 * - 高斯 σ = radius / 2，核截断在 ±radius，加权重归一；
 * - 每轮隔 2px 取一对相邻权重，用一次双线性采样合并（offset = i + wH / w），
 *   避免「每 0.5σ 一个 tap」的粗采样把细字采样成网格纹理；
 * - 权重按 a = exp(-1/(2σ²)) 递推（g *= q; q *= a²），循环里不做 exp。
 *
 * 逐像素变半径必须 API 33+（RuntimeShader）；低版本由调用方退回「均匀 blur + 蒙版」。
 * 边界外采样走镜像反射（见 shader 内 mirror），不 clamp 重复顶行。
 */
fun BackdropEffectScope.variableBlur(
    @FloatRange(from = 0.0) maxRadius: Float,
    @FloatRange(from = 0.0) solidHeight: Float,
    @FloatRange(from = 0.0) endHeight: Float,
) {
    if (!isRuntimeShaderSupported()) return
    if (maxRadius <= 0f || endHeight <= 0f) return

    // 不再申请扩展层 padding（原本 +ceil(radius)+2 的透明边）：扩展区的透明像素会把
    // 顶沿 pad 高的一条带染成空/错位，进入那条带的文字看不到模糊（2026-12-27 用户反馈）。
    // 本效果在图层内取样，出界像素由 shader 的 mirror 反射补齐；带顶在屏幕最上沿、
    // 带底处半径已收到 0，不需要向外借像素。
    val layerWidth = size.width
    val layerHeight = size.height
    if (layerWidth <= 0f || layerHeight <= 0f) return

    val solid = solidHeight.coerceIn(0f, endHeight)
    val end = endHeight.coerceAtLeast(solid + 0.001f)

    fun buildPass(key: String, vertical: Boolean): RenderEffect {
        val shader = obtainRuntimeShader(key, blurShader(vertical))
        shader.setFloatUniform("size", layerWidth, layerHeight)
        shader.setFloatUniform("maxRadius", maxRadius)
        shader.setFloatUniform("solidY", solid)
        shader.setFloatUniform("endY", end)
        return RuntimeShaderEffect(shader, "content")
    }

    // 先竖后横：chain(outer, inner) 里 inner 先作用，outer 采 inner 的输出。
    val vertical = buildPass("VariableBlurV", vertical = true)
    val horizontal = buildPass("VariableBlurH", vertical = false)
    val chained = android.graphics.RenderEffect.createChainEffect(
        horizontal.asAndroidRenderEffect(),
        vertical.asAndroidRenderEffect(),
    )
    renderEffect = chained.asComposeRenderEffect()
}

/**
 * 循环上界（px）：只需盖住 9dp 在常见最高密度（4x 屏 ≈ 36px）下的半径；
 * 实际每轮都会 `break` 在局部半径处，运行时不会跑满。
 */
private const val MAX_RADIUS_PX = 64.0f

@Language("AGSL")
private fun blurShader(vertical: Boolean): String {
    val axis = if (vertical) "float2(0.0, 1.0)" else "float2(1.0, 0.0)"

    return """
        uniform shader content;
        uniform float2 size;
        uniform float maxRadius;
        uniform float solidY;
        uniform float endY;

        const half MAX_R = $MAX_RADIUS_PX;

        float radiusAt(float y) {
            float t = clamp((y - solidY) / max(endY - solidY, 0.0001), 0.0, 1.0);
            float s = t * t * (3.0 - 2.0 * t);
            return maxRadius * (1.0 - s);
        }

        // 出界采样用镜像反射，不用 clamp：
        // clamp 会把第 0 行的像素重复喂给顶上那半圈采样点（行 0 权重高达一半），
        // 于是屏幕最顶部那一条缝里会透出第 0 行原样的清晰文字 —— 越靠近顶沿越清楚，
        // 而且跟半径 / 淡出无关（2026-12-27 用户反馈的「顶部细缝恢复清楚」）。
        // 镜像把边界外当成内容自身的延续，顶沿附近只会平滑糊开，不再复制单行。
        float2 mirror(float2 p) {
            float2 hi = size - 1.0;
            p.x = p.x < 0.0 ? -p.x : (p.x > hi.x ? hi.x * 2.0 - p.x : p.x);
            p.y = p.y < 0.0 ? -p.y : (p.y > hi.y ? hi.y * 2.0 - p.y : p.y);
            return clamp(p, float2(0.0), hi);
        }

        half4 main(float2 coord) {
            float radius = radiusAt(coord.y);
            half r = floor(radius + 0.5);
            if (r < 1.0) {
                return content.eval(mirror(coord));
            }

            float sigma = max(radius / 2.0, 1.0);
            float a = exp(-0.5 / (sigma * sigma));
            float a2 = a * a;
            float g = a;
            float q = a2 * a;
            float2 d = $axis;

            half4 sum = content.eval(mirror(coord));
            float weightSum = 1.0;

            for (half i = 1.0; i < MAX_R; i += 2.0) {
                if (i < r) {
                    float wL = g;
                    g *= q;
                    q *= a2;
                    float wH = g;
                    g *= q;
                    q *= a2;
                    float w = wL + wH;
                    float off = float(i) + wH / w;
                    sum += (content.eval(mirror(coord + d * off)) +
                        content.eval(mirror(coord - d * off))) * w;
                    weightSum += w * 2.0;
                } else {
                    break;
                }
            }

            // r 为奇数时，最大的一对里剩下 ±r 这一个没配对。
            if (r < MAX_R && mod(r, 2.0) == 1.0) {
                float w = g;
                sum += (content.eval(mirror(coord + d * float(r))) +
                    content.eval(mirror(coord - d * float(r)))) * w;
                weightSum += w * 2.0;
            }

            return sum / weightSum;
        }
    """.trimIndent()
}
