package com.hischedule.app.ui.welcome

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.LocalWelcomeColors

// 欢迎页艺术件专属尺寸：只属于这一种版式，文件内私有，不扩散成全局 token。

/** 柔光漂移幅度（dp）：极慢呼吸，肉眼几乎察觉不到，但页面「活着」。 */
private val GlowDrift = 7.dp

/** 唯一一团柔光的半径系数（相对屏幕长边）。 */
private const val GlowRadiusFactor = 0.85f

private val CardTilt = -7f
private val CardPadding = 16.dp
private val CellGap = 6.dp
/** L1 浮卡与页面一级卡同层：连续曲率 24dp。 */
private val CardShape = AppRadius.card()
/** HIG Concentric：格子距卡边 [CardPadding]，半径 = 24 − 16 = 8dp，与浮卡同心。 */
private val CellShape = AppRadius.concentric(AppRadius.Card, CardPadding)
private val TileTopBand = 7.dp
private val LiftedOffset = 3.dp

/** 浮卡内迷你课表：5 列 × 4 行。tone 是十二课程色下标，lifted = 被指尖抬起的那一块。 */
private data class BoardCell(
    val col: Int,
    val row: Int,
    val span: Int,
    val tone: Int,
    val lifted: Boolean = false,
)

/**
 * 课程块的落座顺序：从左到右、从上到下（与入场动效的逐块出现一致）。
 * 占据的格子互不重叠，留出的空格就是「空课位」。
 *
 * 以单节为主、只留少量连堂（[span]=2）：用户的课表连堂少、课程多，连堂铺太多就不像了。
 * 连堂是一整块（同色跨两节）；不同块之间上下紧挨的两节强制异色，
 * 免得被看成「同一门课被拆成两块」。
 */
private val WelcomeCourseCells = listOf(
    BoardCell(0, 0, 1, 0),
    BoardCell(0, 2, 1, 2),
    BoardCell(1, 0, 2, 3),          // 连堂：1、2 节
    BoardCell(1, 3, 1, 6),
    BoardCell(2, 1, 1, 4),
    BoardCell(2, 2, 1, 5),
    BoardCell(3, 0, 1, 6),
    BoardCell(3, 2, 2, 0, lifted = true),   // 连堂：3、4 节，抬起的是这一整块
    BoardCell(4, 1, 1, 7),
    BoardCell(4, 3, 1, 1),
)

private const val BoardRows = 4
private const val BoardCols = 5

/**
 * 欢迎页背景：系统分组灰底 + 一团极淡的 Accent 径向柔光（颜色取 [LocalWelcomeColors]）。
 *
 * 用 `Brush.radialGradient` 直接画渐变——渐变本身就是柔的，不需要真实模糊图层，
 * 每帧成本只是一个整屏矩形。柔光极慢往返漂移，离开组合自动停下。
 * 2026-12-17 晚收束：去掉暖纸底与三团彩光，和 App 主体的中性基底对齐。
 */
@Composable
fun WelcomeBackdrop(modifier: Modifier = Modifier) {
    val colors = LocalWelcomeColors.current
    val transition = rememberInfiniteTransition(label = "welcomeGlow")
    val drift = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 13000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "welcomeGlowDrift",
    )
    Canvas(modifier) {
        drawRect(colors.base)
        val w = size.width
        val h = size.height
        val longSide = maxOf(w, h)
        val driftPx = GlowDrift.toPx()
        val d = drift.value
        // 一团很淡的 Accent：压在浮卡背后偏右上，只把画面提透一点，不形成「彩色背景」。
        val cx = w * 0.72f + (d - 0.5f) * driftPx
        val cy = h * 0.26f - (d - 0.5f) * driftPx
        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to colors.glow,
                    0.42f to colors.glow.copy(alpha = colors.glow.alpha * 0.52f),
                    1f to Color.Transparent,
                ),
                center = Offset(cx, cy),
                radius = longSide * GlowRadiusFactor,
            ),
        )
    }
}

/**
 * Hero「周课表浮卡」：倾斜 -7° 的一张圆角卡，里面是 5×4 迷你课表。
 *
 * 课程块用十二课程色的三件套（`body` 作底、`header` 作顶部色带）；空格是极淡的底格；
 * 标了 `lifted` 的那一块会随着 [liftedProgress] 轻轻抬起（脱离卡面一点 + 投影 + 微放大）。
 *
 * @param tileProgress 每块课程块的入场进度（0 = 未出现，1 = 落座），按 [WelcomeCourseCells] 下标。
 */
@Composable
fun WelcomeWeekCard(
    cardWidth: Dp,
    tileProgress: (Int) -> Float,
    liftedProgress: Float,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWelcomeColors.current
    val tones = CourseTones
    BoxWithConstraints(
        modifier = modifier
            .width(cardWidth)
            .rotate(CardTilt)
            .shadow(elevation = 20.dp, shape = CardShape, clip = false)
            .clip(CardShape)
            .background(colors.cardFill)
            .border(AppSpacing.Hairline, colors.cardStroke, CardShape),
    ) {
        val cellWidth = (maxWidth - CardPadding * 2 - CellGap * (BoardCols - 1)) / BoardCols
        val cellHeight = cellWidth * 0.88f
        val boardHeight = CardPadding * 2 + cellHeight * BoardRows + CellGap * (BoardRows - 1)
        Box(Modifier.fillMaxWidth().height(boardHeight)) {
            // 空课位：极淡的底格，先把网格摆出来
            for (row in 0 until BoardRows) {
                for (col in 0 until BoardCols) {
                    Box(
                        modifier = Modifier
                            .offset(
                                x = CardPadding + (cellWidth + CellGap) * col,
                                y = CardPadding + (cellHeight + CellGap) * row,
                            )
                            .size(cellWidth, cellHeight)
                            .clip(CellShape)
                            .background(colors.wellFill),
                    )
                }
            }
            // 课程块：逐块落座，最后抬起的是那一块的「活」感
            WelcomeCourseCells.forEachIndexed { index, cell ->
                val progress = tileProgress(index).coerceIn(0f, 1f)
                val tone = tones[cell.tone % tones.size]
                val lift = if (cell.lifted) liftedProgress.coerceIn(0f, 1f) else 0f
                Box(
                    modifier = Modifier
                        .offset(
                            x = CardPadding + (cellWidth + CellGap) * cell.col,
                            y = CardPadding + (cellHeight + CellGap) * cell.row - LiftedOffset * lift,
                        )
                        .size(
                            width = cellWidth,
                            height = cellHeight * cell.span + CellGap * (cell.span - 1),
                        )
                        .then(
                            if (lift > 0f) {
                                Modifier.shadow(elevation = 10.dp * lift, shape = CellShape, clip = false)
                            } else {
                                Modifier
                            },
                        )
                        .graphicsLayer {
                            // 入场：淡入 + 从 0.84 放大到 1；抬起只放大内容 5%。
                            alpha = progress
                            val scale = 0.84f + 0.16f * progress + 0.05f * lift
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(CellShape),
                ) {
                    Column(Modifier.fillMaxSize().background(tone.body)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(TileTopBand)
                                .background(tone.header),
                        )
                        Box(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * 标题第二行背后的手绘荧光笔划痕：一条微微起伏、圆头的粗笔触，按 [progress] 从左到右画出。
 *
 * 传 `Modifier.matchParentSize()` 让它和标题文字同盒，画在字下面。
 */
@Composable
fun MarkerSwash(progress: Float, modifier: Modifier = Modifier) {
    val color = LocalWelcomeColors.current.swash
    Canvas(modifier) {
        if (progress <= 0f) return@Canvas
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.02f, h * 0.66f)
            cubicTo(w * 0.30f, h * 0.46f, w * 0.64f, h * 0.54f, w * 0.97f, h * 0.56f)
        }
        clipRect(right = w * progress.coerceIn(0f, 1f)) {
            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = 12.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}
