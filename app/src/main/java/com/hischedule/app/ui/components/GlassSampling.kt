package com.hischedule.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.hischedule.app.ui.theme.GlassButtonFill
import com.hischedule.app.ui.theme.GlassContainer
import com.kyant.backdrop.Backdrop

/**
 * 玻璃按钮要不要**真采样背景**（而不是靠半透明白颜料硬撑）。
 *
 * 背景：顶栏圆钮 / 顶栏胶囊 / 底部 dock 原来都用 `emptyBackdrop()`，也就是"不采样"。
 * 那种玻璃的"透"其实只是白 72% 的透明度——彩色课表透过 28% 直接染上来，
 * 白 + 彩色 = 发灰（用户反馈「透过背景发灰」）。真采样之后背景会被先糊开、再去色提亮，
 * 白压上去是什么色都不脏。
 *
 * **为什么不能每处都直接采样**：圆钮如果在某个 `layerBackdrop` 的录制范围**里面**，
 * 采样那一层就是自引用（绘制时录图层、图层里又画着自己），RenderThread 会 native 崩溃、
 * 应用直接被踢回桌面。所以采样源由 [LocalGlassSamplingBackdrop] 从上往下显式给，
 * **只给「和录制层互为兄弟节点」的地方**（顶栏在滚动区外面，模糊带一直在这么采）。
 *
 * 回退：把 [ButtonsSampleBackdrop] 改成 `false`，全 App 立刻回到原来的空采样行为，
 * 不用改任何调用点。
 */
object GlassSampling {
    /**
     * 总开关。
     *
     * 关掉 = 所有玻璃按钮重新用空采样（等于本次改动之前的版本），一行回退。
     * 出现任何异常（绘制错位、掉帧、崩溃）先关这里，再排查。
     */
    const val ButtonsSampleBackdrop = true

    /** 采样时的模糊半径：把背景的色块糊成一片柔和的底，按钮上不会出现格子边。 */
    val SampleBlurDp = 8f

    /**
     * 采样时的折射（官方 demo 的 dock 就是 `lens(24dp, 24dp)`）。
     * 第一个参数是「玻璃厚度」，越大边缘弯折越明显；原来写 12 是薄玻璃时代的折中。
     */
    val SampleLensDp = 24f

    /**
     * 采样时对背景做的去色 / 提亮。
     *
     * 官方用 `vibrancy()`（饱和度 ×1.5）—— 它的 demo 背景是壁纸，低频、低饱和，增强后玻璃
     * 「活得起来」。我们的背景是硬边高饱和课表色块，增强的结果是整颗按钮变成背景色：
     * 实测 0.4 白、0.6 白都是橙的（见 2026-12-15 截图）。所以这一处**故意不照抄官方**：
     * 降饱和 + 轻微提亮，让透进来的只是背景的「亮度氛围」而不是它的色相。
     */
    const val SampleBrightness = 0.06f
    const val SampleSaturation = 0.45f

    /**
     * 采样时表面色的不透明度。
     *
     * 官方 demo 是 `GlassContainer` 自带的 0.4；在真机上试过 0.4（= 完全照抄官方），
     * 我们的背景是高饱和硬边课表格子，40dp 圆钮里 8dp 模糊只糊开一点点，
     * 0.4 白压不住色相，按钮会整颗变成背景色（课表橙色块的橙）。
     * 提到 0.6 仍在「薄玻璃」这一档，但色相被压到只留一点氛围。
     */
    const val SampleSurfaceAlpha = 0.45f
}

/**
 * 玻璃按钮的表面色：**有真采样时用官方那档薄白，没有时退回厚白**。
 *
 * 为什么不能只用一档：kyant 官方组件永远有采样，所以表面色敢给 `GlassContainer`（0.4 白）；
 * 我们的顶栏在静止时那层录制是空的（见 [GlassSampling]），此时 0.4 白压在白色页面上
 * 等于这颗按钮没有填充，只剩一圈阴影。所以必须留一个兜底档：
 *
 * - 有采样 → [GlassContainer]：0.4 的薄白，背景已经被糊开，薄才像玻璃；
 * - 无采样 → [GlassButtonFill]：0.72 的厚白，靠白本身立住按钮。
 *
 * **两个 alpha 只在这一处决定**，调用点不要自己 copy(alpha = …)。
 */
@Composable
fun glassButtonFill(sampling: Boolean): Color =
    if (sampling) GlassContainer.copy(alpha = GlassSampling.SampleSurfaceAlpha) else GlassButtonFill

/**
 * 当前可用的玻璃采样源。
 *
 * - 传 `null`（默认）：控件用 `emptyBackdrop()`，只有表面色 + 高光 + 阴影 —— 本次改动之前的行为。
 * - 传一个 [Backdrop]：控件真采样它。**只能传「不包含该控件自身」的那一层**，
 *   传错了就是自引用 native 崩溃（见 [GlassSampling] 的说明）。
 *
 * 由 `ScrollPage` / `WeekScreen` 在顶栏、底栏外面下发，因为它们的录制层（滚动区）
 * 和顶栏是兄弟节点。控件自己不去猜、不去找 —— 猜错就是崩溃。
 */
val LocalGlassSamplingBackdrop = compositionLocalOf<Backdrop?> { null }
