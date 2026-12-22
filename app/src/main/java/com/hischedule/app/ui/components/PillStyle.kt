package com.hischedule.app.ui.components

import androidx.compose.ui.unit.dp

/**
 * 胶囊按钮的统一尺寸。
 *
 * 顶栏动作、页面底部的主按钮、面板里的文字按钮全部取这一档：同一个高度、
 * 同一圈正圆角，界面上任何两颗胶囊摆在一起都是一样高的。
 *
 * 这里只留尺寸，**不再提供按钮本体**：旧的黑底 / 白底描边 `PillButton` 已随
 * 液态玻璃改版彻底删除。功能层控件用 [LiquidActionButton]（玻璃胶囊），
 * 内容层（弹窗 / 面板里）用 `TextActionButton`（纯文字，不叠第二层材质）。
 */
object PillStyle {
    /** 胶囊净高度：labelLarge 一行 20dp + 上下各 12dp。44dp 对齐 HIG 的控件默认尺寸
     * （accessibility.md › Mobility：iOS 默认 44×44pt，R3，2026-12-23）；命中区即视觉尺寸。 */
    val Height = 44.dp

    /** 纯文字胶囊的左右留白。带图标的按钮在自己的 Row 里单独给宽一点。 */
    val PaddingH = 18.dp
}
