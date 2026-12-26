package com.hischedule.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.hischedule.app.ui.design.AppHaptics
import com.hischedule.app.ui.design.AppLayout
import com.hischedule.app.ui.design.LocalAppWindowHeight
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.LocalDarkTheme
import com.hischedule.app.ui.theme.TextPrimary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 滚轮选择器的外框：默认三行高（可用 [visibleRows] 放宽到五行等），
 * 中间一圈用**两条发丝分割线**标出「选中的是这一行」。
 *
 * 用法是往里放若干 [WheelColumn]，每列 `Modifier.weight(1f)`：
 * ```
 * WheelFrame {
 *     WheelColumn(days, initial = 0, onSelect = { ... }, modifier = Modifier.weight(1f))
 *     WheelColumn(hours, initial = 8, onSelect = { ... }, modifier = Modifier.weight(1f))
 * }
 * ```
 * 两条线画在列下面（先画线再放内容），不接收触摸，拖动不受影响。
 *
 * 以前这里画的是一整圈圆角描边：四角把「选中行」圈成一个盒子，在多列并排时
 * 会变成几个方框叠在玻璃面板上，边框比滚轮本身还显眼。改成上下两条通长的发丝线之后，
 * 视线只被「夹住的那一行」引导，和 iOS / ColorOS 的日期时间选择器是同一套语言，
 * 玻璃面板也终于透得出来。线宽取 1 物理像素（用 density 换算），不随缩放变粗变细。
 */
/**
 * 滚轮一行的高度：至少 [itemHeight]，大字号下只在「正中文字行高 + 上下各 4dp」更高时才长。
 *
 * [WheelFrame] 与 [WheelColumn] 必须读同一个函数，否则框与列的行高对不上、选中项会偏。
 */
@Composable
private fun wheelRowHeight(itemHeight: Dp, centerStyle: TextStyle): Dp {
    // 矮窗（手机横屏）行高收紧到 44dp 上限：三行滚轮 132dp，配合 GlassSheet 的紧凑留白
    // 才能让标题 + 滚轮 + 底部按钮一屏放得下。大字号仍按文字行高兜底，不裁字。
    val compact = LocalAppWindowHeight.current < AppLayout.CompactSheetHeight
    val base = if (compact) minOf(itemHeight, 44.dp) else itemHeight
    val lineHeight = centerStyle.lineHeight
    if (!lineHeight.isSpecified) return base
    val textHeight = with(LocalDensity.current) { lineHeight.toDp() }
    return maxOf(base, textHeight + 8.dp)
}

/** 矮窗（手机横屏）可见行数封顶 3 行：五行滚轮在 360dp 高的窗口里放不下，滚动也难找。 */
@Composable
private fun effectiveVisibleRows(visibleRows: Int): Int =
    if (LocalAppWindowHeight.current < AppLayout.CompactSheetHeight) minOf(visibleRows, 3)
    else visibleRows

@Composable
fun WheelFrame(
    modifier: Modifier = Modifier,
    itemHeight: Dp = 46.dp,
    // 一次能看到几行（含正中一行）：3 行最紧凑，5 行左右各露两行，挑长列表时不盲滚。
    visibleRows: Int = 3,
    // 正中那一行的文字样式：行高要按它的实际行高兜底（与 [WheelColumn] 同一口径）。
    centerStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    content: @Composable RowScope.() -> Unit,
) {
    // 与 SettingsDivider 同一个口径：1 物理像素，高分屏上才是真正的「发丝」。
    val hairline = with(LocalDensity.current) { (1f / density).dp }
    // 2026-12-21 用户反馈底部弹窗被撑得太大：行高不再整体 ×fontScale（2.0 下 52dp→104dp，
    // 每行一大片空白）。改成只保证「正中一行文字放得下」：1.0 字号仍是 itemHeight，
    // 大字号时只长到文字行高 + 上下 4dp。
    val rowHeight = wheelRowHeight(itemHeight, centerStyle)
    val rows = effectiveVisibleRows(visibleRows)
    val dividerColor = Divider
    Box(modifier = modifier.height(rowHeight * rows)) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(rowHeight)
                .drawBehind {
                    val thickness = hairline.toPx()
                    drawRect(
                        color = dividerColor,
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, thickness),
                    )
                    drawRect(
                        color = dividerColor,
                        topLeft = Offset(0f, size.height - thickness),
                        size = Size(size.width, thickness),
                    )
                },
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * 固定不滚的一列，摆在滚轮里当「钉住的那一格」（例如开学日期里的年份）。
 *
 * 字号、墨色与滚轮正中那行一致，位置也一样，只是拖不动——用户看得到年份，
 * 却没有办法把它滑到一个不存在的年份上去。
 */
@Composable
fun FixedWheelColumn(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = style,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/**
 * 滚轮之间的冒号分隔符（`08 : 10`）。
 *
 * 不直接用 `Text(":")`：字符的墨迹在行框里的位置由字体决定，「：」两点只占 baseline
 * 上方一小段，而 `Text` 的垂直居中是按整条行框（ascent + descent）算的——两者不是同一个
 * 中心，所以字符冒号放进滚轮里总是差半个字，换字体、换字号还会再差一次。
 * 这里直接把两点画出来，圆心严格对称在组件中线上，居中就是真的居中。
 */
@Composable
fun WheelColon(
    modifier: Modifier = Modifier,
    // 用正文墨色而不是 onSurface 加透明度：分隔符是这一行的结构，要压得住两侧的大字数字，
    // 灰一档就会读成「滚轮旁边有个模糊的灰点」。
    color: Color = TextPrimary,
    dotSize: Dp = 3.dp,
    gap: Dp = 4.dp,
) {
    Canvas(modifier.size(width = dotSize, height = dotSize * 2 + gap)) {
        val radius = dotSize.toPx() / 2f
        // 两点的圆心离中线各半个间距 + 半个点径，整体（含两个点）正好关于中线对称。
        val offCenter = gap.toPx() / 2f + radius
        val cx = size.width / 2f
        val cy = size.height / 2f
        drawCircle(color, radius, Offset(cx, cy - offCenter))
        drawCircle(color, radius, Offset(cx, cy + offCenter))
    }
}

/**
 * 起止时间之间的短横（`08:10 — 08:55`）。同样是自绘：
 * 连字符的墨迹高度和行框中心也对不上，跟上面的冒号并排放会一高一低。
 * 圆头两端，粗细与分割线同一档。
 */
@Composable
fun WheelDash(
    modifier: Modifier = Modifier,
    // 起止之间的这道横杠是「两个时刻」的分界，视觉重量要靠近选中行的数字，
    // 不能像连字符那么细。粗细、长度都按 dp 给，明暗两套各取正文墨色。
    color: Color = TextPrimary,
    width: Dp = 12.dp,
    thickness: Dp = 2.5.dp,
) {
    Canvas(modifier.size(width = width, height = thickness)) {
        drawRoundRect(
            color = color,
            cornerRadius = CornerRadius(size.height / 2f),
        )
    }
}

/**
 * 可手势滑动的单列滚轮：LazyColumn + snap 吸附，松手自动对齐整行。
 * 选中项由滚轮自己维护并向上报；需要联动（比如「结束不得早于开始」）时，
 * 调用方把校正后的目标下标放进 [syncIndex]，滚轮会动画滚过去。
 *
 * **只有手指滚出来的位置才向上报**（见 [byUser]）。外部联动摆上去的那些行不是用户的
 * 选择，报回去会让调用方把自己刚摆好的值又改一遍：顶开 → 回弹 → 再顶开，来回打架。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WheelColumn(
    values: List<String>,
    initialIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 46.dp,
    // 与所在 [WheelFrame] 的 visibleRows 保持一致，否则首尾项到不了正中、选中项会偏。
    visibleRows: Int = 3,
    centerColor: Color = MaterialTheme.colorScheme.onSurface,
    // 深色侧行必须够亮：文字是 bodyLarge（16sp 常规），按小字 4.5:1 算；
    // #98989D @ 0.45 合成只有 2.25:1，@ 0.62 也只有 3.19:1，0.85 合成 #848489 → 4.86:1。
    // 浅色保持 0.45 不动。
    sideColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = if (LocalDarkTheme.current) 0.85f else 0.45f,
    ),
    // 时间等长文本列把选中行放大、旁行缩小，读起来才不会一片同样粗的数字糊在一起。
    centerStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    sideStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    syncIndex: Int? = null,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialIndex.coerceIn(values.indices),
    )
    val scope = rememberCoroutineScope()

    // 正中那一行对应的数据项，滑动时实时跟随；snap 结束后正好落在整行上。
    val centerIndex by remember(listState, initialIndex, values) {
        derivedStateOf {
            val layout = listState.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
            layout.visibleItemsInfo
                .firstOrNull { it.offset <= center && center < it.offset + it.size }
                ?.index
                ?: initialIndex.coerceIn(values.indices)
        }
    }

    // 这一列现在的位置是谁摆的：手指（点一下也算），还是外面的联动动画。
    //
    // 手指一落到这一列上就置 true——包括只按不拖、点选某一行：轻轻一点不产生任何
    // DragInteraction，只认「拖拽」会把点选吞掉；反过来，拖完松手的惯性滑行不会再发
    // down，这个标记会一直留着，惯性尾巴照常上报。
    // 联动动画开始前置 false：动画经过的那些行不是用户的选择。
    var byUser by remember { mutableStateOf(false) }

    // 外部联动：只在目标下标变化时滚一次。传 null 表示这一列不需要同步。
    // 两指同时滚时这一列可能还在手指下，此时先等着，停稳后再校正；否则动画和手势互抢，
    // 滚轮最终停在哪一行会和调用方的状态脱钩，保存出去的值就跟看到的不一样。
    LaunchedEffect(syncIndex) {
        val target = syncIndex ?: return@LaunchedEffect
        if (target !in values.indices) return@LaunchedEffect
        snapshotFlow { listState.isScrollInProgress }.first { !it }
        if (!isActive || target == centerIndex) return@LaunchedEffect
        // 下面这段位移是调用方要的，不是用户的选择：中途经过的行不许上报。
        byUser = false
        listState.animateScrollToItem(target)
    }

    // 正中那行一换就**立刻**上报，不等「停稳」。
    //
    // 以前只在 isScrollInProgress 变回 false（手指松开 + 吸附动画播完）时才上报。
    // 问题在于吸附动画的尾巴是弹簧收尾：最后两三百毫秒的位移只有亚像素级，肉眼早就
    // 看作「停好了」，可滚动状态还是 true——这时马上点「确定」，读到的仍是旧值
    // （2026-12-10 反馈：看着停稳了，一点还是旧数据）。
    // 现在中间那行的数据一变就写出去：眼睛看到的是哪一行，生效的就是哪一行。
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(centerIndex) {
        // HIG Selection：滚轮每跨过一格轻「嗒」一次。只认用户手势导致的 centerIndex 变化，
        // 联动动画（syncIndex）会先把 byUser 置 false，程序化定位不震。
        if (byUser) {
            onSelect(centerIndex)
            AppHaptics.selection(haptic)
        }
    }

    LaunchedEffect(centerIndex, listState.isScrollInProgress) {
        // 停稳后再补报一次：手指拖出去又拖回同一行时 centerIndex 没变，上面那条实时
        // 上报不会触发；这里保证「最终停在哪一行，值就是哪一行」。
        if (byUser && !listState.isScrollInProgress) onSelect(centerIndex)
    }

    // 与 WheelFrame 同一个口径：只保证正中文字放得下，不把整行按 fontScale 翻倍。
    val scaledItemHeight = wheelRowHeight(itemHeight, centerStyle)
    val rows = effectiveVisibleRows(visibleRows)
    // 正中一行两侧各留 (visibleRows - 1) / 2 行空白：首项、末项也能被拖到正中，
    // 选中项永远停在描边框里。
    val sidePadding = scaledItemHeight * ((rows - 1) / 2)
    Box(
        modifier = modifier
            .height(scaledItemHeight * rows)
            // 手指一落到这一列上就认作「用户在自己滚」：拖拽的 DragInteraction 要等过了
            // 触摸阈值才发，轻轻一按就松开（点选一行）时根本不会发，光靠它会把点选吞掉。
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    byUser = true
                }
            },
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
            contentPadding = PaddingValues(vertical = sidePadding),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(values) { index, value ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(scaledItemHeight)
                        .clickable(
                            // 去掉点击时的灰色涟漪反馈，滚动/点击都只改变选中项本身。
                            interactionSource = null,
                            indication = null,
                        ) {
                            // contentPadding 已让首尾项也能到中间，scrollToItem(index) 会把它对齐到
                            // 视口起点（即中间行），不要再补 -行高偏移，否则会多滚一格。
                            scope.launch { listState.animateScrollToItem(index) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val selected = index == centerIndex
                    Text(
                        text = value,
                        style = (if (selected) centerStyle else sideStyle).copy(
                            color = if (selected) centerColor else sideColor,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
