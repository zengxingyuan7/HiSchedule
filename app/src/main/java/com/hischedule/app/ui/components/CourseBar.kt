package com.hischedule.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppRadius
import kotlin.math.roundToInt

/**
 * 课程色带宽度。
 *
 * 5dp 在有些密度下是 17.5px，内缘正好压在半个像素上，抗锯齿会把那条边抹成一条淡色细线
 * （看着像白边）。所以真正取宽度时一律 `roundToInt()` 取整像素。
 */
internal val CourseBarWidth: Dp = 5.dp

/**
 * 弯尾圆弧半径 = 卡片圆角半径 × 这个倍数。
 *
 * 必须是大于 1 的数：弧比卡片圆角平缓，色带才会越走越往外偏、被圆角裁细到消失。
 * 越接近 1，色带贴得越紧、弯得越久才消失；越大，越早离开卡片、尾巴越短。
 */
private const val BAR_TAIL_RADIUS_SCALE = 1.35f

/** 弯尾扫过的角度：画到整条完全越出卡片为止，多画的部分反正会被裁掉。 */
private const val BAR_TAIL_SWEEP = 80f

/**
 * 卡片左缘的课程色带：中间贴边笔直，两端各接一段**比卡片圆角更平缓**的弧。
 *
 * 为什么不用一条 `drawRect`：矩形的上下两端会被卡片圆角切出一个和圆弧对不齐的直角，
 * 放大看就是「色带没走到头」或「多出一个小方块」。这里的弧越走越往外偏，被卡片
 * 自己的圆角裁得越来越细，最后收成尖消失在边界上——纯几何，不用透明度渐变。
 *
 * 前提：**调用方已经按同一个圆角裁切了卡片**（`Surface(shape = RoundedCornerShape(...))`
 * 或 `Modifier.clip(...)`），弯尾伸出卡片的那一段靠这层裁切去掉。没裁的话会看到弧线
 * 探出卡片外。
 *
 * 什么时候用：白卡上「这门课是哪个颜色」的纵向标识（今日页焦点卡、课程详情卡）。
 * 什么时候别用：课表格子里的色带（横的，格子太小，弯尾没有落点）、玻璃表面。
 *
 * 注意：弯尾按四分之一圆弧半径推导，与 [AppRadius.card] 的连续曲率不再同心；
 * 当前无调用点，若日后复用须先改成「色带与卡片 `Outline` 求交（`Path.op(Intersect)`）」。
 */
fun Modifier.courseBarBand(
    color: Color,
    width: Dp = CourseBarWidth,
    radius: Dp = AppRadius.Card,
): Modifier = drawWithCache {
    // 轮廓只跟尺寸、圆角、线宽有关，缓存在这一层：卡片尺寸不变时不再重建 Path。
    val area = courseBarArea(
        density = this,
        size = size,
        cornerRadius = radius.toPx(),
        width = width,
    )
    onDrawBehind { drawPath(path = area, color = color) }
}

/**
 * 色带覆盖的区域（实心轮廓，不是描边）。
 *
 * 做法是画一条中心线（直段 + 两端弯尾），再用 `Paint.getFillPath` 按线宽描粗成实心——
 * 和 Compose 的 `drawPath(Stroke)` 是同一套光栅规则，所以两处看起来一致。
 */
internal fun courseBarArea(
    density: Density,
    size: Size,
    cornerRadius: Float,
    width: Dp = CourseBarWidth,
): Path {
    val barWidth = with(density) { width.toPx().roundToInt().toFloat() }
    val r = cornerRadius
    // 外缘往卡片外多探 1px：边界完全交给卡片裁切，色带自己的抗锯齿不参与。
    val outerEdge = -1f
    val centerX = outerEdge + barWidth / 2f
    // 弯尾半径比圆角大：圆心与直段相切于 (centerX, r)，往右偏一个弯尾半径。
    val tailRadius = r * BAR_TAIL_RADIUS_SCALE
    val ovalSize = Size(tailRadius * 2f, tailRadius * 2f)

    val centerline = Path()
    // 上弯尾：从弧尾倒着画回直段起点 (centerX, r)，接上直段。
    centerline.arcTo(
        Rect(Offset(centerX, r - tailRadius), ovalSize),
        180f + BAR_TAIL_SWEEP,
        -BAR_TAIL_SWEEP,
        true,
    )
    // 直段：贴左边缘，从上圆角起点走到下圆角起点。
    centerline.lineTo(centerX, size.height - r)
    // 下弯尾：往下拐出去。
    centerline.arcTo(
        Rect(Offset(centerX, size.height - r - tailRadius), ovalSize),
        180f,
        -BAR_TAIL_SWEEP,
        false,
    )

    // 描边 → 实心轮廓。
    val area = android.graphics.Path()
    android.graphics.Paint().apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = barWidth
        strokeJoin = android.graphics.Paint.Join.ROUND
    }.getFillPath(centerline.asAndroidPath(), area)
    return area.asComposePath()
}
