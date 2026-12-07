package com.hischedule.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hischedule.app.ui.theme.InteractionInk

/**
 * 二级页左上角的返回圆钮：白底圆、黑色细折角、2dp 轻投影。
 *
 * 圆本身的尺寸/底色/投影由 [RoundIconButton] 统一定义，这里只管放哪个符号，
 * 所以课表页顶栏的分享与更多圆钮看起来和它完全是一套。
 *
 * @param onBack 点击回退。
 */
@Composable
fun RoundBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RoundIconButton(onClick = onBack, modifier = modifier) {
        Chevron(direction = ChevronDirection.Left, tint = InteractionInk, contentDescription = "返回")
    }
}
