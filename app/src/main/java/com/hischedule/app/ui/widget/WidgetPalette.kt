package com.hischedule.app.ui.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColorProvider
import androidx.compose.ui.graphics.toArgb
import com.hischedule.app.ui.theme.AppColors
import com.hischedule.app.ui.theme.DarkAppColors
import com.hischedule.app.ui.theme.LightAppColors

/**
 * 挂件用的一套颜色：**从 App 的语义色现取**，不在挂件里写色号。
 *
 * 为什么不是直接用 `ui/theme` 的 Composable getter：挂件跑在桌面进程里，没有 App 的
 * 组合环境（拿不到 `LocalAppColors`），只能在提供内容时把 ARGB 取出来交给 [ColorProvider]。
 * 取的是同一份 token，App 改配色时挂件自动跟着变。
 *
 * 每一项都带 day / night：挂件跟随**桌面**的深浅色，而不是 App 内开关——桌面是系统管的，
 * 用户把桌面切深色而挂件还是白的会很怪。
 */
internal class WidgetPalette private constructor(
    val surface: GlanceColorProvider,
    val textPrimary: GlanceColorProvider,
    val textSecondary: GlanceColorProvider,
    val divider: GlanceColorProvider,
    /** 课块底：按课程取色用的 `tone.body` 系列（极浅）。 */
    val blockFills: List<GlanceColorProvider>,
    /** 课块左边条：同色系的 `tone.ink`。 */
    val blockBars: List<GlanceColorProvider>,
) {
    companion object {
        fun of(): WidgetPalette {
            val light = LightAppColors
            val dark = DarkAppColors
            return WidgetPalette(
                surface = pair(light, dark) { it.surface },
                textPrimary = pair(light, dark) { it.textPrimary },
                textSecondary = pair(light, dark) { it.textSecondary },
                divider = pair(light, dark) { it.divider },
                // 和课表格子同一套：body 铺底、ink 写字，看起来才是「同一门课」。
                blockFills = light.courseTones.indices.map { i ->
                    pair(light, dark) { it.courseTones[i].body }
                },
                blockBars = light.courseTones.indices.map { i ->
                    pair(light, dark) { it.courseTones[i].ink }
                },
            )
        }

        private fun pair(light: AppColors, dark: AppColors, pick: (AppColors) -> Color): GlanceColorProvider =
            ColorProvider(day = pick(light), night = pick(dark))
    }
}

/** 取 ARGB 备用（调试 / 未来的纯 RemoteViews 路径）：目前只在需要打印时用。 */
internal fun Color.argbHex(): String = "#%08X".format(toArgb())
