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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * 滚轮选择器的外框：固定三行高，中间一圈细描边标出「选中的是这一行」。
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
    content: @Composable RowScope.() -> Unit,
) {
    Box(modifier = modifier.height(itemHeight * 3)) {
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
 * 选中项只由滚轮自己维护并向上报，不接收外部反向同步，避免数据流来回打架；
 * 需要联动（比如「结束不得早于开始」）由调用方在确认时统一收敛。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WheelColumn(
    values: List<String>,
    initialIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 46.dp,
    centerColor: Color = MaterialTheme.colorScheme.onSurface,
    sideColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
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

    LaunchedEffect(centerIndex) { onSelect(centerIndex) }

    Box(modifier = modifier.height(itemHeight * 3)) {
        LazyColumn(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
            contentPadding = PaddingValues(vertical = itemHeight),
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
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (index == centerIndex) centerColor else sideColor,
                    )
                }
            }
        }
    }
}
