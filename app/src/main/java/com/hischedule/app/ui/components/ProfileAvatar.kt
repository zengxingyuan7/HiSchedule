package com.hischedule.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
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
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.AvatarTone
import com.hischedule.app.ui.theme.AvatarTones
import com.hischedule.app.ui.theme.OfflineInk
import com.hischedule.app.ui.theme.OnlineInk
import com.hischedule.app.ui.theme.SurfaceContainer
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.avatarTone

/**
 * 头像右下角那枚状态点：在线绿点 / 离线灰点。
 *
 * 有账号身份就一定有状态点——离线只是换成灰点占住绿点的位置，**不是把点拿掉**
 * （2026-12-19 用户指出：无点会让头像在在线 / 离线之间跳一下，也读不出「有账号但掉线」）。
 * 还没有账号身份（未登录 / 读取中占位）才不叠点，传 null。
 */
enum class AvatarPresence { Online, Offline }

/** 在线状态点：资料页头像 12dp，我的页账号卡头像 9dp。 */
private val AvatarDotLarge = 12.dp
private val AvatarDotSmall = 9.dp

/**
 * 在线点沿两个轴往圆心方向收进的量，按点径的比例算。
 *
 * `Alignment.BottomEnd` 把点放在头像**外接方框**的右下角，而那是圆外：72dp 圆在 45°
 * 方向的边界约 (61.5, 61.5)，12dp 点的中心却落在 (66, 66)，只沾边、不重叠，看着像
 * 浮在头像旁边的一粒点。收一半点径（0.5）虽压进圆内，但点中心落到半径以内约 2dp，
 * 用户嫌「太靠头像里面」；0.4 时中心落在 (61.2, 61.2)、距圆心约 35.6dp，正好骑在
 * 72dp 圆的圆周（半径 36dp）上——一半在里、一半探出去，是「徽标咬在头像边上」的观感。
 */
private const val AvatarDotInsetRatio = 0.4f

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
 * 状态标记叠在右下角、压住头像圆周（在线 `OnlineInk` 绿点 / 离线 `OfflineInk` 灰点 +
 * 页面底色 `AppBackground` 描边环）；只有未登录 / 没账号身份（[presence] 为 null）时不叠点。
 * 描边**不取头像色**：彩底上同色描边在头像外那半圈会露成一道彩弧，和页面底色打架
 * （2026-12-19 用户指出）；取页面底色才能把点从彩底上干净切出来。
 * 这是全页**唯一**的状态标记：头像已经叠点时，旁边别再放状态圆点或「在线」文字。
 *
 * @param givenName 姓名去掉姓后的名（用 [givenNameOf] 取）；null / 空串走中性灰底占位
 * @param presence 账号状态：在线绿点 / 离线灰点；null 不叠点（未登录、占位）
 * @param size 圆直径：资料页 / 我的页账号区 72dp
 */
@Composable
fun ProfileAvatar(
    givenName: String?,
    presence: AvatarPresence?,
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
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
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
                        label.length >= 2 -> AppType.Hero
                        large -> AppType.Display
                        else -> AppType.Title
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = tone.ink,
                    maxLines = 1,
                )
            }
        }
        if (presence != null) {
            val dot = if (large) AvatarDotLarge else AvatarDotSmall
            // 往圆心收半个点径：状态点压在头像圆周上，而不是贴着外接方框浮在外面。
            // 描边取页面底色：把点从彩底上切出来，探出头像的那半圈也不会露成一道彩弧。
            val inset = dot * AvatarDotInsetRatio
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = -inset, y = -inset)
                    .size(dot)
                    .clip(CircleShape)
                    .background(if (presence == AvatarPresence.Online) OnlineInk else OfflineInk)
                    .border(2.dp, AppBackground, CircleShape),
            )
        }
    }
}
