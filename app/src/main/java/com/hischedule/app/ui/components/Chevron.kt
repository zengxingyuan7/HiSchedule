package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.theme.LocalAppColors

/**
 * 全 App 唯一的尖括号尺寸档位。
 *
 * 以前「箭头」散在五处各写各的：设置行和表单行 30dp、添加课程的下拉 24dp、
 * 课表周次用的是实心三角 22dp、教务导入的返回还是带尾巴的完整箭头。
 * 同一个意思（可以过去 / 可以展开）长成四种样子，放一起就知道不是一套。
 * 现在只有这一个入口、一套几何 —— 几何直接取 [AppIcons] 里的 Lucide `chevron-*`。
 *
 * 例外只有一个：顶栏的**返回键**是带杆的 [AppIcons.ArrowLeft]（用户指定），
 * 不走本组件，也不跟行尾折角一起变细 —— 它是主操作图标，用 [ChevronStyle.GlyphSize]
 * （24dp / 2dp）；行尾的「可以过去 / 可以展开」才用 [ChevronStyle.FoldGlyphSize]
 * （20dp / 1.5dp）这套轻一档的画法。
 */
object ChevronStyle {
    /**
     * 行末箭头的占位：30dp 的槽。
     *
     * 图形本身只画 [GlyphSize]，多出来的空白是透明的、不占视觉重量，
     * 但保住这一格宽度，右侧的值和折角才不会贴在一起。
     */
    val Size = 30.dp

    /**
     * 行尾折角的绘制尺寸：20dp。
     *
     * 折角只是提示符号，不该和正文抢重量。24dp 下 Lucide 折角约 12dp 高、
     * 描边占高度 1/6；收到 20dp 后约 10dp 高，再叠加 [AppIcons] 里单独的
     * 1.5dp 线宽，笔画占比降到 1/8，和 14sp 正文、发丝分割线摆一起才协调。
     *
     * 外框槽位仍是 [Size]（30dp）—— 缩小图形不动布局，右侧值的位置不变。
     */
    val FoldGlyphSize = 20.dp

    /**
     * 返回键箭头的绘制尺寸：24dp。
     *
     * 顶栏返回是带杆的 [AppIcons.ArrowLeft]，属于主操作图标，不跟行尾折角一起弱化；
     * [RoundBackButton] / [PageTopBar] 用它保住和「取消」文字胶囊补间时的宽度关系。
     */
    val GlyphSize = 24.dp

    /**
     * 行尾箭头的统一颜色。
     *
     * 以前三处各取各的：设置行 `#B8BEC7`、表单行 `onSurfaceVariant@0.7`、添加课程的下拉
     * 箭头 `TextSecondary` —— 同一个「可以过去 / 可以展开」的符号在相邻两行里深浅都不一样。
     * 现在全部取这一档浅灰：箭头是提示，不是内容，别和右侧的值抢注意力。
     * 2026-12-28 HIG 审查：原先再叠 0.75 alpha 后白卡上只有约 1.4:1，真机上几乎看不见；
     * 直接用 outline 原值（浅色 #C7C7CC / 深色 #636366），对齐 iOS 披露指示符的存在感。
     */
    val Tint: Color
        @Composable get() = LocalAppColors.current.outline
}

/** 尖括号朝向。左右会自动跟随 RTL 镜像。 */
enum class ChevronDirection { Left, Right, Down, Up }

/**
 * 折角的粗细档位——**跟着它身边的字走**，不是跟着「折角」这个符号走。
 *
 * - [Fold]：行尾折角、下拉、展开/收起。身边是 13~14sp 正文或浅灰的值，1.5 线正好。
 * - [Title]：和粗体标题排在同一行（本周页顶栏「第 X 周 ⌄」）。身边是 24sp Bold 和
 *   2dp 圆钮，1.5 线渲染出来只有 1.25dp，细得像一根发丝，一行里出现两种粗细；
 *   这一档用 2dp 线（同主图标），渲染后约 1.67dp，和右边的圆钮落在同一档。
 *
 * 别为了「看起来更精致」到处往 [Title] 升——除了标题行，其它地方的折角都该是细的。
 */
enum class ChevronWeight { Fold, Title }

/**
 * 统一的尖括号：`>` `<` `v` `^` 只有这一个入口。
 *
 * 只画符号本身，不带点击区域——需要点击时由调用方在外面套 Box / clickable，
 * 这样符号尺寸和点击热区分得开（比如返回键是 40dp 圆钮，里面放 30dp 的符号）。
 *
 * @param tint 不传时跟随 [LocalContentColor]，和所在文字同色。
 * @param weight 线宽档位，默认 [ChevronWeight.Fold]（细的那档）；只有和粗体标题同行的
 *   折角才传 [ChevronWeight.Title]。
 */
@Composable
fun Chevron(
    direction: ChevronDirection,
    modifier: Modifier = Modifier,
    size: Dp = ChevronStyle.Size,
    tint: Color = Color.Unspecified,
    weight: ChevronWeight = ChevronWeight.Fold,
    contentDescription: String? = null,
) {
    val color = if (tint == Color.Unspecified) LocalContentColor.current else tint

    // 左右跟随书写方向互换，和 AutoMirrored 图标原来的行为一致。
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    val arrow = if (!mirrored) {
        direction
    } else when (direction) {
        ChevronDirection.Left -> ChevronDirection.Right
        ChevronDirection.Right -> ChevronDirection.Left
        ChevronDirection.Down, ChevronDirection.Up -> direction
    }

    val a11y = if (contentDescription == null) {
        Modifier
    } else {
        Modifier.semantics { this.contentDescription = contentDescription }
    }

    Box(
        modifier = modifier.size(size).then(a11y),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = when (arrow) {
                ChevronDirection.Left ->
                    if (weight == ChevronWeight.Title) AppIcons.ChevronLeftTitle else AppIcons.ChevronLeft
                ChevronDirection.Right ->
                    if (weight == ChevronWeight.Title) AppIcons.ChevronRightTitle else AppIcons.ChevronRight
                ChevronDirection.Down ->
                    if (weight == ChevronWeight.Title) AppIcons.ChevronDownTitle else AppIcons.ChevronDown
                ChevronDirection.Up ->
                    if (weight == ChevronWeight.Title) AppIcons.ChevronUpTitle else AppIcons.ChevronUp
            },
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(ChevronStyle.FoldGlyphSize),
        )
    }
}
