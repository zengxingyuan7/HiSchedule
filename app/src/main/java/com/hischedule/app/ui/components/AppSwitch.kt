package com.hischedule.app.ui.components

import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.hischedule.app.glass.rememberGlassHaptics
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.InteractionFill
import com.hischedule.app.ui.theme.OnAccent

/**
 * 全局统一的开关：开启浅蓝轨道白圆点，关闭浅灰轨道白圆点。
 *
 * Material 默认的关闭态是灰蓝轨道 + 灰拇指，压在白卡上显得发闷、还有点偏蓝；
 * 这里改成中性的浅灰轨道 + 纯白拇指（无描边），与整页黑白灰的语言一致。
 *
 * 开启态用 [Accent]（浅蓝）而不是黑：开关是全 App 唯一需要「一眼看出开没开」的控件，
 * 黑白灰里它只能靠圆点左右位置区分，扫一眼要停顿；给一点颜色能立刻读出来。
 * 这是全局唯一的界面用色，按钮、导航、选中胶囊依旧是黑，别把 Accent 扩散过去。
 * 关态保持中性灰，不给它上色 —— 否则「开 / 关」的强弱差会被抹平。
 *
 * 切换时给一次干脆的确认震感：开关是有明确状态的动作，用「咔哒」而不是轻拨。
 * 这个震感跟随应用内震动总开关（关着就静音）。
 * [haptic] = false 供震动开关自己用：它不能走通用路径——打开时总开关还是关的，
 * 通用路径会被静音；关闭时总开关还是开的，通用路径又会多响一下。
 * 所以那个开关的震感由调用方在状态切换处自己处理（见 SettingsScreen.toggleHaptics）。
 */
/** 视觉缩放：52×32dp 的轨道缩到这个比例是 44×27dp，跟 54dp 设置行、20dp 图标放在一起不显笨。 */
private const val SwitchScale = 0.85f

@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    haptic: Boolean = true,
) {
    val glassHaptics = rememberGlassHaptics()
    Switch(
        modifier = Modifier.graphicsLayer {
            // M3 的轨道尺寸写死在 token 里（52×32dp），用 Modifier.size 去改会直接把轨道裁掉一角，
            // 所以只能整体缩放：视觉 44×27dp，layout 仍是 52×32 —— 行高、右侧留白、
            // 甚至触控热区都不受影响（M3 自己还有 48dp 的最小交互尺寸兜底）。
            scaleX = SwitchScale
            scaleY = SwitchScale
        },
        checked = checked,
        // 只在用户真实操作（点击或拖动到头）时触发，外部状态变化不会走这里。
        onCheckedChange = onCheckedChange?.let { callback ->
            { value ->
                if (haptic) glassHaptics.confirm()
                callback(value)
            }
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = OnAccent,
            checkedTrackColor = Accent,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = InteractionFill,
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}
