package com.hischedule.app.ui.components.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.ChevronStyle
import com.hischedule.app.ui.components.pressHighlight
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.CardDivider
import com.hischedule.app.ui.theme.CardHairline
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 设置类页面的公共版式规范。
 *
 * 之前每个设置页自己写一套「通栏白底 + 20dp 内边距」，改一次圆角要翻五个文件。
 * 现在尺寸全部收到这里：卡片圆角、屏幕留白、行高、图标槽、分割线缩进都从这里取，
 * 新页面直接用 [SettingsCard] + [SettingsRow] 就自动是同一套版式。
 */
object SettingsStyle {
    /** 卡片左右留白：卡片不贴屏幕边，露出页面浅灰底，一块一块分开。 */
    val ScreenPadding = 16.dp

    /**
     * 卡片圆角：**20dp 是用户选定的档位，别再按「对齐 WorkBuddy」之类的理由改小**。
     *
     * 2026-12-18 曾试过 16dp（当时对照 WorkBuddy 实测约 15dp），装真机后用户否掉：
     * 「还是大圆角好看」。同日放宽的行高 / 内边距 / 图标尺寸都保留，只有圆角回滚。
     * 与 `AppRadius.Panel`（22dp 弹窗 / 大玻璃面板）相邻一档，整机的大圆角语言靠这两档连起来。
     */
    val CardCorner = 20.dp

    /** 卡片之间的竖向间距。 */
    val CardGap = 12.dp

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
     * 单行（无副标题）的行高。
     *
     * 54dp → 58dp（2026-12-18）：同样四行卡，WorkBuddy 比我们高约 8%，行与行之间呼吸更足；
     * 54dp 配 bodyLarge 16sp 读起来是「挤在一起的一列」，不是「一列可以点的项」。
     */
    val RowHeight = 58.dp

    val RowPaddingStart = 18.dp
    val RowPaddingEnd = 18.dp

    /**
     * 行首图标尺寸。
     *
     * 21dp → 20dp（2026-12-18）：与 16sp 标题的比例更接近 WorkBuddy 实测（约 20dp 图标 / 17pt 字）。
     */
    val IconSize = 20.dp

    /**
     * 图标到标题的空隙。
     *
     * 图标是一整格方框，图形本身四周还留了 2dp 内边距，所以这里写 8dp 时
     * 肉眼看到的空隙接近 12dp，图标和标题读作一组的两个部分、但又不会挤在一起。
     * （6dp 的旧值视觉约 10dp，配 20dp 图标偏紧。）
     */
    val IconGap = 8.dp

    /**
     * 行尾箭头。图标是一整块方框，里面的折角本身只占中间一竖条——
     * 24dp 的框里折角只有 11dp 高，比正文的 14dp 明显小一截。
     * 尺寸直接取全 App 的 [ChevronStyle.Size]（30dp），折角才和标题文字等高；
     * 以后要整体调箭头，只改那一处。
     */
    val ChevronSize = ChevronStyle.Size

    /** 分割线左端与标题文字对齐（让开图标），右端留出行尾留白——两端都不碰卡片边。 */
    val DividerStart = RowPaddingStart + IconSize + IconGap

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
                            bottom = 8.dp,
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
                        style = MaterialTheme.typography.labelLarge,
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
            // 深色卡片细边：纯黑底上勾出卡片轮廓（浅色 CardHairline 为透明，不画边）。
            val hairline = CardHairline
            Surface(
                shape = RoundedCornerShape(SettingsStyle.CardCorner),
                color = AppSurface,
                border = if (hairline != Color.Transparent) BorderStroke(0.5.dp, hairline) else null,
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
 * 组内分割线：`CardDivider` 色（比全局 `Divider` 淡一档——白卡上这条线是提示不是切口），
 * 两端都不到卡片边缘。位置由所在卡片的 [LocalSettingsDividerInsets] 决定。
 *
 * 线宽按「2 个物理像素」算而不是写死 1dp：这台机器密度 3.x，1dp 会被画成 3 个像素，
 * 看起来是一条实线，把卡片割成一块一块；1 个物理像素又太细几乎看不见，1.5 仍偏细，
 * 所以取 2 物理像素（2026-12-17 用户反馈「太细，加粗一点点 → 再加粗一点」）。
 * 除以 density 之后不管什么屏幕都保持细线观感。
 *
 * **粗细是对的，颜色曾经是错的**：2026-12-18 与 WorkBuddy 截图逐像素对比，
 * 对方同样是 2 物理像素但色值约 `#EBEBEB`，我们沿用 `#DCDCE0` 深了 15 阶，
 * 于是「线在、但读成了刀口」。现在颜色走 [CardDivider]，厚度别动。
 */
@Composable
fun SettingsDivider(
    start: Dp = LocalSettingsDividerInsets.current.start,
    end: Dp = LocalSettingsDividerInsets.current.end,
) {
    val line = with(LocalDensity.current) { (2f / density).dp }
    HorizontalDivider(
        thickness = line,
        color = CardDivider,
        modifier = Modifier.padding(start = start, end = end),
    )
}
