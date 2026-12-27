package com.hischedule.app.ui.design

import androidx.compose.ui.graphics.Color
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
 * 几何取自 Lucide Icons（ISC License，https://lucide.dev；部分源自 Feather，MIT），
 * 只挑本 App 用到的这些，path 数据来自其官方 SVG 源（icons/ 目录下对应 SVG）。
 * 图标名括号里的 `lucide:xxx` 是对应的官方图标名，换图时按它去查。
 *
 * 描边图标统一「只描边不填充」，颜色全部交给 `Icon` 的 `tint`。
 * 图标只有一套描边几何：dock 水滴内的选中态不换图标、不加粗，只靠水滴层着色
 * （`DockInk` 浅黑 / 深白）区分（2026-12-17 用户要求去掉加粗版）。
 */
object AppIcons {

    // ---------------------------------------------------------------- 基础动作

    /** 加号。 */
    val Plus: ImageVector by lazy {
        strokeIcon(
            "plus (lucide:plus)",
            "M5 12h14",
            "M12 5v14",
        )
    }

    /** 减号。 */
    val Minus: ImageVector by lazy {
        strokeIcon(
            "minus (lucide:minus)",
            "M5 12h14",
        )
    }

    /** 关掉 / 清除。 */
    val Close: ImageVector by lazy {
        strokeIcon(
            "close (lucide:x)",
            "M18 6 6 18",
            "m6 6 12 12",
        )
    }

    /** 勾选 / 完成。 */
    val Check: ImageVector by lazy {
        strokeIcon(
            "check (lucide:check)",
            "M20 6 9 17l-5-5",
        )
    }

    /** 课程详情卡右上角的「编辑这门课」（Lucide square-pen，方框 + 铅笔）。 */
    val Edit: ImageVector by lazy {
        strokeIcon(
            "edit (lucide:square-pen)",
            "M12 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7",
            "M18.375 2.625a1 1 0 0 1 3 3l-9.013 9.014a2 2 0 0 1-.853.505l-2.873.84a.5.5 0 0 1-.62-.62l.84-2.873a2 2 0 0 1 .506-.852z",
        )
    }

    /** 「这里还能选」的上下双尖角（Lucide chevrons-up-down）。 */
    val Selector: ImageVector by lazy {
        strokeIcon(
            "selector (lucide:chevrons-up-down)",
            "m7 15 5 5 5-5",
            "m7 9 5-5 5 5",
        )
    }

    /** 顶栏返回键用的带杆左箭头（Lucide arrow-left），和行尾的 [ChevronLeft] 折角不是一回事。 */
    val ArrowLeft: ImageVector by lazy {
        strokeIcon(
            "arrowleft (lucide:arrow-left)",
            "m12 19-7-7 7-7",
            "M19 12H5",
        )
    }

    /**
     * 竖排三点（Lucide ellipsis-vertical）：「更多」菜单的触发符。
     *
     * 官方 SVG 是三个 `<circle cx=12 cy=5/12/19 r=1>`、描边 2dp。[strokeIcon] 只收
     * path 字符串、画不了 circle 元素，所以用两段半圆弧拼出同样的整圆（每段 `a1 1 0 1 0
     * 2 0` 再折回），圆心 / 半径与官方逐点一致——不再用短线段 + 圆头去「像」一个点。
     */
    val MoreVertical: ImageVector by lazy {
        strokeIcon(
            "morevertical (lucide:ellipsis-vertical)",
            "M11 5a1 1 0 1 0 2 0a1 1 0 1 0-2 0",
            "M11 12a1 1 0 1 0 2 0a1 1 0 1 0-2 0",
            "M11 19a1 1 0 1 0 2 0a1 1 0 1 0-2 0",
        )
    }

    /** 退出登录（Lucide log-out）：开门离去的箭头，菜单里的登出项用。 */
    val LogOut: ImageVector by lazy {
        strokeIcon(
            "logout (lucide:log-out)",
            "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4",
            "m16 17 5-5-5-5",
            "M21 12H9",
        )
    }

    // 折角：设置行、表单行共用一套几何（Lucide chevron-*）。
    // 线宽比主图标细一档：折角在 24 网格里只有 12dp 高，2dp 线占 1/6，和 14sp 正文
    // 摆一起偏重。1.5 沿线宽降到笔画占高度 1/8，接近系统导航折角的比例。
    private const val ChevronStroke = 1.5f

    val ChevronLeft: ImageVector by lazy {
        strokeIcon(
            "chevronleft (lucide:chevron-left)",
            "m15 18-6-6 6-6",
            strokeWidth = ChevronStroke,
        )
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon(
            "chevronright (lucide:chevron-right)",
            "m9 18 6-6-6-6",
            strokeWidth = ChevronStroke,
        )
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon(
            "chevrondown (lucide:chevron-down)",
            "m6 9 6 6 6-6",
            strokeWidth = ChevronStroke,
        )
    }

    val ChevronUp: ImageVector by lazy {
        strokeIcon(
            "chevronup (lucide:chevron-up)",
            "m18 15-6-6-6 6",
            strokeWidth = ChevronStroke,
        )
    }

    // 标题行里的折角：几何和上面四个完全一样，只把线宽提到主图标那档 2dp。
    // 为什么需要这一档：1.5 线是配 13~14sp 正文 + 浅灰行的；摆进顶栏和 24sp Bold 的
    // 「第 X 周」、两颗 2dp 圆钮并排时，渲染出来只有 1.25dp，像一根发丝，
    // 同一行里出现两种粗细（用户反馈「周次旁边的折角粗细不统一」）。
    // 别拿它替换行尾折角——行尾还是用细的那档，粗细跟着它身边的字走。
    private const val TitleChevronStroke = 2f

    val ChevronLeftTitle: ImageVector by lazy {
        strokeIcon(
            "chevronlefttitle (lucide:chevron-left)",
            "m15 18-6-6 6-6",
            strokeWidth = TitleChevronStroke,
        )
    }

    val ChevronRightTitle: ImageVector by lazy {
        strokeIcon(
            "chevronrighttitle (lucide:chevron-right)",
            "m9 18 6-6-6-6",
            strokeWidth = TitleChevronStroke,
        )
    }

    val ChevronDownTitle: ImageVector by lazy {
        strokeIcon(
            "chevrondowntitle (lucide:chevron-down)",
            "m6 9 6 6 6-6",
            strokeWidth = TitleChevronStroke,
        )
    }

    val ChevronUpTitle: ImageVector by lazy {
        strokeIcon(
            "chevronuptitle (lucide:chevron-up)",
            "m18 15-6-6-6 6",
            strokeWidth = TitleChevronStroke,
        )
    }

    /** 删除（Lucide trash）。 */
    val Trash: ImageVector by lazy {
        strokeIcon(
            "trash (lucide:trash)",
            "M10 11v6",
            "M14 11v6",
            "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
            "M3 6h18",
            "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
        )
    }

    /** 警告三角（Lucide triangle-exclamation-point）。 */
    val AlertTriangle: ImageVector by lazy {
        strokeIcon(
            "alerttriangle (lucide:triangle-exclamation-point)",
            "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3",
            "M12 9v4",
            "M12 17h.01",
        )
    }

    /** 日历（Lucide calendar）。 */
    val Calendar: ImageVector by lazy {
        strokeIcon(
            "calendar (lucide:calendar)",
            "M8 2v3",
            "M16 2v3",
            "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z",
            "M3 9h18",
        )
    }

    /**
     * 多张日历（Lucide calendars）：前一张完整，后一张从左上角露出边框。
     *
     * 用于「课表管理」——管的是多张课表，比单张的 [Calendar] 更贴切。
     * 官方 SVG 里的 `rect` 已等价展开成圆角矩形 path（rx=2）。
     */
    val Calendars: ImageVector by lazy {
        strokeIcon(
            "calendars (lucide:calendars)",
            "M12 2v2",
            "M15.726 21.01A2 2 0 0 1 14 22H4a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2",
            "M18 2v2",
            "M2 13h2",
            "M8 8h14",
            // rect x=8 y=3 w=14 h=14 rx=2 的 path 等价写法。
            "M10 3H20a2 2 0 0 1 2 2V15a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Z",
        )
    }

    /** 本周 tab：日历 + 六个点（Lucide calendar-days），日期区铺满点，读作「一周的每一天」。 */
    val CalendarDays: ImageVector by lazy {
        strokeIcon(
            "calendardays (lucide:calendar-days)",
            "M8 2v3",
            "M16 2v3",
            "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z",
            "M3 9h18",
            "M8 13h.01",
            "M12 13h.01",
            "M16 13h.01",
            "M8 17h.01",
            "M12 17h.01",
            "M16 17h.01",
        )
    }

    /** 今日 tab：日历 + 勾（Lucide calendar-check），表示「今天这一格已完成 / 今日安排」。 */
    val CalendarCheck: ImageVector by lazy {
        strokeIcon(
            "calendarcheck (lucide:calendar-check)",
            "M8 2v3",
            "M16 2v3",
            "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z",
            "M3 9h18",
            "m9 15 2 2 4-4",
        )
    }

    /**
     * 考试：试卷 + 笔（Lucide file-pen-line）。
     *
     * 以前用 clipboard-check（写字板 + 勾）：勾是「已完成」语义，考试却是还没考的事，
     * 也容易被读成待办清单；换成一页卷子 + 一支笔，直接指向「考试作答」。
     */
    val FilePenLine: ImageVector by lazy {
        strokeIcon(
            "filepenline (lucide:file-pen-line)",
            "M12.5 22H18a2 2 0 0 0 2-2V7l-5-5H6a2 2 0 0 0-2 2v9.5",
            "M14 2v4a2 2 0 0 0 2 2h4",
            "M13.378 15.626a1 1 0 1 0-3.004-3.004l-5.01 5.012a2 2 0 0 0-.506.854l-.837 2.87a.5.5 0 0 0 .62.62l2.87-.837a2 2 0 0 0 .854-.506z",
        )
    }

    /** 空教室：一扇开着的门（Lucide door-open）。门开着 = 这间可用，比整栋教学楼更贴「空教室」。 */
    val DoorOpen: ImageVector by lazy {
        strokeIcon(
            "dooropen (lucide:door-open)",
            "M10 21H2",
            "M10 3H7a2 2 0 0 0-2 2v16",
            "M14 12h.01",
            "M19 21V5a2 2 0 0 0-1.675-1.974l-6.163-1.013A1 1 0 0 0 10 3v18a1 1 0 0 0 1.124.992z",
            "M22 21h-3",
        )
    }

    /** 成绩：柱状图（Lucide chart-column）。成绩是「分数 / 统计」，不是毕业帽。 */
    val ChartColumn: ImageVector by lazy {
        strokeIcon(
            "chartcolumn (lucide:chart-column)",
            "M3 3v16a2 2 0 0 0 2 2h16",
            "M18 17V9",
            "M13 17V5",
            "M8 17v-3",
        )
    }

    /** 用户（Lucide user）。 */
    val User: ImageVector by lazy {
        strokeIcon(
            "user (lucide:user)",
            "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
            "M8 7a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
        )
    }

    /** 地点（Lucide map-pin）。 */
    val MapPin: ImageVector by lazy {
        strokeIcon(
            "mappin (lucide:map-pin)",
            "M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 16 0",
            "M9 10a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
        )
    }

    /** 备注（Lucide sticky-note）。 */
    val Note: ImageVector by lazy {
        strokeIcon(
            "note (lucide:sticky-note)",
            "M21 9a2.4 2.4 0 0 0-.706-1.706l-3.588-3.588A2.4 2.4 0 0 0 15 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2z",
            "M15 3v5a1 1 0 0 0 1 1h5",
        )
    }

    /** 把东西交出去（Lucide upload）：箭头朝上 = 送出去；备份页「导出备份」用它。 */
    val Upload: ImageVector by lazy {
        strokeIcon(
            "upload (lucide:upload)",
            "M12 3v12",
            "m17 8-5-5-5 5",
            "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
        )
    }

    /**
     * 备份与恢复（Lucide database-backup）：整库圆柱 + 回转箭头 = 把整库导出存档 / 从备份取回。
     *
     * 以前用 archive（收纳盒）：盒子读作「归档 / 收纳」，看不出数据进出；
     * 「备份与恢复」管的是整库数据的一进一出，圆柱 + 回转箭头一眼对得上。
     * 官方 SVG 的 ellipse（cx=12 cy=5 rx=9 ry=3）已等价展开成椭圆 path。
     */
    val DatabaseBackup: ImageVector by lazy {
        strokeIcon(
            "databasebackup (lucide:database-backup)",
            "M3 5a9 3 0 1 0 18 0a9 3 0 1 0 -18 0",
            "M3 12a9 3 0 0 0 5 2.69",
            "M21 9.3V5",
            "M3 5v14a9 3 0 0 0 6.47 2.88",
            "M12 12v4h4",
            "M13 20a5 5 0 0 0 9-3 4.5 4.5 0 0 0-4.5-4.5c-1.33 0-2.54.54-3.41 1.41L12 16",
        )
    }

    /** 从一份文件恢复（Lucide rotate-ccw-clock：逆时针箭头 + 时钟）。别拿 [Refresh] 顶替。 */
    val Restore: ImageVector by lazy {
        strokeIcon(
            "restore (lucide:rotate-ccw-clock)",
            "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
            "M3 3v5h5",
            "M12 7v5l4 2",
        )
    }

    /** 刷新 / 同步（Lucide refresh-cw）。 */
    val Refresh: ImageVector by lazy {
        strokeIcon(
            "refresh (lucide:refresh-cw)",
            "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5",
            "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5",
        )
    }

    /** 安全 / 隐私（Lucide shield-check）。 */
    val ShieldCheck: ImageVector by lazy {
        strokeIcon(
            "shieldcheck (lucide:shield-check)",
            "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
            "m9 12 2 2 4-4",
        )
    }

    /** 登录（Lucide log-in）。 */
    val Login: ImageVector by lazy {
        strokeIcon(
            "login (lucide:log-in)",
            "m10 17 5-5-5-5",
            "M15 12H3",
            "M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4",
        )
    }

    /** 开学日期：日历内数字 1（Lucide calendar-1），读作「开学的第一天」，和纯日历的课表管理分开。 */
    val CalendarOne: ImageVector by lazy {
        strokeIcon(
            "calendarone (lucide:calendar-1)",
            "M11 13h1v4",
            "M16 2v3",
            "M3 9h18",
            "M8 2v3",
            "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z",
        )
    }

    /** 「教学周数」：井号（Lucide hash），和右侧「共 20 周」读成同一件事。 */
    val Numbers: ImageVector by lazy {
        strokeIcon(
            "numbers (lucide:hash)",
            "M4 9L20 9",
            "M4 15L20 15",
            "M10 3L8 21",
            "M16 3L14 21",
        )
    }

    /** 时间（Lucide clock）。 */
    val Clock: ImageVector by lazy {
        strokeIcon(
            "clock (lucide:clock)",
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "M12 6v6l4 2",
        )
    }

    /** 可见（Lucide eye）。 */
    val Eye: ImageVector by lazy {
        strokeIcon(
            "eye (lucide:eye)",
            "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0",
            "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
        )
    }

    /** 斜杠眼：隐藏 / 不显示的示意（Lucide eye-off）。「显示非本周课程」关态用 [EyeOff]。 */
    val EyeOff: ImageVector by lazy {
        strokeIcon(
            "eyeoff (lucide:eye-off)",
            "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.8 10.8 0 0 1-1.444 2.49",
            "M14.084 14.158a3 3 0 0 1-4.242-4.242",
            "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143",
            "m2 2 20 20",
        )
    }

    /** 闭眼：密码隐藏态的「不看」（Lucide eye-closed），与 [Eye] 成对。 */
    val EyeClosed: ImageVector by lazy {
        strokeIcon(
            "eyeclosed (lucide:eye-closed)",
            "m15 18-.722-3.25",
            "M2 8a10.645 10.645 0 0 0 20 0",
            "m20 15-1.726-2.05",
            "m4 15 1.726-2.05",
            "m9 18 .722-3.25",
        )
    }

    /** 信息（Lucide info）。 */
    val InfoCircle: ImageVector by lazy {
        strokeIcon(
            "infocircle (lucide:info)",
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "M12 16v-4",
            "M12 8h.01",
        )
    }

    /** 断网 / 网络不可用（Lucide wifi-off）：更新日志拉取失败的空态用。 */
    val WifiOff: ImageVector by lazy {
        strokeIcon(
            "wifioff (lucide:wifi-off)",
            "M12 20h.01",
            "M8.5 16.429a5 5 0 0 1 7 0",
            "M5 12.859a10 10 0 0 1 5.17-2.69",
            "M19 12.859a10 10 0 0 0-2.007-1.523",
            "M2 8.82a15 15 0 0 1 4.177-2.643",
            "M22 8.82a15 15 0 0 0-11.288-3.764",
            "m2 2 20 20",
        )
    }

    /** 白天 / 浅色主题（Lucide sun）。 */
    val Sun: ImageVector by lazy {
        strokeIcon(
            "sun (lucide:sun)",
            "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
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

    /** 上午：地平线上的太阳（Lucide sunrise）。 */
    val Sunrise: ImageVector by lazy {
        strokeIcon(
            "sunrise (lucide:sunrise)",
            "M12 3v6",
            "M16 17a4 4 0 0 0-8 0",
            "m19.07 9.93-1.41 1.41",
            "M2 17h2",
            "M20 17h2",
            "M22 21H2",
            "m4.93 9.93 1.41 1.41",
            "m9 6 3-3 3 3",
        )
    }

    /** 夜晚 / 深色主题（Lucide moon）。 */
    val Moon: ImageVector by lazy {
        strokeIcon(
            "moon (lucide:moon)",
            "M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401",
        )
    }

    /** 触感反馈（Lucide vibrate）：机身两侧波纹 + 中间震动中的手机。 */
    val Vibrate: ImageVector by lazy {
        strokeIcon(
            "vibrate (lucide:vibrate)",
            "m2 8 2 2-2 2 2 2-2 2",
            "m22 8-2 2 2 2-2 2 2 2",
            "M8 5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4a2 2 0 0 1-2-2z",
        )
    }

    /** 通用「设置」入口（Lucide sliders-horizontal）：三条带滑块的横轨。 */
    val SlidersHorizontal: ImageVector by lazy {
        strokeIcon(
            "slidershorizontal (lucide:sliders-horizontal)",
            "M10 5H3",
            "M12 19H3",
            "M14 3v4",
            "M16 17v4",
            "M21 12h-9",
            "M21 19h-5",
            "M21 5h-7",
            "M8 10v4",
            "M8 12H3",
        )
    }

}

// ---------------------------------------------------------------- 构建工具

/**
 * 24 网格、圆头圆角 —— 全 App 图标只有这一种几何语言。
 *
 * 线宽默认 2dp（Lucide 标准主图标）；行尾折角传 1.5f 细一档，理由见下方折角常量。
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
