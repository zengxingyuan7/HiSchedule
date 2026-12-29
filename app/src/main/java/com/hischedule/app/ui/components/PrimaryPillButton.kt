package com.hischedule.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.AccentFill
import com.hischedule.app.ui.theme.OnAccent

/** 全宽主按钮高度（欢迎页、登录页共用，和玻璃 dock 胶囊同一分量）。 */
private val PrimaryPillHeight = 56.dp

/**
 * 全宽主行动按钮：`AccentFill` 实心胶囊 + `OnAccent` 文字（深色白字 4.59:1），按下轻缩到 0.97、松手回弹。
 *
 * 什么时候用：欢迎页「登录教务，导入课表」、登录页「登录 / 完成认证」这种
 * **一屏只有一颗、按下就推进主流程**的按钮。
 * 什么时候别用：页面内的轻动作（用 [SoftPillButton]）、玻璃层上的动作（用 [LiquidActionButton]）、
 * 二次确认弹窗里的按钮（弹窗自带按钮）。禁用时整颗降到 0.4 透明度并关掉点击，
 * 宽度保持不动，文案切换不会让布局跳。
 *
 * @param icon 文案右侧的可选图标（如欢迎页的右箭头）；正常登录按钮不需要图标，传 null。
 * @param loading 进行中：文案前加转圈、关掉点击，但**保留主色不降到禁用透明度**，
 *   避免加载时整颗按钮发灰；文案本身不换语义动词（「登录中…」仍属「登录」）。
 */
@Composable
fun PrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !loading) 0.97f else 1f,
        animationSpec = tween(AppMotion.Press),
        label = "primaryPillPress",
    )
    Box(
        modifier = modifier
            // 含文字：大字号下按内容长高，不裁字；1.0 字号仍由 56dp 兜底。
            .heightIn(min = PrimaryPillHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled || loading) 1f else 0.4f
            }
            .clip(AppRadius.Capsule)
            .background(AccentFill)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(AppSpacing.Lg),
                    strokeWidth = 2.dp,
                    color = OnAccent,
                )
                Spacer(Modifier.width(AppSpacing.Xs))
            }
            Text(
                text = text,
                fontSize = AppType.Title,
                fontWeight = FontWeight.SemiBold,
                color = OnAccent,
                maxLines = 1,
            )
            if (icon != null) {
                Spacer(Modifier.width(AppSpacing.Xs))
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = OnAccent,
                    modifier = Modifier.size(AppSpacing.Lg),
                )
            }
        }
    }
}
