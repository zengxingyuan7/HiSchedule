package com.hischedule.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.CardDivider
import com.hischedule.app.ui.theme.CardHairline
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 议程卡：**一张白卡收住「此刻 / 下一节」和今天剩下的条目**，读成一页日程纸，
 * 而不是「一张彩色海报 + 几行游离文字」。
 *
 * 2026-12-19 今日页改版（方案 A「白卡日视图」）新增。卡内顺序固定：
 * 焦点格（调用方自己画）→ [AgendaDivider] → 条目行 [AgendaRow] → 发丝线 → 条目行 …
 * 卡片本身不带封面、不铺色、不投影：内容包括「此刻」都由调用方放进 [content]。
 *
 * 什么时候用：一页的主线是一串**按时间先后**的条目，且其中一件事要比其余更突出
 * （今日页：正在上 / 下一节在最上，其余课在下面）。条目共用一个时间列、行间只用发丝线。
 * 什么时候别用：
 * - 设置类页面 → `SettingsCard` + `SettingsRow`（那套有图标、值、箭头、开关）；
 * - 需要分组标题、可折叠的卡片 → 用 `SettingsCard` / `ExpandReveal`；
 * - 只是「几张并列的卡片」→ 直接 `Column` + 每张自己的圆角，别硬塞进一张卡。
 *
 * 圆角取 [AppRadius.Card]（20dp）、底色 [AppSurface]，与设置卡同一层语言；卡外的左右
 * 留白由调用方给（页面自己传 [AppSpacing.Lg]，卡片不替页面决定页边距）。
 */
@Composable
fun AgendaCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(AppRadius.Card)
    // 深色卡片细边：纯黑底上勾出卡片轮廓（浅色 CardHairline 为透明，不画边）。
    val hairline = CardHairline
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppSurface)
            .then(
                if (hairline != Color.Transparent) Modifier.border(0.5.dp, hairline, shape)
                else Modifier,
            ),
        content = content,
    )
}

/**
 * 议程卡内的发丝线：直接复用全 App 统一的 [SettingsDivider]（`CardDivider` 色、
 * 2 物理像素的密度换算线宽），左右两端各内缩 [AgendaContentInset]。
 *
 * 为什么不是全局 `Divider`：卡内这条线是「同一张纸上的一行提示」，全局分割线色在白卡上
 * 会切成口子；但线宽 / 颜色必须和设置卡、添加课程页走同一套（2026-12-22 用户指出
 * 这里原来自绘 1dp 的 Box，比其他页面的线粗一档，已改为统一走 [SettingsDivider]）。
 * 为什么左右都缩进：与卡内条目共用同一条左右竖线，居中内容下面也对称。
 */
@Composable
fun AgendaDivider(modifier: Modifier = Modifier) {
    Box(modifier) {
        SettingsDivider(
            start = AgendaContentInset,
            end = AgendaContentInset,
        )
    }
}

/**
 * 议程卡的「状态格」：一颗小圆点 + 状态字，下面一个大数字 / 时刻 + 单位，再下面标题与说明。
 *
 * 今日页三处共用这一格（2026-12-19 方案 A）：
 * - **有课**：`进行中` / `下一节` + `10:15` + `– 11:50`（大数字=开始，单位=结束），带 3dp 进度；
 * - **还没开学**：`12` + `天后开学`，没有进度；
 * - **学期已结束**：`20` + `周`，没有进度。
 * 三张卡由同一套固定槽位保证等高，「有课 ↔ 没课 ↔ 假期」切换时状态格这一块不跳
 * （2026-12-22 M2 起，今日页空态卡改为自然高度 + 共享父容器弹簧补间，不再读外部高度函数）。
 *
 * 层次只用墨色与字号：圆点 + 状态字用 [accent] 上色（课程 `tone.ink` / 考试 `WarningInk` /
 * 假期传 `TextSecondary` 保持中性）；大数字 [value] 墨色，单位 [unit] 17sp 次级灰同基线；
 * 课名 / 标题 22sp 墨色；副行（地点 · 老师）14sp 次级灰（2026-12-23 从 12sp 脚注档提上来）。
 *
 * 什么时候用：一张议程卡最上面那一格，且这一页只有一件事值得放大。
 * 什么时候别用：并列的多组数字 → `HeroMetricCard`；设置类信息 → `SettingsRow`。
 * 只有一处例外要染底：考试日传 `background = WarningBg`，让白卡里有一格暖色。
 *
 * @param value 大数字 / 时刻（44sp，[AppType.Metric]）：上课前是开始时刻、上课中是结束时刻。
 * @param unit 紧跟其后的单位或结束时刻（17sp 次级灰，同基线）。课程传 `– 11:50`，假期传 `天后开学`；
 *   不适用就传 null。
 * @param trailing 右上角一行小字（倒计时 / 日期），没有就传 null。
 * @param progress 0..1 才画 3dp 进度条；其余状态传 null，槽位仍占住，卡片高度不变。
 * @param onClick 非空时整格可点（考试日去考试页）。
 */
@Composable
fun AgendaStatusCell(
    accent: Color,
    status: String,
    value: String,
    unit: String?,
    title: String,
    meta: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    progress: Float? = null,
    background: Color = AppSurface,
    onClick: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val metaSlotHeight = with(density) { StatusMetaLineHeight.toDp() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 先铺底色再挂点击：`pressHighlight` 画在底色之上，按下去才看得见那一层压暗。
            .background(background)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(AppSpacing.Lg),
    ) {
        FlowRow(
            // 状态行包着 13sp 状态字与右上角小字：放得下时一行两端对齐（与 1.0 字号一致），
            // 大字号下挤不下时让 trailing 折到下一行完整显示；heightIn 让这一格能长高、不裁字。
            modifier = Modifier.fillMaxWidth().heightIn(min = StatusRowHeight),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(StatusDotSize).background(accent, CircleShape))
                Spacer(Modifier.width(StatusDotGap))
                Text(
                    text = status,
                    fontSize = AppType.BodySmall,
                    lineHeight = StatusLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (trailing != null) {
                Text(
                    text = trailing,
                    style = AppTabular,
                    fontSize = AppType.BodySmall,
                    lineHeight = StatusLineHeight,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height(StatusTimeTopGap))
        // 主视觉只在「开始 ↔ 结束」真正切换时淡切 180ms（按 MotionScale 折算，
        // Reduce Motion 下瞬时到位）；每分钟倒计时刷新不改 value/unit，不触发动画。
        AnimatedContent(
            targetState = value to unit,
            transitionSpec = {
                fadeIn(animationSpec = tween(MotionScale.of(AppMotion.Fade))) togetherWith
                    fadeOut(animationSpec = tween(MotionScale.of(AppMotion.Fade)))
            },
            contentAlignment = Alignment.BottomStart,
            label = "AgendaStatusTime",
        ) { (targetValue, targetUnit) ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = targetValue,
                    style = AppTabular,
                    fontSize = AppType.Metric,
                    lineHeight = MetricLineHeight,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = MetricTracking,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.alignByBaseline(),
                )
                if (targetUnit != null) {
                    Spacer(Modifier.width(StatusUnitGap))
                    Text(
                        text = targetUnit,
                        style = AppTabular,
                        fontSize = AppType.Title,
                        lineHeight = StatusUnitLineHeight,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
        }
        Spacer(Modifier.height(StatusTitleTopGap))
        // 标题只占一行：折两行会把格子撑高、状态一换就跳；太长用省略号。
        Text(
            text = title,
            fontSize = AppType.Hero,
            lineHeight = StatusTitleLineHeight,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(StatusMetaTopGap))
        // meta 槽位常驻：没地点没老师也占住这一行，不能让「下一节」比「进行中」矮一截。
        Box(
            modifier = Modifier.fillMaxWidth().height(metaSlotHeight),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    fontSize = AppType.Body,
                    lineHeight = StatusMetaLineHeight,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(StatusProgressTopGap))
        // 进度槽位常驻：没有进度时只留空，不画空轨道，但高度不变。
        Box(
            modifier = Modifier.fillMaxWidth().height(StatusProgressHeight),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (progress != null) {
                val p = progress.coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(StatusProgressHeight).background(CardDivider, CircleShape)) {
                    Box(
                        Modifier
                            .fillMaxWidth(p)
                            .height(StatusProgressHeight)
                            .background(accent, CircleShape),
                    )
                }
            }
        }
    }
}

// ── 状态格尺寸（只属于这一格，不要扩散到条目行） ──

/** 大数字的行高与字距（44sp 下 `10:15` 收紧 1.9dp）。 */
private val MetricLineHeight = 46.sp
private val MetricTracking = (-1.9).sp

/** 状态行 22dp；圆点 8dp，与状态字间距 7dp。 */
private val StatusRowHeight = 22.dp
private val StatusLineHeight = 16.sp
private val StatusDotSize = 8.dp
private val StatusDotGap = 7.dp

/** 状态行 → 大数字 4dp；大数字 → 标题 2dp；标题 → meta 3dp；meta → 进度 14dp。 */
private val StatusTimeTopGap = 4.dp
private val StatusTitleTopGap = 2.dp
private val StatusMetaTopGap = 3.dp
private val StatusProgressTopGap = 14.dp

/** 大数字与单位之间 7dp（`10:15 – 11:50`），单位行高 22sp。 */
private val StatusUnitGap = 7.dp
private val StatusUnitLineHeight = 22.sp

/** 标题（22sp）行高 27sp；meta（14sp）行高 19sp。 */
private val StatusTitleLineHeight = 27.sp
private val StatusMetaLineHeight = 19.sp

/** 进度条 3dp 圆头。 */
private val StatusProgressHeight = 3.dp

/**
 * 议程卡里的一行（只读条目）：左起时间列 + 课程色条 + 课名 / 副行。
 *
 * 尺寸（2026-12-19 定，行高从旧版 80dp 收到 68dp，满课也能在一屏里看全）：
 * - 行高 68dp，左右缩进 16dp，与卡内焦点格同一条竖线；
 * - 时间列 50dp：开始时间 `15sp` SemiBold 等宽、结束时间 `12sp` 次级灰；
 * - 色条 3dp × 30dp、1.5dp 圆角：小尺寸识别标记用课程的 `ink` 深色（见 `docs/UI_STYLE.md`
 *   的课程色分工），不是 `header` 粉彩——窄条上粉彩几乎看不见；
 * - 课名 `17sp` SemiBold 单行省略，副行 `12sp` 次级色单行省略。
 *
 * 什么时候用：`AgendaCard` 里的「其余条目」。什么时候别用：可配置的设置行 → `SettingsRow`；
 * 需要图标 / 值 / 箭头 / 开关的行不在这里。
 *
 * @param start 开始时间（`HH:mm`）；没有就传 null，那一行只留结束时间。
 * @param end 结束时间；没有就不画。
 * @param barColor 行首色条颜色（课程取 `tone.ink`，考试取 `WarningInk`）。
 * @param onClick 非空时整行可点（按下铺 `RowPressed`、不跑涟漪）。
 */
@Composable
fun AgendaRow(
    start: String?,
    end: String?,
    barColor: Color,
    title: String,
    meta: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            // 行内是课名 + 副行文字：大字号下允许长高，不裁字。
            .heightIn(min = AgendaRowHeight)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = pressHighlight(RowPressed),
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = AgendaContentInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 时间列用最小宽度：1.0 字号仍是 50dp，大字号下按「08:00」实际宽度撑开不裁字。
        Column(modifier = Modifier.widthIn(min = AgendaTimeWidth)) {
            if (start != null) {
                Text(
                    text = start,
                    style = AppTabular,
                    fontSize = AppType.RowTitle,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (end != null) {
                Text(
                    text = end,
                    style = AppTabular,
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.width(AgendaTimeBarGap))
        Box(
            Modifier
                .width(AgendaBarWidth)
                .height(AgendaBarHeight)
                .background(barColor, RoundedCornerShape(AgendaBarRadius)),
        )
        Spacer(Modifier.width(AgendaGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = AppType.Title,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(AgendaMetaTopGap))
                Text(
                    text = meta,
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 卡内左右缩进：与焦点格、页面左右留白同一条竖线（16dp）。 */
private val AgendaContentInset = AppSpacing.Lg

/** 一行 68dp：比旧版 80dp 紧一档，满课（6 节）也能一屏看全。 */
private val AgendaRowHeight = 68.dp

/** 时间列 50dp：`HH:mm` 在 15sp 下的实宽约 42dp，留出余量让每行课名起点对齐。 */
private val AgendaTimeWidth = 50.dp

/** 色条 / 正文之间的间距（13dp）。 */
private val AgendaGap = 13.dp

/**
 * 时间列 → 色条的间距（8dp，2026-12-22）：原与色条→正文同为 13dp，但时间列 50dp 里的
 * 「14:00」实宽约 42dp，自带 8dp 死空间，视觉上时间离色条（约 21dp）反而比色条离正文
 * （13dp）远，比例反了。收成 `Sm` 一档后时间→色条约 16dp < 色条→正文 13dp 的反向问题
 * 解除，呼吸留在「色条 → 课名」这一段活的。
 */
private val AgendaTimeBarGap = AppSpacing.Sm

/** 行首课程色条：3dp 宽、30dp 高、1.5dp 圆角（课程色分工里的「小尺寸识别标记」）。 */
private val AgendaBarWidth = 3.dp
private val AgendaBarHeight = 30.dp
private val AgendaBarRadius = 1.5.dp

/** 课名与副行之间的间距（1dp，两行本来就贴得近）。 */
private val AgendaMetaTopGap = 1.dp
