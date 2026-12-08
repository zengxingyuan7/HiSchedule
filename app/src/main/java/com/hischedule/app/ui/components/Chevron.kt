package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.LocalAppColors

/**
 * 全 App 唯一的尖括号尺寸档位。
 *
 * 以前「箭头」散在五处各写各的：设置行和表单行 30dp、添加课程的下拉 24dp、
 * 课表周次用的是实心三角 22dp、教务导入的返回还是带尾巴的完整箭头。
 * 同一个意思（可以过去 / 可以展开）长成四种样子，放一起就知道不是一套。
 * 现在形状统一成 KeyboardArrow 系列（细折角），尺寸统一取这一档。
 * 描边（outlined）而非实心（filled）：同样的折角，实心版线宽明显粗一档，
 * 在浅灰提示色里像加重了语气；描边版更轻，符合「箭头只是提示，不是内容」。
 */
object ChevronStyle {
    /**
     * 折角与正文齐平的尺寸。
     *
     * 图标是一整块方形画布，折角只占中间一竖条：24dp 的框里折角只有约 11dp 高，
     * 比 bodyLarge 的 14dp 明显小一截；30dp 时折角约 14.6dp，正好和标题一样高。
     * 多出来的空白是透明的，不占视觉重量。
     */
    val Size = 30.dp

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
    val image = when (direction) {
        ChevronDirection.Left -> Icons.AutoMirrored.Outlined.KeyboardArrowLeft
        ChevronDirection.Right -> Icons.AutoMirrored.Outlined.KeyboardArrowRight
        ChevronDirection.Down -> Icons.Outlined.KeyboardArrowDown
        ChevronDirection.Up -> Icons.Outlined.KeyboardArrowUp
    }
    Icon(
        imageVector = image,
        contentDescription = contentDescription,
        tint = if (tint == Color.Unspecified) LocalContentColor.current else tint,
        modifier = modifier.size(size),
    )
}
