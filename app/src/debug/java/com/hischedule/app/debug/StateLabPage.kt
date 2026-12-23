package com.hischedule.app.debug

import androidx.compose.foundation.layout.Arrangement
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
import com.hischedule.app.ui.components.AgendaCard
import com.hischedule.app.ui.components.AgendaDivider
import com.hischedule.app.ui.components.AgendaRow
import com.hischedule.app.ui.components.EmptyHint
import com.hischedule.app.ui.components.StateTransition
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.SoftPillButton
import com.hischedule.app.ui.settings.LoadFailed
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private enum class PageState(val label: String) {
    LOADING("加载中"), EMPTY("空态"), ERROR("失败"), CONTENT("有内容"),
}

/**
 * 页面状态演练：驱动真实的 [StateTransition]（考试 / 成绩 / 空教室四处共用），
 * 观察 180ms 淡入 + 8dp 上浮 + SizeTransform 高度补间。
 */
@Composable
internal fun StateLabPage(env: DebugEnv) {
    var state by remember { mutableStateOf(PageState.LOADING) }
    var autoCycle by remember { mutableStateOf(false) }
    var rowCount by remember { mutableIntStateOf(3) }

    LaunchedEffect(autoCycle) {
        while (autoCycle) {
            delay(1400)
            state = when (state) {
                PageState.LOADING -> PageState.EMPTY
                PageState.EMPTY -> PageState.ERROR
                PageState.ERROR -> PageState.CONTENT
                PageState.CONTENT -> PageState.LOADING
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Xl),
    ) {
        StateTransition(state = state, label = "debugPageState") { target ->
            when (target) {
                PageState.LOADING -> HintSlot { CenteredHint("正在获取…") }
                PageState.EMPTY -> HintSlot {
                    EmptyHint(icon = AppIcons.FilePenLine, text = "暂无考试安排")
                }
                PageState.ERROR -> HintSlot { LoadFailed(onRetry = { autoCycle = false; state = PageState.CONTENT }) }
                PageState.CONTENT -> AgendaCard {
                    repeat(rowCount) { index ->
                        if (index > 0) AgendaDivider()
                        val tone = CourseTones[index % CourseTones.size]
                        AgendaRow(
                            start = String.format("%02d:30", 8 + index * 2),
                            end = String.format("%02d:15", 9 + index * 2),
                            barColor = tone.ink,
                            title = "${env.sample.courseName} ${index + 1}",
                            meta = listOf(env.sample.location, env.sample.teacher)
                                .filter { it.isNotBlank() }.joinToString(" · "),
                        )
                    }
                }
            }
        }

        ControlCard("语义状态 · 观察淡入淡出与高度补间") {
            PillGroup {
                PageState.entries.forEach { candidate ->
                    SoftPillButton(
                        text = candidate.label,
                        primary = state == candidate,
                        onClick = { autoCycle = false; state = candidate },
                    )
                }
                SoftPillButton(
                    text = if (autoCycle) "停止循环" else "自动循环四态",
                    primary = autoCycle,
                    onClick = { autoCycle = !autoCycle },
                )
            }
        }

        ControlCard("内容行数 · 改变与 220dp 提示槽的高度差") {
            PillGroup {
                listOf(1, 3, 6).forEach { count ->
                    SoftPillButton(
                        text = "$count 行",
                        primary = rowCount == count,
                        onClick = {
                            rowCount = count
                            autoCycle = false
                            state = PageState.CONTENT
                        },
                    )
                }
            }
            Text(
                text = "加载 / 空 / 失败都占 HintSlot 220dp；内容行数不同，SizeTransform 的补间幅度也不同。",
                fontSize = AppType.Footnote,
                color = TextSecondary,
            )
        }
    }
}

