package com.hischedule.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 滚轮选择器的外框：默认三行高（可用 [visibleRows] 放宽到五行等），
 * 中间一圈细描边标出「选中的是这一行」。
 *
 * 用法是往里放若干 [WheelColumn]，每列 `Modifier.weight(1f)`：
 * ```
 * WheelFrame {
 *     WheelColumn(days, initial = 0, onSelect = { ... }, modifier = Modifier.weight(1f))
 *     WheelColumn(hours, initial = 8, onSelect = { ... }, modifier = Modifier.weight(1f))
 * }
 * ```
 * 描边框画在列下面（先画框再放内容），不会挡住拖动：它自己不接收触摸。
 */
@Composable
fun WheelFrame(
    modifier: Modifier = Modifier,
    itemHeight: Dp = 46.dp,
    // 一次能看到几行（含正中一行）：3 行最紧凑，5 行左右各露两行，挑长列表时不盲滚。
    visibleRows: Int = 3,
    content: @Composable RowScope.() -> Unit,
) {
    Box(modifier = modifier.height(itemHeight * visibleRows)) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(itemHeight)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                ),
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * 可手势滑动的单列滚轮：LazyColumn + snap 吸附，松手自动对齐整行。
 * 选中项由滚轮自己维护并向上报；需要联动（比如「结束不得早于开始」）时，
 * 调用方把校正后的目标下标放进 [syncIndex]，滚轮会动画滚过去。
 * 动画期间的中间项不向上报，否则两端会互相校正、来回打架。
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
    sideColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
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
    val centerIndex by derivedStateOf {
        val layout = listState.layoutInfo
        val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
        layout.visibleItemsInfo
            .firstOrNull { it.offset <= center && center < it.offset + it.size }
            ?.index
            ?: initialIndex.coerceIn(values.indices)
    }

    // 外部联动：只在目标下标变化时滚一次。传 null 表示这一列不需要同步。
    // 两指同时滚时这一列可能还在手指下，此时先等着，停稳后再校正；否则动画和手势互抢，
    // 滚轮最终停在哪一行会和调用方的状态脱钩，保存出去的值就跟看到的不一样。
    var syncing by remember { mutableStateOf(false) }
    LaunchedEffect(syncIndex) {
        val target = syncIndex ?: return@LaunchedEffect
        if (target !in values.indices) return@LaunchedEffect
        snapshotFlow { listState.isScrollInProgress }.first { !it }
        if (!isActive || target == centerIndex) return@LaunchedEffect
        syncing = true
        try {
            listState.animateScrollToItem(target)
        } finally {
            syncing = false
        }
        // 动画被打断（用户中途又按住）时不补报，交给下面的停稳回调；
        // 正常结束则补报一次，确保状态一定等于最终停下的那一行。
        if (isActive) onSelect(target)
    }

    LaunchedEffect(centerIndex, listState.isScrollInProgress) {
        // isScrollInProgress 从 true 变 false 就是「松手停稳」：
        // 哪怕中间行没变，也要补报一次，避免动画期间被抑制的回调把最终值丢掉。
        if (!syncing && !listState.isScrollInProgress) onSelect(centerIndex)
    }

    // 正中一行两侧各留 (visibleRows - 1) / 2 行空白：首项、末项也能被拖到正中，
    // 选中项永远停在描边框里。
    val sidePadding = itemHeight * ((visibleRows - 1) / 2)
    Box(modifier = modifier.height(itemHeight * visibleRows)) {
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
                        .height(itemHeight)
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
