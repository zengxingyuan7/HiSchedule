package com.hischedule.app.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppType

/**
 * 底部 dock 的排版尺寸。
 *
 * AppRoot 里画 dock、周课表里让内容「刚好停在 dock 上方」，两处读的必须是同一组数，
 * 否则拉到底时最后一节的落点会差出几 dp：要么被 dock 压住一条边，要么悬在半空。
 */
internal val DOCK_HEIGHT = 56.dp
internal val DOCK_BOTTOM_MARGIN = 8.dp

/**
 * dock 高度：固定 [DOCK_HEIGHT]，**不随系统字号放大**。
 *
 * 2026-12-21 用户反馈：2.0 字号下把整条胶囊也按 fontScale 撑到 112dp 太大、很笨重。
 * tab 文案只有 9sp，放大两倍后「21dp 图标 + 2dp 间距 + 一行文字」仍能放进 56dp
 * （内高 48dp），所以字号交给系统、容器保持原尺寸即可。
 *
 * 布局（LiquidBottomTabs）、隐藏位移、各页底部留白都读这一个函数，几处不会各算各的。
 */
internal fun dockHeight(): Dp = DOCK_HEIGHT

/**
 * **贴底玻璃胶囊**（[com.hischedule.app.ui.components.GlassDock]：新建 / 删除 / 添加时段 /
 * 获取课表）里「图标在上、文字在下」这两行的尺码：图标大、文字小。
 *
 * 2026-12-10 用户要求统一成这一档（原来 20dp + 14sp，文字比图标还抢眼）。
 * 课表管理的「新建 ↔ 删除」是自绘内容，也必须读这组，否则它单独一颗会大一号。
 *
 * **dock tab 不读这里**（`AppRoot.NavIcon` 保持 21dp + 9sp 不变）—— 用户明确说 tab 不要动，
 * 那颗标签本来就比胶囊文字小，跟着改反而会变大。
 *
 * 文字这一档用 [AppType.Caption]（11sp）：HIG Typography 的最小字号是 11pt（R2，2026-12-23），
 * 原 10sp 低于下限；11sp 也是课格课名同款，「获取课表」四个字更清楚。
 */
internal val DOCK_PILL_ICON_SIZE = 24.dp
internal val DOCK_PILL_LABEL_SIZE: TextUnit = AppType.Caption
internal val DOCK_PILL_GAP = 2.dp
