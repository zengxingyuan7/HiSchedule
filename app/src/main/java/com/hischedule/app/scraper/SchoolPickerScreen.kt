package com.hischedule.app.scraper

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 导课入口页：先选已适配的学校，再进对应教务系统的 WebView。
 *
 * 卡片风格沿用设置页那套（[SettingsCard] + [SettingsRow]）：白卡分组、54dp 行、
 * 行尾箭头。当前只列出 [JwSchools] 里登记的学校，外加一个自定义网址入口——
 * 自定义进去后地址栏留空，由用户自己输教务地址。
 *
 * 右上角搜索按钮跳到独立的 [SchoolSearchScreen]，搜索框和结果都留在那一页，
 * 不挤占这个入口页的空间。
 *
 * 「已适配」指这套课表解析器（正方 / 金智）已在对应的教务系统上验证过；
 * 具体用哪套解析器仍是进入页面后按 DOM 自动识别，不由学校卡决定。
 */
@Composable
fun SchoolPickerScreen(
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onPickSchool: (JwSchool) -> Unit,
    onCustom: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "选择学校",
            onBack = onBack,
            actionIcon = Icons.Outlined.Search,
            actionIconDescription = "搜索学校",
            onActionIcon = onSearch,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = SettingsStyle.FirstCardGap, bottom = 24.dp),
        ) {
            // 操作提示紧跟顶栏、作为第一行：先告诉用户进去之后要做什么，
            // 再让他挑入口。收成一句一行，不做换行的两行说明。
            Text(
                text = "翻到课表页后点右上角「识别」",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = SettingsStyle.ScreenPadding),
            )

            Spacer(Modifier.height(SettingsStyle.CardGap))
            // 自定义入口放最上面：能在这里找到入口的人，通常就是学校不在列表里的那种；
            // 已适配学校是「点一下就行」的多数路径，排在它下面。
            SettingsCard {
                SettingsRow(
                    title = "自定义网址",
                    subtitle = "手动输入教务系统地址",
                    icon = Icons.Outlined.Language,
                    onClick = onCustom,
                )
            }

            Spacer(Modifier.height(SettingsStyle.CardGap))
            SettingsCard(title = "已适配学校") {
                JwSchools.all.forEachIndexed { index, school ->
                    if (index > 0) SettingsDivider()
                    SettingsRow(
                        title = school.name,
                        subtitle = school.subtitle,
                        tags = school.tags,
                        icon = Icons.Outlined.School,
                        onClick = { onPickSchool(school) },
                    )
                }
            }
        }
    }
}
