package com.hischedule.app.ui.components.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.components.ChevronStyle
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.SettingsSeparator
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 设置类页面的公共版式规范。
 *
 * 之前每个设置页自己写一套「通栏白底 + 20dp 内边距」，改一次圆角要翻五个文件。
 * 现在尺寸全部收到这里：卡片圆角、屏幕留白、行高、图标槽、分割线缩进都从这里取，
 * 新页面直接用 [SettingsCard] + [SettingsRow] 就自动是同一套版式。
 */
object SettingsStyle {
    /** 卡片左右留白：参考图卡片距屏边约 17dp，16dp 基本对齐。 */
    val ScreenPadding = 16.dp

    /** 卡片圆角：保持苹果式 26dp 连续曲率圆角，不按参考图改小（2026-12-28 用户明确保留）。 */
    val CardCorner = 26.dp

    /**
     * 卡片之间的竖向间距。参考图实测约 16dp（卡 2 高约 259dp / 5 行，行距 16dp），
     * 2026-12-28 从 34 → 24 → 16dp 收到参考图口径：卡与卡分开但不散。
     */
    val CardGap = 16.dp

    /**
     * 页面顶栏到第一张卡的距离。
     *
     * 与设置页列表的起排位置同口径（10dp 列表内边距 + 6dp 分组标题上间距），
     * 让这类「顶栏 + 一张设置卡」的页面卡片都落在同一高度，翻页时顶边不跳。
     */
    val FirstCardGap = 16.dp

    /**
     * 卡片内上下内缩。
     *
     * 原来是 2dp，想让首尾行的按压底色「不贴卡片边」，结果反而是按下时卡片最上面、
     * 最下面各留一条 2dp 的白边——灰块浮在卡片里，像少铺了一层。
     * 现在收成 0：按压色一直铺到卡片边，由卡片自己的圆角裁一刀，
     * 首行上缘、末行下缘自然跟着圆角走，和 iOS 分组列表整行高亮的感觉一致。
     */
    val CardPaddingV = 0.dp

    /**
     * 单行（无副标题）的行高。参考图卡 2 共 5 行、卡高约 259dp → 单行 51.8dp，
     * 维持 52dp 不变（2026-12-28 按 iOS 26 设置页实测从 58dp 收到 52dp，标题与右侧值统一 18sp）。
     */
    val RowHeight = 52.dp

    // 设置页字号标准（2026-12-28 以「我的」页为全局设置页标准定稿，所有设置类页面从这里取）：
    // 行标题 17sp Medium / 22sp 行高（2026-12-28 用户要求左侧黑字回到苹果 Body 17pt），
    // 右侧值 16sp Regular / 21sp 行高 + 专用中灰 [SettingsValue]。
    // 颜色与层级仍走设置页口径，不要再在各页单独写数字。
    val RowTitleSize = 17.sp
    val RowTitleLineHeight = 22.sp
    val RowValueSize = 16.sp
    val RowValueLineHeight = 21.sp

    /** 身份区（账号卡 / 学生账号页）：姓名 20sp SemiBold、副行 14sp。 */
    val IdentityNameSize = 20.sp
    val IdentityNameLineHeight = 25.sp
    val IdentitySubtitleSize = 14.sp
    val IdentitySubtitleLineHeight = 19.sp

    /** 根页大标题：34sp Bold / 41sp 行高左对齐（HIG Large Title 34pt，2026-12-28 从参考图的 38sp 收敛）。 */
    val LargeTitleSize = 34.sp
    val LargeTitleLineHeight = 41.sp

    val RowPaddingStart = 18.dp
    // 参考图右侧箭头更靠边，同时给 18sp 的长右值（如「2026-2027 第1学期」）腾出单行宽度；
    // 收到 10dp 后标题与右值之间还能留下约 8–10dp 空隙，不贴在一起。
    val RowPaddingEnd = 10.dp

    /**
     * 行首图标的占位槽：28dp（图标 22dp 居中放在槽里）。
     * 「我的」页图标不画底框，但槽位保留，文字左缘因此固定在第 56dp、分隔线左缩进不挪。
     */
    val IconSlot = 28.dp

    /** 行首图标尺寸：22dp 无底框线性图标（中性灰，不上色）。 */
    val IconSize = 22.dp

    /**
     * 图标槽到标题的空隙：28dp 槽 + 8dp = 文字左缘 18 + 28 + 8 = 54dp。
     * 参考图文字左缘约 57dp；为 18sp 长右值多让 2dp，视觉几乎无差。
     */
    val IconGap = 8.dp

    /**
     * 行尾箭头。图标是一整块方框，里面的折角本身只占中间一竖条——
     * 24dp 的框里折角只有 11dp 高，比正文的 14dp 明显小一截。
     * 尺寸直接取全 App 的 [ChevronStyle.Size]（30dp），折角才和标题文字等高；
     * 原按 [ChevronStyle.Size]（30dp）占位，2026-12-28 参考图里折角更小巧、更靠右，
     * 收到 24dp（内层 20dp 图形不变），给 18sp 右值留出完整单行和标题间距。
     */
    val ChevronSize = 24.dp

    /**
     * 行尾视觉留白（光学对齐用）。
     *
     * 折角图形只有 20dp、路径只占正中约 5dp 宽，摆进槽里右侧天然空出约 7dp；
     * 开关、选择器图标、无箭头的纯值行如果直接贴到槽位右缘，就会比折角的尖端
     * 多伸出 7dp，竖着看右边参差不齐。给这几类尾部统一补上同样的 7dp，
     * 它们的视觉右缘才和折角尖端落在同一条竖线上（离卡片边约 17dp，对齐 iOS 的 16pt）。
     */
    val TrailingEndInset = 7.dp

    /** 分割线左端与标题文字对齐（让开图标槽 + 间隙），右端留出行尾留白——两端都不碰卡片边。 */
    val DividerStart = RowPaddingStart + IconSlot + IconGap

    /** 没有图标的分组（如关于页），分割线从文字左缘起笔。 */
    val DividerStartNoIcon = RowPaddingStart

    val DividerEnd = RowPaddingEnd

    /**
     * 标题后那枚小灰标签的宽度上限。
     *
     * 标签按内容自然宽排布且不参与弹性分配，教务偶尔会塞进很长的考试类型 / 课程性质；
     * 不限宽时它会吃光整行，把左边的课程名挤成省略号（看上去就是「课程名不显示」）。
     */
    val TagMaxWidth = 120.dp
}

/** 分割线的两端缩进。卡片按自己有没有图标改这一对值，行内不用重复传。 */
data class SettingsDividerInsets(val start: Dp, val end: Dp)

/** 由 [SettingsCard] 下发，[SettingsDivider] 读取：调用方只管插线，不用管缩进。 */
val LocalSettingsDividerInsets = compositionLocalOf {
    SettingsDividerInsets(SettingsStyle.DividerStart, SettingsStyle.DividerEnd)
}

/**
 * 设置分组卡片：纯白大圆角矩形，没有描边也没有阴影，靠页面浅灰底把卡片衬出来。
 *
 * 之前那圈 1dp 描边在真机上会让卡片显得「框住」了内容，去掉之后只留白色块面，
 * 和整机的黑白灰语言更一致。
 *
 * @param title 卡片上方的小标题，灰色小字，可省略。
 * @param titleAction 传了就把标题整行变成可点入口（右侧加一枚上下双尖角表示「这里能切」）。
 *   用在本组的取值需要切换、而切换动作又该和这组标题待在一起时（如成绩页切学期）。
 *   不传则标题仍是静态灰字，所有现有页面不受影响。
 * @param titlePopup 挂在标题行上的菜单（一般是 `AnimatedPopupMenu`），Popup 会锚在标题
 *   这一行上、从标题下沿展开。只在传了 [titleAction] 时有意义。
 * @param dividerStart 组内分割线的左端缩进，默认与标题文字对齐；无图标的组传
 *   [SettingsStyle.DividerStartNoIcon]。
 */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    titleAction: (() -> Unit)? = null,
    titlePopup: (@Composable () -> Unit)? = null,
    dividerStart: Dp = SettingsStyle.DividerStart,
    dividerEnd: Dp = SettingsStyle.DividerEnd,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier) {
        if (title != null) {
            Box {
                Row(
                    modifier = Modifier
                        .padding(
                            // 卡片外留白 16dp 之后再加 4dp，标题比卡片边略缩进一点。
                            start = SettingsStyle.ScreenPadding + 4.dp,
                            bottom = 6.dp,
                        )
                        .then(
                            if (titleAction != null) {
                                Modifier.clickable(
                                    interactionSource = null,
                                    indication = pressHighlight(RowPressed),
                                    onClick = titleAction,
                                )
                            } else {
                                Modifier
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        // iOS 分组标题：13pt 次级灰，比卡片边内缩 4dp。
                        fontSize = AppType.BodySmall,
                        lineHeight = 18.sp,
                        color = TextSecondary,
                    )
                    if (titleAction != null) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = AppIcons.Selector,
                            contentDescription = "切换",
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                if (titlePopup != null) titlePopup()
            }
        }
        CompositionLocalProvider(
            LocalSettingsDividerInsets provides SettingsDividerInsets(dividerStart, dividerEnd),
        ) {
            // 卡片只留纯色块面：浅色靠页面灰底衬出白卡，深色 #1C1C1E 压纯黑底，按 iOS 26 不再画细边。
            Surface(
                shape = AppRadius.continuous(SettingsStyle.CardCorner),
                color = AppSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsStyle.ScreenPadding),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = SettingsStyle.CardPaddingV),
                    content = content,
                )
            }
        }
    }
}

/**
 * 组内分割线：`SettingsSeparator` 色（2026-12-28 用户两次反馈偏深，先 #E2E2E4 再压到 #ECECEE / 深色 #2C2C2F），
 * 两端都不到卡片边缘。位置由所在卡片的 [LocalSettingsDividerInsets] 决定。
 *
 * 线宽按「2 个物理像素」算而不是写死 1dp：这台机器密度 3.x，1dp 会被画成 3 个像素，
 * 看起来是一条实线，把卡片割成一块一块；1 个物理像素又太细几乎看不见，1.5 仍偏细，
 * 所以取 2 物理像素（2026-12-17 用户反馈「太细，加粗一点点 → 再加粗一点」）。
 * 除以 density 之后不管什么屏幕都保持细线观感。
 */
@Composable
fun SettingsDivider(
    start: Dp = LocalSettingsDividerInsets.current.start,
    end: Dp = LocalSettingsDividerInsets.current.end,
) {
    val line = with(LocalDensity.current) { (2f / density).dp }
    HorizontalDivider(
        thickness = line,
        color = SettingsSeparator,
        modifier = Modifier.padding(start = start, end = end),
    )
}
