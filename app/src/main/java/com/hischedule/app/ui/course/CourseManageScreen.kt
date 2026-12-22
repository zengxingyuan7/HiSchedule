package com.hischedule.app.ui.course

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hischedule.app.domain.displayName
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.theme.TextSecondary
import java.text.Collator
import java.util.Locale

/**
 * 课程管理：把当前课表里所有课按「一门课一行」列出来，点进去改或删。
 *
 * 课程在数据层是同名多行（一节上课时间一行），这一页按课名合并成一门：
 * 一行就是一整门课，点开进的是整门课的详情（全部时段都在），不再只能从课表格子里
 * 摸到其中一段时间。
 *
 * 排序按中文拼音（[Collator] 就是系统那套中文排序，和通讯录一致），
 * 不按周几/节次排——先找到课，再看它什么时候上。
 *
 * 删除只在详情页里：列表这一层只负责挑，不摆删除按钮，扫一眼课名时不会误触。
 */
@Composable
fun CourseManageScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onOpenCourse: (Long) -> Unit,
) {
    val semester by vm.selectedSemester.collectAsState()
    val courses by vm.selectedCourses.collectAsState()
    // 同名多行合并成一门：key 是课名，value 是它的全部时段（点它进整门课的详情）。
    val grouped = remember(courses) {
        val collator = Collator.getInstance(Locale.CHINA)
        courses.groupBy { it.name }
            .toList()
            .sortedWith(compareBy(collator) { it.first })
    }

    ScrollPage(
        topBar = {
            PageTopBar(title = "课程管理", onBack = onBack)
        },
        // 这一页没有底部胶囊，留白只到手腕舒服的位置，不按课表管理页的 160dp 算。
        contentPadding = PaddingValues(top = 8.dp, bottom = 112.dp),
        spacing = SettingsStyle.CardGap,
    ) {
        // 学年学期：这一页列的是「哪张课表」的课，光看顶栏「课程管理」看不出来。
        // 和卡片标题同一档灰字，缩进也和卡片标题一致；与下面卡片的间距交给 ScrollPage 的 spacing。
        semester?.let { shown ->
            Text(
                text = shown.displayName,
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
                modifier = Modifier.padding(start = SettingsStyle.ScreenPadding + 4.dp),
            )
        }
        when {
            // 选中课表被删掉之后这一页可能停在空态：说清是「没选课表」，不是「没课」。
            semester == null -> HintSlot { CenteredHint("还没有选择课表") }
            grouped.isEmpty() -> HintSlot { CenteredHint("还没有课程") }
            else -> SettingsCard(
                // 整页只有一张卡，课程一多就沿着卡往下排，行间一条发丝线。
                dividerStart = SettingsStyle.DividerStartNoIcon,
            ) {
                grouped.forEachIndexed { index, (name, slots) ->
                    if (index > 0) SettingsDivider()
                    SettingsRow(
                        // 只留课名：这一页是用来「找到那门课」的，上课时间点进去看。
                        title = name,
                        // 点哪一段都进同一门课：编辑页按课名取全部时段。
                        onClick = { slots.firstOrNull()?.let { onOpenCourse(it.id) } },
                    )
                }
            }
        }
    }
}
