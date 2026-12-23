package com.hischedule.app.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.hischedule.app.ui.MessageCenter
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.GlassSheetCard
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.DialogNote
import com.hischedule.app.ui.design.SoftPillButton
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.WarningInk

private enum class DialogScenario(val label: String) {
    NORMAL("普通确认"),
    DESTRUCTIVE("破坏性恢复确认"),
    BUSY("写库中禁点"),
    LONG("长文案"),
}

/** 弹窗 · 玻璃面板 · 弹出菜单 · 轻提示演练：全部走真实宿主与真实 backdrop。 */
@Composable
internal fun OverlayLabPage(env: DebugEnv) {
    var dialog by remember { mutableStateOf<DialogScenario?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var menuChoice by remember { mutableStateOf<String?>(null) }
    var sheetAction by remember { mutableStateOf<String?>(null) }
    var receivedCount by remember { mutableIntStateOf(0) }
    var lastMessages by remember { mutableStateOf(emptyList<String>()) }
    val sheetHost = LocalGlassSheetHost.current

    LaunchedEffect(Unit) {
        MessageCenter.messages.collect { msg ->
            receivedCount++
            lastMessages = (lastMessages + msg.text).takeLast(4)
        }
    }

    if (dialog != null) {
        val scenario = dialog!!
        AppConfirmDialog(
            title = when (scenario) {
                DialogScenario.NORMAL -> "删除这门课？"
                DialogScenario.DESTRUCTIVE -> "恢复这份备份？"
                DialogScenario.BUSY -> "正在恢复…"
                DialogScenario.LONG -> "确认这份很长的说明？"
            },
            subtitle = when (scenario) {
                DialogScenario.NORMAL -> "删除后本学期的这一时段会空出来。"
                DialogScenario.DESTRUCTIVE -> "本机现有的课表、考试、成绩与设置都会被替换。恢复前会自动保留当前数据，可在本页撤销。"
                DialogScenario.BUSY -> "写库中不可重复点击，按钮留在原位但点不动。"
                DialogScenario.LONG -> env.sample.courseName
            },
            icon = if (scenario == DialogScenario.DESTRUCTIVE) AppIcons.Restore else null,
            destructive = scenario == DialogScenario.DESTRUCTIVE,
            primaryLabel = when (scenario) {
                DialogScenario.NORMAL -> "删除"
                DialogScenario.DESTRUCTIVE -> "替换本机数据"
                DialogScenario.BUSY -> "正在恢复…"
                DialogScenario.LONG -> "我知道了"
            },
            primaryEnabled = scenario != DialogScenario.BUSY,
            secondaryLabel = "取消",
            onPrimary = { dialog = null },
            onSecondary = { dialog = null },
            onDismiss = { dialog = null },
        ) {
            DialogNote(
                when (scenario) {
                    DialogScenario.DESTRUCTIVE -> "学期 2 张 · 课程 18 门 · 考试 6 场 · 成绩 42 条"
                    DialogScenario.LONG -> "这是一段刻意写得很长的弹窗正文，用来观察 2.0 字号下标题、说明、正文与两颗按钮会不会被裁掉或挤出屏幕，同时确认玻璃卡片仍保持在同一层。"
                    else -> "正文示例：DialogNote 与按钮共用同一张玻璃卡片。"
                },
                color = if (scenario == DialogScenario.DESTRUCTIVE) WarningInk else TextSecondary,
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Xl),
    ) {
        ControlCard("确认弹窗 · 真实 AppConfirmDialog + AppDialogOverlay") {
            PillGroup {
                DialogScenario.entries.forEach { candidate ->
                    SoftPillButton(
                        text = candidate.label,
                        primary = dialog == candidate,
                        onClick = { dialog = candidate },
                    )
                }
            }
        }

        ControlCard("底部玻璃面板 · GlassSheetHost") {
            PillGroup {
                SoftPillButton(
                    text = "打开面板",
                    onClick = {
                        sheetHost?.show { close ->
                            GlassSheetCard {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.Md),
                                ) {
                                    Text(
                                        text = "真实 GlassSheetCard",
                                        fontSize = AppType.RowTitle,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = "观察下拉关闭、返回键、遮罩点击与 backdrop 采样。",
                                        fontSize = AppType.BodySmall,
                                        color = TextSecondary,
                                    )
                                    SoftPillButton(text = "关闭", primary = true, onClick = close)
                                }
                            }
                        }
                        sheetAction = "已打开"
                    },
                )
            }
            if (sheetAction != null) {
                Text(text = sheetAction!!, fontSize = AppType.Footnote, color = TextSecondary)
            }
        }

        ControlCard("弹出菜单 · AnimatedPopupMenu") {
            Box {
                PillGroup {
                    SoftPillButton(
                        text = "展开菜单",
                        primary = showMenu,
                        onClick = { showMenu = true },
                    )
                }
                if (showMenu) {
                    AnimatedPopupMenu(
                        items = listOf(
                            PopupMenuItem(label = "正式版通道", showCheck = true, checked = true) {
                                menuChoice = "正式版通道"; showMenu = false
                            },
                            PopupMenuItem(label = "预发布通道", showCheck = true) {
                                menuChoice = "预发布通道"; showMenu = false
                            },
                            PopupMenuItem(label = "禁用项", enabled = false) {},
                        ),
                        onDismiss = { showMenu = false },
                    )
                }
            }
            if (menuChoice != null) {
                Text(text = "选中：$menuChoice", fontSize = AppType.Footnote, color = TextSecondary)
            }
        }

        ControlCard("轻提示 · MessageCenter 连发与去重") {
            PillGroup {
                SoftPillButton(text = "发一条", onClick = { MessageCenter.post("导入失败，请检查网络") })
                SoftPillButton(
                    text = "连发 5 条",
                    onClick = { repeat(5) { index -> MessageCenter.post("连续操作 #${index + 1} 失败") } },
                )
                SoftPillButton(
                    text = "同句连发 3 次",
                    onClick = { repeat(3) { MessageCenter.post("同一句话还在屏幕上") } },
                )
            }
            Text(
                text = "共收到 $receivedCount 条事件（真实轻提示胶囊由 AppRoot 统一绘制，这里只记事件流）：",
                fontSize = AppType.Footnote,
                color = TextSecondary,
            )
            lastMessages.forEach { msg ->
                Text(text = "· $msg", fontSize = AppType.Footnote, color = TextPrimary)
            }
        }
    }
}

