package com.hischedule.app

import androidx.compose.ui.graphics.Color
import com.hischedule.app.ui.theme.LightAppColors
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow
import kotlin.math.max
import kotlin.math.min

/**
 * 浅色对比度合同（2026-12-21 C2 整改，见 docs/C2_CONTRAST_PLAN.md）。
 *
 * 文字一律按 4.5:1（涉及的字号都是 9–15sp 的小字）；直接读 [LightAppColors] 真值，
 * 以后改 Color.kt、或给文字叠 alpha，这组断言会立刻拦住。
 */
class ContrastContractTest {

    private fun linear(v: Float): Double {
        val c = v.toDouble()
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(color: Color): Double =
        0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)

    private fun contrast(fg: Color, bg: Color): Double {
        val a = luminance(fg)
        val b = luminance(bg)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    private fun assertContrast(label: String, fg: Color, bg: Color, min: Double = 4.5) {
        val ratio = contrast(fg, bg)
        assertTrue("$label 对比度 ${"%.2f".format(ratio)}:1 < $min:1", ratio >= min)
    }

    private val colors = LightAppColors

    @Test
    fun secondaryTextMeetsContrastOnAllLightSurfaces() {
        val surfaces = listOf(
            "surface" to colors.surface,
            "background" to colors.background,
            "surfaceContainer" to colors.surfaceContainer,
            "pale" to colors.pale,
        )
        for ((name, bg) in surfaces) {
            assertContrast("textSecondary on $name", colors.textSecondary, bg)
            assertContrast("muted on $name", colors.muted, bg)
        }
    }

    @Test
    fun accentMeetsContrastAsTextAndFill() {
        assertContrast("accent on surface", colors.accent, colors.surface)
        assertContrast("accent on background", colors.accent, colors.background)
        assertContrast("accent on accentPale", colors.accent, colors.accentPale)
        assertContrast("onAccent on accent", colors.onAccent, colors.accent)
        assertContrast("onAccent on accentPressed", colors.onAccent, colors.accentPressed)
    }

    @Test
    fun semanticTextMeetsContrast() {
        assertContrast("warningInk on warningBg", colors.warningInk, colors.warningBg)
        assertContrast("dangerInk on surface", colors.dangerInk, colors.surface)
        assertContrast("dangerInk on background", colors.dangerInk, colors.background)
        assertContrast("onlineInk on surface", colors.onlineInk, colors.surface)
    }

    @Test
    fun lightCourseToneInkMeetsContrastOnBody() {
        colors.courseTones.forEachIndexed { index, tone ->
            assertContrast("courseTone[$index] ink on body", tone.ink, tone.body)
            // 叠课角标：body 色数字压在 ink 色圆上。
            assertContrast("courseTone[$index] body on ink badge", tone.body, tone.ink)
        }
        val dimmed = colors.dimmedCourseTone
        assertContrast("dimmed ink on body", dimmed.ink, dimmed.body)
        assertContrast("dimmed body on ink badge", dimmed.body, dimmed.ink)
    }
}
