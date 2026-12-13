package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.theme.InteractionInk

/**
 * 二级页左上角的返回圆钮：白底圆、黑色左箭头、2dp 轻投影。
 *
 * 圆本身的尺寸/底色/投影由 [RoundIconButton] 统一定义，这里只管放哪个符号，
 * 所以课表页顶栏的分享与更多圆钮看起来和它完全是一套。
 * 符号取 [AppIcons.ArrowLeft]（带杆的箭头），和行尾的折角是两种东西。
 *
 * @param onBack 点击回退。
 */
@Composable
fun RoundBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RoundIconButton(onClick = onBack, modifier = modifier) {
        Icon(
            imageVector = AppIcons.ArrowLeft,
            contentDescription = "返回",
            tint = InteractionInk,
            modifier = Modifier.size(ChevronStyle.GlyphSize),
        )
    }
}
