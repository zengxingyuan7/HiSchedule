package com.hischedule.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.OnlineInk
import com.hischedule.app.ui.theme.SurfaceContainer
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/** 在线状态点：资料页头像 12dp，我的页账号卡头像 9dp。 */
private val AvatarDotLarge = 12.dp
private val AvatarDotSmall = 9.dp

/** 头像大字/小字的分界：≥64dp 当作资料页大头像，显示名全字；以下只显示名首字。 */
private val AvatarLargeThreshold = 64.dp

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
 * 账号头像：圆形 + 姓名里的「名」；没姓名时退回默认头像占位（灰圆底 + 描边人形）。
 *
 * 什么时候用：学生账号页的身份头、我的页账号卡这类「账号身份」位置。
 * 什么时候别用：设置行行首的普通图标（用裸描边图标，不要套圆底）。
 *
 * 大字头像（资料页 72dp）显示名全字（「星源」，名超过两个字取前两字）；
 * 行内小头像（我的页账号卡 40dp）只显示名的首字（「星」）——两个汉字压进小圆
 * 会糊，单字更清楚。字号分三档：大圆单字 22sp、大圆双字 17sp、小圆单字 15sp。
 *
 * 在线标记叠在右下角（`OnlineInk` 圆点 + 页面底色描边环）；离线不叠点。
 * 这是全页**唯一**的在线标记：头像已经叠点时，旁边别再放状态圆点或「在线」文字。
 * 教务不提供学生照片，所以用名做字标头像，和 Apple / 社交平台的默认头像同一做法。
 *
 * @param givenName 姓名去掉姓后的名（用 [givenNameOf] 取）；null / 空串走默认头像占位
 * @param online 是否有有效教务票据；true 时右下角叠绿点
 * @param size 圆直径：资料页 72dp，我的页账号区 72dp
 * @param ringColor 在线绿点外圈的描边色：底色页传 [AppBackground]，放在白卡 / 白底头像上传 `AppSurface`
 * @param backgroundColor 头像圆的底色：默认灰（[SurfaceContainer]）；直接坐在页面灰底上的
 *   账号区传 `AppSurface`（白底），否则灰圆会和灰底糊成一片（2026-12-18 用户指定账号区用白底）
 */
@Composable
fun ProfileAvatar(
    givenName: String?,
    online: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    ringColor: Color = AppBackground,
    backgroundColor: Color = SurfaceContainer,
) {
    val large = size >= AvatarLargeThreshold
    val label = givenName?.trim().orEmpty().let { if (large) it.take(2) else it.take(1) }
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(backgroundColor),
            contentAlignment = Alignment.Center,
        ) {
            if (label.isEmpty()) {
                Icon(
                    imageVector = AppIcons.User,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(size * 0.42f),
                )
            } else {
                Text(
                    text = label,
                    fontSize = when {
                        label.length >= 2 -> AppType.Title
                        large -> AppType.Hero
                        else -> AppType.RowTitle
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                )
            }
        }
        if (online) {
            val dot = if (large) AvatarDotLarge else AvatarDotSmall
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dot)
                    .clip(CircleShape)
                    .background(OnlineInk)
                    .border(2.dp, ringColor, CircleShape),
            )
        }
    }
}
