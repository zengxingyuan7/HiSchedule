package com.hischedule.app.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextSecondary

/** 动作胶囊的统一高度：主按钮与旁边的文字按钮同高，并排才不一个高一个矮。
 *  44dp 对齐 HIG 控件默认尺寸（accessibility.md › Mobility，R3，2026-12-23）。 */
val SoftPillHeight = 44.dp

/** 主胶囊的左右内边距。14dp ≈ 一个字的呼吸量；20dp 会让四字按钮显胖。 */
val SoftPillPaddingH = 14.dp

/**
 * 胶囊文字的唯一样式出处。要给胶囊按最宽文案定宽时（TextMeasurer），必须用这个样式去量，
 * 否则量出来的宽度和真正画出来的不是一套字距——最长那档文案会撑破预留宽度，被挤得偏左，
 * 看着像「不居中」，短文案余数充裕才正常居中。
 *
 * 基于 [LocalTextStyle]（默认 bodyLarge）只改字号与字重，和下面 Text 的实际渲染逐字一致。
 */
val SoftPillTextStyle: TextStyle
    @Composable get() = LocalTextStyle.current.copy(
        fontSize = AppType.Body,
        fontWeight = FontWeight.Medium,
    )

/**
 * 页面里的「白底胶囊 + 灰字按钮」：不动用玻璃的一档动作。
 *
 * 和 [com.hischedule.app.ui.components.LiquidActionButton] 的分工：
 * - 玻璃胶囊只给**功能层**——顶栏、dock、浮在滚动内容之上的东西，因为只有那里底下有
 *   真实内容可以折射，玻璃才成立。
 * - 页面正文里（落在页面灰底上、卡片旁边）用这颗白底胶囊：和卡片同色，浮起来一层，
 *   一眼能看出「这是动作」而不是「这是信息」，也不会出现「灰底上又浮一块玻璃」。
 *
 * @param primary true = 白底胶囊 + 深字；false = 只有灰字、无底，作次要入口。
 * @param enabled 下载中 / 检查中这类不可重复触发的状态传 false：仍然保留原宽度，
 *   只压掉点击与按下反馈，避免按钮宽度跳动导致旁边的按钮横移。
 */
@Composable
fun SoftPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = modifier
            // 含文字：大字号下按内容长高，不裁字；1.0 字号仍由 40dp 兜底。
            .heightIn(min = SoftPillHeight)
            .then(
                if (primary) {
                    Modifier
                        .clip(AppRadius.Capsule)
                        .background(AppSurface)
                } else {
                    Modifier
                }
            )
            // 按下只压透明度：这是页面级动作，不做缩放，不铺涟漪。
            .graphicsLayer { alpha = if (pressed && enabled) 0.6f else 1f }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (primary) SoftPillPaddingH else 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = SoftPillTextStyle,
            color = if (primary) InteractionInk else TextSecondary,
            maxLines = 1,
        )
    }
}
