package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.Semester
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.WheelColumn
import com.hischedule.app.ui.components.WheelFrame
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 教学周数：单列滚轮选 1..[MAX_SEMESTER_WEEKS]，确认后写回当前课表。
 *
 * 与「开学日期」同一套版式（大号预览 + 滚轮 + 黑胶囊确认）：
 * 这两个值一起决定「今天是第几周」，放在相邻的两个入口里，操作手感也该一致。
 * 改周数不动课程数据，但排到新范围之外的课会被裁掉，页面里把这点写明。
 */
@Composable
fun SemesterWeeksScreen(vm: ScheduleViewModel, onBack: () -> Unit) {
    val semester by vm.currentSemester.collectAsState(initial = null)
    // 学期异步到达：用 id 作 key，等真实数据到了再整体建一次，
    // 滚轮直接停在当前周数上，不会先跳一下默认 20 周。
    key(semester?.id) {
        SemesterWeeksContent(vm = vm, semester = semester, onBack = onBack)
    }
}

@Composable
private fun SemesterWeeksContent(
    vm: ScheduleViewModel,
    semester: Semester?,
    onBack: () -> Unit,
) {
    val weeks = remember { (1..MAX_SEMESTER_WEEKS).toList() }
    var pick by remember {
        mutableStateOf((semester?.totalWeeks ?: 20).coerceIn(1, MAX_SEMESTER_WEEKS))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "教学周数",
            onBack = onBack,
            // 与「开学日期」页、课表管理页同一颗顶栏白胶囊。
            actionText = "保存",
            actionEnabled = semester != null,
            onAction = {
                vm.setTotalWeeks(pick)
                onBack()
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
        ) {
            // 与开学日页一致：卡片顶到顶栏下方定距处起排，两页翻动时卡片顶边不动。
            Spacer(Modifier.height(SettingsStyle.FirstCardGap))
            // 与「开学日期」页同构：一张白卡收住「课表总周数 + 滚轮 + 说明」。
            Surface(
                shape = RoundedCornerShape(SettingsStyle.CardCorner),
                color = AppSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsStyle.ScreenPadding),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "这张课表一共安排",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    // 固定高度：数字从个位涨到两位、或系统字号调大时会撑高布局，
                    // 下方滚轮跟着跳就稳不住了。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${pick}周",
                            fontSize = 52.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Spacer(Modifier.height(22.dp))
                    SettingsDivider(start = 20.dp, end = 20.dp)
                    Spacer(Modifier.height(22.dp))

                    Text(
                        text = "选择${semester?.name ?: "当前课表"}的教学周数",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    )
                    Spacer(Modifier.height(14.dp))

                    WheelFrame(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        itemHeight = 56.dp,
                    ) {
                        WheelColumn(
                            values = weeks.map { "${it}周" },
                            initialIndex = weeks.indexOf(pick),
                            onSelect = { pick = weeks[it] },
                            modifier = Modifier.fillMaxWidth(),
                            itemHeight = 56.dp,
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "调小周数后，排在新范围之外的课程不会显示（数据仍在，改回来就恢复）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                    )
                }
            }
        }
    }
}
