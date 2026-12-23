package com.kyant.backdrop.catalog.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule

internal val LocalLiquidBottomTabScale =
    staticCompositionLocalOf { { 1f } }

/**
 * 当前 content 是否正在被「水滴采样层」绘制。
 * 该层透明且被 tint 成强调色，只在水滴内部可见；上层 content 可用它切换描边/填充图标。
 */
val LocalLiquidBottomTabDropLayer =
    staticCompositionLocalOf { false }

/**
 * tab 项所在的布局槽位（横排 dock 是 Row，竖排 dock 是 Column）。
 *
 * 横排时返回 `fillMaxHeight().weight(1f)`，竖排时返回 `fillMaxWidth().weight(1f)`，
 * 让同一份 tab 内容在两种方向下都铺满自己那一格。
 */
class LiquidTabScope internal constructor(
    private val slot: (Modifier) -> Modifier,
) {
    fun Modifier.tabSlot(): Modifier = slot(this)
}

@Composable
fun LiquidTabScope.LiquidBottomTab(
    onClick: () -> Unit,
    /**
     * 当前 tab 是否被选中。读屏用户在三个 tab 间浏览时，需要「标题 + 选中状态」才能
     * 知道现在停在哪一页；`Role.Tab` 已由本组件给出，这里只补 `selected` 语义。
     * 不加这个的话 TalkBack 只会念标题，切页后没有「已选中」反馈（M1，2026-12-21）。
     */
    isSelected: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val scale = LocalLiquidBottomTabScale.current
    Column(
        modifier
            .clip(Capsule())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            // 与 clickable 落在同一节点：selected 合并进 Role.Tab，读屏一次念完。
            .semantics { selected = isSelected }
            .tabSlot()
            .graphicsLayer {
                val scale = scale()
                scaleX = scale
                scaleY = scale
            },
        verticalArrangement = Arrangement.spacedBy(2f.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}
