package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 一列滚轮的规格。
 *
 * @param values 直接显示的文字（"08"、"3周"、"2026-2027学年"）。
 * @param initialIndex 打开面板那一刻停在哪个下标；越界会夹回范围内。
 * @param weight 这一列占的横向比例：学年比学期长，给它 1.3。
 * @param fixed 钉住不滚（开学日期的年份）：只显示、拖不动，也不参与取值。
 *
 * 需要「外部把某列滚到指定位置」的联动（时段起止、节数区间）不在这个规格里：
 * 那是区间滚轮的事，直接组合 [WheelColumn] 并传它的 `syncIndex`。
 */
@Immutable
class WheelSpec(
    val values: List<String>,
    val initialIndex: Int = 0,
    val weight: Float = 1f,
    val fixed: Boolean = false,
)

/**
 * 底部滚轮选择面板：一行若干列滚轮 + 取消/确定。
 *
 * 这是「从一组值里挑一个组合」的唯一长相。原来教学周数、新建课表、开学日期
 * 各自写了一遍 `GlassSheet + WheelFrame + WheelColumn`，
 * 连 `itemHeight = 52.dp` / `titleLarge` / 两侧 `bodyLarge` 都是一字不差地抄的；
 * 差异只有列数、列宽、行高和那一句说明。收进这里之后，调滚轮手感只改这一个文件。
 *
 * **区间滚轮不归这里**：课程节数（第 3 节 — 第 5 节）和时段起止（08:10 — 08:55）
 * 是「两列数字 + 归一规则 + 中间短横」，联动逻辑本来各页不同，硬套这层只会把
 * `normalize` 变成回调参数，反而更难读。它们仍然各自组合 [WheelFrame]。
 *
 * @param columns 列的顺序、宽度、初始值。
 * @param onConfirm 每列最终下标（与 [columns] 等长，固定列给它的 initialIndex）。
 * @param onSelect 任何一列变化时上报当前全部下标：开学日期要靠它实时算「第几周」。
 * @param padH 滚轮左右内缩：单列（周数、时长）收窄到 64dp 才不像一根空管子。
 * @param itemHeight / visibleRows 行高与可见行数：默认三行 52dp 是时间/周数的手感；
 *        新建课表是 46dp + 五行（学年跨度大，要看到前后两届）。
 */
@Composable
fun WheelPickerSheet(
    title: String,
    columns: List<WheelSpec>,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
    confirmText: String = "确定",
    itemHeight: Dp = 52.dp,
    visibleRows: Int = 3,
    padH: Dp = 4.dp,
    centerStyle: TextStyle = MaterialTheme.typography.titleLarge,
    sideStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    onSelect: (List<Int>) -> Unit = {},
) {
    // 初始值只在打开这一刻取一次：面板是一次性的（关掉即丢弃），
    // 之后选中项由每列自己维护。不用 columns 做 key —— 调用点每次组合都会新建 List，
    // 带上它等于每秒把用户滚到的位置重置回初始值。
    var indices by remember {
        mutableStateOf(columns.map { it.initialIndex.coerceIn(it.values.indices) })
    }

    GlassSheet(
        title = title,
        onDismiss = onDismiss,
        modifier = modifier,
        note = note,
        confirmText = confirmText,
        onConfirm = {
            // 换月后「日」列可能从 31 收成 28，下标跟着夹一次再交出去。
            onConfirm(indices.mapIndexed { i, v -> v.coerceIn(columns[i].values.indices) })
        },
    ) {
        WheelFrame(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = padH),
            itemHeight = itemHeight,
            visibleRows = visibleRows,
            centerStyle = centerStyle,
        ) {
            columns.forEachIndexed { i, spec ->
                if (spec.fixed) {
                    FixedWheelColumn(
                        text = spec.values.getOrElse(spec.initialIndex) { "" },
                        modifier = Modifier.weight(spec.weight),
                        style = centerStyle,
                    )
                } else {
                    // 值集合的**长度**一变（换月：28/29/30/31 天）就重建这一列：
                    // WheelColumn 的 rememberLazyListState 只在首次组合读 initialIndex，
                    // 不重建会停在一个已经不存在的下标上，显示空白。
                    key(spec.values.size) {
                        WheelColumn(
                            values = spec.values,
                            initialIndex = indices[i].coerceIn(spec.values.indices),
                            onSelect = { picked ->
                                indices = indices.toMutableList().also { it[i] = picked }
                                onSelect(indices)
                            },
                            modifier = Modifier.weight(spec.weight),
                            itemHeight = itemHeight,
                            visibleRows = visibleRows,
                            centerStyle = centerStyle,
                            sideStyle = sideStyle,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 时长滚轮面板：单列滚轮列出所有分钟档位，滚到哪档点「确定」就是哪档。
 *
 * 时间表设置页（上课/课间时长）用这一套。
 * 现在只是 [WheelPickerSheet] 的单列特例——保留这个名字，调用点不用改。
 */
@Composable
fun DurationSheet(
    title: String,
    options: List<Int>,
    initialMinutes: Int,
    onClose: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    WheelPickerSheet(
        title = title,
        columns = listOf(
            WheelSpec(
                values = options.map { "$it 分钟" },
                initialIndex = options.indexOf(initialMinutes).coerceAtLeast(0),
            ),
        ),
        padH = 64.dp,
        onDismiss = onClose,
        onConfirm = { onConfirm(options[it[0]]) },
    )
}
