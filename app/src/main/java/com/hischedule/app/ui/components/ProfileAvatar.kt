package com.hischedule.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.AvatarTone
import com.hischedule.app.ui.theme.AvatarTones
import com.hischedule.app.ui.theme.SurfaceContainer
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.avatarTone

/** 头像大字/小字的分界：≥48dp 当作身份头像（我的页账号卡 56dp / 账号页 60dp / 资料页 72dp），显示名全字；以下只显示名首字。 */
private val AvatarLargeThreshold = 48.dp

/** 常见复姓：取「名」时剥掉两个字的姓，避免「欧阳娜娜」被切成「阳娜娜」。 */
private val CompoundSurnames = setOf(
    "欧阳", "上官", "司马", "诸葛", "东方", "皇甫", "尉迟", "公孙", "慕容", "夏侯",
    "宇文", "长孙", "司徒", "司空", "令狐", "钟离", "轩辕", "拓跋", "独孤", "南宫",
    "西门", "东郭", "呼延", "申屠", "太史", "端木", "百里", "东野", "万俟", "闻人",
    "淳于", "单于", "赫连", "澹台", "公冶", "宗政", "濮阳", "公羊", "乐正", "漆雕",
    "谷梁", "宰父", "巫马", "亓官", "段干", "东门", "南门", "微生", "公西", "公良",
    "公仪", "梁丘", "左丘", "公伯", "公户", "公乘", "公皙", "南荣", "子车", "羊舌",
    "第五", "夹谷", "壤驷", "即墨", "达奚",
)

/**
 * 从姓名里取「名」：去掉姓（常见复姓按两字剥，其余按一字剥）。
 *
 * 例：曾星源 → 星源；张三 → 三；欧阳娜娜 → 娜娜。
 * 空串 / null 返回 null；单字姓名（剥完为空）退回原字。
 */
fun givenNameOf(fullName: String?): String? {
    val trimmed = fullName?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val cut = if (trimmed.length > 2 && trimmed.take(2) in CompoundSurnames) 2 else 1
    return trimmed.drop(cut).ifBlank { trimmed }
}

/**
 * 账号头像：圆形彩底 + 姓名里的「名」反白字；没姓名时退回中性灰底 + 描边人形占位。
 *
 * 什么时候用：学生账号页的身份头、我的页账号卡这类「账号身份」位置。
 * 什么时候别用：设置行行首的普通图标（用裸描边图标，不要套圆底）。
 *
 * 彩底按名字稳定取色（`avatarTone`：同一名字永远同一色，深浅各一套），取 iOS 联系人 /
 * Apple ID 默认头像的做法——教务不提供学生照片，字标头像是同一路数，2026-12-19 用户
 * 嫌白底黑字太单调后改。**没有姓名时不给身份色**：未登录就保持中性灰底，不凭空染一颗。
 *
 * 大字头像（资料页 72dp）显示名全字（「星源」，名超过两个字取前两字）；
 * 行内小头像（40dp）只显示名的首字（「星」）——两个汉字压进小圆会糊，单字更清楚。
 * 字号分三档：大圆单字 36sp（`AppType.Display`）、大圆双字 22sp（`Hero`）、小圆单字 17sp（`Title`）。
 * 72dp 圆的内接正方形边长约 51dp：单字 36sp 居中后四周仍留约 18dp，双字 22sp 并排宽约 44dp
 * 也塞得进去，字标饱满但不顶圆边（2026-12-19 用户嫌字小、留白太多后整体上提一档）。
 *
 * 头像右下角不再叠状态点（在线绿点 / 离线灰点已删除）：账号状态改由姓名下的文字
 * 「在线 / 离线 · 需重新登录」表达。
 *
 * @param givenName 姓名去掉姓后的名（用 [givenNameOf] 取）；null / 空串走中性灰底占位
 * @param size 圆直径：资料页 / 我的页账号区 72dp
 */
@Composable
fun ProfileAvatar(
    givenName: String?,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
) {
    val large = size >= AvatarLargeThreshold
    val label = givenName?.trim().orEmpty().let { if (large) it.take(2) else it.take(1) }
    // 彩底按名字取，随深浅模式翻；没身份就用中性灰，别给未登录的人染上一颗身份色。
    val tone: AvatarTone = if (label.isEmpty()) {
        AvatarTone(background = SurfaceContainer, ink = TextSecondary)
    } else {
        avatarTone(givenName, AvatarTones)
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tone.background),
        contentAlignment = Alignment.Center,
    ) {
        if (label.isEmpty()) {
            Icon(
                imageVector = AppIcons.User,
                contentDescription = null,
                tint = tone.ink,
                modifier = Modifier.size(size * 0.42f),
            )
        } else {
            Text(
                text = label,
                fontSize = when {
                    // 身份头像按圆径分档：72dp 资料头像用 Display/Hero(36/22sp)；
                    // 56–60dp 账号头像双字 19sp、单字 22sp；更小的行内头像退回单字 Title(17sp)。
                    label.length >= 2 -> when {
                        size >= 72.dp -> AppType.Hero
                        size >= 56.dp -> 19.sp
                        else -> 16.sp
                    }
                    large -> when {
                        size >= 72.dp -> AppType.Display
                        size >= 56.dp -> AppType.Hero
                        else -> 20.sp
                    }
                    else -> AppType.Title
                },
                fontWeight = FontWeight.SemiBold,
                color = tone.ink,
                maxLines = 1,
            )
        }
    }
}
