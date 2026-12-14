package com.hischedule.app.ui.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 提示语（加载中 / 空 / 失败）在滚动容器里的落脚处：给一段固定高度再居中。
 *
 * 为什么必须定高：它在 `ScrollPage` 的内容列里，父级高度无界，`fillMaxSize` 撑不开，
 * 直接放会挤在左上角。定高之后 [CenteredHint] 的居中有参照。
 *
 * 所有「这一页还没有内容」的状态都走这一组，不要各页自己写 `Box + fillMaxSize`：
 * 高度不一致会让不同页面的空状态一个在屏幕中间、一个在顶部。
 */
@Composable
fun HintSlot(height: Dp = 220.dp, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * 居中的一段次要文字：正在获取 / 还没有记录。
 *
 * 左右留一档页面边距并居中折行：失败原因这类文案会到二三十个字（「没读到校区，可能教务
 * 未登录或网络不通…」），不留边距会一直顶到屏幕两边、长的还要被切掉半句。
 */
@Composable
fun CenteredHint(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            fontSize = AppType.BodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = AppSpacing.Xl),
        )
    }
}
