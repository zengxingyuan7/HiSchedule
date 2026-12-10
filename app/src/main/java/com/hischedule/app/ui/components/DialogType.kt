package com.hischedule.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import com.hischedule.app.ui.design.AppType

/**
 * 弹窗排版：居中弹窗（[AppDialog]）与底部面板（[GlassSheet]）共用这一套。
 *
 * 依据是苹果的 alert：标题 17pt 半粗、说明 13pt、按钮 17pt，主次只靠字重分。
 * 三个元素在两种载体上取同一档，同一个确认动作不会因为「在屏幕中间」还是「贴在底部」
 * 而字不一样大。
 *
 * 以前两边各写各的：居中弹窗用 Material 的 `titleMedium`(16) / `bodyMedium`(14)，
 * 底部面板用 `titleLarge`(22) / 13sp——「清除登录缓存」因此比「删除课表」小一号。
 * `titleLarge` 22sp 是页面级大标题（关于页那种），不该拿来当弹窗标题。
 *
 * 行高不单独写：从 [MaterialTheme.typography] 对应那一档继承（约 1.4 倍），
 * 两种载体自然一致。改字号只能从这里改，别在调用处就地写 sp。
 */
object DialogType {
    /** 标题：17sp 半粗。 */
    val Title: TextStyle
        @Composable get() = MaterialTheme.typography.titleMedium.copy(fontSize = AppType.Title)

    /** 标题下那句说明：13sp，用次级灰。 */
    val Note: TextStyle
        @Composable get() = MaterialTheme.typography.bodyMedium.copy(fontSize = AppType.BodySmall)

    /** 操作按钮文字：17sp（主操作 SemiBold、次操作 Medium，由 [TextActionButton] 分）。 */
    val Action: TextStyle
        @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontSize = AppType.Title)
}
