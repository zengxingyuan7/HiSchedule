package com.gdou.schedule.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.gdou.schedule.glass.rememberGlassHaptics
import com.gdou.schedule.ui.theme.InteractionInk

/**
 * 全局统一的开关：开启黑轨道白圆点，关闭浅灰轨道白圆点。
 *
 * Material 默认的关闭态是灰蓝轨道 + 灰拇指，压在白卡上显得发闷、还有点偏蓝；
 * 这里改成中性的浅灰轨道 + 纯白拇指（无描边），与整页黑白灰的语言一致。
 * 开启态也从默认主题色收成黑（InteractionInk），和选中胶囊同一套强调色。
 *
 * 切换时给一次干脆的确认震感：开关是有明确状态的动作，用「咔哒」而不是轻拨。
 * [hapticAlways] 给震动总开关自己用：无论开还是关，那一下都要响——
 * 不然「打开震动」的动作本身是无声的，用户感知不到开关已经生效。
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    hapticAlways: Boolean = false,
) {
    val glassHaptics = rememberGlassHaptics()
    Switch(
        checked = checked,
        // 只在用户真实操作（点击或拖动到头）时触发，外部状态变化不会走这里。
        onCheckedChange = onCheckedChange?.let { callback ->
            { value ->
                glassHaptics.confirm(bypassGate = hapticAlways)
                callback(value)
            }
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = InteractionInk,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = Color(0xFFE7EAEF),
            uncheckedBorderColor = Color.Transparent,
        ),
    )
}
