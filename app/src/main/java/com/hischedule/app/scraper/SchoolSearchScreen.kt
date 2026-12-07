package com.hischedule.app.scraper

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.InteractionPale
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 学校搜索子页：从选择学校页右上角进入，顶栏写「搜索学校」，下面才是搜索框。
 *
 * 只按校名过滤（标签和副标题不参与检索）；没输入时下方保持空白，不预先列出学校。
 * 点结果直接进导入页，不再回这页二次确认。
 */
@Composable
fun SchoolSearchScreen(
    onBack: () -> Unit,
    onPickSchool: (JwSchool) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val keyword = query.trim()
    val matched = JwSchools.all.filter { school ->
        keyword.isEmpty() || school.name.contains(keyword, ignoreCase = true)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(title = "搜索学校", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = SettingsStyle.FirstCardGap, bottom = 24.dp),
        ) {
            SchoolSearchBar(
                query = query,
                onQueryChange = { query = it },
                focusRequester = focusRequester,
                modifier = Modifier.padding(horizontal = SettingsStyle.ScreenPadding),
            )
            Spacer(Modifier.height(SettingsStyle.CardGap))

            // 没输入就保持空白，不预先列出学校；输入后搜不到才给提示。
            if (keyword.isNotEmpty() && matched.isEmpty()) {
                Text(
                    text = "没有找到匹配的学校",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = SettingsStyle.ScreenPadding + 4.dp,
                            vertical = 20.dp,
                        ),
                )
            } else if (keyword.isNotEmpty()) {
                SettingsCard(title = "搜索结果") {
                    matched.forEachIndexed { index, school ->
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
}

/** 搜索栏：中性浅灰底 46dp 圆角矩形，左边放大镜、右边清空；光标用 App 区别色蓝。 */
@Composable
private fun SchoolSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            // 浅灰底：比纯白低几档即可，只看得出「是个输入区」，不上赛过卡片的灰。
            .background(InteractionPale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
            // 光标用 App 的区别色蓝：键盘已呼出时能看到插入位置。
            cursorBrush = SolidColor(Accent),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
            decorationBox = { inner ->
                // placeholder 和内层输入框必须同时绘制：只在空值时把 inner 换成占位符，
                // 光标（属于 inner）也会一起消失——键盘弹出了却看不到插入位置。
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "搜索学校名称",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "清空搜索",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
    }
}
