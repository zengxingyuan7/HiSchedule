package com.hischedule.app.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * 全 App 唯一的图标出处。
 *
 * 什么时候用：所有界面里的图标都从这里取，`Icon(imageVector = AppIcons.Xxx)`。
 * 什么时候别用：不要为了某个页面临时改线宽 / 换一套图标语言 —— 这里只有一种语言：
 * 24 网格、2dp 描边、圆头圆角。几何取自 Lucide Icons（ISC License，
 * https://lucide.dev ），只挑本 App 用到的这些。
 *
 * 描边图标统一「只描边不填充」，颜色全部交给 `Icon` 的 `tint`；
 * 需要实心态的（倒三角）单独用 `fillIcon` 构建，别在调用处改参数。
 */
object AppIcons {

    // ---------------------------------------------------------------- 基础动作

    val Plus: ImageVector by lazy { strokeIcon("plus", "M5 12h14", "M12 5v14") }

    val Minus: ImageVector by lazy { strokeIcon("minus", "M5 12h14") }

    val Close: ImageVector by lazy { strokeIcon("close", "M18 6 6 18", "M6 6l12 12") }

    val Check: ImageVector by lazy { strokeIcon("check", "M20 6 9 17l-5-5") }

    val Dots: ImageVector by lazy {
        strokeIcon(
            "dots",
            circle(5f, 12f, 1f),
            circle(12f, 12f, 1f),
            circle(19f, 12f, 1f),
        )
    }

    val DotsVertical: ImageVector by lazy {
        strokeIcon(
            "dots-vertical",
            circle(12f, 5f, 1f),
            circle(12f, 12f, 1f),
            circle(12f, 19f, 1f),
        )
    }

    /** 「当前值 + 倒三角」里的那颗倒三角（周次下拉），是实心三角，不是折角箭头。 */
    val CaretDown: ImageVector by lazy {
        fillIcon(
            "caret-down",
            "M18 9c.852 0 1.297 .986 .783 1.623l-.076 .084l-6 6c-.375 .376 -.907 .413 " +
                "-1.325 .11l-.1 -.084l-6 -6c-.515 -.637 -.07 -1.623 .783 -1.623z",
        )
    }

    /** 「这里还能选」的上下双尖角（通道选择）。 */
    val Selector: ImageVector by lazy {
        strokeIcon("selector", "m7 15 5 5 5-5", "m7 9 5-5 5 5")
    }

    // 折角：设置行、表单行、返回键共用一套几何（Lucide chevron-*）。

    val ChevronLeft: ImageVector by lazy { strokeIcon("chevron-left", "m15 18-6-6 6-6") }

    val ChevronRight: ImageVector by lazy { strokeIcon("chevron-right", "m9 18 6-6-6-6") }

    val ChevronDown: ImageVector by lazy { strokeIcon("chevron-down", "m6 9 6 6 6-6") }

    val ChevronUp: ImageVector by lazy { strokeIcon("chevron-up", "m18 15-6-6-6 6") }

    val Trash: ImageVector by lazy {
        strokeIcon(
            "trash",
            "M3 6h18",
            "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
            "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
            "M10 11v6",
            "M14 11v6",
        )
    }

    val AlertTriangle: ImageVector by lazy {
        strokeIcon(
            "alert-triangle",
            "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 20h16a2 2 0 0 0 1.73-2Z",
            "M12 9v4",
            "M12 17h.01",
        )
    }

    // ---------------------------------------------------------------- 业务语义

    val Calendar: ImageVector by lazy {
        strokeIcon(
            "calendar",
            "M3 6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
            "M16 2v4",
            "M8 2v4",
            "M3 10h18",
        )
    }

    val CalendarWeek: ImageVector by lazy {
        strokeIcon(
            "calendar-week",
            "M3 6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
            "M16 2v4",
            "M8 2v4",
            "M3 10h18",
            "M8 14h.01",
            "M12 14h.01",
            "M16 14h.01",
            "M8 18h.01",
            "M12 18h.01",
        )
    }

    /** 考试：一张纸 + 一支笔（Lucide square-pen），读作「答题」，不是「列表 / 待办」。 */
    val SquarePen: ImageVector by lazy {
        strokeIcon(
            "square-pen",
            "M12 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7",
            "M18.375 2.625a1 1 0 0 1 3 3l-9.013 9.014a2 2 0 0 1-.853.505l-2.873.84a.5.5 0 0 1-.62-.62" +
                "l.84-2.873a2 2 0 0 1 .505-.853z",
        )
    }

    /** 成绩：柱状图（Lucide chart-column）。成绩是「分数 / 统计」，不是毕业帽。 */
    val ChartColumn: ImageVector by lazy {
        strokeIcon(
            "chart-column",
            "M3 3v16a2 2 0 0 0 2 2h16",
            "M18 17V9",
            "M13 17V5",
            "M8 17v-3",
        )
    }

    val User: ImageVector by lazy {
        strokeIcon(
            "user",
            "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
            circle(12f, 7f, 4f),
        )
    }

    val MapPin: ImageVector by lazy {
        strokeIcon(
            "map-pin",
            "M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 " +
                "20.193 4 14.993 4 10a8 8 0 0 1 16 0",
            circle(12f, 10f, 3f),
        )
    }

    val Note: ImageVector by lazy {
        strokeIcon(
            "note",
            "M16 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h11l5-5V5a2 2 0 0 0-2-2z",
            "M15 3v4a2 2 0 0 0 2 2h4",
        )
    }

    val Refresh: ImageVector by lazy {
        strokeIcon(
            "refresh",
            "M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
            "M3 3v5h5",
            "M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16",
            "M16 16h5v5",
        )
    }

    val ShieldCheck: ImageVector by lazy {
        strokeIcon(
            "shield-check",
            "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 " +
                "1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 " +
                "1 0 0 1 1 1z",
            "m9 12 2 2 4-4",
        )
    }

    val Mail: ImageVector by lazy {
        strokeIcon(
            "mail",
            "M22 6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2z",
            "m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7",
        )
    }

    val Login: ImageVector by lazy {
        strokeIcon(
            "login",
            "M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4",
            "m10 17 5-5-5-5",
            "M15 12H3",
        )
    }

    val School: ImageVector by lazy {
        strokeIcon(
            "school",
            "M21.42 10.922a1 1 0 0 0-.019-1.838L12.83 5.18a2 2 0 0 0-1.66 0L2.6 9.084a1 1 0 " +
                "0 0 0 1.832l8.57 3.908a2 2 0 0 0 1.66 0z",
            "M22 10v6",
            "M6 12.5V16a6 3 0 0 0 12 0v-3.5",
        )
    }

    val Flag: ImageVector by lazy {
        strokeIcon(
            "flag",
            "M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z",
            "M4 22v-7",
        )
    }

    /** 「教学周数」：带序号的列表，比井号更像「周次序列」。 */
    val ListOrdered: ImageVector by lazy {
        strokeIcon(
            "list-ordered",
            "M10 6h11",
            "M10 12h11",
            "M10 18h11",
            "M4 6h1v4",
            "M4 10h2",
            "M6 18H4c0-1 2-2 2-3s-1-1.5-2-1",
        )
    }

    val Clock: ImageVector by lazy {
        strokeIcon("clock", circle(12f, 12f, 10f), "M12 6v6l4 2")
    }

    val Eye: ImageVector by lazy {
        strokeIcon(
            "eye",
            "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 " +
                "10.75 10.75 0 0 1-19.876 0",
            circle(12f, 12f, 3f),
        )
    }

    val BellRinging: ImageVector by lazy {
        strokeIcon(
            "bell-ringing",
            "M10.268 21a2 2 0 0 0 3.464 0",
            "M22 8c0-2.3-.8-4.3-2-6",
            "M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 18 12.499 " +
                "18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326",
            "M4 2C2.8 3.7 2 5.7 2 8",
        )
    }

    val InfoCircle: ImageVector by lazy {
        strokeIcon(
            "info-circle",
            circle(12f, 12f, 10f),
            "M12 16v-4",
            "M12 8h.01",
        )
    }

    val Sun: ImageVector by lazy {
        strokeIcon(
            "sun",
            circle(12f, 12f, 4f),
            "M12 2v2",
            "M12 20v2",
            "m4.93 4.93 1.41 1.41",
            "m17.66 17.66 1.41 1.41",
            "M2 12h2",
            "M20 12h2",
            "m6.34 17.66-1.41 1.41",
            "m19.07 4.93-1.41 1.41",
        )
    }

    /** 上午：地平线上的半轮太阳 + 一支向上的箭头。 */
    val Sunrise: ImageVector by lazy {
        strokeIcon(
            "sunrise",
            "M12 2v8",
            "m4.93 10.93 1.41 1.41",
            "M2 18h2",
            "M20 18h2",
            "m19.07 10.93-1.41 1.41",
            "M22 22H2",
            "m8 6 4-4 4 4",
            "M16 18a4 4 0 0 0-8 0",
        )
    }

    val Moon: ImageVector by lazy {
        strokeIcon(
            "moon",
            "M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z",
        )
    }
}

// ---------------------------------------------------------------- 构建工具

/** 24 网格、2dp 描边、圆头圆角 —— 全 App 图标只有这一种线。 */
private fun strokeIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        paths.forEach { path ->
            addPath(
                pathData = addPathNodes(path),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

/** 实心图标（倒三角），不描边。 */
private fun fillIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        paths.forEach { path ->
            addPath(
                pathData = addPathNodes(path),
                pathFillType = PathFillType.EvenOdd,
                fill = SolidColor(Color.Black),
            )
        }
    }.build()

private fun circle(cx: Float, cy: Float, r: Float): String =
    "M$cx $cy" + "m" + (-r) + " 0" +
        "a$r $r 0 1 0 " + (2 * r) + " 0" +
        "a$r $r 0 1 0 " + (-2 * r) + " 0"
