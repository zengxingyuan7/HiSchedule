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
 * 24 网格、圆头圆角；线宽主图标 2dp、行尾折角 1.5dp（细一档的辅助符号）。
 * 几何取自 Tabler Icons（MIT License，
 * https://tabler.io/icons ），只挑本 App 用到的这些，path 数据来自其官方 SVG 源。
 *
 * 描边图标统一「只描边不填充」，颜色全部交给 `Icon` 的 `tint`；
 * 需要实心态的（倒三角）单独用 `fillIcon` 构建，别在调用处改参数。
 */
object AppIcons {

    // ---------------------------------------------------------------- 基础动作

    val Plus: ImageVector by lazy { strokeIcon("plus", "M12 5l0 14", "M5 12l14 0") }

    val Minus: ImageVector by lazy { strokeIcon("minus", "M5 12l14 0") }

    val Close: ImageVector by lazy { strokeIcon("close", "M18 6l-12 12", "M6 6l12 12") }

    val Check: ImageVector by lazy { strokeIcon("check", "M5 12l5 5l10 -10") }

    /** 课程详情卡右上角的「编辑这门课」（Tabler edit，方框 + 铅笔）。 */
    val Edit: ImageVector by lazy {
        strokeIcon(
            "edit",
            "M7 7h-1a2 2 0 0 0 -2 2v9a2 2 0 0 0 2 2h9a2 2 0 0 0 2 -2v-1",
            "M20.385 6.585a2.1 2.1 0 0 0 -2.97 -2.97l-8.415 8.385v3h3l8.385 -8.415z",
            "M16 5l3 3",
        )
    }

    val Dots: ImageVector by lazy {
        strokeIcon(
            "dots",
            "M4 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M18 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        )
    }

    val DotsVertical: ImageVector by lazy {
        strokeIcon(
            "dots-vertical",
            "M11 12a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M11 19a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
            "M11 5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        )
    }

    /** 「这里还能选」的上下双尖角（通道选择）。 */
    val Selector: ImageVector by lazy {
        strokeIcon("selector", "M8 9l4 -4l4 4", "M16 15l-4 4l-4 -4")
    }

    /** 顶栏返回键用的带杆左箭头（Tabler arrow-left），和行尾的 [ChevronLeft] 折角不是一回事。 */
    val ArrowLeft: ImageVector by lazy {
        strokeIcon("arrow-left", "M5 12l14 0", "M5 12l6 6", "M5 12l6 -6")
    }

    // 折角：设置行、表单行共用一套几何（Tabler chevron-*）。
    // 线宽比主图标细一档：折角在 24 网格里只有 12dp 高，2dp 线占 1/6，和 14sp 正文
    // 摆一起偏重。1.5 沿线宽降到笔画占高度 1/8，接近系统导航折角的比例。
    private const val ChevronStroke = 1.5f

    val ChevronLeft: ImageVector by lazy {
        strokeIcon("chevron-left", "M15 6l-6 6l6 6", strokeWidth = ChevronStroke)
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("chevron-right", "M9 6l6 6l-6 6", strokeWidth = ChevronStroke)
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("chevron-down", "M6 9l6 6l6 -6", strokeWidth = ChevronStroke)
    }

    val ChevronUp: ImageVector by lazy {
        strokeIcon("chevron-up", "M6 15l6 -6l6 6", strokeWidth = ChevronStroke)
    }

    // 标题行里的折角：几何和上面四个完全一样，只把线宽提到主图标那档 2dp。
    // 为什么需要这一档：1.5 线是配 13~14sp 正文 + 浅灰行的；摆进顶栏和 24sp Bold 的
    // 「第 X 周」、两颗 2dp 圆钮并排时，渲染出来只有 1.25dp，像一根发丝，
    // 同一行里出现两种粗细（用户反馈「周次旁边的折角粗细不统一」）。
    // 别拿它替换行尾折角——行尾还是用细的那档，粗细跟着它身边的字走。
    private const val TitleChevronStroke = 2f

    val ChevronLeftTitle: ImageVector by lazy {
        strokeIcon("chevron-left-title", "M15 6l-6 6l6 6", strokeWidth = TitleChevronStroke)
    }

    val ChevronRightTitle: ImageVector by lazy {
        strokeIcon("chevron-right-title", "M9 6l6 6l-6 6", strokeWidth = TitleChevronStroke)
    }

    val ChevronDownTitle: ImageVector by lazy {
        strokeIcon("chevron-down-title", "M6 9l6 6l6 -6", strokeWidth = TitleChevronStroke)
    }

    val ChevronUpTitle: ImageVector by lazy {
        strokeIcon("chevron-up-title", "M6 15l6 -6l6 6", strokeWidth = TitleChevronStroke)
    }

    val Trash: ImageVector by lazy {
        strokeIcon(
            "trash",
            "M4 7l16 0",
            "M10 11l0 6",
            "M14 11l0 6",
            "M5 7l1 12a2 2 0 0 0 2 2h8a2 2 0 0 0 2 -2l1 -12",
            "M9 7v-3a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v3",
        )
    }

    val AlertTriangle: ImageVector by lazy {
        strokeIcon(
            "alert-triangle",
            "M12 9v4",
            "M10.363 3.591l-8.106 13.534a1.914 1.914 0 0 0 1.636 2.871h16.214" +
                "a1.914 1.914 0 0 0 1.636 -2.87l-8.106 -13.536a1.914 1.914 0 0 0 -3.274 0",
            "M12 16h.01",
        )
    }

    // ---------------------------------------------------------------- 业务语义

    val Calendar: ImageVector by lazy {
        strokeIcon(
            "calendar",
            "M4 7a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12",
            "M16 3v4",
            "M8 3v4",
            "M4 11h16",
        )
    }

    val CalendarWeek: ImageVector by lazy {
        strokeIcon(
            "calendar-week",
            "M4 7a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12",
            "M16 3v4",
            "M8 3v4",
            "M4 11h16",
            "M7 14h.013",
            "M10.01 14h.005",
            "M13.01 14h.005",
            "M16.015 14h.005",
            "M13.015 17h.005",
            "M7.01 17h.005",
            "M10.01 17h.005",
        )
    }

    /** 今日 tab：日历 + 一个小方块（Tabler calendar-event），表示「今天这一格」。 */
    val CalendarEvent: ImageVector by lazy {
        strokeIcon(
            "calendar-event",
            "M4 7a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2l0 -12",
            "M16 3l0 4",
            "M8 3l0 4",
            "M4 11l16 0",
            "M8 15h2v2h-2l0 -2",
        )
    }

    /** 考试：写字板 + 勾（Tabler clipboard-check），读作「答卷 / 核对」，不是「编辑文档」。 */
    val ClipboardCheck: ImageVector by lazy {
        strokeIcon(
            "clipboard-check",
            "M9 5h-2a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-12a2 2 0 0 0 -2 -2h-2",
            "M9 5a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2a2 2 0 0 1 -2 2h-2a2 2 0 0 1 -2 -2",
            "M9 14l2 2l4 -4",
        )
    }

    /**
     * 空教室：一栋教学楼（Tabler building）。
     *
     * 原来用的是「门」（Tabler door）。门本身没画错，但它的轮廓是「竖长圆角框 + 框内一点」，
     * 和旁边「考试」的清单板是同一个形状——三个入口在 20dp 下变成两个方框加一张柱状图，
     * 只能靠下面的文字区分。换成一栋带窗格的楼：轮廓是「窗格 + 底座横线」，
     * 与清单板（框）、柱状图（条）互不混淆，而且这个入口点进去本来就是按楼栋列空教室。
     */
    val Building: ImageVector by lazy {
        strokeIcon(
            "building",
            "M3 21l18 0",
            "M5 21v-16a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v16",
            "M9 8l1 0",
            "M9 12l1 0",
            "M9 16l1 0",
            "M14 8l1 0",
            "M14 12l1 0",
            "M14 16l1 0",
        )
    }

    /** 成绩：柱状图（Tabler chart-column）。成绩是「分数 / 统计」，不是毕业帽。 */
    val ChartColumn: ImageVector by lazy {        strokeIcon(
            "chart-column",
            "M4 20h3",
            "M17 20h3",
            "M10.5 20h3",
            "M4 16h3",
            "M17 16h3",
            "M10.5 16h3",
            "M4 12h3",
            "M17 12h3",
            "M10.5 12h3",
            "M4 8h3",
            "M17 8h3",
            "M4 4h3",
        )
    }

    val User: ImageVector by lazy {
        strokeIcon(
            "user",
            "M8 7a4 4 0 1 0 8 0a4 4 0 0 0 -8 0",
            "M6 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2",
        )
    }

    val MapPin: ImageVector by lazy {
        strokeIcon(
            "map-pin",
            "M9 11a3 3 0 1 0 6 0a3 3 0 0 0 -6 0",
            "M17.657 16.657l-4.243 4.243a2 2 0 0 1 -2.827 0l-4.244 -4.243a8 8 0 1 1 11.314 0",
        )
    }

    val Note: ImageVector by lazy {
        strokeIcon(
            "note",
            "M13 20l7 -7",
            "M13 20v-6a1 1 0 0 1 1 -1h6v-7a2 2 0 0 0 -2 -2h-12a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h7",
        )
    }

    /** 取回并保存到本机（教务「获取课表」胶囊）。「正在转」的状态用 [Refresh]，别混。 */
    val Download: ImageVector by lazy {
        strokeIcon(
            "download",
            "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2",
            "M7 11l5 5l5 -5",
            "M12 4l0 12",
        )
    }

    /**
     * 把东西交出去（完整备份「导出」）。
     *
     * 与 [Download] 是一对：箭头朝上 = 送出去，朝下 = 收进来。两者都带底座，
     * 一眼能认出是「文件」而不是「云」。
     */
    val Upload: ImageVector by lazy {
        strokeIcon(
            "upload",
            "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2 -2v-2",
            "M7 9l5 -5l5 5",
            "M12 4l0 12",
        )
    }

    /** 从一份文件恢复（「从备份恢复」）。循环箭头 = 回到之前的状态，别拿 [Refresh] 顶替。 */
    val Restore: ImageVector by lazy {
        strokeIcon(
            "restore",
            "M3.06 13a9 9 0 1 0 .49 -4.4",
            "M3 4.05v4.95h4.95",
            "M12 7.5v4.75h4",
        )
    }

    val Refresh: ImageVector by lazy {
        strokeIcon(
            "refresh",
            "M20 11a8.1 8.1 0 0 0 -15.5 -2m-.5 -4v4h4",
            "M4 13a8.1 8.1 0 0 0 15.5 2m.5 4v-4h-4",
        )
    }

    val ShieldCheck: ImageVector by lazy {
        strokeIcon(
            "shield-check",
            "M11.46 20.846a12 12 0 0 1 -7.96 -14.846a12 12 0 0 0 8.5 -3a12 12 0 0 0 8.5 3" +
                "a12 12 0 0 1 -.09 7.06",
            "M15 19l2 2l4 -4",
        )
    }

    val Mail: ImageVector by lazy {
        strokeIcon(
            "mail",
            "M3 7a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10",
            "M3 7l9 6l9 -6",
        )
    }

    val Login: ImageVector by lazy {
        strokeIcon(
            "login",
            "M15 8v-2a2 2 0 0 0 -2 -2h-7a2 2 0 0 0 -2 2v12a2 2 0 0 0 2 2h7a2 2 0 0 0 2 -2v-2",
            "M21 12h-13l3 -3",
            "M11 15l-3 -3",
        )
    }

    val School: ImageVector by lazy {
        strokeIcon(
            "school",
            "M22 9l-10 -4l-10 4l10 4l10 -4v6",
            "M6 10.6v5.4a6 3 0 0 0 12 0v-5.4",
        )
    }

    /** 开学日期：日历 + 一颗星（Tabler calendar-star），星标指「特殊日子」，和纯日历的课表管理分开。 */
    val CalendarStar: ImageVector by lazy {
        strokeIcon(
            "calendar-star",
            "M11 21h-5a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2h12a2 2 0 0 1 2 2v3.5",
            "M16 3v4",
            "M8 3v4",
            "M4 11h11",
            "M17.8 20.817l-2.172 1.138a.392 .392 0 0 1 -.568 -.41l.415 -2.411l-1.757 -1.707" +
                "a.389 .389 0 0 1 .217 -.665l2.428 -.352l1.086 -2.193a.392 .392 0 0 1 .702 0" +
                "l1.086 2.193l2.428 .352a.39 .39 0 0 1 .217 .665l-1.757 1.707l.414 2.41" +
                "a.39 .39 0 0 1 -.567 .411l-2.172 -1.138",
        )
    }

    /** 「教学周数」：纯数字（Tabler numbers），和右侧「共 20 周」读成同一件事。 */
    val Numbers: ImageVector by lazy {
        strokeIcon(
            "numbers",
            "M8 10v-7l-2 2",
            "M6 16a2 2 0 1 1 4 0c0 .591 -.601 1.46 -1 2l-3 3h4",
            "M15 14a2 2 0 1 0 2 -2a2 2 0 1 0 -2 -2",
            "M6.5 10h3",
        )
    }

    val Clock: ImageVector by lazy {
        strokeIcon(
            "clock",
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
            "M12 7v5l3 3",
        )
    }

    val Eye: ImageVector by lazy {
        strokeIcon(
            "eye",
            "M10 12a2 2 0 1 0 4 0a2 2 0 0 0 -4 0",
            "M21 12c-2.4 4 -5.4 6 -9 6c-3.6 0 -6.6 -2 -9 -6c2.4 -4 5.4 -6 9 -6c3.6 0 6.6 2 9 6",
        )
    }

    /** 斜杠眼：不可见 / 隐藏的示意（Tabler eye-off）。开关的「不看」关态用 [EyeClosed]。 */
    val EyeOff: ImageVector by lazy {
        strokeIcon(
            "eye-off",
            "M10.585 10.587a2 2 0 0 0 2.829 2.828",
            "M16.681 16.673a8.717 8.717 0 0 1 -4.681 1.327c-3.6 0 -6.6 -2 -9 -6c1.272 -2.12 2.712 -3.678 4.32 -4.674m2.86 -1.146a9.055 9.055 0 0 1 1.82 -.18c3.6 0 6.6 2 9 6c-.666 1.11 -1.379 2.067 -2.138 2.87",
            "M3 3l18 18",
        )
    }

    /**
     * 闭眼：开关关闭态的「暂时不看」示意（Tabler eye-closed，v2.9 新增），与 [Eye] 成对。
     *
     * 和 [EyeOff] 的区别：这里是同一只眼睛的睁/闭两态，几何同源；斜杠眼多一道斜杠，
     * 读成「不可见 / 禁用」。「显示非本周课程」这类"关掉只是不看、内容还在"的开关用它。
     */
    val EyeClosed: ImageVector by lazy {
        strokeIcon(
            "eye-closed",
            "M21 9c-2.4 2.667 -5.4 4 -9 4c-3.6 0 -6.6 -1.333 -9 -4",
            "M3 15l2.5 -3.8",
            "M21 14.976l-2.492 -3.776",
            "M9 17l.5 -4",
            "M15 17l-.5 -4",
        )
    }

    val BellRinging: ImageVector by lazy {
        strokeIcon(
            "bell-ringing",
            "M10 5a2 2 0 0 1 4 0a7 7 0 0 1 4 6v3a4 4 0 0 0 2 3h-16a4 4 0 0 0 2 -3v-3a7 7 0 0 1 4 -6",
            "M9 17v1a3 3 0 0 0 6 0v-1",
            "M21 6.727a11.05 11.05 0 0 0 -2.794 -3.727",
            "M3 6.727a11.05 11.05 0 0 1 2.792 -3.727",
        )
    }

    /** 静音铃：提醒全关时的示意，与 [BellRinging] 成对。 */
    val BellOff: ImageVector by lazy {
        strokeIcon(
            "bell-off",
            "M9.346 5.353c.21 -.129 .428 -.246 .654 -.353a2 2 0 1 1 4 0a7 7 0 0 1 4 6v3m-1 3h-13a4 4 0 0 0 2 -3v-3a6.996 6.996 0 0 1 1.273 -3.707",
            "M9 17v1a3 3 0 0 0 6 0v-1",
            "M3 3l18 18",
        )
    }

    val InfoCircle: ImageVector by lazy {
        strokeIcon(
            "info-circle",
            "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0",
            "M12 9h.01",
            "M11 12h1v4h1",
        )
    }

    val Sun: ImageVector by lazy {
        strokeIcon(
            "sun",
            "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
            "M3 12h1m8 -9v1m8 8h1m-9 8v1m-6.4 -15.4l.7 .7m12.1 -.7l-.7 .7" +
                "m0 11.4l.7 .7m-12.1 -.7l-.7 .7",
        )
    }

    /** 上午：地平线上的半轮太阳 + 一支向上的箭头。 */
    val Sunrise: ImageVector by lazy {
        strokeIcon(
            "sunrise",
            "M3 17h1m16 0h1m-15.4 -6.4l.7 .7m12.1 -.7l-.7 .7m-9.7 5.7a4 4 0 0 1 8 0",
            "M3 21l18 0",
            "M12 9v-6l3 3m-6 0l3 -3",
        )
    }

    val Moon: ImageVector by lazy {
        strokeIcon(
            "moon",
            "M12 3c.132 0 .263 0 .393 0a7.5 7.5 0 0 0 7.92 12.446" +
                "a9 9 0 1 1 -8.313 -12.454l0 .008",
        )
    }

    // ---------------------------------------------------------------- 实心态（tab 水滴选中）
    // 这三颗与上面的描边版成对：dock 的水滴采样层被 tint 成黑色，只在选中那一格可见。
    // NavIcon 读到 LocalLiquidBottomTabDropLayer=true 时换成这里的实心几何，
    // 于是「水滴盖住的图标变填充、滑走后回描边」。其余界面仍用描边版。

    val SunFilled: ImageVector by lazy {
        fillIcon(
            "sun-filled",
            "M12 19a1 1 0 0 1 .993 .883l.007 .117v1a1 1 0 0 1 -1.993 .117l-.007 -.117v-1a1 1 0 0 1 1 -1z",
            "M18.313 16.91l.094 .083l.7 .7a1 1 0 0 1 -1.32 1.497l-.094 -.083l-.7 -.7" +
                "a1 1 0 0 1 1.218 -1.567l.102 .07z",
            "M7.007 16.993a1 1 0 0 1 .083 1.32l-.083 .094l-.7 .7a1 1 0 0 1 -1.497 -1.32" +
                "l.083 -.094l.7 -.7a1 1 0 0 1 1.414 0z",
            "M4 11a1 1 0 0 1 .117 1.993l-.117 .007h-1a1 1 0 0 1 -.117 -1.993l.117 -.007h1z",
            "M21 11a1 1 0 0 1 .117 1.993l-.117 .007h-1a1 1 0 0 1 -.117 -1.993l.117 -.007h1z",
            "M6.213 4.81l.094 .083l.7 .7a1 1 0 0 1 -1.32 1.497l-.094 -.083l-.7 -.7" +
                "a1 1 0 0 1 1.217 -1.567l.102 .07z",
            "M19.107 4.893a1 1 0 0 1 .083 1.32l-.083 .094l-.7 .7a1 1 0 0 1 -1.497 -1.32" +
                "l.083 -.094l.7 -.7a1 1 0 0 1 1.414 0z",
            "M12 2a1 1 0 0 1 .993 .883l.007 .117v1a1 1 0 0 1 -1.993 .117l-.007 -.117v-1a1 1 0 0 1 1 -1z",
            "M12 7a5 5 0 1 1 -4.995 5.217l-.005 -.217l.005 -.217a5 5 0 0 1 4.995 -4.783z",
        )
    }

    val UserFilled: ImageVector by lazy {
        fillIcon(
            "user-filled",
            "M12 2a5 5 0 1 1 -5 5l.005 -.217a5 5 0 0 1 4.995 -4.783z",
            "M14 14a5 5 0 0 1 5 5v1a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-1a5 5 0 0 1 5 -5h4z",
        )
    }

    val CalendarWeekFilled: ImageVector by lazy {
        fillIcon(
            "calendar-week-filled",
            "M16 2c.183 0 .355 .05 .502 .135l.033 .02c.28 .177 .465 .49 .465 .845v1h1" +
                "a3 3 0 0 1 2.995 2.824l.005 .176v12a3 3 0 0 1 -2.824 2.995l-.176 .005h-12" +
                "a3 3 0 0 1 -2.995 -2.824l-.005 -.176v-12a3 3 0 0 1 2.824 -2.995l.176 -.005h1v-1" +
                "a1 1 0 0 1 .514 -.874l.093 -.046l.066 -.025l.1 -.029l.107 -.019l.12 -.007" +
                "q .083 0 .161 .013l.122 .029l.04 .012l.06 .023c.328 .135 .568 .44 .61 .806" +
                "l.007 .117v1h6v-1a1 1 0 0 1 1 -1m3 7h-14v9.625c0 .705 .386 1.286 .883 1.366" +
                "l.117 .009h12c.513 0 .936 -.53 .993 -1.215l.007 -.16z",
            "M9.015 13a1 1 0 0 1 -1 1a1.001 1.001 0 1 1 -.005 -2c.557 0 1.005 .448 1.005 1",
            "M13.015 13a1 1 0 0 1 -1 1a1.001 1.001 0 1 1 -.005 -2c.557 0 1.005 .448 1.005 1",
            "M17.02 13a1 1 0 0 1 -1 1a1.001 1.001 0 1 1 -.005 -2c.557 0 1.005 .448 1.005 1",
            "M12.02 15a1 1 0 0 1 0 2a1.001 1.001 0 1 1 -.005 -2z",
            "M9.015 16a1 1 0 0 1 -1 1a1.001 1.001 0 1 1 -.005 -2c.557 0 1.005 .448 1.005 1",
        )
    }

    /** 今日 tab 水滴内：Tabler calendar-event 填充版，实心日历 + EvenOdd 挖出的方块。 */
    val CalendarEventFilled: ImageVector by lazy {
        fillIcon(
            "calendar-event-filled",
            "M16 2a1 1 0 0 1 .993 .883l.007 .117v1h1a3 3 0 0 1 2.995 2.824l.005 .176v12" +
                "a3 3 0 0 1 -2.824 2.995l-.176 .005h-12a3 3 0 0 1 -2.995 -2.824l-.005 -.176v-12" +
                "a3 3 0 0 1 2.824 -2.995l.176 -.005h1v-1a1 1 0 0 1 1.993 -.117l.007 .117v1h6v-1" +
                "a1 1 0 0 1 1 -1m3 8h-14v8.625c0 .705 .386 1.286 .883 1.366l.117 .009h12" +
                "c.513 0 .936 -.53 .993 -1.215l.007 -.16zm-9 4a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-2" +
                "a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1z",
        )
    }
}

// ---------------------------------------------------------------- 构建工具

/**
 * 24 网格、圆头圆角 —— 全 App 图标只有这一种几何语言。
 *
 * 线宽默认 2dp（主图标）；行尾折角传 1.5f 细一档，理由见 [AppIcons.ChevronStroke]。
 */
private fun strokeIcon(
    name: String,
    vararg paths: String,
    strokeWidth: Float = 2f,
): ImageVector =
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
                strokeLineWidth = strokeWidth,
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
