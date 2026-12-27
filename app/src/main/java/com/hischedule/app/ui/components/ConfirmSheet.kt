package com.hischedule.app.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 底部触发的销毁性动作（删课表 / 删课程 / 删时段 / 学生账号页「退出登录」）的确认载体：**贴底的玻璃面板**。
 * 顶部 / 中部触发的确认走 [ConfirmDialog]（居中），不倒手去屏底。
 *
 * 为什么不是居中的 [AppConfirmDialog]：这几条确认永远是「手指刚在屏幕下半部分点过删除，
 * 紧接着要回答删不删」。卡片居中时，确认键落在屏幕中段，单手拇指够不到，得倒一次手；
 * 贴在底部的面板把「取消 / 删除」放在拇指自然停留的位置，点完就能走。
 *
 * 分工（2026-12-10 定）：
 * - **删除类** → 本组件（底部，确认键在拇指区）；
 * - **提示类**（撞课、课表已存在、更新提示、开学日期）→ [AppConfirmDialog]（居中，
 *   这类是「读一句话、点知道了」，不需要连续操作）。
 *
 * 卡片本体仍是 [GlassSheet]：圆角、左右留缝、离底距离、两个文字按钮的位置都和
 * 选择面板一模一样。这里不再铺第二层材质，也不给「删除」做红色实心块——
 * 只把字染成 error（[destructive]），面板的质感才不会被一块色块打断。
 *
 * @param confirmText 主操作文案，默认「删除」。
 * @param cancelText 传 null 只画一颗居中的确认按钮（极少用）。
 * @param note 标题下那句灰字说明（多张课表时列名字）。正文放 [content]。
 */
@Composable
fun ConfirmSheet(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    confirmText: String = "删除",
    cancelText: String? = "取消",
    note: String? = null,
    destructive: Boolean = true,
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    GlassSheet(
        title = title,
        onDismiss = onDismiss,
        modifier = modifier,
        note = note,
        confirmText = confirmText,
        cancelText = cancelText,
        confirmEnabled = confirmEnabled,
        confirmDestructive = destructive,
        onConfirm = onConfirm,
        content = content,
    )
}

/**
 * [ConfirmSheet] 的**居中**版本，走 [AppConfirmDialog]。
 *
 * 两者参数一一对应，选哪个只看触发点：**按钮在屏幕顶部 / 中部（右上角「更多」菜单的「登出」、
 * 时段行尾的「删除」）→ 这张卡片**；按钮在底部 → [ConfirmSheet]。手指刚点过的位置离确认键越近越好，
 * 倒一次手就是一次犹豫。顶部菜单要先收起再开卡片：菜单回调里只置一个 `mutableStateOf`，
 * 由组合树里的 `ConfirmDialog` 弹出（[AppConfirmDialog] 由全局宿主绘制，卡片本身不占布局）。
 *
 * @param note 标题下那句副标题，和 [ConfirmSheet] 的 `note` 同义。
 */
@Composable
fun ConfirmDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    confirmText: String = "删除",
    cancelText: String? = "取消",
    note: String? = null,
    destructive: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    AppConfirmDialog(
        title = title,
        onDismiss = onDismiss,
        modifier = modifier,
        subtitle = note,
        primaryLabel = confirmText,
        onPrimary = onConfirm,
        secondaryLabel = cancelText,
        onSecondary = onDismiss,
        destructive = destructive,
        content = content,
    )
}

/**
 * 在玻璃宿主上直接开一张 [ConfirmSheet]，省掉每处自己写 `show { close -> … }`。
 *
 * 只能在**事件回调**里调（和 [GlassSheetHost.show] 同一条约束）。
 *
 * 确认时先 `close()` 再执行 [onConfirm]：面板的退场动画（180ms）和「数据真的被删、
 * 列表开始重排」同时进行，看起来是「面板一走，那一行就没了」；
 * 反过来先删再关，面板会停在旧内容上多待一帧，背后的列表已经变了。
 */
fun GlassSheetHost.confirm(
    title: String,
    onConfirm: () -> Unit,
    confirmText: String = "删除",
    cancelText: String? = "取消",
    note: String? = null,
    destructive: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    show { close ->
        ConfirmSheet(
            title = title,
            onDismiss = close,
            onConfirm = {
                close()
                onConfirm()
            },
            confirmText = confirmText,
            cancelText = cancelText,
            note = note,
            destructive = destructive,
            content = content,
        )
    }
}
