package com.hischedule.app.ui.design

import android.content.Context
import android.provider.Settings
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * 全 App 唯一触感入口（按 Apple HIG《Playing haptics》收口）。
 *
 * HIG 把触感分成三类：Selection（在一系列离散值中移动）、Impact（视图卡入到位）、
 * Notification（任务结果）。Compose 目前只提供两档，映射为：
 * - [selection] / [impact] → [HapticFeedbackType.TextHandleMove]（轻）
 * - [longPress] → [HapticFeedbackType.LongPress]（重，仅用于长按手势起点）
 *
 * **克制原则**：不给普通按钮点击、菜单弹出、滚动、翻页、程序化状态变化加触感。
 * 每个入口都必须由「用户手势导致的离散值变化 / 物理吸附」触发，并按值去重。
 *
 * **可选**：HIG 要求触感可关闭。这里把应用内总开关 [setAppEnabled] 与系统「触感反馈」
 * 开关取交集，任一关闭即全部静默；与 [MotionScale]（Reduce Motion）相互独立，
 * 两者是两项不同的用户偏好。
 */
object AppHaptics {

    private var appContext: Context? = null

    /** 应用内总开关，由 AppRoot 随设置流同步；默认 true，与 UserSettings.hapticsEnabled 一致。 */
    @Volatile
    private var appEnabled = true

    /** 在 AppRoot 组合期缓存 applicationContext；重复调用无副作用。 */
    fun read(context: Context) {
        appContext = context.applicationContext
    }

    /** 由 AppRoot 随设置流同步应用内偏好，触发时只读这个 volatile 字段，不阻塞主线程。 */
    fun setAppEnabled(enabled: Boolean) {
        appEnabled = enabled
    }

    /**
     * 系统「触感反馈」开关；设置页用它提示「系统触感已关闭」，避免用户以为 App 坏了。
     * 无 Context（JVM 单测）时按开启处理。
     */
    @Suppress("DEPRECATION") // 新 API 无等价 Settings 键；系统仍维持该设置项供用户开关
    fun systemEnabled(): Boolean {
        val ctx = appContext ?: return true
        return runCatching {
            Settings.System.getInt(
                ctx.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1,
            ) == 1
        }.getOrDefault(true)
    }

    /** 应用内偏好 AND 系统开关；任一关闭即静默（HIG：Make haptics optional）。 */
    private val enabled: Boolean
        get() = appEnabled && systemEnabled()

    /** Selection：离散值正在变化（滚轮、学年/学期轨、校区轨、周次格、水滴拖动）。 */
    fun selection(haptic: HapticFeedback) {
        if (!enabled) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    /** Impact：视图卡入到位 / 标准控件行为（开关翻转、面板松手关闭）。 */
    fun impact(haptic: HapticFeedback) = selection(haptic)

    /** 长按手势起点（课格长按开始拖选），不用于按钮点击。 */
    fun longPress(haptic: HapticFeedback) {
        if (!enabled) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}
