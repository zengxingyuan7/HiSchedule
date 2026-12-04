package com.hischedule.app.glass

import android.content.Context
import android.os.Build
import android.os.SystemClock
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
 * ColorOS / 一加 Ace 3 Pro 的 0916 线性马达（LRA）专项调校，依据真机马达能力检测：
 * - `supportedPrimitives` 为空，Composition 原语不可用，全部走波形或厂商预置效果；
 * - `supportedEffects` 含 CLICK/TICK/THUD/HEAVY_CLICK —— 厂商为这颗 LRA
 *   预调校的正弦波形库（系统触感、输入法触感都走它），质感远好于自拼方波；
 * - `AMPLITUDE_CONTROL` 可用，自拼波形的振幅线性可调。
 *
 * 因此采用「质感 + 轻重」双轨：
 * - 关键确认（开关、落定、快甩）用厂商预置效果，手感与系统级触感一致；
 * - 细微分档（按下、拨过一格、回弹触边）用自拼波形，强度线性跟物理量走。
 *
 * 0916 专项处理：
 * - 自拼波形尾部用 0 振幅主动刹车 6ms，避免 LRA 自由衰减的拖尾和下一档 tick
 *   叠成「嗡嗡声 / 明明只操作一次却响两下」；
 * - 同一手势内 press 与 settle 合并：快速点击只留按下的那一下，跨档 tick 之后
 *   紧跟的落定也吃掉，不再额外叠一记重击；
 * - 两次起振最短间隔 40ms，给 LRA 的起振与刹车留足时间；
 * - 跟随系统触感开关，用户关掉触感就保持安静；
 * - 自拼波形强度映射经实测为线性（scale 0.32→1016、0.5→1383、0.65→1684），
 *   调参可预期。
 */
class GlassHaptics(context: Context) {

    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    /** 厂商预调校的标准效果（0916 专用波形）里，本机确认可用的那些。 */
    private val predefinedEffects: Set<Int> = supportedEffects()

    /** 0916 支持振幅控制；万一遇到不支持的机型，细节档退回预置的 tick。 */
    private val amplitudeControl: Boolean = try {
        vibrator.hasAmplitudeControl()
    } catch (_: Throwable) {
        false
    }

    private val touchAttributes =
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)

    /** 上次起振时刻，用于限流。 */
    private var lastAt = 0L

    /** 上次按下 / 跨档的时刻，用于同一手势内合并落定反馈。 */
    private var lastPressAt = 0L
    private var lastTickAt = 0L

    /** 绳子张力：上次脉冲时刻与档位，越拉越紧时脉冲越密、越重。 */
    private var lastTensionAt = 0L
    private var lastTensionStep = -1

    /**
     * 指尖按下（玻璃按压、按钮按下）：厂商预置的轻触波形，
     * 与系统全局触感同款质感，轻而干净。
     */
    fun press() {
        if (preferred(VibrationEffect.EFFECT_TICK, 0.32f, 10)) {
            lastPressAt = SystemClock.uptimeMillis()
        }
    }

    /**
     * 拨过一格 / 回弹触边：自拼轻拨，强度线性跟物理量走（跨几格、拉多深）。
     */
    fun tick(scale: Float) {
        val played = if (amplitudeControl) {
            waveform(scale, 10)
        } else {
            preferred(VibrationEffect.EFFECT_TICK, scale, 10)
        }
        if (played) lastTickAt = SystemClock.uptimeMillis()
    }

    /**
     * 绳子被越拉越紧：拉伸越深，脉冲越密、越重。
     * [progress] 为 0~1，橡皮筋被拉开的比例；往回松手时不震，避免一次拉伸响两下。
     */
    fun tension(progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        val now = SystemClock.uptimeMillis()
        // 每 1/8 一段张力档位，跨过新档位立刻给一下，让「绷紧」有刻度感。
        // 回拉时只更新档位不震 —— 绳子松开的触感交给视觉，不叠第二次震动。
        val step = (p * TENSION_STEPS).toInt()
        if (step < lastTensionStep) {
            lastTensionStep = step
            return
        }
        val crossedStep = step > lastTensionStep
        // 越紧间隔越短：140ms → 45ms；40ms 的全局闸门保证不会糊成一片。
        val interval = (TENSION_MAX_INTERVAL_MS -
            (TENSION_MAX_INTERVAL_MS - TENSION_MIN_INTERVAL_MS) * p).toLong()
        if (!crossedStep && now - lastTensionAt < interval) return
        val strength = 0.38f + 0.52f * p
        val played = if (amplitudeControl) {
            waveform(strength, 12)
        } else {
            preferred(VibrationEffect.EFFECT_TICK, strength, 12)
        }
        if (played) {
            lastTensionAt = SystemClock.uptimeMillis()
            lastTensionStep = step
        }
    }

    /**
     * 明确的确认（开关切换）：厂商预置的「咔哒」，干脆有回弹。
     * [bypassGate] 用于震动开关自身——总开关的开与关那一下都要有反馈，
     * 否则「打开震动」的动作本身就是无声的，用户开了也不知道有没有生效。
     */
    fun confirm(bypassGate: Boolean = false) {
        preferred(VibrationEffect.EFFECT_CLICK, 0.45f, 16, bypassGate)
    }

    /**
     * 玻璃落定：按水滴拉伸程度分级 —— 慢拨是普通「咔哒」，
     * 甩得重则升级为厂商预置的重击波形，触感与视觉形变严格同步。
     * [impact] 为 0~1，1 表示拉伸已到上限（快甩）。
     */
    fun settle(impact: Float) {
        val now = SystemClock.uptimeMillis()
        // 普通点击的 press 已经震过一下，落定不再补第二下。
        if (impact < 0.5f && now - lastPressAt < PRESS_MERGE_MS) return
        // 刚跨过档位时 LRA 还在刹车，紧跟着的落定会叠成两下，直接吃掉。
        if (now - lastTickAt < TICK_MERGE_MS) return
        val effectId =
            if (impact >= 0.35f) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK
        preferred(effectId, 0.35f + impact * 0.45f, 16)
    }

    /** 直接问本机马达支持哪些预置效果，而不是按机型硬编码。 */
    private fun supportedEffects(): Set<Int> {
        val candidates = listOf(
            VibrationEffect.EFFECT_TICK,
            VibrationEffect.EFFECT_CLICK,
            VibrationEffect.EFFECT_HEAVY_CLICK,
            THUD_EFFECT_ID,
        )
        return candidates.filterTo(mutableSetOf()) {
            vibrator.areAllEffectsSupported(it) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
        }
    }

    /**
     * 预置效果优先；不可用时用自拼波形兜底。
     * 注意兜底路径不能再过一次 [gate]，否则刚更新的 lastAt 会把自己限流掉。
     */
    private fun preferred(
        effectId: Int,
        scale: Float,
        durationMs: Int,
        bypassGate: Boolean = false,
    ): Boolean {
        if (!gate(bypassGate)) return false
        if (effectId in predefinedEffects) {
            vibrator.vibrate(VibrationEffect.createPredefined(effectId), touchAttributes)
        } else {
            emitWaveform(scale, durationMs)
        }
        return true
    }

    private fun waveform(scale: Float, durationMs: Int, bypassGate: Boolean = false): Boolean {
        if (!gate(bypassGate)) return false
        return emitWaveform(scale, durationMs)
    }

    /** 已经过闸门的波形发射：峰值取满幅，ColorOS 按实际振幅映射预置强度。 */
    private fun emitWaveform(scale: Float, durationMs: Int): Boolean {
        val strength = scale.coerceIn(0f, 1f)
        if (strength <= 0f) return false
        val peak = (40f + 215f * strength).toInt().coerceAtMost(255)
        // 0916 是 LRA：起振给 3ms 斜坡，尾部 6ms 用 0 振幅主动刹车，
        // 否则自由衰减的拖尾会和下一档 tick 叠成「嗡嗡 / 响两下」。
        val rise = 3L
        val brake = 6L
        val hold = (durationMs.toLong() - rise - brake).coerceAtLeast(1L)
        vibrator.vibrate(
            VibrationEffect.createWaveform(
                longArrayOf(0L, rise, hold, brake),
                intArrayOf(0, (peak * 0.7f).toInt(), peak, 0),
                -1,
            ),
            touchAttributes,
        )
        return true
    }

    /** 限流与可用性检查。LRA 刹车拖尾约 20~40ms，间隔过短会糊成嗡嗡声。 */
    private fun gate(bypassAppSwitch: Boolean = false): Boolean {
        // 应用内震动总开关（设置页「震动反馈」，默认关）：关着的时候所有触感一律静音。
        if (!bypassAppSwitch && !appHapticsEnabled) return false
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < MIN_INTERVAL_MS) return false
        if (!vibrator.hasVibrator()) return false
        lastAt = now
        return true
    }

    companion object {
        /** 两次起振的最小间隔：给 0916 的拖尾留足刹车时间。 */
        private const val MIN_INTERVAL_MS = 40L

        /** 按下后多久内的落定算同一次点击，合并掉第二下。 */
        private const val PRESS_MERGE_MS = 140L

        /** 跨档后多久内的落定算同一次拨动，合并掉第二下。 */
        private const val TICK_MERGE_MS = 70L

        /** 绳子张力：档位数，以及脉冲间隔从松到紧的范围。 */
        private const val TENSION_STEPS = 8
        private const val TENSION_MAX_INTERVAL_MS = 140L
        private const val TENSION_MIN_INTERVAL_MS = 45L

        /** EFFECT_THUD 在部分 SDK 树上不可解析，用实际值 4。 */
        private const val THUD_EFFECT_ID = 4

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
