package com.hischedule.app.scraper

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.School
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle

/**
 * 导课入口页：选学校，然后进对应的导课页。
 *
 * **一所学校只有一张卡**。校园网还是走学校的 WEBVPN，不再让用户选——
 * 进导课页后由 [JwNativeRouter] 自己探（`netcheck` 一次 302 就知道），
 * 判错了在页面里手选即可。原来分开的「校园网」「校外入口」两张卡，
 * 本质上就是把「我现在连的是不是校园网」这个问题推给用户。
 *
 * 已适配学校走**原生登录**（[NativeImportScreen]：学号密码 + 企业微信动态码，
 * 页面里没有 WebView）；协议哪天被学校改掉，还有「⋯ → 手动网页导入」这条后路
 * （[ImportScreen]），但它是后路，不占入口。
 *
 * 卡片风格沿用设置页那套（[SettingsCard] + [SettingsRow]）：白卡分组、54dp 行、
 * 行尾箭头。没有搜索入口：已适配学校就这一所，列表一眼看得完，单独一页搜索框
 * 只是把选学校这件事拆成两步。
 *
 * 这里**不再提供「自定义网址」入口**：能导的学校都该在 [JwSchools] 里登记
 * （课表解析器要跟它配套），放一个任意地址的入口只会让不支持的学校导进来一半。
 * 参考实现（`GDOU-haida-schedule`）也是同一种取舍。
 */
@Composable
fun SchoolPickerScreen(
    onBack: () -> Unit,
    onPickSchool: (JwSchool) -> Unit,
) {
    ScrollPage(
        topBar = {
            PageTopBar(
                title = "选择学校",
                onBack = onBack,
            )
        },
        contentPadding = PaddingValues(
            top = SettingsStyle.FirstCardGap,
            bottom = 24.dp,
        ),
        spacing = SettingsStyle.CardGap,
    ) {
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
