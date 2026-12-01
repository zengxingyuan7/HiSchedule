package com.gdou.schedule.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gdou.schedule.domain.DEFAULT_TEMPLATE_ID
import com.gdou.schedule.domain.ScheduleTemplate
import com.gdou.schedule.ui.ScheduleViewModel
import com.gdou.schedule.ui.components.PageTopBar
import com.gdou.schedule.ui.components.PillButton
import com.gdou.schedule.ui.theme.Divider
import com.gdou.schedule.ui.theme.InteractionInk
import com.gdou.schedule.ui.theme.TextSecondary

/**
 * 时间表列表：全屏页，标题与设置页入口一致（「时间表设置」）。
 * 当前使用中的卡片加深边框，按钮在「使用 / 取消使用」间切换；点卡片进入编辑。
 */
@Composable
fun ScheduleTemplateScreen(
    vm: ScheduleViewModel,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (String) -> Unit,
) {
    val templates by vm.templates.collectAsState(initial = emptyList())
    val settings by vm.settings.collectAsState()

    LaunchedEffect(Unit) { vm.ensureDefaultTemplate() }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "时间表设置",
            onBack = onBack,
            actionText = "创建",
            onAction = onCreate,
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 20.dp,
                vertical = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(templates, key = { it.id }) { template ->
                TemplateCard(
                    template = template,
                    active = template.id == settings.activeTemplateId,
                    // 内置那套只读：只能看，不能改也不能删。
                    readOnly = template.id == DEFAULT_TEMPLATE_ID,
                    // 全应用只剩这一套时，它也不能被取消使用——否则课表就没有作息可用了。
                    onlyOne = templates.size == 1,
                    onOpen = { onEdit(template.id) },
                    onToggleUse = {
                        if (template.id == settings.activeTemplateId) vm.clearActiveTemplate()
                        else vm.useTemplate(template.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun TemplateCard(
    template: ScheduleTemplate,
    active: Boolean,
    readOnly: Boolean,
    onlyOne: Boolean,
    onOpen: () -> Unit,
    onToggleUse: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (active) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(if (active) 2.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    // 名字是用户自己起的，可能很长；宁可省略也不要挤掉右边的按钮。
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    // 内置那套改不了，就别再勾人去「编辑」了。
                    text = if (readOnly) "点击查看" else "点击进入编辑",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (active && onlyOne) {
                // 只有这一套时间表：按钮换成不可点的灰标签，说明它不能被取消。
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Text(
                        text = "默认使用中",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            } else if (active) {
                // 使用中：黑底白字胶囊（与全 app 的选中胶囊同一语言），点一下取消使用。
                PillButton(
                    text = "取消使用",
                    container = InteractionInk,
                    content = Color.White,
                    border = null,
                    onClick = onToggleUse,
                )
            } else {
                // 未使用：白底描边胶囊。
                PillButton(
                    text = "使用",
                    container = Color.Transparent,
                    content = TextSecondary,
                    border = BorderStroke(1.dp, Divider),
                    onClick = onToggleUse,
                )
            }
        }
    }
}
