package com.hischedule.app

import androidx.compose.ui.graphics.Color
import com.hischedule.app.ui.theme.DarkAppColors
import com.hischedule.app.ui.theme.DarkHighContrastAppColors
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

    // ---------------------------------------------------------------------------------------
    // 深色合同（2026-12-23 暗色重做，见 docs/DARK_MODE_COLOR_PLAN.md §8）。
    // 深色下强调 / 语义色换成 2025-06 参考档，课程 12 色换新表；这里直接读真值，改错立刻拦住。
    // ---------------------------------------------------------------------------------------

    private val dark = DarkAppColors

    /** 半透明前景合成到不透明底上的实际颜色（与界面渲染口径一致）。 */
    private fun composite(fg: Color, bg: Color): Color {
        val a = fg.alpha
        return Color(
            red = fg.red * a + bg.red * (1 - a),
            green = fg.green * a + bg.green * (1 - a),
            blue = fg.blue * a + bg.blue * (1 - a),
            alpha = 1f,
        )
    }

    @Test
    fun darkSecondaryTextMeetsContrastOnAllSurfaces() {
        for ((name, bg) in listOf(
            "surface" to dark.surface,
            "background" to dark.background,
            "surfaceLow" to dark.surfaceLow,
        )) {
            assertContrast("dark textSecondary on $name", dark.textSecondary, bg)
        }
        // 三级文字只给大号 / 非正文，按 3:1 校核。
        assertContrast("dark textTertiary on surface", dark.textTertiary, dark.surface, min = 3.0)
    }

    @Test
    fun darkAccentMeetsContrastAsTextAndFill() {
        assertContrast("dark accent on background", dark.accent, dark.background)
        assertContrast("dark accent on surface", dark.accent, dark.surface)
        assertContrast("dark accent on accentPale", dark.accent, dark.accentPale)
        // 白字只压在 accentFill / accentFillPressed 上，不直接压 accent。
        assertContrast("dark onAccent on accentFill", dark.onAccent, dark.accentFill)
        assertContrast("dark onAccent on accentFillPressed", dark.onAccent, dark.accentFillPressed)
    }

    @Test
    fun darkSemanticTextMeetsContrast() {
        assertContrast("dark warningInk on warningBg", dark.warningInk, dark.warningBg)
        assertContrast("dark warningInk on surface", dark.warningInk, dark.surface)
        assertContrast("dark dangerInk on surface", dark.dangerInk, dark.surface)
        assertContrast("dark dangerInk on background", dark.dangerInk, dark.background)
        assertContrast("dark onlineInk on surface", dark.onlineInk, dark.surface)
        assertContrast("dark onErrorContainer on errorContainer", dark.onErrorContainer, dark.errorContainer)
    }

    @Test
    fun darkDockIdleLabelMeetsContrastOnGlassDock() {
        assertContrast("dark dockIdleIcon on glassDock", dark.dockIdleIcon, dark.glassDock)
        assertContrast("dark dockInk on glassDock", dark.dockInk, dark.glassDock)
    }

    @Test
    fun darkWheelSideRowMeetsContrastOnSheetPanel() {
        // 滚轮侧行是 bodyLarge（16sp 常规），按小字 4.5:1 算。
        // 面板 = glassSheet(#1C1C1E @ 0.78) 压纯黑底；侧行 = textSecondary @ 0.85 压面板。
        val panel = composite(dark.glassSheet, dark.background)
        val side = composite(dark.textSecondary.copy(alpha = 0.85f), panel)
        assertContrast("dark wheel side row on sheet panel", side, panel)
        assertContrast("dark wheel center row on sheet panel", dark.textPrimary, panel)
        assertContrast("dark textSecondary on sheet panel", dark.textSecondary, panel)
    }

    @Test
    fun darkCourseToneInkMeetsContrastOnBodyAndHeader() {
        dark.courseTones.forEachIndexed { index, tone ->
            assertContrast("dark courseTone[$index] ink on body", tone.ink, tone.body)
            assertContrast("dark courseTone[$index] ink on header", tone.ink, tone.header)
            // 叠课角标：body 色数字压在 ink 色圆上。
            assertContrast("dark courseTone[$index] body on ink badge", tone.body, tone.ink)
        }
        val dimmed = dark.dimmedCourseTone
        assertContrast("dark dimmed ink on body", dimmed.ink, dimmed.body)
        assertContrast("dark dimmed ink on header", dimmed.ink, dimmed.header)
        assertContrast("dark dimmed body on ink badge", dimmed.body, dimmed.ink)
    }

    @Test
    fun darkHighContrastTierMeetsContrast() {
        val hc = DarkHighContrastAppColors
        assertContrast("hc textSecondary on surfaceLow", hc.textSecondary, hc.surfaceLow)
        assertContrast("hc textTertiary on surface", hc.textTertiary, hc.surface)
        assertContrast("hc dockIdleIcon on glassDock", hc.dockIdleIcon, hc.glassDock)
        assertContrast("hc onAccent on accentFill", hc.onAccent, hc.accentFill)
        // 高对比度档的玻璃面板必须更实，避免背景透出干扰文字。
        assertTrue("hc glassSheet alpha 应 ≥ 0.9", hc.glassSheet.alpha >= 0.9f)
    }
}
