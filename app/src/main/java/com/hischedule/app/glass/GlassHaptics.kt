package com.hischedule.app.glass

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * 液态玻璃的「手感」。
 *
 * ## 分层：语义在上，波形在下
 *
 * 调用点只说语义（按下 / 拨过一格 / 落定 / 拉到尽头 / 开关），不碰任何波形参数；
 * 具体怎么发由本类按**运行时探测到的能力**决定。不按机型硬编码 —— Android 机型太多，
 * 同一机型刷不同系统版本，HAL 行为也可能不同。
 *
 * ## 四条发射路径（开机探测一次，落到第一条可用的；失败逐级降级）
 *
 * 1. **Envelope（官方包络，API 36+）**：`BasicEnvelopeBuilder.addControlPoint(振幅, 锐度, 时长)`。
 *    这是 Android 上唯一真能表达苹果那个 sharpness 的接口 —— 由 HAL 按马达特性插值，
 *    天生跨设备。要求系统与 HAL 都实现（`areEnvelopeEffectsSupported()` 且 info 有效）。
 * 2. **Primitive（合成原语，API 31+，本项目 minSdk 恰好是 31）**：CLICK / TICK / LOW_TICK /
 *    THUD 等，带强度缩放。原语本身就是厂商调好的短脉冲，质感稳，可用哪几个由马达决定。
 * 3. **Predefined（厂商预置效果）**：EFFECT_CLICK / TICK / HEAVY_CLICK / THUD。
 *    **强度不可调**（`createPredefined` 不收振幅），只能靠"换一条效果"表达轻重。
 * 4. **Waveform（裸波形）**：只有振幅控制、既无原语也无预置的机器。少段、每段 ≥3ms。
 *
 * 探测不到的一律不震：没有振幅控制的转子马达放短脉冲，要么没感觉、要么糊成一团。
 *
 * ## 本机（PJX110 / 0916，Android 17）实测
 *
 * `dumpsys vibrator_manager` 的 VibratorInfo：
 * - capabilities 含 `AMPLITUDE_CONTROL`；`supportedEffects` 有 CLICK / DOUBLE_CLICK /
 *   TICK / THUD / POP / HEAVY_CLICK + 厂商 6~12；
 * - `supportedPrimitives = []`、`compositionSizeMax = 0` → 原语不可用；
 * - `mMaxEnvelopeEffectSize = 0`、控制点时长 0 → 官方包络不可用；
 * - `q-factor` 与 frequencyProfile 全 NaN → 频率不可控。
 *
 * 所以本机走 **Predefined**。
 *
 * 更要紧的一条：这台的 HAL 会把 app 自拼的 waveform **重写**成厂商预置段 —— 日志里是
 * `played: [OplusPrebakedSegment{mDuration=30, mEffectStrength=856}, …]`，我们请求
 * 10~16ms 的 4 段波形，实际播了 87~90ms。也就是说预置可用的机器上，自拼波形的时长和
 * 强度都不可信：**能走预置就走预置**，裸波形只留给没别的路的设备。
 *
 * ## 强度与锐度
 *
 * 预置路径强度固定，所以 [settle] 只能按力度在 CLICK / HEAVY_CLICK 之间二选一；
 * 这是预置的上限，不是没做完。包络与原语路径才有连续强度。
 */
class GlassHaptics(context: Context) {

    private val vibrator: Vibrator =
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator

    private val hasVibrator: Boolean = try {
        vibrator.hasVibrator()
    } catch (_: Throwable) {
        false
    }

    /** 本机确认可用的厂商预置效果。 */
    private val supportedEffects: Set<Int> = listOf(
        VibrationEffect.EFFECT_TICK,
        VibrationEffect.EFFECT_CLICK,
        VibrationEffect.EFFECT_HEAVY_CLICK,
        THUD_EFFECT_ID,
    ).filterTo(mutableSetOf()) { supported(it) }

    private val amplitudeControl: Boolean = try {
        vibrator.hasAmplitudeControl()
    } catch (_: Throwable) {
        false
    }

    private val family: Family = detect()

    private val touchAttributes =
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)

    private var lastAt = 0L
    private var lastPressAt = 0L
    private var lastTickAt = 0L

    /** 橡皮筋上一个"边"的档位：0 未到、1 拉出感觉、2 已经拉不动。 */
    private var tensionMilestone = 0

    /**
     * 指尖按下：最轻的一记，只表示"碰到了"，不承担任何信息。
     * 它不是苹果的系统语义，属于 HIG《Custom haptics》允许的自定义触感。
     */
    fun press() {
        if (!gate()) return
        if (emit(Feel(0.30f, 0.55f, 10, PRIMITIVE_TICK, VibrationEffect.EFFECT_TICK))) {
            lastPressAt = SystemClock.uptimeMillis()
        }
    }

    /**
     * 拨过一格：对应苹果的 Selection 触感 —— HIG：「Selection haptics provide feedback
     * while the values of a UI element are changing.」轻、短、可重复。
     */
    fun tick(scale: Float) {
        if (!gate()) return
        val feel = Feel(
            strength = scale.coerceIn(0f, 1f),
            sharpness = 0.85f,
            durationMs = 10,
            primitive = PRIMITIVE_TICK,
            effect = VibrationEffect.EFFECT_CLICK,
        )
        if (emit(feel)) lastTickAt = SystemClock.uptimeMillis()
    }

    /**
     * 玻璃落定：对应苹果的 Impact —— 按"相撞物体的软硬"分档。预置路径只能二值切换，
     * 包络 / 原语路径才做得到连续过渡。
     */
    fun settle(impact: Float) {
        val a = impact.coerceIn(0f, 1f)
        val now = SystemClock.uptimeMillis()
        // 普通点击的 press 已经震过一下，落定不再补第二下（一次操作只响一声）。
        if (a < 0.5f && now - lastPressAt < PRESS_MERGE_MS) return
        // 刚跨过档位时马达还在刹车，紧跟着的落定会叠成两下，直接吃掉。
        if (now - lastTickAt < TICK_MERGE_MS) return
        if (!gate()) return
        val heavy = a >= 0.35f
        emit(
            Feel(
                strength = 0.35f + 0.5f * a,
                sharpness = 0.3f + 0.5f * a,
                durationMs = 12,
                primitive = if (heavy) PRIMITIVE_THUD else PRIMITIVE_CLICK,
                effect = if (heavy) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK,
            )
        )
    }

    /**
     * 橡皮筋拉到尽头：只在跨过两个"边"时各响一次（HIG：「In most apps, prefer playing
     * short haptics that complement discrete events.」）。越到底越闷、越重，
     * 方向是"撞到硬物"，所以用 THUD 那一档。
     */
    fun tension(progress: Float) {
        val p = progress.coerceIn(0f, 1f)
        if (p < TENSION_RESET) {
            tensionMilestone = 0
            return
        }
        val milestone = when {
            p >= TENSION_HARD_EDGE -> 2
            p >= TENSION_SOFT_EDGE -> 1
            else -> 0
        }
        // 只往上跨档才震；继续深拉不重复，回拉不震。
        if (milestone <= tensionMilestone) return
        if (!gate()) return
        tensionMilestone = milestone
        emit(
            Feel(
                strength = 0.40f + 0.20f * milestone,
                sharpness = 0.15f * milestone,
                durationMs = 14,
                primitive = if (milestone >= 2) PRIMITIVE_THUD else PRIMITIVE_CLICK,
                effect = if (milestone >= 2) THUD_EFFECT_ID else VibrationEffect.EFFECT_CLICK,
            )
        )
    }

    /**
     * 开关切换：厂商预置的「咔哒」，强度本来就该固定，正好用预置。
     * [bypassGate] 用于震动开关自身 —— 打开那一下总开关还是关的。
     */
    fun confirm(bypassGate: Boolean = false) {
        if (!gate(bypassGate)) return
        emit(Feel(0.55f, 0.45f, 12, PRIMITIVE_CLICK, VibrationEffect.EFFECT_CLICK))
    }

    // ------------------------------------------------------------------ 发射

    /** 一次触感的完整描述：语义层只填这几个数，怎么落地由 [family] 决定。 */
    private class Feel(
        val strength: Float,
        /** 0 = 软 / 闷，1 = 脆 / 硬。苹果 Core Haptics 的 sharpness，只有包络路径用得上。 */
        val sharpness: Float,
        val durationMs: Int,
        val primitive: Int,
        val effect: Int,
    )

    private enum class Family { Envelope, Primitive, Predefined, Waveform, None }

    private fun detect(): Family {
        if (!hasVibrator) return Family.None
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && envelopeUsable()) {
            return Family.Envelope
        }
        if (primitivesUsable()) return Family.Primitive
        if (supportedEffects.isNotEmpty()) return Family.Predefined
        if (amplitudeControl) return Family.Waveform
        return Family.None
    }

    /** 按本机能力逐条尝试，任一条成功即止。 */
    private fun emit(feel: Feel): Boolean = when (family) {
        Family.Envelope ->
            emitEnvelope(feel) || emitPrimitive(feel) || emitPredefined(feel) || emitWaveform(feel)
        Family.Primitive ->
            emitPrimitive(feel) || emitPredefined(feel) || emitWaveform(feel)
        Family.Predefined -> emitPredefined(feel) || emitWaveform(feel)
        Family.Waveform -> emitWaveform(feel)
        Family.None -> false
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun envelopeUsable(): Boolean = try {
        if (!vibrator.areEnvelopeEffectsSupported()) {
            false
        } else {
            val info = vibrator.envelopeEffectInfo
            info.maxSize > 0 && info.maxControlPointDurationMillis > 0
        }
    } catch (_: Throwable) {
        false
    }

    /**
     * 官方包络：把「振幅 + 锐度 + 时长」交给 HAL 插值，是跨设备最正的一条路。
     * 控制点时长必须落在这台机器报的 min~max 之间 —— 短于 min 会被当成一次阶跃，
     * 那正是手拼 1ms 波形听起来像"蚂蚁爬"的原因，所以这里按 info 老实夹紧。
     */
    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun emitEnvelope(feel: Feel): Boolean = try {
        val info = vibrator.envelopeEffectInfo
        if (info.maxSize <= 0) {
            false
        } else {
            val minPoint = info.minControlPointDurationMillis.coerceAtLeast(1L)
            val maxPoint = info.maxControlPointDurationMillis.coerceAtLeast(minPoint)
            val point = feel.durationMs.toLong().coerceIn(minPoint, maxPoint)
            val sharpness = feel.sharpness.coerceIn(0f, 1f)
            val effect = VibrationEffect.BasicEnvelopeBuilder()
                .setInitialSharpness(sharpness)
                .addControlPoint(feel.strength.coerceIn(0.05f, 1f), sharpness, point)
                .build()
            vibrator.vibrate(effect, touchAttributes)
            true
        }
    } catch (_: Throwable) {
        false
    }

    private fun primitivesUsable(): Boolean = try {
        vibrator.areAllPrimitivesSupported(PRIMITIVE_TICK, PRIMITIVE_CLICK)
    } catch (_: Throwable) {
        false
    }

    /** 原语：厂商调好的短脉冲，带强度缩放，质感比自拼波形稳。 */
    private fun emitPrimitive(feel: Feel): Boolean = try {
        if (!vibrator.areAllPrimitivesSupported(feel.primitive)) {
            false
        } else {
            val effect = VibrationEffect.startComposition()
                .addPrimitive(feel.primitive, feel.strength.coerceIn(0f, 1f))
                .compose()
            vibrator.vibrate(effect, touchAttributes)
            true
        }
    } catch (_: Throwable) {
        false
    }

    /**
     * 厂商预置：强度固定，只能整条照放。请求的那条没有就退到 CLICK / TICK。
     * 本机实测这条路径播出的是 `Prebaked=TICK(STRONG)` 这类系统调好的波形，
     * 不会被 HAL 重写成 30ms 段 —— 这正是它比裸波形可靠的地方。
     */
    private fun emitPredefined(feel: Feel): Boolean {
        val effectId = when {
            feel.effect in supportedEffects -> feel.effect
            VibrationEffect.EFFECT_CLICK in supportedEffects -> VibrationEffect.EFFECT_CLICK
            VibrationEffect.EFFECT_TICK in supportedEffects -> VibrationEffect.EFFECT_TICK
            else -> return false
        }
        return try {
            vibrator.vibrate(VibrationEffect.createPredefined(effectId), touchAttributes)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * 裸波形：只给"有振幅控制、但既无原语也无预置"的机器兜底。
     *
     * 四段、每段 ≥3ms：LRA 需要时间建立与收住一次振荡，段切得太细会被马达自己平均掉
     * （或被 HAL 量化掉），听感变成碎响。尾部 0 振幅用于主动刹车。
     */
    private fun emitWaveform(feel: Feel): Boolean {
        if (!amplitudeControl) return false
        val strength = feel.strength.coerceIn(0f, 1f)
        if (strength <= 0f) return false
        val peak = (40f + 215f * strength).toInt().coerceAtMost(255)
        val rise = 3L
        val brake = 6L
        val hold = feel.durationMs.toLong().coerceAtLeast(rise + brake + 1L) - rise - brake
        return try {
            vibrator.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0L, rise, hold, brake),
                    intArrayOf(0, (peak * 0.7f).toInt(), peak, 0),
                    -1,
                ),
                touchAttributes,
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun supported(effectId: Int): Boolean = try {
        vibrator.areAllEffectsSupported(effectId) == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
    } catch (_: Throwable) {
        false
    }

    /** 限流与可用性检查。LRA 刹车拖尾约 20~40ms，间隔过短会糊成嗡嗡声。 */
    private fun gate(bypassAppSwitch: Boolean = false): Boolean {
        // 应用内震动总开关（设置页「震动反馈」，默认关）：关着的时候所有触感一律静音。
        if (!bypassAppSwitch && !appHapticsEnabled) return false
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < MIN_INTERVAL_MS) return false
        if (!hasVibrator) return false
        lastAt = now
        return true
    }

    companion object {
        /** 两次起振的最小间隔。 */
        private const val MIN_INTERVAL_MS = 40L

        /** 按下后多久内的落定算同一次点击，合并掉第二下。 */
        private const val PRESS_MERGE_MS = 140L

        /** 跨档后多久内的落定算同一次拨动，合并掉第二下。 */
        private const val TICK_MERGE_MS = 70L

        /** 橡皮筋的两个"边"；松到 20% 以下重置。 */
        private const val TENSION_SOFT_EDGE = 0.60f
        private const val TENSION_HARD_EDGE = 0.92f
        private const val TENSION_RESET = 0.20f

        /** `VibrationEffect` 没有公开 THUD 常量，用 HAL 里的实际 id。 */
        private const val THUD_EFFECT_ID = 4

        /** 合成原语。本项目 minSdk = 31，恰好是这套接口的下限，不必做版本判断。 */
        private const val PRIMITIVE_CLICK = VibrationEffect.Composition.PRIMITIVE_CLICK
        private const val PRIMITIVE_TICK = VibrationEffect.Composition.PRIMITIVE_TICK
        private const val PRIMITIVE_THUD = VibrationEffect.Composition.PRIMITIVE_THUD

        /**
         * 应用内震动总开关，全局静态：设置页开关写 DataStore，
         * MainActivity 订阅 settings 把值同步到这里，所有调用点零成本生效。
         * 默认关闭 —— 触感是偏好，不是默认体验（HIG：「Make haptics optional.」）。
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
