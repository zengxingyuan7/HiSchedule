package com.hischedule.app.glass

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * 液态玻璃的「手感」：把玻璃的按压、拨动、落定映射成马达上细腻的震感。
 *
 * 0916 线性马达（LRA）特殊优化，依据真机 VibratorInfo：
 * - `supportedPrimitives` 为空，Composition 原语不可用，全部走波形；
 * - `supportedEffects` 含 CLICK/TICK/THUD/POP/HEAVY_CLICK —— 厂商为这颗 LRA
 *   预调校的正弦波形库（系统触感、输入法触感都走它），质感远好于自拼方波；
 * - `AMPLITUDE_CONTROL` 可用，自拼波形的振幅线性可调。
 *
 * 因此采用「质感 + 轻重」双轨：
 * - 关键确认（开关、落定、快甩）用厂商预置效果，手感与系统级触感一致；
 * - 细微分档（按下、拨过一格、回弹触边）用自拼波形，强度线性跟物理量走。
 *
 * 其他调教：
 * - LRA 有起振与刹车拖尾，两次起振最短间隔放宽到 40ms，否则糊成嗡嗡声；
 * - 跟随系统触感开关，用户关掉触感就保持安静；
 * - 自拼波形强度映射经实测为线性（scale 0.32→1016、0.5→1383、0.65→1684），
 *   调参可预期。
 */
class GlassHaptics(context: Context) {

    private val vibrator: Vibrator =
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    /** 厂商预调校的标准效果（0916 专用波形）里，本机确认可用的那些。 */
    private val predefinedEffects: Set<Int> = listOf(
        VibrationEffect.EFFECT_TICK,
        VibrationEffect.EFFECT_CLICK,
        VibrationEffect.EFFECT_HEAVY_CLICK,
        // VibrationEffect.EFFECT_THUD 在部分 SDK 树上不可解析，用实际值 4。
        4,
    ).filterTo(mutableSetOf()) { effectId ->
        vibrator.areAllEffectsSupported(effectId) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
    }

    private val touchAttributes =
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)

    /** 上次起振时刻，用于限流。 */
    private var lastAt = 0L

    /**
     * 指尖按下（玻璃按压、按钮按下）：厂商预置的轻触波形，
     * 与系统全局触感同款质感，轻而干净。
     */
    fun press() = predefined(VibrationEffect.EFFECT_TICK) { waveform(0.32f, 10) }

    /**
     * 拨过一格 / 回弹触边：自拼轻拨，强度线性跟物理量走（跨几格、拉多深）。
     */
    fun tick(scale: Float) {
        waveform(scale, 10)
    }

    /**
     * 明确的确认（开关切换）：厂商预置的「咔哒」，干脆有回弹。
     * [bypassGate] 用于震动开关自身——总开关的开与关那一下都要有反馈，
     * 否则「打开震动」的动作本身就是无声的，用户开了也不知道有没有生效。
     */
    fun confirm(bypassGate: Boolean = false) =
        predefined(VibrationEffect.EFFECT_CLICK, bypassGate) { waveform(0.45f, 16) }

    /**
     * 玻璃落定：按水滴拉伸程度分级 —— 慢拨是普通「咔哒」，
     * 甩得重则升级为厂商预置的重击波形，触感与视觉形变严格同步。
     * [impact] 为 0~1，1 表示拉伸已到上限（快甩）。
     */
    fun settle(impact: Float) {
        val fallbackEffectId =
            if (impact >= 0.35f) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK
        predefined(fallbackEffectId) { waveform(0.35f + impact * 0.45f, 16) }
    }

    private fun predefined(effectId: Int, bypassGate: Boolean = false, fallback: () -> Unit) {
        if (!gate(bypassGate)) return
        if (effectId in predefinedEffects) {
            vibrator.vibrate(VibrationEffect.createPredefined(effectId), touchAttributes)
        } else {
            fallback()
        }
    }

    /** 自拼窄幅短波形：强度线性可调的细节档。峰值取满幅 —— ColorOS 按实际
     *  振幅映射预置强度，砍峰会整体变轻。 */
    private fun waveform(scale: Float, durationMs: Int) {
        if (!gate()) return
        val strength = scale.coerceIn(0f, 1f)
        if (strength <= 0f) return
        val peak = (40f + 215f * strength).toInt()
        vibrator.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, durationMs.toLong()), intArrayOf(0, peak), -1),
            touchAttributes,
        )
    }

    /** 限流与可用性检查。LRA 刹车拖尾约 20~40ms，间隔过短会糊成嗡嗡声。 */
    private fun gate(bypassAppSwitch: Boolean = false): Boolean {
        // 应用内震动总开关（设置页「震动反馈」，默认关）：关着的时候所有触感一律静音。
        if (!bypassAppSwitch && !appHapticsEnabled) return false
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastAt < MIN_INTERVAL_MS) return false
        if (!vibrator.hasVibrator()) return false
        lastAt = now
        return true
    }

    companion object {
        /** 两次起振的最小间隔：给 0916 的拖尾留足刹车时间。 */
        private const val MIN_INTERVAL_MS = 40L

        /**
         * 应用内震动总开关，全局静态：设置页开关写 DataStore，
         * MainActivity 订阅 settings 把值同步到这里，所有调用点零成本生效。
         * 默认关闭——触感是偏好，不是默认体验。
         */
        @Volatile
        var appHapticsEnabled: Boolean = false
    }
}

@Composable
fun rememberGlassHaptics(): GlassHaptics {
    val context = LocalContext.current
    return remember { GlassHaptics(context) }
}
