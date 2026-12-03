package com.hischedule.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import java.time.LocalDate

/**
 * 创建新学期弹窗：选学年（滚轮）+ 学期（胶囊），确定后建一个**空课表**并切换过去。
 *
 * 课表管理的「创建新学期」和主页空课表的「创建新课表」用的是同一个弹窗——
 * 两处入口各写一套的话，滚轮手感、覆盖提示、按钮文案迟早会跑偏。
 *
 * 不再有「教务自动识别 / 手动创建」二选一：创建就是建空学期，
 * 课程之后在课表页手动添加或从教务导入。
 * 选中的学期如果已经存在，就地提示将删除原课表，确认按钮变成「删除并重建」。
 */
@Composable
internal fun CreateSemesterDialog(
    semesters: List<Semester>,
    courseCount: (String) -> Int?,
    onCreate: (name: String, startDate: LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val baseYear = LocalDate.now().year
    val years = remember(baseYear) { (baseYear - 4..baseYear + 4).toList() }
    var pickYear by remember { mutableStateOf(baseYear) }
    var pickTerm by remember { mutableStateOf(1) }
    val startDate =
        if (pickTerm == 1) LocalDate.of(pickYear, 9, 1) else LocalDate.of(pickYear + 1, 3, 1)
    val name = "$pickYear-${pickYear + 1} 第${pickTerm}学期"
    // 同名学期已存在 → 本次创建等于覆盖，要明确告诉用户原课表会被删掉。
    val existing = semesters.firstOrNull { it.name == name }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                Text(
                    text = "选择学期",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "只创建空课表，课程稍后添加",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "学年",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                // 学年用滚轮（与开学日期页同款），学期保留胶囊。
                WheelFrame(itemHeight = 44.dp) {
                    WheelColumn(
                        values = years.map { "${it}-${it + 1}学年" },
                        initialIndex = years.indexOf(baseYear),
                        onSelect = { pickYear = years[it] },
                        modifier = Modifier.fillMaxWidth(),
                        itemHeight = 44.dp,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "学期",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip(
                        text = "第1学期",
                        selected = pickTerm == 1,
                        onClick = { pickTerm = 1 },
                    )
                    SelectChip(
                        text = "第2学期",
                        selected = pickTerm == 2,
                        onClick = { pickTerm = 2 },
                    )
                }
                Spacer(Modifier.height(12.dp))
                // 固定高度的提示位：默认提示一行、覆盖警告两行，都在同一格子里垂直居中，
                // 切学期时提示内容变化不会把弹窗高度撑来撑去。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (existing == null) {
                        Text(
                            text = "开学日期默认 $startDate，教学周数默认 $DEFAULT_SEMESTER_WEEKS 周；" +
                                "两者创建后都能在「学期管理 → 管理」里调整。",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    } else {
                        val n = courseCount(existing.id)
                        Text(
                            text = if (n != null && n > 0) {
                                "「${existing.name}」已存在，含 $n 门课；创建空课表会删除原有课表，且不可恢复。"
                            } else {
                                "「${existing.name}」已存在（空课表），确认后将重建该学期。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(
                        text = "取消",
                        container = Color.Transparent,
                        content = TextSecondary,
                        border = BorderStroke(1.dp, Divider),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        onClick = { onCreate(name, startDate) },
                        shape = RoundedCornerShape(percent = 50),
                        color = if (existing == null) InteractionInk else MaterialTheme.colorScheme.error,
                        contentColor = Color.White,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = if (existing == null) "创建空课表" else "删除并重建",
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 二选一胶囊：选中黑底白字，未选浅底描边。 */
@Composable
private fun SelectChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = 50),
        color = if (selected) InteractionInk else Color(0xFFF9FAFB),
        contentColor = if (selected) Color.White else TextPrimary,
        border = if (selected) null else BorderStroke(1.dp, Divider),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}
