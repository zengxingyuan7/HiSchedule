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
     * 折角本身的绘制尺寸，和 [AppIcons] 的 24 网格 1:1。
     *
     * 24dp 下 Lucide 的折角约 12dp 高、2dp 粗，和原来的自绘折线观感接近；
     * 若跟着槽位放大到 30dp，线会变成 2.5dp，比正文和分割线都粗一档。
     */
    val GlyphSize = 24.dp

    /**
     * 行尾箭头的统一颜色。
     *
     * 以前三处各取各的：设置行 `#B8BEC7`、表单行 `onSurfaceVariant@0.7`、添加课程的下拉
     * 箭头 `TextSecondary` —— 同一个「可以过去 / 可以展开」的符号在相邻两行里深浅都不一样。
     * 现在全部取这一档浅灰：箭头是提示，不是内容，别和右侧的值抢注意力。
     */
    val Tint: Color
        @Composable get() = LocalAppColors.current.outline.copy(alpha = 0.75f)
}

/** 尖括号朝向。左右会自动跟随 RTL 镜像。 */
enum class ChevronDirection { Left, Right, Down, Up }

/**
 * 统一的尖括号：`>` `<` `v` `^` 只有这一个入口。
 *
 * 只画符号本身，不带点击区域——需要点击时由调用方在外面套 Box / clickable，
 * 这样符号尺寸和点击热区分得开（比如返回键是 40dp 圆钮，里面放 30dp 的符号）。
 *
 * @param tint 不传时跟随 [LocalContentColor]，和所在文字同色。
 */
@Composable
fun Chevron(
    direction: ChevronDirection,
    modifier: Modifier = Modifier,
    size: Dp = ChevronStyle.Size,
    tint: Color = Color.Unspecified,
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
                ChevronDirection.Left -> AppIcons.ChevronLeft
                ChevronDirection.Right -> AppIcons.ChevronRight
                ChevronDirection.Down -> AppIcons.ChevronDown
                ChevronDirection.Up -> AppIcons.ChevronUp
            },
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(ChevronStyle.GlyphSize),
        )
    }
}
