package com.hischedule.app.ui.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.RoundedRectangle
import com.kyant.shapes.UnevenRoundedRectangle

/**
 * 设计 token：全 App 只此一份数值。
 *
 * 为什么要有这一层：界面里的 8dp / 12dp / 13sp 原来散落在几十个文件里各写各的，
 * 改一次间距要全仓搜数字，人（和 AI）加新页面时会顺手再发明一个 11.5sp、一个 14dp。
 * 从那以后「同一层的东西不一样高」就成了常态。
 *
 * 规矩：
 * - 写界面时**先从这三个对象里取值**，取不到再看是不是该补一档，而不是就地写数字。
 * - 只有「这个数值只属于某个组件本身」时（例如壳体的圆角、胶囊的直径）才允许在
 *   组件内部写常量，并且必须 `private`，不让它扩散到调用处。
 * - 新增一档数值 = 改设计规范，要有理由，并且同步更新 `docs/UI_STYLE.md`。
 */

/** 间距。命名按档位而不是用途，避免「这个 16 到底算卡内还是卡间」的争论。 */
object AppSpacing {
    /** 一物理像素级：分割线、描边。 */
    val Hairline = 1.dp

    /** 4dp：图标与文字之间那一档最小的呼吸。 */
    val Xs = 4.dp

    /** 8dp：同一组内元素之间。 */
    val Sm = 8.dp

    /** 12dp：卡片之间、段落之间。 */
    val Md = 12.dp

    /** 16dp：页面左右留白、卡片内左右缩进。 */
    val Lg = 16.dp

    /** 20dp：一组内容与下一组之间的空档。 */
    val Xl = 20.dp

    /** 28dp：页面底部留白。 */
    val Xxl = 28.dp
}

/**
 * 圆角体系，按 Apple HIG（WWDC25 #356「Get to know the new design system」）三类形状组织：
 * **Fixed**（远离角落的小元素）、**Capsule**（半高半径、触控动作）、**Concentric**（父子共享圆心）。
 *
 * 曲线一律用 `com.kyant.shapes.RoundedRectangle` 的连续曲率（`.continuous`），
 * 不再用 Compose 默认四分之一圆弧做卡片与面板；小元素仍归 Fixed，避免高频滚动时
 * `Outline.Generic` 的路径开销。半径按 `r_inner = max(r_outer - inset, r_min)` 逐层推导。
 */
object AppRadius {
    /** L1 内容层一级卡片（grouped section）：设置卡、议程卡、快捷卡、表单卡。 */
    val Card = 24.dp

    /** L0 浮起的功能层：贴底 / 悬浮玻璃面板 32dp、居中弹窗 28dp、弹出菜单 22dp。 */
    val Sheet = 32.dp
    val Dialog = 28.dp
    val Menu = 22.dp

    /** 图片、预览等媒体块（固定小形状）。 */
    val Media = 14.dp

    /** 小标签（[AppTag]）。 */
    val Tag = 6.dp

    /** 提示条里的小色块按钮。 */
    val Chip = 10.dp

    /** 同心下限：内缩过深时不出直角。 */
    val ConcentricMinimum = 8.dp

    /** HIG Capsule：半径 = 容器高度的一半，不写具体半径。 */
    val Capsule = RoundedCornerShape(percent = 50)

    /** HIG Continuous：连续曲率，用于卡片与面板。 */
    fun continuous(radius: Dp): Shape = RoundedRectangle(radius)

    /** L1 一级卡片统一形状（连续曲率）。 */
    val CardShape: Shape = continuous(Card)
    fun card(): Shape = CardShape

    /** L0 玻璃面板：贴底只圆上角，悬浮四角全圆。 */
    fun sheet(connectedToBottom: Boolean): Shape =
        if (connectedToBottom) {
            UnevenRoundedRectangle(topStart = Sheet, topEnd = Sheet)
        } else {
            continuous(Sheet)
        }

    /** L0 居中弹窗。 */
    val DialogShape: Shape = continuous(Dialog)
    fun dialog(): Shape = DialogShape

    /** L0 弹出菜单。 */
    val MenuShape: Shape = continuous(Menu)
    fun menu(): Shape = MenuShape

    /** HIG Fixed：远离角落的小元素，保持四分之一圆弧。 */
    fun fixed(radius: Dp): Shape = RoundedCornerShape(radius)

    /** HIG Concentric 半径：内层 = 父半径 − 内边距，带下限。 */
    fun concentricRadius(parent: Dp, inset: Dp, minimum: Dp = ConcentricMinimum): Dp =
        (parent - inset).coerceAtLeast(minimum)

    /** HIG Concentric 形状：内层与父容器共享圆心，消除 pinched / flared。 */
    fun concentric(parent: Dp, inset: Dp, minimum: Dp = ConcentricMinimum): Shape =
        continuous(concentricRadius(parent, inset, minimum))
}

/**
 * 字号梯度。**只有这十档**，`fontSize` 一律从这里取。
 *
 * 原来仓里出现过 9 / 10 / 10.5 / 11 / 11.5 / 12 / 12.5 / 13 / 13.5 / 14 / 15 / 16 / 17 / 22
 * 十四种字号，差半号的两档肉眼分不出来，只会让两行并排时基线看着不齐。
 * 这里把它们收成十档；老代码还没全部换过来，新代码必须用这里。
 *
 * [Metric] 是 2026-12-19 今日页改版（方向 B「大字节目单」）新开的展示档：
 * 一页只出现一次的主视觉大钟点，不是正文可以顺手借用的字号。
 * 同日曾开的 Poster（104→72sp 海报大日期）在用户要求「月日一样大、日太大了」后
 * 整串日期改回 [Display] 36sp，该档已删。
 */
object AppType {
    /** 44sp：海报主视觉里的大钟点（今日页下一节 / 进行中的起止时间）。 */
    val Metric = 44.sp

    /** 36sp：一页只出现一个的展示型大字——汇总卡结论数字（成绩页绩点）/ 72dp 头像单字字标。 */
    val Display = 36.sp

    /** 22sp：关于页那种页面级大标题。 */
    val Hero = 22.sp

    /** 17sp：页面内主标题、空状态标题。 */
    val Title = 17.sp

    /** 15sp：设置行标题、表单标签。 */
    val RowTitle = 15.sp

    /** 14sp：正文、按钮文字、顶栏动作。 */
    val Body = 14.sp

    /** 13sp：次要正文、卡外说明段、提示语。 */
    val BodySmall = 13.sp

    /** 12sp：脚注、日期、版本号。 */
    val Footnote = 12.sp

    /**
     * 11sp：课格内的课名 / 地点、节次列起止时间（2026-12-22 用户要求收编的第十档）。
     * 正好是 HIG Typography 的 11pt 下限；课格一列文字宽约 34dp，11sp 一行恰好 3 个汉字。
     */
    val Caption = 11.sp

    /** 10sp：标签、徽章、极小注脚。 */
    val Micro = 10.sp
}

/**
 * 长文正文配套行高。
 *
 * 连续阅读的法条 / 许可全文用 [AppType.Title] 17sp 配 26sp 行高（1.53 倍），
 * 与设置行标题（17sp / 22sp）区分开：设置行要紧凑对齐，法条要留呼吸。
 * 两边都是 sp，随系统 fontScale 同步放大，不做 2.0 字号下缩行高的事。
 */
object AppLineHeight {
    val Document = 26.sp
}

/**
 * 等宽数字的 OpenType 特性值（tabular figures）。
 *
 * 默认字形是「比例数字」：`1` 比 `0` 窄，一行数字的总宽跟着内容变。数字**成列**或
 * **逐秒改写**的地方（时间轴 08:00/08:45、倒计时「还剩 12 分钟」、绩点、统计数字），
 * 比例数字会让冒号左右错位、整行宽度来回伸缩。
 *
 * 只在数字列上用，正文和标题不要套：等宽会让字距发松。中文字形不受影响。
 */
const val TabularDigits = "tnum"

/**
 * 等宽数字样式。与 [AppType] 的字号组合使用：
 *
 * ```
 * Text("08:00", style = AppTabular, fontSize = AppType.Footnote)
 * ```
 *
 * 只带 `fontFeatureSettings`，字号/字重/颜色仍由调用处（[AppType]、`fontWeight`、`color`）
 * 决定——它不是第 27 档字号。
 */
val AppTabular = TextStyle(fontFeatureSettings = TabularDigits)

/**
 * 动效时长（毫秒）。
 *
 * 玻璃面板进出、子页转场都要咬准同一组时长，否则两段动画差 20ms 就会看着「飘」。
 * 数值沿用各组件已经调好的那几档，不要另起。
 */
object AppMotion {
    /** 按下反馈（缩放 / 透明度到位的时间）。 */
    const val Press = 110

    /** 淡入淡出。 */
    const val Fade = 180

    /** 内容从行下缘展开（[com.hischedule.app.ui.components.ExpandReveal]）。 */
    const val Expand = 220

    /** 玻璃面板进场。 */
    const val SheetIn = 160

    /** 玻璃面板退场。 */
    const val SheetOut = 150

    /** 二级页滑入 / 滑出、tab 层让位。 */
    const val SubPage = 320
}
