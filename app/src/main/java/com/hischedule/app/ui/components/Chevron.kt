package com.hischedule.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.LocalAppColors

/**
 * 全 App 唯一的尖括号尺寸档位。
 *
 * 以前「箭头」散在五处各写各的：设置行和表单行 30dp、添加课程的下拉 24dp、
 * 课表周次用的是实心三角 22dp、教务导入的返回还是带尾巴的完整箭头。
 * 同一个意思（可以过去 / 可以展开）长成四种样子，放一起就知道不是一套。
 * 现在只有这一个入口、一套几何。
 *
 * 形状从 Material 的 KeyboardArrow 换成了自绘折线：那套图标是 24 单位画布里
 * 描边 2 单位，铺到 30dp 就是 2.5dp 的线，比正文和分割线都粗一档，
 * 一列「>」挂在卡片右缘像五颗小钉子。自绘后线宽独立成一个参数，折角尺寸保持不变，
 * 只把线收细——箭头是提示，不是内容。
 */
object ChevronStyle {
    /**
     * 折角与正文齐平的尺寸。
     *
     * 折角本身只占画布中间一条（见下方 ratio），30dp 时折角高约 11.4dp，
     * 和 titleMedium 的字高相当；多出来的空白是透明的，不占视觉重量。
     */
    val Size = 30.dp

    /**
     * 折线线宽。
     *
     * 1.5dp 大约是一根细分割线的粗细，2 倍密度下落在 3 个像素上，边缘靠抗锯齿收圆，
     * 远看是一条线而不是一块面。以前 KeyboardArrow 在这里是 2.5dp，粗了近七成。
     */
    val StrokeWidth = 1.5.dp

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

/** 折角的半长 / 半宽，相对画布短边。取值对齐原来 KeyboardArrow 的折角，只换线宽不换大小。 */
private const val LONG_RATIO = 0.19f
private const val SHORT_RATIO = 0.098f

/** 尖括号朝向。左右会自动跟随 RTL 镜像。 */
enum class ChevronDirection { Left, Right, Down, Up }

/**
 * 统一的尖括号：`>` `<` `v` `^` 只有这一个入口。
 *
 * 只画符号本身，不带点击区域——需要点击时由调用方在外面套 Box / clickable，
 * 这样符号尺寸和点击热区分得开（比如返回键是 40dp 圆钮，里面放 30dp 的符号）。
 *
 * 折线用圆头圆角（[StrokeCap.Round] / [StrokeJoin.Round]）：细线配尖角会在顶点
 * 扎出一根毛刺，圆一下才像一笔画出来的。
 *
 * @param tint 不传时跟随 [LocalContentColor]，和所在文字同色。
 * @param strokeWidth 单独要更轻/更重的地方才传，默认全 App 一档。
 */
@Composable
fun Chevron(
    direction: ChevronDirection,
    modifier: Modifier = Modifier,
    size: Dp = ChevronStyle.Size,
    tint: Color = Color.Unspecified,
    contentDescription: String? = null,
    strokeWidth: Dp = ChevronStyle.StrokeWidth,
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

    Canvas(modifier = modifier.size(size).then(a11y)) {
        val base = this.size.minDimension
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        // 长边是折两下跨出去的那一头（Right 时竖直），短边是顶点探出去的深度。
        val long = base * LONG_RATIO
        val short = base * SHORT_RATIO

        val path = Path()
        when (arrow) {
            ChevronDirection.Right -> {
                path.moveTo(cx - short, cy - long)
                path.lineTo(cx + short, cy)
                path.lineTo(cx - short, cy + long)
            }
            ChevronDirection.Left -> {
                path.moveTo(cx + short, cy - long)
                path.lineTo(cx - short, cy)
                path.lineTo(cx + short, cy + long)
            }
            ChevronDirection.Down -> {
                path.moveTo(cx - long, cy - short)
                path.lineTo(cx, cy + short)
                path.lineTo(cx + long, cy - short)
            }
            ChevronDirection.Up -> {
                path.moveTo(cx - long, cy + short)
                path.lineTo(cx, cy - short)
                path.lineTo(cx + long, cy + short)
            }
        }

        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = strokeWidth.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}
