package com.gdou.schedule.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gdou.schedule.domain.DEFAULT_TEMPLATE_ID
import com.gdou.schedule.domain.ScheduleTemplate
import com.gdou.schedule.ui.ScheduleViewModel
import com.gdou.schedule.ui.components.CurrentBadge
import com.gdou.schedule.ui.components.PageTopBar
import com.gdou.schedule.ui.components.PillButton
import com.gdou.schedule.ui.theme.Divider
import com.gdou.schedule.ui.theme.InteractionInk
import com.gdou.schedule.ui.theme.TextSecondary

/**
 * 时间表列表：全屏页，标题与设置页入口一致（「时间表设置」）。
 *
 * 两种状态，靠右上角一个「管理」切换：
 * - 平时：点卡片 = 设为正在使用，黑边就是「当前这套」，右侧只留一颗「详情」；
 * - 管理中（按钮变「完成」）：卡片右侧长出设置和删除两颗钮，
 *   点设置进编辑页改作息，点删除先弹确认再删掉。
 *
 * 卡片上不再挂第二个按钮，新建入口统一收到页面底部的黑色胶囊里。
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
    var editing by remember { mutableStateOf(false) }
    // 等着确认删除的那条：删除不可恢复，先问一句再动手。
    var pendingDelete by remember { mutableStateOf<ScheduleTemplate?>(null) }

    LaunchedEffect(Unit) { vm.ensureDefaultTemplate() }

    Column(modifier = Modifier.fillMaxSize()) {
        PageTopBar(
            title = "时间表设置",
            onBack = onBack,
            actionText = if (editing) "完成" else "管理",
            onAction = { editing = !editing },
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
                val active = template.id == settings.activeTemplateId
                TemplateCard(
                    template = template,
                    active = active,
                    editing = editing,
                    onTap = {
                        // 已经是当前这套就不用再写一遍库，点了没反应比闪一下更自然。
                        if (!active) vm.useTemplate(template.id)
                    },
                    // 平时（默认界面）：右侧给一颗「详情」，内置那套只能这样看内容，
                    // 自定义那套进去就是改作息；卡片本身仍然点一下 = 使用。
                    onDetail = if (editing) null else ({ onEdit(template.id) }),
                    // 管理态才给齿轮；内置那套只能看，不给钮，免得点进去发现啥也改不了。
                    onSettings = if (editing && template.id != DEFAULT_TEMPLATE_ID) {
                        { onEdit(template.id) }
                    } else {
                        null
                    },
                    // 删除从编辑页收到这里：跟设置钮并排，一次管理就能改或删。
                    onDelete = if (editing && template.id != DEFAULT_TEMPLATE_ID) {
                        { pendingDelete = template }
                    } else {
                        null
                    },
                )
            }
        }
        // 新建入口常驻底部：黑底白字胶囊，与卡片上的黑边共用一套黑白语言。
        // 不铺满整行，按文字宽度收成一颗居中的短胶囊。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                onClick = onCreate,
                shape = RoundedCornerShape(percent = 50),
                color = InteractionInk,
                contentColor = Color.White,
                modifier = Modifier.wrapContentWidth(),
            ) {
                Text(
                    text = "+ 创建新时间表",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 36.dp, vertical = 14.dp),
                )
            }
        }
    }

    // 删除确认：白底圆角卡 + 两颗胶囊，与学期管理的删除是同一套语言。
    val target = pendingDelete
    if (target != null) {
        val deletingActive = target.id == settings.activeTemplateId
        Dialog(onDismissRequest = { pendingDelete = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                    Text(
                        text = "删除「${target.name}」？",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = InteractionInk,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "这套作息的节次和上课时间会一起删掉，且不可恢复。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InteractionInk,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (deletingActive) {
                            "它正在使用，删除后会自动切回内置的「广海时间表」。"
                        } else {
                            "当前正在使用的时间表不受影响。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (deletingActive) MaterialTheme.colorScheme.error else TextSecondary,
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(
                            text = "取消",
                            container = Color.Transparent,
                            content = TextSecondary,
                            border = BorderStroke(1.dp, Divider),
                            onClick = { pendingDelete = null },
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            onClick = {
                                val id = target.id
                                pendingDelete = null
                                vm.deleteTemplate(id)
                            },
                            shape = RoundedCornerShape(percent = 50),
                            color = MaterialTheme.colorScheme.error,
                            contentColor = Color.White,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "删除",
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
}

@Composable
private fun TemplateCard(
    template: ScheduleTemplate,
    active: Boolean,
    editing: Boolean,
    onTap: () -> Unit,
    onDetail: (() -> Unit)?,
    onSettings: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val shape = RoundedCornerShape(16.dp)
    // 正在使用 = 黑色粗描边。不用主题色点缀：整页只有黑白灰，一眼就能看出哪套是当前用的。
    val borderWidth = if (active) 2.dp else 1.dp
    val borderColor = if (active) InteractionInk else Divider
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(borderWidth, borderColor, shape)
            // 浏览态整卡可点 = 使用；修改态整卡不动，动手的入口只有右侧那颗钮。
            .then(if (editing) Modifier else Modifier.clickable(onClick = onTap))
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    // 名字是用户自己起的，可能很长；宁可省略也不要撑破卡片。
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // 当前这套挂个黑胶囊，跟学期卡同一套标法：不用比描边粗细。
                if (active) {
                    Spacer(Modifier.width(6.dp))
                    CurrentBadge()
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = when {
                    // 修改状态下说清楚点哪里；内置那套没有入口，直接说明不能改。
                    editing -> if (template.id == DEFAULT_TEMPLATE_ID) {
                        "内置时间表，不可修改"
                    } else {
                        "点右侧设置修改"
                    }
                    active -> "当前课表按这套作息"
                    else -> "点击设为正在使用"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (active) InteractionInk else TextSecondary,
            )
        }
        if (onDetail != null) {
            Spacer(Modifier.width(12.dp))
            // 平时右侧那颗「详情」：白底描边胶囊，和整卡的黑边同属一套黑白灰。
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color.White)
                    .border(1.dp, Divider, RoundedCornerShape(percent = 50))
                    .clickable(onClick = onDetail)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "详情",
                    style = MaterialTheme.typography.labelMedium,
                    color = InteractionInk,
                    maxLines = 1,
                )
            }
        }
        if (onSettings != null) {
            Spacer(Modifier.width(12.dp))
            // 与学期卡那颗设置钮同一套：白底描边圆形，32dp。
            Box(
                modifier = Modifier
                    .size(ManageButtonSize)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color.White)
                    .border(1.dp, Divider, RoundedCornerShape(percent = 50))
                    .clickable(onClick = onSettings),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "时间表设置",
                    tint = InteractionInk,
                    modifier = Modifier.size(ManageIconSize),
                )
            }
        }
        if (onDelete != null) {
            Spacer(Modifier.width(8.dp))
            // 删除钮与设置钮同尺寸同底子，只把图标染红——危险感交给颜色，不换版式。
            Box(
                modifier = Modifier
                    .size(ManageButtonSize)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color.White)
                    .border(1.dp, Divider, RoundedCornerShape(percent = 50))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "删除时间表",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(ManageIconSize),
                )
            }
        }
    }
}

/** 修改态右侧设置钮的尺寸，与学期管理里的同款钮对齐。 */
private val ManageButtonSize = 32.dp
private val ManageIconSize = 16.dp
