package com.hischedule.app.ui.settings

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
import com.hischedule.app.domain.DEFAULT_TEMPLATE_ID
import com.hischedule.app.domain.ScheduleTemplate
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.PillButton
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 时间表列表：全屏页，标题与设置页入口一致（「时间表设置」）。
 *
 * 两种状态，靠右上角一个「管理」切换：
 * - 平时：点卡片 = 进编辑页；右侧胶囊「使用 / 取消使用」切换当前作息，
 *   正在用的那套黑粗描边 + 白底描边「取消使用」钮，其余细灰描边 + 黑色「使用」钮；
 * - 管理中（按钮变「完成」）：卡片右侧只留一颗删除钮，点删除先弹确认再删掉。
 *
 * 新建入口统一收到页面底部的黑色胶囊里。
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
                    // 平时点卡片 = 进编辑页（与参考版式「点击进入编辑」一致）；
                    // 管理态整卡不动，动手的入口只有右侧那两颗钮。
                    onTap = if (editing) null else ({ onEdit(template.id) }),
                    // 右侧胶囊：没在用的点一下 = 使用；正在用的点一下 = 取消使用。
                    onToggleUse = if (editing) null else {
                        {
                            if (!active) vm.useTemplate(template.id)
                        }
                    },
                    // 删除从编辑页收到这里：管理态一次就能删。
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

/**
 * 一张时间表卡片：大圆角白卡 + 描边，左上标题、下方灰色说明行，右侧一颗胶囊按钮。
 *
 * 正在使用的这套描边粗一档（黑），按钮变「取消使用」（白底描边）；
 * 其余细描边灰，按钮是黑色实心「使用」。点卡片整体 = 进编辑页。
 * 管理模式下右侧换成设置 + 删除两颗圆钮，点卡片不再有动作。
 */
@Composable
private fun TemplateCard(
    template: ScheduleTemplate,
    active: Boolean,
    editing: Boolean,
    onTap: (() -> Unit)?,
    onToggleUse: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val shape = RoundedCornerShape(18.dp)
    // 正在使用 = 黑色粗描边。不用主题色点缀：整页只有黑白灰，一眼就能看出哪套是当前用的。
    val borderWidth = if (active) 2.dp else 1.dp
    val borderColor = if (active) InteractionInk else Divider
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(borderWidth, borderColor, shape)
            .then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = template.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = InteractionInk,
                // 名字是用户自己起的，可能很长；宁可省略也不要撑破卡片。
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = when {
                    // 修改状态下说清楚点哪里；内置那套没有入口，直接说明不能改。
                    editing -> if (template.id == DEFAULT_TEMPLATE_ID) {
                        "内置时间表，不可删除"
                    } else {
                        "点右侧删除钮删除"
                    }
                    else -> "点击进入编辑"
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        if (onToggleUse != null) {
            Spacer(Modifier.width(12.dp))
            // 右侧胶囊：正在用 = 白底描边「取消使用」，没在用 = 黑色实心「使用」。
            // 与参考版式同构（右缘垂直居中一颗按钮），配色换成黑白灰。
            Surface(
                onClick = onToggleUse,
                shape = RoundedCornerShape(percent = 50),
                color = if (active) Color.Transparent else InteractionInk,
                contentColor = if (active) InteractionInk else Color.White,
                border = if (active) BorderStroke(1.dp, InteractionInk) else null,
            ) {
                Text(
                    text = if (active) "取消使用" else "使用",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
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
