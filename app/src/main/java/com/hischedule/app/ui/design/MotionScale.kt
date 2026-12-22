package com.hischedule.app.ui.design

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import kotlin.math.roundToInt

/**
 * 系统「动画时长缩放」的全局系数（开发者选项 / 无障碍「移除动画」，对应 HIG Reduce Motion）。
 *
 * Compose 的 `tween` / `spring` 不读这个系统设置，关掉动画后各页仍会播完整的转场、展开、
 * 欢迎页入场——与用户的系统级意愿相悖。这里把它读成全局系数，在长动画的时长处乘上去：
 * - `scale = 1`（默认）：时长原样，视觉零变化；
 * - `scale = 0`（移除动画）：时长为 0，`tween` 等价于瞬时到位；
 * - `0 < scale < 1`：按比例缩短。
 *
 * 约定（2026-12-21，HIG_GAP_TASKS §3）：
 * 1. **只在长动画 / 转场 / 展开处乘**（二级页、欢迎页、面板、菜单、dock）；
 *    按压微反馈（110ms 那档）本就短，不值得逐个改，也不该在关动画时留残影——
 *    不过为口径统一，`AppMotion` 各档一并走 [of]，scale=1 时完全相同。
 * 2. **实时读取系统值**（2026-12-21 修正）：早期版本在进程启动时只读一次，导致系统缩放
 *    改回 1 后已启动的进程仍按 0 运行、看起来「动画全被删了」。现在每次取用都读
 *    Settings，改系统开关即时生效，无需杀进程重启。Settings.Global 走系统内存缓存，
 *    这里的调用都在动画 spec 构造 / 组合期，开销可忽略。
 * 3. **不做 App 内开关**——跟随系统，与深色模式同一理由。
 * 4. 弹簧没有 duration，`scale = 0` 时用 [isOff] 分支改 `snap()`，不要播弹性。
 */
object MotionScale {
    private var appContext: Context? = null

    /** 在 AppRoot 组合期缓存 applicationContext；重复调用无副作用。 */
    fun read(context: Context) {
        appContext = context.applicationContext
    }

    /** 当前系统动画缩放；无 Context（JVM 单测）时按默认 1 处理。 */
    private val factor: Float
        get() {
            val ctx = appContext ?: return 1f
            return runCatching {
                Settings.Global.getFloat(
                    ctx.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                )
            }.getOrDefault(1f).coerceIn(0f, 10f)
        }

    /** 系统动画缩放是否已关闭（0）。弹簧在此时直接跳终态。 */
    val isOff: Boolean get() = factor == 0f

    /** 把设计时长通过系统缩放折算成实际毫秒；scale=0 时为 0，非负数。 */
    fun of(ms: Int): Int = (ms * factor).roundToInt().coerceAtLeast(0)

    /**
     * 弹簧在移除动画时直接跳终态（HIG Reduce Motion：弹簧收紧、不做位移动画）。
     * 弹簧本身没有 duration，不能靠 [of] 缩；用本函数把 spec 换成 `snap()`。
     *
     * [visibilityThreshold] 只透传给弹簧（如 `IntSize.VisibilityThreshold`）：
     * `snap()` 没有这个参数（只有 delay），瞬时到位时阈值本来就不参与计算。
     */
    fun <T> springOrSnap(
        dampingRatio: Float,
        stiffness: Float,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> =
        if (isOff) {
            snap()
        } else {
            spring(
                dampingRatio = dampingRatio,
                stiffness = stiffness,
                visibilityThreshold = visibilityThreshold,
            )
        }
}
