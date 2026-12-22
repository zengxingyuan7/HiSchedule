package com.hischedule.app.ui.week

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.semesterWeekOneMonday
import com.hischedule.app.domain.compactCourseLocation
import com.hischedule.app.domain.compactCourseName
import com.hischedule.app.domain.displayName
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppLayout
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.LocalAppWindowWidth
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.scaledByFontScale
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.TabularDigits
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.Chevron
import com.hischedule.app.ui.components.ChevronDirection
import com.hischedule.app.ui.components.CourseDetailBody
import com.hischedule.app.ui.components.CourseDetailSheet
import com.hischedule.app.ui.components.EmptyScheduleHint
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.components.LiquidActionButton
import com.hischedule.app.ui.components.LocalGlassSamplingBackdrop
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.components.RoundButtonIconSize
import com.hischedule.app.ui.components.RoundIconButton
import com.hischedule.app.ui.components.RubberBandPagerBox
import com.hischedule.app.ui.components.RubberBandScrollBox
import com.hischedule.app.ui.components.WeekPickerSheet
import com.hischedule.app.ui.components.noRippleClick
import com.hischedule.app.ui.components.sortCoursesForDetail
import com.hischedule.app.ui.DOCK_BOTTOM_MARGIN
import com.hischedule.app.ui.dockHeight
import com.hischedule.app.ui.LocalTabVisible
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.SurfaceLow
import com.hischedule.app.ui.theme.DangerInk
import com.hischedule.app.ui.theme.WarningInk
import com.hischedule.app.domain.ChangeType
import com.hischedule.app.domain.CourseChangeReport
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.DimmedCourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.LocalAppColors
import com.hischedule.app.ui.theme.LocalDarkTheme
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.OnInteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.TopScrim
import com.hischedule.app.ui.theme.courseToneMap
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.hischedule.app.ui.theme.TimetableLine
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import java.time.LocalDate

/**
 * 单节课格子的基准高度（1.0 字号 = 62dp）。
 *
 * 节次列每格画三行文字：节次号（titleSmall）+ 起止时间（各 9sp）。这些字是 sp，会随系统
 * 字号放大；格子若固定 62dp，2.0 字号下三行总高会超过格子，垂直居中时 y 变负、向上溢出
 * 与上一格重叠（用户实测 2.0 下时间数字叠在一起）。所以格子高度跟着 fontScale 等比放大：
 * 节次文字与格子同比变大，比例恒定，永不溢出。grid 的绘制 / 点击命中 / 拖选热区全部从
 * 同一个 cell 派生，必须统一走 [cellHeight]，不能有的缩放有的不缩放——否则看到的位置和
 * 能点的位置就错开了。
 */
private val CELL_HEIGHT = 62.dp

/**
 * 课格内文字的字号 / 行高（2026-12-22 用户要求）：课名、地点统一 `AppType.Caption` 11sp。
 * 曾为了 11sp 一行放下 3 个汉字而压缩节次列 / 页边距 / 块间缝，但用户不接受课块变宽，
 * 拍板「块变窄，字体大小不变」——几何全部还原到第一轮的窄块（时间列 44dp、页边距 8/10dp、
 * 列间缝 1.5dp、块内缩 1dp、文字边距 2dp），实测文字宽约 34dp，11sp 一行仍恰好 3 个汉字
 * （3×11=33dp，第 4 个放不下）。11sp 同日收编为 `AppType.Caption`（第十档，HIG 11pt 下限）。
 * 行高与可用行数在 [buildWeekGridVisuals] 里一起算，块有多高就放几行，不裁半行。
 */
private val CourseCellFontSize = AppType.Caption
private val CourseNameLineHeight = 13.sp
private val CoursePlaceLineHeight = 13.sp
private val CourseTextGap = 1.dp

/** 当前字号下的格子高度。所有几何都从它派生，保证绘制与命中一致。 */
private fun cellHeight(fontScale: Float): Dp = CELL_HEIGHT * fontScale

/**
 * 节次列宽度（1.0 字号 44dp）。
 *
 * 2.0 字号下 10sp → 20sp 的「08:10」约 52dp，固定 44dp 会向左右溢出、压到周一课格
 * （H1，2026-12-22 真机实测）。字号放大时按 32dp / 倍字宽增宽：1.0 → 44dp，2.0 → 76dp。
 * 表头、网格、命中、拖选都从 [timeColumnWidth] 取，不能各算一套。
 */
private val TIME_COLUMN_WIDTH = 44.dp

private fun timeColumnWidth(fontScale: Float): Dp =
    TIME_COLUMN_WIDTH + 32.dp * (fontScale - 1f).coerceAtLeast(0f)

// ── 课表内容的几何：只此一份 ─────────────────────────────────────────────────
// 页面的 padding 与网格内部算列宽用的版心都读这几个值。
// 以前同一个 8 / 10 在多处各写一遍，改一处别处就悄悄错开。
private val WEEK_PAD_START = 8.dp
private val WEEK_PAD_END = 10.dp

/** 表头上下留白。 */
private val WEEK_HEADER_PAD_TOP = 2.dp
private val WEEK_HEADER_PAD_BOTTOM = 6.dp

/** 星期字与日期圆之间的空隙、日期圆的直径。表头高度 = 星期字高 + 这两项。 */
private val WEEK_DATE_GAP = 2.dp
/**
 * 日期圆的直径（1.0 字号 26dp）：随 fontScale 等比放大，但不超过一列的 86%——
 * 2.0 字号下 52dp 的圆会压住相邻日期（38dp 列宽），封顶后既不裁字也不叠字（H1，2026-12-22）。
 */
private val WEEK_DATE_DIAMETER = 26.dp

private fun dateCircleDiameter(fontScale: Float, columnWidth: Dp): Dp =
    minOf(
        WEEK_DATE_DIAMETER * fontScale.coerceAtLeast(1f),
        columnWidth * 0.86f,
    )

/**
 * 右下角「回到本周」胶囊：总宽比露出来的多一截，多出来的右端刻意留在屏幕外。
 *
 * [BACK_TO_WEEK_OVERHANG] 是往右推出的距离——胶囊右端越过屏幕边缘被裁掉，
 * 屏幕内只看到左半边的圆角和文字。这样整颗按钮贴着右边缘，右手拇指从边上滑进来
 * 第一个碰到的就是它，不用刻意往屏幕中间够。
 *
 * 可见宽度 = 宽度 - overhang = 104dp，装得下「回到本周」四个 14sp 字 + 左右各 12dp 留白。
 * 再大就占掉太多课表，且显得像枚主按钮——它只在离开本周时出现，是低频的回退操作。
 *
 * 翻进 / 翻出本周时从屏幕右缘滑进 / 滑出（见下方 slide）。胶囊本身保持组合，
 * 本周时只是滑到屏幕外且不接收触摸，这样返回本周再翻走时动画还能接着播。
 *
 * 显隐只用 offset 平移（布局阶段，不建绘制层），不用 graphicsLayer 的 alpha / scale /
 * translationX —— 那三个任一都会触发离屏合成层，backdrop 的阴影首帧按矩形边界合成、
 * 呈方角，之后再弹回圆角（用户实测的「闪一下」）。滑进滑出则透明度恒为 1，圆角始终正确。
 */
private val BACK_TO_WEEK_WIDTH = 128.dp
private val BACK_TO_WEEK_HEIGHT = 44.dp
private val BACK_TO_WEEK_OVERHANG = 24.dp

/** 隐藏时在探出量之外再右移多少：要 > 可见宽度 104dp，才把整颗胶囊推到屏幕外。 */
private val BACK_TO_WEEK_HIDDEN_SHIFT = 128.dp
private val BACK_TO_WEEK_TEXT_PADDING = 12.dp

/**
 * 最后一节课还能再往上滑多远，也就是它停住之后与 dock 上沿之间那道空白。
 *
 * 底部留白 [bottomSpacer] 本身只等于「dock 压住的那一截」，滚到底时最后一节
 * 恰好贴着 dock 上沿露出来 —— 一分不多。可那样太挤：贴边读起来像被裁掉半行，
 * 而且手势滑到底没有任何收束感。这一段是纯额外余量，只加长可滚动距离，
 * 不移动任何元素；没滚到底时它整个在屏幕外面，看不见。
 */
private val WEEK_BOTTOM_SLACK = 32.dp

/**
 * 周标题反白 / 顶部灰幕的滚动阈值：标题在 64dp 顶栏里垂直居中，
 * 滚过 16dp 时表头已经顶到文字下沿。两个组件共用同一个值，颜色和灰幕才会同步。
 */
private val TitleOverlapThreshold = 16.dp

private val WEEKDAYS = listOf("一", "二", "三", "四", "五", "六", "日")

/** 节次列「第几节」的字。 */
@Composable
private fun periodNumberStyle(): TextStyle =
    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)

/** 节次列起止时间的字（`Caption` 11sp，达 HIG 11pt 下限）。等宽数字：08:00/08:45 的冒号要成列。 */
@Composable
private fun periodTimeStyle(): TextStyle =
    MaterialTheme.typography.labelSmall.copy(
        fontSize = AppType.Caption,
        fontFeatureSettings = TabularDigits,
    )

/**
 * 课表页的全部外观：文字样式 + 文字与线条的颜色。
 *
 * 所有周共用同一个对象：以后调字号、字重、行高只改这里。
 */
private class WeekLook(
    val periodNumber: TextStyle,
    val periodTime: TextStyle,
    val weekday: TextStyle,
    val month: TextStyle,
    val date: TextStyle,
    val divider: Color,
    val numberColor: Color,
    val timeColor: Color,
    val monthColor: Color,
    val weekdayColor: Color,
    val dateColor: Color,
    val todayCircleColor: Color,
    val todayTextColor: Color,
)

/**
 * 页面上那一套外观。颜色直接读 [LocalAppColors]，与 Theme.kt 里
 * onSurface / onSurfaceVariant / surface 的映射是同一份真值，不会再分叉。
 */
@Composable
private fun rememberWeekLook(): WeekLook {
    val weekdayStyle = MaterialTheme.typography.labelLarge.copy(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    )
    // 月份竖排：「11」在上、「月」在下，正好塞进节次列那一条窄栏。
    val monthStyle = MaterialTheme.typography.labelLarge.copy(
        fontWeight = FontWeight.Medium,
        lineHeight = 15.sp,
        textAlign = TextAlign.Center,
    )
    // 日期竖排在周栏里，11/12/13 逐日往下走，等宽数字才不会让日期列左右挪。
    val dateStyle = MaterialTheme.typography.labelLarge.copy(
        fontSize = AppType.Footnote,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = TabularDigits,
    )
    val numberStyle = periodNumberStyle()
    val timeStyle = periodTimeStyle()
    val divider = TimetableLine
    val colors = LocalAppColors.current
    return remember(weekdayStyle, monthStyle, dateStyle, numberStyle, timeStyle, divider, colors) {
        WeekLook(
            periodNumber = numberStyle,
            periodTime = timeStyle,
            weekday = weekdayStyle,
            month = monthStyle,
            date = dateStyle,
            divider = divider,
            numberColor = colors.textPrimary,
            timeColor = colors.textSecondary,
            monthColor = colors.textPrimary,
            weekdayColor = colors.textPrimary,
            dateColor = colors.textSecondary,
            todayCircleColor = colors.textPrimary,
            todayTextColor = colors.surface,
        )
    }
}

/**
 * 列与列之间只靠虚线分隔，和纸质课表一样。虚线颜色由绘制调用方传入。
 */
/** 分隔虚线的画笔复用一份：原来每帧每列都新建一个，切周重绘时白白分配几十个对象。 */
private val DividerDash = PathEffect.dashPathEffect(floatArrayOf(5f, 7f))

/**
 * 「切换学期」面板：列出全部学期，当前那个打勾，点一个就把当前学期切过去。
 *
 * 只改「看哪张」，不动课表内容，也不做导课 / 刷新——那些各有自己的入口。
 * 从顶层 [LocalGlassSheetHost] 弹，面板画在录制层外面，材质和其它面板一致。
 * 内容在点击瞬间 snap 一份学期列表与当前 id，之后 vm 选中态变化不该让面板里的勾偷偷挪位。
 * 行内不铺按压灰：点一行立刻关面板，灰色反馈只会一闪（2026-12-19 用户要求去掉）。
 */
@Composable
private fun SemesterSwitchSheet(
    semesters: List<Semester>,
    currentId: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(
        title = "切换学期",
        onDismiss = onDismiss,
        // 点一行即生效，面板里不再塞一个没有语义的确定键。
        confirmText = null,
        cancelText = "取消",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 课表多了会超出一屏：限高 + 滚动，别把面板顶到状态栏。
                .heightIn(max = SwitchSheetListMaxHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            semesters.forEach { item ->
                val selected = item.id == currentId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .noRippleClick { onPick(item.id) }
                        .padding(horizontal = AppSpacing.Sm, vertical = SwitchRowPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.displayName,
                        fontSize = AppType.Body,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        color = if (selected) TextPrimary else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Icon(
                            imageVector = AppIcons.Check,
                            contentDescription = "当前学期",
                            tint = Accent,
                            modifier = Modifier.size(SwitchCheckSize),
                        )
                    }
                }
            }
        }
    }
}

/** 异动类型的中文名：三档与 [ChangeType] 一一对应。 */
private val ChangeType.label: String
    get() = when (this) {
        ChangeType.MOVED -> "调课"
        ChangeType.ADDED -> "新增"
        ChangeType.REMOVED -> "取消"
    }

/**
 * 类型标签的颜色：只有「取消」用错误红，其余保持正文档——一屏三个红字会像报错。
 *
 * 写成函数而不是 `@Composable val` 扩展属性：Compose 的注解不能挂在没有 backing field
 * 的顶层属性上，挂 getter 又要另写一层；这里只有三个分支，函数最直白。
 */
@Composable
private fun changeInk(type: ChangeType): Color = when (type) {
    ChangeType.MOVED -> WarningInk
    ChangeType.ADDED -> TextSecondary
    ChangeType.REMOVED -> DangerInk
}

/**
 * 异动明细：底部玻璃面板，逐条列「类型 + 课名 + 位置变化」。
 *
 * 面板收到的是一份快照（[report] 参数），不读 flow：打开它的同时存储已被清空，
 * 让它自己去读会得到 null，面板刚弹出来就空了。
 */
@Composable
private fun CourseChangeSheet(
    report: CourseChangeReport,
    onDismiss: () -> Unit,
) {
    val kindWidth = ChangeKindWidth.scaledByFontScale()
    GlassSheet(
        title = "课表有调整",
        note = report.semesterName,
        onDismiss = onDismiss,
        // 纯展示，没有要确认的动作：只留一个「知道了」。
        confirmText = null,
        cancelText = "知道了",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = ChangeSheetListMaxHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            report.changes.forEach { change ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.Sm, vertical = ChangeRowPadding),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.Xs),
                    ) {
                        Text(
                            text = change.type.label,
                            fontSize = AppType.BodySmall,
                            color = changeInk(change.type),
                            modifier = Modifier.width(kindWidth),
                        )
                        Text(
                            text = change.courseName,
                            fontSize = AppType.Body,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = change.detail,
                        fontSize = AppType.Footnote,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = kindWidth + AppSpacing.Xs),
                    )
                }
            }
        }
    }
}

/** 选周后面板退场完整播完再翻周：退场还没走完就切，背景会先跳一下，像面板闪没了。 */
private const val WeekPickGoDelayMs = 200L

/** 切换面板列表的最高高度：超过就滚动，面板不会被一长串学期顶满全屏。 */
private val SwitchSheetListMaxHeight = 320.dp
/** 每行课表名的上下留白。 */
private val SwitchRowPadding = 11.dp
/** 当前课表打勾图标的边长。 */
private val SwitchCheckSize = 18.dp

/** 异动面板列表的限高：和切换学期面板同档，超过就滚动，别把面板顶到状态栏。 */
private val ChangeSheetListMaxHeight = 320.dp

/** 异动每行的上下留白：比可点行（[SwitchRowPadding]）紧一档——这里是只读列表。 */
private val ChangeRowPadding = 9.dp

/** 异动类型标签（调课 / 新增 / 取消）的固定宽度：三行标签左对齐，明细才对得齐。 */
private val ChangeKindWidth = 32.dp

@OptIn(ExperimentalMaterial3Api::class)
// StateFlow.value 是刻意为之（见 showOtherWeeks 处注释，避免切回前台时先画一帧旧课表）；
// Scaffold 的 contentPadding 由页面内部自行处理，不套用外层。
@SuppressLint("StateFlowValueCalledInComposition", "UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun WeekScreen(
    vm: ScheduleViewModel,
    // 顶栏右侧「+」的入口：动作本身（导航 / 刷新）留在 AppRoot，
    // 本页只负责把菜单摆出来、把点击转过去。
    onOpenSchoolImport: () -> Unit = {},
    // 「立即刷新」：不弹学期面板，直接从教务刷新当前选中的这张课表。
    onRefreshSemester: () -> Unit = {},
    onOpenAddCourse: () -> Unit = {},
    // 画布排课：长按课表空白格拖出一段后抬手，带着「第几天 / 第几节到第几节 / 哪一周」去开新建课程。
    // 和上面「+ → 手动添课」是两个入口：那个从零填表，这个把时段（含周次）先填好。
    onCreateCourseAt: (day: Int, startPeriod: Int, endPeriod: Int, week: Int) -> Unit =
        { _, _, _, _ -> },
    // 「+」菜单里的课程管理：整页列表归 AppRoot 导航，本页只管转一下。
    onOpenCourseManage: () -> Unit = {},
    // 详情卡右上角的编辑：跳到整门课详情（全部时段铺开），导航同样留在 AppRoot。
    onOpenCourseEditor: (Long) -> Unit = {},
) {
    // 课表页画的就是「当前课表」：用户在课表管理里点哪张，这里就是哪张。
    val semesters by vm.semesters.collectAsState()
    val semester by vm.selectedSemester.collectAsState()
    val courses by vm.selectedCourses.collectAsState()
    val dataReady by vm.dataReady.collectAsState()
    // 「切换学期」面板从 AppRoot 下发的宿主弹（面板必须画在页面录制层外，见 GlassSheet.kt）。
    val glassSheet = LocalGlassSheetHost.current
    // 刚同步完的课表异动（有才显示，见顶栏的感叹号入口）。
    val changeReport by vm.courseChangeReport.collectAsState()
    // 只认当前这张课表的报告：切到别的学期时不该继续挂着。
    val activeChangeReport = changeReport?.takeIf { it.semesterId == semester?.id }
    /**
     * 打开异动面板：**先把报告快照下来再清存储**。
     *
     * 面板画在宿主里、和这一页不共享状态；清空之后 [changeReport] 变 null，
     * 面板仍然要能显示刚才那一份，所以传的是参数而不是让它自己去读 flow。
     */
    val openChangeSheet: (CourseChangeReport) -> Unit = { report ->
        vm.dismissCourseChanges()
        glassSheet?.show { close ->
            CourseChangeSheet(report = report, onDismiss = close)
        }
    }
    // 本页只关心作息时间。原来整份 settings 都订阅，翻一周就写一次「上次浏览的周次」，
    // 写回 DataStore 又让 settings 重新发射，于是每翻一周整页都要多重组一次。
    // distinctUntilChanged 必须加：settings 每次发射都会重新 decodePeriods 出新的 List，
    // 引用不同但内容相同；不去重的话，写一次周次 = 每一页的 WeekGrid 都拿到新引用
    // 而整页重录（真机实测每次翻页后都多出一帧 50–100ms 的尖峰）。
    val periodTimes by remember { vm.settings.map { it.periodTimes }.distinctUntilChanged() }
        .collectAsState(DEFAULT_PERIOD_TIMES)
    val settings = remember(periodTimes) { UserSettings(periodTimes = periodTimes) }
    // 「显示非本周课程」：后台冻结，避免用户在设置页点开关时，常驻在后台的课表
    // 当场把三页网格全量重算一遍（那是开关「卡」的真正原因）。
    val tabVisible = LocalTabVisible.current.visible
    val tabVisibleLatest by rememberUpdatedState(tabVisible)
    // 后台期间冻结的值：只在课表页可见时由 flow 推进。后台收到变化不写它，
    // WeekScreen 就不会因开关变化而重组，Pager 那三页自然也不重算。
    var frozenShowOtherWeeks by remember { mutableStateOf(true) }
    val showOtherWeeksFlow = remember {
        vm.settings.map { it.showOtherWeekCourses }.distinctUntilChanged()
    }
    LaunchedEffect(showOtherWeeksFlow) {
        showOtherWeeksFlow.collect { value ->
            if (tabVisibleLatest) frozenShowOtherWeeks = value
        }
    }
    // 前台直接读 StateFlow 的当前值：组合阶段就拿到最新开关状态，切回课表那一帧
    // 画的就是新状态，不再先画旧课表、等 effect 补写后灰块才出现。
    // 前台的值变化仍由上面的 collect 写 frozen 来触发重组；后台则用冻结值不动。
    val showOtherWeeks = if (tabVisible) {
        vm.settings.value.showOtherWeekCourses
    } else {
        frozenShowOtherWeeks
    }

    // 「今天」与「第一周周一」原来每页组合时各算一次：翻周时 3 页同时组合，就是 3 次
    // LocalDate.now()（每次都要解析时区）+ 3 次周一对齐。提到顶层后只有本周页整体重组才算。
    val today = LocalDate.now()
    // 开学日未知（只可能来自「导课没拿到校历」）：不画日期、不标今天，也不显示「第 X 周」。
    // 以前这里会拿「本周一」顶上去当假表头，第 1 周落在哪全凭导入那天，周次整个是错的。
    // 只有「还没有课表」的一周预览仍然需要一张占位表头（它本来就不声称自己是第几周）。
    val hasStartDate = semester?.startDate != null
    // 有学期：教学周从开学日之后（含当天）的第一个周一起算，这是原有的教学周口径。
    // 没有学期：表格画的就是「本周」，要取本周一。
    // 不能在这里继续用 semesterWeekOneMonday(today)——那个函数给的是「今天之后的第一个周一」，
    // 周五进来会算到下周一，整张表就提前了一周。
    val weekOneMonday = remember(semester?.startDate, today) {
        semester?.startDate?.let(::semesterWeekOneMonday)
            ?: today.minusDays((today.dayOfWeek.value - 1).toLong())
    }
    val todayWeek = currentTeachingWeek(semester)
    // 没有学期时只画「一周预览」：页数取 1，而不是默认的 20 周。
    // 此时连课程都没有（courses 是按正在浏览的那张课表取的），多给几页也只是一串空表。
    val totalWeeks = semester?.totalWeeks ?: 1
    // 有没有课只影响「本周没有课」小提示和浮动按钮，不再决定表格画不画：
    // 空课表也要照常把格子铺出来，否则整页一张引导卡看着像页面坏了。
    val hasCourses = courses.isNotEmpty()
    // 课表画几行：跟着时间表的节数走（时间表加到 12 节，课表就要有 12 行）。
    // 同时兜住「作息改小后留下的旧课」——课程延伸到更后面也要留出格子，不然那几节直接消失。
    // 在这里统一算一次而不是每页各算：各周行数相同，翻周时滚动位置才不会跳。
    val periodCount = remember(periodTimes, courses) {
        maxOf(periodTimes.size, courses.maxOfOrNull { it.endPeriod } ?: 0, 1)
    }
    // 冷启动的头几十毫秒：设置 / 学期还在从库里读，这期间算不出当前教学周，Pager 只能被建在
    // 第 1 页，等学期到了再 scrollToPage 滚到本周——用户看到的
    // 就是「打开先显示第一周，再跳成本周」。所以学期列表还没读到之前连表头带网格都不画，
    // 只铺一层和 Scaffold 同色的白底；读到之后再建 Pager，第一帧的落点直接就是本周。
    //
    // 判据用 semesters 而非 semester：semester 为 null 还有「还没选过课表」的意思，
    // 那是要照常画空态预览的；只有 semesters 为 null 才是「还不知道有没有学期」。
    val semesterRows = semesters
    if (!dataReady || semesterRows == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppSurface),
        )
        return
    }
    // Pager 页索引即周次-1。初始落在当前教学周；还没开学时由下面的 LaunchedEffect
    // 读一次上次浏览的周次再滚过去。
    //
    // Pager 的 state 跟着「正在浏览的课表」重建：从「还没有课表」的一周预览切到
    // 真有课表时，页内容要按新的学期重排一次表头（月份/日期）与网格。
    // 不重建的话，那一页可能停在预览态（只有星期、没有月份和日期，还挂着
    // 「还没有课表」），而顶栏已经按新学期画好了「第 X 周」，两截对不上。
    val pagerState = key(semester?.id) {
        rememberPagerState(
            initialPage = (todayWeek ?: 1).coerceIn(1, totalWeeks) - 1,
            pageCount = { totalWeeks },
        )
    }
    val scope = rememberCoroutineScope()
    // 右上角「+」圆钮的按压状态：按钮自己用它做形变。
    val importHighlight = remember(scope) { InteractiveHighlight(scope) }
    // 当前周不要在顶层直接读 currentPage：它每跨过半页就变一次，顶层读会让整个
    // WeekScreen（含 pager 与所有已组合的页）重新组合一遍，手指刚滑到一半就掉帧。
    // 改成派生值，谁需要谁在很小的范围里读。
    val selectedWeekState = remember(pagerState) { derivedStateOf { pagerState.currentPage + 1 } }

    // 双栏（M4-c）：只有课表 tab 会走到这里，所以「窗口 ≥ TwoPaneMinWidth（1000dp）」即双栏。
    // 宽度读根布局实测值（LocalAppWindowWidth），旋转 / 改窗口大小自动切换，不读设备类型。
    // 1000dp 以下（含 840–999dp 的竖屏平板）仍走单栏 + 贴底面板：不把课表列挤窄。
    val windowWidth = LocalAppWindowWidth.current
    val twoPane = windowWidth >= AppLayout.TwoPaneMinWidth
    // 双栏块宽 = 课表上限 840 + 间隔 16 + 右栏 340 = 1196dp；窗口更宽时整块居中。
    val twoPaneBlockWidth = AppLayout.WeekMaxWidth + AppLayout.TwoPaneGap + AppLayout.DetailPaneWidth
    // 课表（左栏）宽度：单栏 = min(窗口, 840)；双栏 = min(窗口, 1196) − 间隔 − 右栏。
    // 顶栏也按它对齐：双栏时顶栏只跨左栏，标题在课表左缘、「+」在课表右缘，不飘到右栏上方。
    val weekPaneWidth = if (twoPane) {
        minOf(windowWidth, twoPaneBlockWidth) - AppLayout.TwoPaneGap - AppLayout.DetailPaneWidth
    } else {
        minOf(windowWidth, AppLayout.WeekMaxWidth)
    }

    // 点中的那一叠课：通常只有一节，课时撞在一起时会有两门（点到的 + 被它压住的）。
    var selectedCourses by remember { mutableStateOf<List<Course>>(emptyList()) }
    // 点到的这叠课里哪些行是这一周不上的：同一格可能压着本周课和其他周的非本周课，
    // 详情卡据此逐张卡判断「非本周」小标与灰调，而不是整叠一个状态。
    var selectedOtherWeekIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    // 点中的这一页里「这一周真上」的行 id：详情卡的教室 / 老师只认这些行，
    // 同一门课按周次换教室、换老师时，不会把别的周次的地点也列进本周的卡片。
    var selectedWeekIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    // 「点课」这个动作本身的序号：每次点课 +1。内容相同的两次点击（关掉面板后
    // 再点同一节课）对结构相等的状态写入是「无变化」，不触发重组；详情面板的
    // effect 只看内容就会把第二次点击整个吞掉（2026-12-22 真机 bug：连点后再点
    // 同一门课面板不再弹出）。序号让「再点一次」永远是可观察的新事件。
    var courseTapSeq by remember { mutableStateOf(0) }
    var importMenuExpanded by remember { mutableStateOf(false) }
    // 「+」菜单切到另一张课表时也要收起：状态若不复位，这一支重新进入组合
    // 时会自己弹出来。
    LaunchedEffect(semester?.id) {
        importMenuExpanded = false
    }

    // 周次面板是否展开：标题右侧那颗折角据此翻上去。
    // 面板由 AppRoot 的玻璃宿主画在页面录制层外面，本页读不到它的开关状态，只能以
    // 「面板内容在不在组合里」为准——取消、点遮罩、返回键、选中某周都走同一条关闭路径，
    // 内容一离开组合折角就翻回来（见下方 openWeekPicker）。
    var weekPickerVisible by remember { mutableStateOf(false) }

    // 从下拉/浮标跳周统一走这里。跨多周时不把中间每一周都快速刷一遍：
    // 先把 pager 瞬间落到目标的相邻页，再滑最后一页——翻页动画保留，
    // 但无论跨几周，眼睛只跟一页。
    val goToWeek: (Int) -> Unit = { week ->
        val target = week.coerceIn(1, totalWeeks) - 1
        val from = pagerState.currentPage
        if (target != from) {
            scope.launch {
                if (abs(target - from) > 1) {
                    pagerState.scrollToPage(if (target > from) target - 1 else target + 1)
                }
                pagerState.animateScrollToPage(target)
            }
        }
    }

    // 左上角「第 X 周 ▾」点开周次面板：面板由 AppRoot 的玻璃宿主画在录制层外面。
    // 面板读的是「打开那一刻」的当前页：滚动停下才可能变，不会读到抖动的中间值。
    // 原「长按回本周」的入口已随 dock 左端按钮一起删除。
    val openWeekPicker: () -> Unit = {
        glassSheet?.show { close ->
            // 面板内容进入组合 = 已打开，离开组合 = 已关闭（退场动画播完才丢）。
            // 在这里写状态而不是在 openWeekPicker 里写：遮罩、返回键也都得算「关掉」。
            DisposableEffect(Unit) {
                weekPickerVisible = true
                onDispose { weekPickerVisible = false }
            }
            WeekPickerSheet(
                title = "选择周次",
                totalWeeks = totalWeeks,
                // 打开那一刻的当前周：derivedStateOf 不会因为滚动中间值反复触发。
                initial = setOf(selectedWeekState.value),
                currentWeek = todayWeek,
                weekOneMonday = weekOneMonday,
                onResult = { picked ->
                    // 单选只会回一颗周；先关面板、等它滑下去再换周，退场还没走完就切，
                    // 背景会先跳一下，看起来像面板「闪没了」；等退场动画播完再翻。
                    picked.firstOrNull()?.let { week ->
                        close()
                        scope.launch {
                            delay(WeekPickGoDelayMs)
                            goToWeek(week)
                        }
                    }
                },
                onDismiss = close,
            )
        }
    }

    // 落到哪一周：换到另一张课表时，今天在它范围内就落到本周，否则从第 1 周开始——
    // 「上次浏览到第几周」是上一张课表的说法，套到另一张上只会落到那张旧课表的末几周。
    // 只有本次启动时恢复出来的那一张，才把上次的周次接着看。
    var landedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(semester?.id, todayWeek) {
        val id = semester?.id ?: return@LaunchedEffect
        val target = when {
            todayWeek != null -> todayWeek
            !landedOnce && id == vm.startupSelectedId -> vm.settings.first().lastViewedWeek
            else -> 1
        }
        landedOnce = true
        val page = target.coerceIn(1, totalWeeks) - 1
        if (page != pagerState.currentPage) pagerState.scrollToPage(page)
    }
    // 只在翻页停稳后记一次，连续切换只写最后一次：滑动过程中不写盘，避免拖慢动画。
    // 只记「今天正在上的那张」的周次：看一张旧课表时写进去，下次启动会把它当成
    // 当前课表的周次还原。
    LaunchedEffect(pagerState, todayWeek) {
        snapshotFlow { pagerState.settledPage }
            .drop(1)
            .collectLatest { page ->
                if (todayWeek == null) return@collectLatest
                delay(400)
                vm.setLastViewedWeek(page + 1)
            }
    }

    // 每周的课程只算一次，且顺手按天分好：pager 页在滑动中随时会被组合，
    // 组合里不能再跑周次解析、过滤这些活。
    // 用「全部课程」而不是「本周课程」来建配色表：这样同一门课在第 3 周和第 9 周颜色不变，
    // 也不会因为某周少一门课就把别的课颜色整体挪位。
    //
    // 一次遍历、逐周分桶：原来对每一周都跑 2 遍全量过滤、再按天过滤 14 遍，
    // 20 周 × 30 门课就是上万次比较加几百个临时 List/Map —— 全压在「进入课表」那一帧上。
    // 现在每门课只扫一遍周次集合往桶里 push，比较次数降到 课程数 × 周数（几百次）。
    // 桶按课程原始顺序 append，所以叠块优先级、同格课的先后与原来完全一致。
    val weekCoursesMap: Map<Int, WeekCourses> = remember(courses, totalWeeks) {
        val parsed = courses.associate { it.id to WeekExpression.parse(it.weeksExpr, totalWeeks) }
        val allBuckets = List(totalWeeks) { ArrayList<Course>(courses.size) }
        val otherBuckets = List(totalWeeks) { ArrayList<Course>(courses.size) }
        val byDayBuckets = List(totalWeeks) { List(7) { ArrayList<Course>() } }
        val otherByDayBuckets = List(totalWeeks) { List(7) { ArrayList<Course>() } }
        courses.forEach { course ->
            val weeks = parsed[course.id].orEmpty()
            // 越界的 dayOfWeek（0 或 8+ 的脏数据）直接不落桶：原来靠 filter 天然漏掉，
            // 改成 coerceIn 会把它硬塞进周一，这里显式跳过保持行为一致。
            val day = course.dayOfWeek - 1
            if (day !in 0..6) return@forEach
            for (week in 1..totalWeeks) {
                val index = week - 1
                if (week in weeks) {
                    allBuckets[index].add(course)
                    byDayBuckets[index][day].add(course)
                } else {
                    otherBuckets[index].add(course)
                    otherByDayBuckets[index][day].add(course)
                }
            }
        }
        buildMap(capacity = totalWeeks) {
            for (week in 1..totalWeeks) {
                val index = week - 1
                put(
                    week,
                    WeekCourses(
                        byDay = (1..7).associateWith { day -> byDayBuckets[index][day - 1] },
                        all = allBuckets[index],
                        otherByDay = (1..7).associateWith { day -> otherByDayBuckets[index][day - 1] },
                        otherAll = otherBuckets[index],
                    ),
                )
            }
        }
    }
    val currentCourseTones = CourseTones
    // 冲突感知配色：同一格子里会同时出现的课永远不同色（见 assignCourseColorIndexes）。
    val toneMap = remember(courses, currentCourseTones, totalWeeks) {
        courseToneMap(courses, currentCourseTones, totalWeeks)
    }
    // 所有 Pager 页共用一个 TextMeasurer：同一门课的名字/教室在不同周其实是同一段文字，
    // 共享后排版结果能跨页命中缓存。每页各建一个的话，滑进新页那一帧要重新排全部文字，
    // 那正是翻周掉帧的主要来源。这里只换缓存归属，不改文字样式与动画。
    val gridMeasurer = rememberTextMeasurer()

    // 课表外观（文字样式 + 颜色）只在这里取一次。
    val weekLook = rememberWeekLook()

    // 底部留白 = 手势条 + dock 下方的缝 + dock 本身，正好是 dock 压在内容上的那一截。
    // 这个数不是拍出来的：滚动内容再往上，最后一节就停在 dock 的上沿 ——
    // 既不会被 dock 挡住，也不会被多留的空白顶得高高悬在 dock 上面。
    //
    // 再叠一段 [WEEK_BOTTOM_SLACK]：上面这三项只是「刚好不被挡住」，想让它离开
    // dock 上沿、留出一道呼吸缝，就得有额外的可滚动距离。
    val bottomSpacer = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        DOCK_BOTTOM_MARGIN + dockHeight() + WEEK_BOTTOM_SLACK
    // 顶栏 = 状态栏 + 64dp 标题行。滚动区从屏幕顶端开始，表头可以一直滑进状态栏；
    // 静止时用同高的 Spacer 把表头顶回标题行下方。
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 顶栏高度跟着字号走：定高 64dp 在 2.0 字号下装不下「第 X 周」+ 学期名两行，
    // 下面那行「2026-2027 第 1 学期」会被切掉下半截。64dp × fontScale 在 1.0 时不变。
    val topBarRowHeight = 64.dp * LocalDensity.current.fontScale
    val topBarHeight = statusBarHeight + topBarRowHeight
    // 所有周共享同一个纵向滚动位置：每周网格高度一致（固定节次 + 同一段底部留白），
    // 翻周时新页天然落在上一周停住的地方。提到 Scaffold 外层是因为顶栏周标题
    // 也要读这个偏移，用来判断课表有没有滑进文字范围、要不要反白。
    val gridScrollState = rememberScrollState()
    // 顶部模糊条的采样源：把课表区域录成一层，模糊条本身画在这层外面采样，
    // 所以不会采到自己（Popup 里自采自那次的 native 崩溃就是这么来的）。
    val weekSurface = AppSurface
    val topBlurBackdrop = rememberLayerBackdrop {
        // 必须垫一层不透明底色：课表页底色是 Scaffold 画的，不在录制范围里，
        // 只录内容的话模糊出来的是一层「透明底的虚影」，叠在清晰的原文上几乎看不出来。
        drawRect(weekSurface)
        drawContent()
    }
    // 顶部模糊条**是否出现**：滚起来立刻出，滚回顶部延迟 220ms 再收 —— 等模糊条
    // 120ms 的淡出走完，不会在回顶的那一刻「啪」一下消失。
    // 它现在只管模糊条的显隐，不再顺带决定录制层挂不挂（见下面的 layerBackdrop，常挂）。
    var topBlurAttached by remember { mutableStateOf(false) }
    LaunchedEffect(gridScrollState) {
        snapshotFlow { gridScrollState.value > 0 }
            .collectLatest { scrolled ->
                if (scrolled) {
                    topBlurAttached = true
                } else {
                    delay(220)
                    topBlurAttached = false
                }
            }
    }

    Scaffold(
        // 课表页整页用 surface：和课程块、浮层同一档，整页是一张「纸」。
        // 浅色是纯白、深色是近黑，不跟随其他页面的 AppBackground——信息密度高，
        // 底色再压一档会显得整屏发沉。网格列不再铺第二层色，避免「一块深一块浅」。
        containerColor = AppSurface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // 顶栏里的玻璃圆钮**真采样**下面那层课表：它们不在 topBlurBackdrop 的录制范围里
            // （那层只录 weight(1f) 的课表视口），所以采自己不会形成自引用。
            // 录制层常挂（见下面 layerBackdrop），所以这里一直下发：采样源跟着滚动状态开关的话，
            // 回顶那一刻圆钮会从「0.45 薄白 + 真模糊」掉回「0.72 厚白 + 空采样」，材质换档。
            CompositionLocalProvider(
                LocalGlassSamplingBackdrop provides topBlurBackdrop,
            ) {
            // app 自绘顶栏：左上角「第 X 周 ▾」切周，右侧一颗「+」圆钮。
            // 透明底，不再用 Material TopAppBar。
            // 宽屏单栏收口（M4-b）：顶栏内容最宽 WeekMaxWidth（840dp）居中，与表头 / 网格
            // 左右对齐；statusBarsPadding 留在通栏外层，横屏挖孔 / 状态栏区域照常避让。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
            // 双栏时顶栏只跨左栏：外层块宽与下方 Row 同口径，标题 /「+」贴着课表左右缘。
            Box(
                modifier = Modifier
                    .widthIn(max = if (twoPane) twoPaneBlockWidth else AppLayout.WeekMaxWidth)
                    .fillMaxWidth(),
                contentAlignment = Alignment.CenterStart,
            ) {
            Row(
                modifier = Modifier
                    .widthIn(max = weekPaneWidth)
                    .fillMaxWidth()
                    .height(topBarRowHeight)
                    // 右边留 16dp，和二级页顶栏（PageTopBar 的返回圆钮 / 右侧胶囊）
                    // 同一个边距 —— 之前 8dp 时两个圆几乎贴住屏幕右边缘，像被挤出去。
                    .padding(start = 8.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    // 标题单独拎成一个 composable：只有它读当前周次，
                    // 切周时不会牵连课表整页重组。文字右侧的折角就是「可展开」的标记。
                    WeekTitle(
                        week = { selectedWeekState.value },
                        scrollState = gridScrollState,
                        // 周数下面那行灰字：正在看的这张课表叫什么。
                        semesterName = semester?.displayName,
                        // 开学日未知时没有「今天第几周」可言，改成一行「开学日未设置」，
                        // 不再显示按假日期算出来的周次（也就没有周次面板可点）。
                        showWeek = semester != null && hasStartDate,
                        showMissingStartDate = semester != null && !hasStartDate,
                        // 一张课表都没有时左上角也要有字，否则整页像没加载完。
                        showNoSemester = semester == null,
                        // 只要建了学期、且知道开学日就有周次可切（空课表也是整学期的空表）。
                        onClick = if (semester != null && hasStartDate) openWeekPicker else null,
                        // 传 lambda 而不是布尔值：折角翻转只让标题自己重组。
                        pickerOpen = { weekPickerVisible },
                    )
                }
                // 顶栏右侧：「课表有调整」感叹号（仅当前课表有异动时出现）+「+」入口。
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 异动做成顶栏的感叹号圆钮：不占课表格子的高度（之前放在滚动内容里
                    // 会把整张表往下挤一格）。点开看明细，**点开即清**——一次性提示，
                    // 不该每次打开课表都挂着。
                    activeChangeReport?.let { report ->
                        RoundIconButton(
                            onClick = { openChangeSheet(report) },
                        ) {
                            Icon(
                                AppIcons.AlertTriangle,
                                contentDescription = "${report.changes.size} 门课有调整",
                                tint = WarningInk,
                                modifier = Modifier.size(RoundButtonIconSize),
                            )
                        }
                    }
                    Box {
                        // 「+」入口：课程相关动作都从这里进。
                        RoundIconButton(
                            onClick = {
                                weekPickerVisible = false
                                importMenuExpanded = true
                            },
                            highlight = importHighlight,
                        ) {
                            Icon(
                                AppIcons.Plus,
                                contentDescription = "添加与管理课程",
                                tint = InteractionInk,
                                modifier = Modifier.size(RoundButtonIconSize),
                            )
                        }
                    if (importMenuExpanded) {
                        AnimatedPopupMenu(
                            // 顺序按用户的使用习惯定（2026-12-19 用户指定：立即刷新紧跟切换学期）：
                            // 1 切换学期：先确认「我在看哪张表」，其余动作都落在这张表上；
                            // 2 立即刷新：选好学期后先更新当前这张；
                            // 3 教务导课 / 4 手动添课：两个「把课弄进来」的入口挨在一起；
                            //   导课是整学期批量（自动的），手动添课是补单节；
                            // 5 课程管理：整页列表改课 / 删课，最重的维护动作压底。
                            // 五项固定都在，按 HIG menus.md 用「置灰保留」而不是「整项拿掉」：
                            // 菜单项数量随状态跳动会让界面显得不稳定，也让人学不全 App 有哪些命令。
                            // 唯一恒亮的是「教务导课」——没课表时它正是恢复路径，置灰等于把人锁死。
                            items = buildList {
                                // 切换学期要 snap 一份当前 id：面板是独立画的一份内容，
                                // 之后 vm 的选中态若变了，面板里的勾选不该跟着悄悄挪。
                                add(PopupMenuItem(
                                    "切换学期",
                                    enabled = semesters.orEmpty().isNotEmpty(),
                                ) {
                                    val all = semesters.orEmpty()
                                    val currentId = semester?.id
                                    glassSheet?.show { close ->
                                        SemesterSwitchSheet(
                                            semesters = all,
                                            currentId = currentId,
                                            onPick = { id ->
                                                close()
                                                vm.selectSemester(id)
                                            },
                                            onDismiss = close,
                                        )
                                    }
                                })
                                // 刷新 / 手动添课 / 课程管理都作用在「当前这张课表」上，没选中就无处落。
                                add(PopupMenuItem(
                                    "立即刷新",
                                    enabled = semester != null,
                                ) { onRefreshSemester() })
                                add(PopupMenuItem("教务导课") { onOpenSchoolImport() })
                                // 有课表但没选中时仍给入口：点进去会先带用户去课表管理挑一张。
                                add(PopupMenuItem(
                                    "手动添课",
                                    enabled = semester != null || semesters.orEmpty().isNotEmpty(),
                                ) { onOpenAddCourse() })
                                add(PopupMenuItem(
                                    "课程管理",
                                    enabled = semester != null,
                                ) { onOpenCourseManage() })
                            },
                            onDismiss = { importMenuExpanded = false },
                            width = 160.dp,
                            // 54dp = 40dp 圆钮 + 14dp 间隙：默认 44dp 时菜单顶边几乎贴住圆底。
                            offsetY = 54.dp,
                        )
                    }
                    }
                }
            }
            }
            }
            }
        },
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
        // 宽屏（M4-b/c）：课表与右栏整体按块宽居中。单栏时块宽 = 课表上限 840，
        // 左栏占满整行（与 M4-b 的限宽居中完全等价）；双栏时左栏 = 课表、右栏 = 详情。
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Row(
            modifier = Modifier
                .widthIn(max = if (twoPane) twoPaneBlockWidth else AppLayout.WeekMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight(),
        ) {
        // 左栏：课表。weight(1f) 在单栏时 = 整行（≤840），双栏时 = 块宽 − 间隔 − 右栏。
        // 顶栏的模糊条 / 灰幕 / 状态栏图标也挂在这一层：双栏时只作用于课表这一侧，
        // 不会糊到右栏详情上。
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
        Column(
            // 滚动区从屏幕顶端开始，表头可以一直滑进状态栏；
            // 静止位置由内容里的 topBarHeight Spacer 保证。
            modifier = Modifier.fillMaxSize(),
        ) {
            // 左右切周用 Pager：页内容提前组合好，滑动时只做整层位移（RenderThread 驱动），
            // 不再像 AnimatedContent 那样在切周瞬间同时组合新旧两份重课表而卡住 UI 线程。
            // 表头放在页内，跟着一起滑，不会出现「课程在动、日期突然跳」的割裂感。
            Box(
                modifier = Modifier
                    .weight(1f)
                    // 顶部模糊条的采样层，同时也是顶栏玻璃圆钮的采样源。挂在课表视口这一层，
                    // 录到的就是屏幕上看得到的那块内容；模糊条和顶栏都是它的兄弟节点，
                    // 不在录制范围内。
                    //
                    // **常挂，不跟着滚动状态开关**（2026-12-18）：原来滚起来才挂、回顶摘掉，
                    // 摘掉后顶栏圆钮的采样源变 null，材质从「0.45 薄白 + 8dp 真模糊」
                    // 掉回「0.72 厚白 + 空采样」——和课程详情页底部胶囊同一个问题。
                    // 静止时课表内容不变，LayerBackdrop 只留一份缓存帧，不逐帧重录。
                    .layerBackdrop(topBlurBackdrop),
            ) {
                // 相邻页在滑动中同时挂着同一个 gridScrollState，位置也是连续的，
                // 不会出现切换瞬间跳动。
                // 左右翻到第一周 / 最后一周后继续拉：给一段跟手的橡皮筋位移（松手弹回），
                // 否则 Pager 在边界是硬夹住的，手指在动、画面不动，看着像手势失灵。
                RubberBandPagerBox(
                    pagerState = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    enabled = totalWeeks > 1,
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        // 只有一周（还没有学期）时把横滑整个关掉：页数虽然是 1，
                        // 但关掉之后连「拉了会抖一下」的回弹都没有，就是一张固定表格。
                        userScrollEnabled = totalWeeks > 1,
                        // 相邻两周提前组合好：滑动时只剩整层位移，不会在手指刚动的那一帧
                        // 才开始组合新的一周（那正是掉帧最明显的位置）。
                        // 实测放到 2 页会让进入课表时同时排版 5 页，启动反而卡，故保持 1。
                        beyondViewportPageCount = 1,
                        // 一次快速滑动只翻一周，且回弹用短 tween 而不是长弹簧：
                        // 原来一甩能连翻好几周，翻过的每一页都要现场组合 + 整屏重画，
                        // 慢设备上就是「尾巴拖得很长」的卡顿感；现在动作短、收得干脆。
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            pagerSnapDistance = PagerSnapDistance.atMost(1),
                            snapAnimationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        ),
                    ) { page ->
                        val week = page + 1
                        val weekData = weekCoursesMap[week]
                        val weekCourses = weekData?.all.orEmpty()
                        // 开关关掉时当这些课不存在：既不画灰块，也算「本周没课」。
                        val otherWeekCourses =
                            if (showOtherWeeks) weekData?.otherAll.orEmpty() else emptyList()
                        // 这里曾经显式加过一层 Modifier.graphicsLayer()，想靠它把整页录制下来、
                        // 拖动时只改图层位移。实测（同机同命令各 3 轮、慢拖 6 次）它并不划算：
                        //   有 layer：p50 13 / p90 16 / p95 21 / janky 3.9%
                        //   无 layer：p50 12 / p90 15 / p95 17 / janky 3.2%
                        // 原因是网格和表头现在各自只有一个 Canvas 节点，绘制内容本来就不会逐帧重建，
                        // Compose 自己的 RenderNode 已经缓存了绘制指令；再套一层只是多一次离屏合成
                        // 和一份额外内存。所以不要加回来 —— 除非以后页内又变回大量独立节点。
                        Column(
                            modifier = Modifier
                                .fillMaxSize(),
                        ) {
                            // 滚到尽头继续拖是一段橡皮筋位移，松手弹回；不用系统拉伸，
                            // 那玩意儿每帧都要把自绘的课表网格重新栅格化一遍。
                            Box(modifier = Modifier.weight(1f)) {
                            // 宽屏单栏收口（M4-b）：表头 + 网格最宽 WeekMaxWidth（840dp）居中。
                            // 只在外层限宽：WeekHeader 与 WeekGrid 的 maxWidth 自然变成 840dp，
                            // colW / 日期圆 / 命中测试 / 绘制视觉全走同一份几何（同源），无需逐处改。
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                            RubberBandScrollBox(
                                modifier = Modifier
                                    .widthIn(max = AppLayout.WeekMaxWidth)
                                    .fillMaxWidth()
                                    .fillMaxHeight(),
                                scrollState = gridScrollState,
                            ) {
                                // 静止时把表头推到整个顶栏下方（状态栏 + 标题行）；
                                // 往上滑时这段空白先滚走，表头再继续滑进标题行和状态栏。
                                Spacer(Modifier.height(topBarHeight))
                                // 表头随纵向滚动一起移动：往上滑时星期/日期和左侧节次列
                                // 一并滑出视野，不再钉在网格上方。周次文字仍固定在顶栏。
                                WeekHeader(
                                    weekOneMonday = weekOneMonday,
                                    today = today,
                                    selectedWeek = week,
                                    // 「有学期但开学日未知」才不画月份和日期：那排数字只能靠猜。
                                    // 一张课表都没有时，表格画的是「本周」（weekOneMonday 已经
                                    // 退回本周一），月份和日期都是真的，照常画——否则空态打开
                                    // 就是一条光秃秃的星期行，左边的月份也跟着消失。
                                    showDates = semester == null || hasStartDate,
                                    measurer = gridMeasurer,
                                    look = weekLook,
                                )
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    WeekGrid(
                                        maxWidth = maxWidth,
                                        measurer = gridMeasurer,
                                        coursesByDay = weekData?.byDay.orEmpty(),
                                        // 开关过滤下沉到 WeekGrid 内部：这里保持原始 Map 引用不变，
                                        // 开关翻转时 WeekGrid 的 remember 键不失效，只有它内部
                                        // 按布尔值取预建好的那套模型，不再连带整页 lambda 重算。
                                        otherWeekByDay = weekData?.otherByDay.orEmpty(),
                                        showOtherWeeks = showOtherWeeks,
                                        toneMap = toneMap,
                                        dimmedTone = DimmedCourseTone,
                                        fallbackTone = currentCourseTones[0],
                                        periodTimes = periodTimes,
                                        periodCount = periodCount,
                                        onCourseClick = { stack, otherWeekIds ->
                                            // 点哪一节就只看哪一节：只把「同一门课、同一个时段」的
                                            // 其它行（单周 / 双周两条，或导入时同一格重复的两条）
                                            // 并进来，周次取并集；这门课在别的星期 / 别的节次的段
                                            // 不带进来——点周一 1-2 节，卡片就只讲周一 1-2 节。
                                            selectedCourses = expandSameSlotRows(stack, courses, totalWeeks)
                                            // 哪些行这周不上由命中的块直接给出：同格混着本周课和灰块时，
                                            // 拿 stack 第一门去 otherAll 反查会判错。
                                            selectedOtherWeekIds = otherWeekIds
                                            selectedWeekIds = weekData?.all.orEmpty().map { it.id }.toSet()
                                            courseTapSeq++
                                        },
                                        // 周次取这一页自己的 page+1，而不是顶层的「当前周」派生值：
                                        // 翻页动画还没停稳时，派生值读到的可能是中间那页。
                                        onCreateCourseAt = { day, start, end ->
                                            onCreateCourseAt(day, start, end, week)
                                        },
                                        week = week,
                                        emptySummary = if (hasStartDate) "本周没有课" else "这一周没有课",
                                        // 与「+」菜单一致：一张课表都没有时不给手动添课，免得点进去再被拦。
                                        onOpenAddCourse = onOpenAddCourse.takeIf {
                                            semester != null || semesters.orEmpty().isNotEmpty()
                                        },
                                        look = weekLook,
                                    )

                                    // 一句「本周没有课」只在「课表里有课、只是这周不上」时成立。
                                    // 一门课都没有（含还没有学期）时不写：整张表空着，
                                    // 说「本周」反而像别的周有课。
                                    if (hasCourses && weekCourses.isEmpty() && otherWeekCourses.isEmpty()) {
                                        // 贴着表头下两节，不压网格中线：整张表居中会落到第六节附近，
                                        // 读起来像页面中段弹了个提示，而不是「这一周没课」的注解。
                                        // 开着「显示非本周课程」且这周围满了灰块时就不写这句话了：
                                        // 灰块本身就说明了状态，文字压在灰块上反而看不清。
                                        EmptyScheduleHint(
                                            modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = cellHeight(LocalDensity.current.fontScale) * 2),
                                            icon = AppIcons.Calendar,
                                            // 开学日未知时没有「本周」可言，换成「这一周」。
                                            text = if (hasStartDate) "本周没有课" else "这一周没有课",
                                            subtitle = "给自己放个假",
                                        )
                                    }

                                    // 还没有选中课表：周次无从算起，整张表是空的。
                                    // 顶栏已经写了「课表 / 还没有选择」，这里说的是另一件事——
                                    // 这张空表本身没有内容，位置跟着课表一起滚走。
                                    // 与「本周没有课」同一套线稿空态（纯日历），两句话是同一类注解。
                                    if (semester == null) {
                                        EmptyScheduleHint(
                                            modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = cellHeight(LocalDensity.current.fontScale) * 2),
                                            icon = AppIcons.Calendar,
                                            // 一张课表都没有 vs 有课表但还没选：两种空态的说法不同，
                                            // 后者不该说自己「没有课表」。
                                            text = if (semesters.orEmpty().isEmpty()) {
                                                "还没有课表"
                                            } else {
                                                "还没有选择课表"
                                            },
                                        )
                                    }
                                }

                                // 拉到底时最后一节停在 dock 上沿再往上 [WEEK_BOTTOM_SLACK] 处。
                                // 这段留白只决定「还能再往上滑多少」，不参与任何定位：
                                // 没滚到底时它在视口外面，所以不会在课上完的周里多出一片空白。
                                Spacer(Modifier.height(bottomSpacer))
                            }
                            }

                            // 不加上沿虚化层：星期/日期表头随滚动滑上去时保持原样显示，
                            // 顶栏那颗玻璃圆钮底下的区域也照常透出内容，不做白→透明淡化。
                            }
                        }
                    }
                }
            }
        }
        // 顶部模糊条：课表滑进顶栏 / 状态栏后，落在遮罩范围内的那一段先糊掉。
        // 画在采样层外面、灰幕下面 —— 先糊再压暗，白字和状态栏图标都有底。
        if (topBlurAttached) {
            TopBlurStrip(
                backdrop = topBlurBackdrop,
                scrollState = gridScrollState,
                modifier = Modifier.align(Alignment.TopCenter),
                height = topBarHeight + TopScrimTail,
            )
        }
        // 反白时从屏幕顶端（含状态栏）铺一道灰→透明的竖渐变：压住底下的课表，
        // 白字才有对比度；静止时 alpha 为 0，不改变原来的纯白顶栏。
        TopScrim(
            scrollState = gridScrollState,
            modifier = Modifier.align(Alignment.TopCenter),
            height = topBarHeight + TopScrimTail,
        )
        // 灰幕铺到状态栏之后，深色图标会糊在深色底上：反白期间转成白色图标。
        StatusBarIconTone(
            scrollState = gridScrollState,
            pageVisible = tabVisible,
        )
        // 右下角「回到本周」：只在离开本周时出现。读周次放在按钮自己的作用域里，
        // 翻周时只重组这一颗，不会把带 Pager 的整页拉进来。挂在左栏里：双栏时贴着课表右下角。
        BackToWeekPill(
            week = { selectedWeekState.value },
            todayWeek = todayWeek,
            onClick = { if (todayWeek != null) goToWeek(todayWeek) },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
        }
        if (twoPane) {
            Spacer(Modifier.width(AppLayout.TwoPaneGap))
            WeekDetailPane(
                courses = selectedCourses,
                semester = semester,
                periodTimes = periodTimes,
                toneMap = toneMap,
                otherWeekIds = selectedOtherWeekIds,
                currentWeekIds = selectedWeekIds,
                topInset = topBarHeight,
                bottomInset = bottomSpacer,
                onEdit = { course ->
                    selectedCourses = emptyList()
                    selectedOtherWeekIds = emptySet()
                    selectedWeekIds = emptySet()
                    onOpenCourseEditor(course.id)
                },
                modifier = Modifier
                    .width(AppLayout.DetailPaneWidth)
                    .fillMaxHeight(),
            )
        }
        }
        }
        }
    }

    // 双栏（M4-c）的选中态衔接：
    // 1) 从单栏跨入双栏时若课程详情面板正开着：关掉面板，选中内容原样落到右栏
    //    （selectedCourses 不动；面板是宿主画的，不关会盖在双栏上）。
    // 2) 切周（翻页停稳）后：选中课程若还在新一周的课表里就保留，并按新一周重算
    //    「本周真上 / 非本周」两组 id；课程已不存在（删课 / 换课表）则清空。
    // 3) 换课表：选中态属于旧课表，直接清空。
    LaunchedEffect(twoPane) {
        if (twoPane && selectedCourses.isNotEmpty()) glassSheet?.dismiss()
    }
    LaunchedEffect(semester?.id) {
        selectedCourses = emptyList()
        selectedOtherWeekIds = emptySet()
        selectedWeekIds = emptySet()
    }
    LaunchedEffect(twoPane, pagerState) {
        if (!twoPane) return@LaunchedEffect
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (selectedCourses.isEmpty()) return@collect
            val weekData = weekCoursesMap[page + 1]
            val allIds = weekData?.all.orEmpty().map { it.id }.toSet()
            val otherIds = weekData?.otherAll.orEmpty().map { it.id }.toSet()
            val kept = selectedCourses.filter { it.id in allIds || it.id in otherIds }
            if (kept.isEmpty()) {
                selectedCourses = emptyList()
                selectedOtherWeekIds = emptySet()
                selectedWeekIds = emptySet()
            } else {
                selectedCourses = kept
                selectedWeekIds = allIds
                selectedOtherWeekIds = kept.filter { it.id !in allIds }.map { it.id }.toSet()
            }
        }
    }

    if (!twoPane) {
    CourseDetailSheet(
        // 点课序号当 key 传下去：内容相同的两次点击（面板开着时点遮罩关掉，
        // 再点同一门课）也要当成新事件弹面板，见 courseTapSeq 的注释。
        tapSeq = courseTapSeq,
        courses = selectedCourses,
        semester = semester,
        periodTimes = periodTimes,
        // 面板圆点取和课表格子同一份配色，保证点哪门课面板就是那个颜色。
        toneMap = toneMap,
        // 这叠课里哪些行这周不上：逐组判断「非本周」小签，同格混排也不会判错。
        otherWeekIds = selectedOtherWeekIds,
        // 教室 / 老师只讲「这一周真上」的那几行：一周一换地点、换老师的课，
        // 别的周次的教室不该出现在本周的面板上（关了「显示非本周课程」更是如此）。
        currentWeekIds = selectedWeekIds,
    // 右上角编辑：先收起详情面板，再跳到整门课详情；不然面板会停在新页面上方。
    onEdit = { course ->
        selectedCourses = emptyList()
        selectedOtherWeekIds = emptySet()
        selectedWeekIds = emptySet()
        onOpenCourseEditor(course.id)
    },
    // 点遮罩 / 下拉 / 返回关闭：清空选中态，退场动画由玻璃宿主播完。
) {
    selectedCourses = emptyList()
    selectedOtherWeekIds = emptySet()
    selectedWeekIds = emptySet()
}
}
}

/**
 * 双栏（M4-c）右侧详情栏：窗口 ≥ [AppLayout.TwoPaneMinWidth]（1000dp）且当前是课表 tab 时，
 * 常驻在课表右侧（宽 [AppLayout.DetailPaneWidth] = 340dp）。
 *
 * 依据 HIG `designing-for-ipados.md › Best practices`：大屏上利用空间、尽量少用模态面板——
 * 单栏里点课弹贴底玻璃面板，这里直接换成常驻右栏，点哪门课换哪门课。
 *
 * - 实色面板（[SurfaceLow] + 20dp 圆角），**不叠玻璃**：遵守「玻璃里不叠玻璃」，
 *   复用 [CourseDetailBody] 纯内容体（与贴底面板同一份排版与配色）；
 * - 空态（Q5-A）：克制线稿日历 + 「点一门课查看详情」；
 * - 顶部让出顶栏高度、底部让出 dock 区域，右栏不会压到顶栏按钮或 dock；
 * - 读屏：整栏挂 `liveRegion = Polite`，选中课程变化时播报，焦点不被抢走。
 */
@Composable
private fun WeekDetailPane(
    courses: List<Course>,
    semester: Semester?,
    periodTimes: List<PeriodTime>,
    toneMap: Map<String, CourseTone>,
    otherWeekIds: Set<Long>,
    currentWeekIds: Set<Long>,
    topInset: Dp,
    bottomInset: Dp,
    onEdit: (Course) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    // 换一门课 / 切周重算后回到顶部：新详情从标题开始读。
    LaunchedEffect(courses) { scrollState.scrollTo(0) }
    Box(
        modifier = modifier
            .padding(top = topInset, bottom = bottomInset, end = AppSpacing.Lg)
            .clip(RoundedCornerShape(AppRadius.Card))
            .background(SurfaceLow)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        if (courses.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(AppSpacing.Xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = AppIcons.Calendar,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(PaneEmptyIconSize),
                )
                Spacer(Modifier.height(AppSpacing.Sm))
                Text(
                    text = "点一门课查看详情",
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(AppSpacing.Xl),
            ) {
                CourseDetailBody(
                    courses = courses,
                    semester = semester,
                    periodTimes = periodTimes,
                    toneMap = toneMap,
                    otherWeekIds = otherWeekIds,
                    currentWeekIds = currentWeekIds,
                    onEdit = onEdit,
                )
            }
        }
    }
}

/** 右栏空态线稿图标：与 EmptyScheduleHint 的 24dp 同档，略放大一档作栏内视觉中心。 */
private val PaneEmptyIconSize = 28.dp

/**
 * 右下角「回到本周」胶囊：总宽比露出来的多一截，多出来的右端刻意留在屏幕外。
 *
 * [BACK_TO_WEEK_OVERHANG] 是往右推出的距离——胶囊右端越过屏幕边缘被裁掉，
 * 屏幕内只看到左半边的圆角和文字。这样整颗按钮贴着右边缘，右手拇指从边上滑进来
 * 第一个碰到的就是它，不用刻意往屏幕中间够。
 *
 * 可见宽度 = 宽度 - overhang = 104dp，装得下「回到本周」四个 14sp 字 + 左右各 12dp 留白。
 * 再大就占掉太多课表，且显得像枚主按钮——它只在离开本周时出现，是低频的回退操作。
 *
 * 翻进 / 翻出本周时从屏幕右缘滑进 / 滑出（见下方 slide）。胶囊本身保持组合，
 * 本周时只是滑到屏幕外且不接收触摸，这样返回本周再翻走时动画还能接着播。
 *
 * 显隐只用 offset 平移（布局阶段，不建绘制层），不用 graphicsLayer 的 alpha / scale /
 * translationX —— 那三个任一都会触发离屏合成层，backdrop 的阴影首帧按矩形边界合成、
 * 呈方角，之后再弹回圆角（用户实测的「闪一下」）。滑进滑出则透明度恒为 1，圆角始终正确。
 */

/**
 * 右下角「回到本周」：离开本周时才出现的液态玻璃胶囊。
 *
 * 周次在这里读而不是在 WeekScreen 顶层读——顶层读一次会在每次翻周时重组整页
 * （Pager + 所有网格），在这里读只有这颗按钮自己重组。
 *
 * 本周时不直接 return 掉组件，而是保留它、只把 slide 动画到 0：胶囊从屏幕右缘
 * 滑出去，翻回本周时是「退场」而不是「啪」地不见。组合结构始终一致（return 只
 * 发生在 todayWeek 还没读出来的冷启动），符合 Compose 的条件规则。
 *
 * 显隐只改 offset（布局阶段的平移），不碰 graphicsLayer —— 后者任一变换都会
 * 触发离屏合成层，玻璃阴影首帧按矩形画、呈方角，就是「闪一下变圆角」的根因。
 */
@Composable
private fun BackToWeekPill(
    week: () -> Int,
    todayWeek: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (todayWeek == null) return
    // 只有离开本周才显示。翻周时这里重算，驱动下面的滑入滑出。
    val visible = week() != todayWeek
    val slide by animateFloatAsState(
        targetValue = if (visible) 0f else 1f,
        animationSpec = tween(
            durationMillis = MotionScale.of(if (visible) 200 else 160),
            easing = FastOutSlowInEasing,
        ),
        label = "backToWeekPill",
    )
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 宽度按文字实测 + 内边距 + 右侧探出量算：定宽 128dp 在 2.0 字号下装不下「回到本周」，
    // 文字右半截被屏幕边缘裁掉。1.0 字号下仍取原来的 128dp 下限。
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.labelLarge
    val textWidth = remember(textStyle, density) {
        with(density) {
            measurer.measure(
                text = "回到本周",
                style = textStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width.toDp()
        }
    }
    val pillWidth = maxOf(
        BACK_TO_WEEK_WIDTH,
        textWidth + BACK_TO_WEEK_TEXT_PADDING * 2 + BACK_TO_WEEK_OVERHANG,
    )
    val hiddenShift = maxOf(BACK_TO_WEEK_HIDDEN_SHIFT, pillWidth)
    // slide=1（本周）时整颗推到屏幕外；slide=0（离开本周）时停在探出 24dp 的就位位置。
    // offset 是布局阶段的平移，全程不建绘制层，玻璃阴影的圆角不会因为合成而闪一下。
    val shift = BACK_TO_WEEK_OVERHANG + hiddenShift * slide
    LiquidActionButton(
        text = "回到本周",
        onClick = onClick,
        // 滑出屏幕后点不到，但保留 enabled 关掉键盘 / 无障碍的无效命中。
        enabled = visible,
        modifier = modifier
            // 底部让开手势条 + dock，再留 72dp —— 24dp 时用户仍嫌太靠下。
            .padding(bottom = navBar + DOCK_BOTTOM_MARGIN + dockHeight() + 72.dp)
            .width(pillWidth)
            // 用 heightIn 而不是定高：大字号下行高变高时胶囊跟着长，不裁字。
            .heightIn(min = BACK_TO_WEEK_HEIGHT)
            // 右端探出屏幕被裁掉，露出左半边圆角和文字；slide 从右缘滑进 / 滑出。
            .offset(x = shift),
        // 文字左对齐：胶囊中心在屏幕外，居中会把字一起带出去。
        contentAlignment = Alignment.CenterStart,
        // 字号收回到 labelLarge(14sp)：离手近的回退胶囊，16sp 显得太抢眼。
        textStyle = textStyle,
        textPadding = PaddingValues(
            horizontal = BACK_TO_WEEK_TEXT_PADDING,
            vertical = 6.dp,
        ),
    )
}

/**
 * 顶栏标题：粗体的「第 X 周」+ 右侧折角（Title 档 2dp），点整块开关周次时间轴（展开时折角翻上去）；
 * 下面跟一行灰色小字写当前这张课表的名字（学年 + 第几学期）。
 *
 * 单独成组件是为了把「当前周次」这个状态读取关在标题里 —— 读在 WeekScreen 顶层的话，
 * 每翻过半页都会让整个课表重新组合一轮。
 *
 * 课表往上滑、进入文字范围后，标题从黑色切成白色：顶栏是透明的，文字就压在
 * 课表内容之上，黑字遇到深色课程块会糊，反白之后始终能读。下面那行学期小字
 * 跟着同一段动画一起翻色（灰 → 半透明白），两行的变化永远同步，不会一黑一白。
 * 用滚动偏移判断而不是像素取样：周标题在 64dp 标题行里垂直居中（约 16dp 起），
 * 滚动超过 16dp 时表头就已经顶到文字下沿了。
 *
 * 没有学期时课表照样画（一周预览，见 [WeekScreen] 的 totalWeeks），但没有周次可言：
 * 标题改显「课表 / 还没有选择」，结构与「第 X 周 / 课表名」完全同构。
 * 早先这里整块留空，靠网格中央那行「还没有课表」解释状态；用户反馈「左上角没有字
 * 感觉很空」——顶栏少一块字，整页像没加载完。现在空态提示分两层：
 * 顶栏说「哪一页、什么情况」，网格里那行仍是空表的注解，两句措辞不同，不算重复。
 */
@Composable
private fun WeekTitle(
    week: () -> Int,
    scrollState: ScrollState,
    // 当前这张课表的名字：放在周数下面当副标题，让用户一眼知道「第 14 周」是哪张课表的第 14 周。
    semesterName: String? = null,
    // 没有学期时没有周次可言，标题改显「还没有课表」，不响应点击也不显示折角。
    showWeek: Boolean = true,
    // 有学期但开学日未知（导课没拿到校历）：不显示「第 X 周」，改显一行小字说明。
    showMissingStartDate: Boolean = false,
    // 一张课表都没有：顶栏不能整块空着（用户反馈「左上角没有字感觉很空」）。
    // 显示「课表 / 还没有选择」，主副两行与有课表时的结构一致。
    showNoSemester: Boolean = false,
    // 为 null 表示还没有学期：不可点、无标记；非 null 时点文字/折角都开周次面板。
    onClick: (() -> Unit)? = null,
    // 周次面板是否开着（用 lambda 传：面板开关引起的重组只落在标题里，
    // 不把带 Pager 的整页拉进来，和上面 week 同一个理由）。
    pickerOpen: () -> Boolean = { false },
) {
    val density = LocalDensity.current
    val overlapThreshold = with(density) { TitleOverlapThreshold.toPx() }
    // derivedStateOf 只在跨过阈值时通知重组，不在滚动每一帧都重绘标题。
    val overTimetable by remember(scrollState, overlapThreshold) {
        derivedStateOf { scrollState.value > overlapThreshold }
    }
    // 深色页底本来就是暗的，标题不需要「滑进课表就反白」；
    // 只有浅色页才需要在灰幕上切成白字。
    // 读 LocalDarkTheme 而不是 isSystemInDarkTheme()：后者的 LocalConfiguration
    // 在本 App 里不会随系统 uiMode 更新（见 MainActivity.systemDark）。
    //
    // 两个颜色提到分支外面：三种标题形态（第 X 周 / 开学日未设置 / 还没有选择）
    // 共用同一对结果，任何一行字滑进灰幕都要一起翻色。之前只写在「第 X 周」分支里，
    // 空课表的「课表 / 还没有选择」和「开学日未设置」滚起来还是黑字（用户指出）。
    val dark = LocalDarkTheme.current
    val titleColor by animateColorAsState(
        targetValue = if (overTimetable && !dark) OnInteractionInk else InteractionInk,
        animationSpec = tween(durationMillis = MotionScale.of(120)),
        label = "weekTitleColor",
    )
    // 副标题跟着标题一起翻色：灰字压在深色课程块上同样会糊，反白后也要淡一点，
    // 免得抢过周数本身。
    val subtitleColor by animateColorAsState(
        targetValue = if (overTimetable && !dark) {
            OnInteractionInk.copy(alpha = 0.72f)
        } else {
            TextSecondary
        },
        animationSpec = tween(durationMillis = MotionScale.of(120)),
        label = "weekSubtitleColor",
    )
    Column(
        modifier = Modifier
            // 按压不再有涟漪（用户指定），也就不需要那层用来裁涟漪的圆角。
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        if (showWeek) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    // 下面多了一行小字，周数从 28sp 收到 24sp：两行合起来仍塞得进 64dp 顶栏，
                    // 又不会因为字号没变反而把「第 X 周」挤到顶栏边缘。
                    text = "第${week()}周",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                )
                if (onClick != null) {
                    // 折角是「这里能选周次」的标记：和粗体标题同行，按折角粗细规则用 Title 档
                    // （[AppIcons.ChevronDownTitle]，2dp）。Lucide 没有实心倒三角，选中态不另造几何。
                    // 跟文字同色，滚进课表反白时一起变白；面板开着时翻上去 180°。
                    val turned = animateFloatAsState(
                        targetValue = if (pickerOpen()) 180f else 0f,
                        animationSpec = tween(
                            durationMillis = MotionScale.of(200),
                            easing = FastOutSlowInEasing,
                        ),
                        label = "weekPickerCaret",
                    )
                    Icon(
                        imageVector = AppIcons.ChevronDownTitle,
                        contentDescription = "选择周次",
                        tint = titleColor,
                        modifier = Modifier
                            .padding(start = 2.dp)
                            .size(20.dp)
                            // 旋转放在图层块里读：动画每帧只改图层属性，不再让标题重组 12 次
                            //（面板入场动画正和它抢同一串帧）。
                            .graphicsLayer { rotationZ = turned.value },
                    )
                }
            }
            if (!semesterName.isNullOrBlank()) {
                Text(
                    text = semesterName,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    // 学期名较长时收成省略号：这一行是辅助信息，不该把顶栏撑开或换行。
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (showMissingStartDate) {
            // 开学日未知时的占位：说明「为什么没有周次」，也指明去哪儿补。
            // 颜色仍走 subtitleColor：这行字同样会滚到课表上面，不跟着翻色就会糊掉。
            Text(
                text = "开学日未设置",
                style = MaterialTheme.typography.bodyMedium,
                color = subtitleColor,
                maxLines = 1,
            )
        } else if (showNoSemester) {
            // 一张课表都没有：给页面名 + 一句状态，占据左上角那两块本会空着的高度。
            //
            // 不写「还没有课表」——网格中央那行小字已经是它，同一句话出现两次很明显。
            // 主标题用「课表」：这一行原本是「第 X 周」的位置，读作「课表：还没有选择」，
            // 与「第 14 周：2026-2027 第 1 学期」是同一种句式。
            //
            // 颜色与「第 X 周」共用 titleColor / subtitleColor，滚动时一起反白：
            // 空表也会把表头和网格线滚到顶栏下面，黑字压上去同样会糊。
            // 仍然不可点：没有周次可切，点击也没有对象。
            Text(
                text = "课表",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = titleColor,
            )
            Text(
                text = "还没有选择",
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * 灰幕 / 模糊条在顶栏（状态栏 + 64dp 标题行）下面继续淡出的一小段。
 * 两处共用同一个值，模糊和压暗的范围才会完全重合。
 *
 * 这段要给得够长：顶栏只占 64dp，暗→亮如果只隔着 24dp，最后那截会像被刀切，
 * 看上去就是遮罩下沿有一条「上面暗、下面亮」的横线。现在给到 64dp，
 * 相当于把整段淡出摊平在「一个顶栏」的高度里，斜率足够缓。
 */
private val TopScrimTail = 64.dp

/** 灰幕颜色：浅色页用偏冷深灰压住白课表，深色页用纯黑继续压暗。 */
private const val TopScrimPeakAlpha = 0.38f

/**
 * 灰幕色标：按余弦曲线细分成 25 段。
 *
 * 形状上要的是「顶部满浓度、中段还留得住灰、末端自然收 0」——
 * 用 (1 + cos(πt)) / 2 正好：两端斜率都是 0，收尾不会留下拐角；
 * 中点仍有峰值的一半，整片才够「灰」。
 *
 * 之前试过指数衰减（e^-3.8t），虽然也没有折点，但中点只剩 0.06，
 * 整个顶栏看着发白、不如分段版有分量，所以换回这条。
 */
private val TopScrimStops: Array<Pair<Float, Color>>
    @Composable get() {
        val scrimColor = TopScrim
        val steps = 24
        return Array(steps + 1) { i ->
            val t = i / steps.toFloat()
            val a = TopScrimPeakAlpha * (1f + cos(Math.PI * t).toFloat()) / 2f
            t to scrimColor.copy(alpha = a)
        }
    }

/**
 * 模糊条的渐隐蒙版：前 45% 全糊（盖住整个标题行），之后按 smoothstep 一路收到 0。
 *
 * 末端取 smoothstep 而不是直线，是因为直线收尾会留下一个「斜率突然变平」的拐角，
 * 那一下就是模糊区和清晰区之间能看见的那道边。
 */
private val TopBlurMaskStops: Array<Pair<Float, Color>> = run {
    val steps = 24
    Array(steps + 1) { i ->
        val t = i / steps.toFloat()
        val v = if (t <= 0.45f) {
            1f
        } else {
            val u = (t - 0.45f) / 0.55f
            1f - u * u * (3f - 2f * u)
        }
        t to Color.Black.copy(alpha = v)
    }
}

/**
 * 反白时压在课表上的顶部灰幕：从屏幕顶端（含状态栏）开始，向下逐渐变透明。
 * 只负责把背景压暗，保证白色周标题有对比度，不画文字、不做模糊（模糊在 [TopBlurStrip]）；
 * 顶栏标题和那两颗玻璃圆钮仍画在它上面。
 *
 * 2026-12-11 对照实验：整片灰幕不挖洞也不垫底，按钮直接压在灰幕上。
 */
@Composable
private fun TopScrim(
    scrollState: ScrollState,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val threshold = with(density) { TitleOverlapThreshold.toPx() }
    val visible by remember(scrollState, threshold) {
        derivedStateOf { scrollState.value > threshold }
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        // 出现得慢一点：忽然冒出一片灰很突兀，慢慢浮上来才像「玻璃在身边变磨砂」。
        animationSpec = tween(durationMillis = MotionScale.of(240)),
        label = "topScrimAlpha",
    )
    if (alpha <= 0.001f) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { this.alpha = alpha }
            .background(Brush.verticalGradient(*TopScrimStops)),
    )
}

/**
 * 顶部模糊条：把滑进顶栏 / 状态栏的那一段课表糊掉。
 *
 * 采样源是课表视口的 [LayerBackdrop]（见 `WeekScreen` 里的 `layerBackdrop`），
 * 模糊条画在那层外面，所以不会采到自己。
 *
 * 向下用 DstIn 蒙版渐隐：上沿全糊、下沿慢慢露出清晰的课表，
 * 和灰幕一起淡出，不会在模糊条下沿留下一道刀切似的接缝。
 */
@Composable
private fun TopBlurStrip(
    backdrop: Backdrop,
    scrollState: ScrollState,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val threshold = with(density) { TitleOverlapThreshold.toPx() }
    val visible by remember(scrollState, threshold) {
        derivedStateOf { scrollState.value > threshold }
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = MotionScale.of(120)),
        label = "topBlurAlpha",
    )
    if (alpha <= 0.001f) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                this.alpha = alpha
                // DstIn 蒙版只该吃掉这一条自己的像素，所以要单独离屏合成一层。
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = { blur(TopBlurRadius.toPx()) },
                // 不要高光 / 投影：这一条只是把下面的内容糊掉，不该看起来像一块玻璃。
                highlight = null,
                shadow = null,
            )
            .drawWithContent {
                drawContent()
                // 模糊的淡出用 [TopBlurMaskStops]：前段全糊、后段 smoothstep 收到 0，
                // 末端斜率也归零，边界处没有拐角，也就没有那道「糊到这里为止」的接缝。
                drawRect(
                    brush = Brush.verticalGradient(*TopBlurMaskStops),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}

/**
 * 模糊半径。
 *
 * 只求把背后的字迹化开、让白标题不吃内容的深浅，不要糊到认不出下面的课：
 * 14dp 会把整块内容糊成一片色斑，看着发脏；9dp 刚好散开一行字的笔画。
 */
private val TopBlurRadius = 9.dp

/**
 * 灰幕铺到屏幕顶端后，状态栏那一截也是深色底：浅色主题默认的深色图标会糊没，
 * 所以反白期间把状态栏图标转成白色。
 *
 * 只在「课表页在前台 + 已滚过阈值」时生效。离开任一条件都还原成深色 ——
 * 课表页切到后台只是被停住、不会销毁，不跟着 pageVisible 走的话，
 * 别的 tab 会顶着一排白图标。
 */
@Composable
private fun StatusBarIconTone(
    scrollState: ScrollState,
    pageVisible: Boolean,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val threshold = remember(density) { with(density) { TitleOverlapThreshold.toPx() } }
    val over by remember(scrollState, threshold) {
        derivedStateOf { scrollState.value > threshold }
    }
    val lightIcons = over && pageVisible
    DisposableEffect(view, lightIcons) {
        val controller = view.context.findActivity()?.window
            ?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = !lightIcons
        onDispose {
            // 组件被移除（离开课表 / 进二级页）时还原，别让别的页面顶着白图标。
            controller?.isAppearanceLightStatusBars = true
        }
    }
}

/** 状态栏图标的明暗要拿到 Activity 的 window：Compose 的 context 外面可能裹了几层。 */
private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

/**
 * 星期/日期表头：左上是月份，今天是深色实心日期。
 *
 * 日期必须以「第 1 周周一」为锚点，而不是开学日：开学日不是周一时（如 9 月 1 日周二），
 * 直接加 7 天会让「星期一」这一列显示成周二，今天就会错位到「日」列。
 */
@Composable
private fun WeekHeader(
    weekOneMonday: LocalDate,
    today: LocalDate,
    selectedWeek: Int,
    /** false = 不知道开学日（校历没取到）：只画星期，不画月份、日期和「今天」。 */
    showDates: Boolean = true,
    measurer: TextMeasurer,
    look: WeekLook,
    modifier: Modifier = Modifier,
) {
    val monday = remember(weekOneMonday, selectedWeek) {
        weekOneMonday.plusWeeks((selectedWeek - 1).toLong())
    }
    val density = LocalDensity.current

    // 表头也收成一次自绘：原来 16 个 Text/Box 节点，Pager 预组合相邻页时要逐个组合、布局；
    // 现在只测 9 段文字 + 画一次。排版同样放在组合阶段，滑入视口只剩 draw。
    // 「今天在第几列」也在这里定下来：绘制时直接比下标，不用对 7 个 LocalDate 逐个 equals。
    val header = remember(monday, today, showDates, look, measurer) {
        val days = (0..6).map { monday.plusDays(it.toLong()) }
        WeekHeaderVisuals(
            month = if (showDates) {
                measurer.measure(AnnotatedString("${monday.monthValue}\n月"), look.month)
            } else {
                null
            },
            weekdays = WEEKDAYS.map { measurer.measure(AnnotatedString(it), look.weekday) },
            dates = if (showDates) {
                days.map { measurer.measure(AnnotatedString(it.dayOfMonth.toString()), look.date) }
            } else {
                emptyList()
            },
            days = days,
            todayIndex = if (showDates) days.indexOf(today) else -1,
        )
    }

    val weekdayHeight = remember(header) { header.weekdays.maxOf { it.size.height }.toFloat() }
    // 自绘后没有真实 Text 节点，先拼好给读屏的一句话，不必每次重组再拼。
    // 本周内包含今天时补「今天周X」：表头画的实心圆读屏原本感知不到。
    val description = remember(monday, selectedWeek, showDates, header.todayIndex) {
        val base = if (!showDates) {
            "第${selectedWeek}周，开学日未设置"
        } else {
            val last = monday.plusDays(6)
            "第${selectedWeek}周，${monday.monthValue}月${monday.dayOfMonth}日" +
                "至${last.monthValue}月${last.dayOfMonth}日"
        }
        val today = WEEKDAYS.getOrNull(header.todayIndex)
            ?.let { "，今天周$it" }
            .orEmpty()
        base + today
    }

    // 绘制常量（列宽、7 个圆心、月份纵向位置）全部进 cache 块：尺寸或内容变了才重算，
    // 重绘时只消费。
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = WEEK_PAD_START, end = WEEK_PAD_END),
    ) {
        // 没有日期那排就不留它的高度：空着一条反而像表头画了一半。
        // 圆的大小依赖列宽（见 dateCircleDiameter），所以要等拿到内容宽度后再算高度。
        val colW = (maxWidth - timeColumnWidth(density.fontScale)) / 7f
        val contentHeight = weekdayHeight + if (showDates) {
            with(density) { (WEEK_DATE_GAP + dateCircleDiameter(density.fontScale, colW)).toPx() }
        } else {
            0f
        }
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = WEEK_HEADER_PAD_TOP,
                    bottom = WEEK_HEADER_PAD_BOTTOM,
                )
                .height(with(density) { contentHeight.toDp() })
                .semantics { contentDescription = description }
                .drawWithCache {
                    // 与网格同理：表头画法也只留一份。
                    onDrawBehind {
                        drawWeekHeaderBody(
                            header = header,
                            weekdayHeight = weekdayHeight,
                            contentWidth = size.width,
                            contentHeight = size.height,
                            look = look,
                        )
                    }
                },
        )
    }
}

/**
 * 表头的绘制主体：左侧竖排月份、7 列星期字与日期、今天那枚实心圆。
 *
 * 和 [drawWeekGridBody] 一样，把排版与绘制拆开：排版结果可缓存，绘制时不再测量文字。
 * [contentWidth] / [contentHeight] 由调用方给出内容区尺寸。
 */
private fun DrawScope.drawWeekHeaderBody(
    header: WeekHeaderVisuals,
    weekdayHeight: Float,
    contentWidth: Float,
    contentHeight: Float,
    look: WeekLook,
) {
    val timeW = timeColumnWidth(fontScale).toPx()
    val colW = (contentWidth - timeW) / 7f
    val gap = WEEK_DATE_GAP.toPx()
    val circleSize = dateCircleDiameter(fontScale, colW.toDp()).toPx()
    val month = header.month
    if (month != null) {
        // 左列和原布局一致：底部留 4dp 后垂直居中。
        val monthTop = (contentHeight - 4.dp.toPx() - month.size.height) / 2f
        val monthLeft = (timeW - month.size.width) / 2f
        drawText(month, color = look.monthColor, topLeft = Offset(monthLeft, monthTop))
    }
    val circleTop = weekdayHeight + gap
    // 7 列的圆心一次算好，绘制循环里不再重复乘加。
    val colCenters = FloatArray(7) { timeW + it * colW + colW / 2f }

    header.weekdays.forEachIndexed { index, weekday ->
        val centerX = colCenters[index]
        drawText(
            weekday,
            color = look.weekdayColor,
            topLeft = Offset(centerX - weekday.size.width / 2f, 0f),
        )
        // 没有日历（开学日未知）时只画星期：日期排整排省略。
        val date = header.dates.getOrNull(index) ?: return@forEachIndexed
        val isToday = index == header.todayIndex
        if (isToday) {
            drawCircle(
                color = look.todayCircleColor,
                radius = circleSize / 2f,
                center = Offset(centerX, circleTop + circleSize / 2f),
            )
        }
        drawText(
            date,
            color = if (isToday) look.todayTextColor else look.dateColor,
            topLeft = Offset(
                centerX - date.size.width / 2f,
                circleTop + (circleSize - date.size.height) / 2f,
            ),
        )
    }
}

/** 表头一次排版的结果：月份、7 个星期字、7 个日期，绘制时不再测量。 */
private class WeekHeaderVisuals(
    val month: TextLayoutResult?,
    val weekdays: List<TextLayoutResult>,
    val dates: List<TextLayoutResult>,
    val days: List<LocalDate>,
    /** 今天落在第几列；本周不含今天时为 -1。 */
    val todayIndex: Int,
)

/** 某一周排好的课程：按天分好给网格用，all 用来判断这周到底有没有课。 */
private class WeekCourses(
    val byDay: Map<Int, List<Course>>,
    val all: List<Course>,
    /** 同一周里「有这门课、但这周不上」的那些，按天分好，画成灰色块。 */
    val otherByDay: Map<Int, List<Course>>,
    val otherAll: List<Course>,
)

private class PeriodRow(
    val number: TextLayoutResult,
    val start: TextLayoutResult?,
    val end: TextLayoutResult?,
)

/**
 * 一页课表的绘制模型：按天分列，每列灰块在下、彩块在上。
 *
 * 同一天里「同名且节次相交」的课先并成一块（单周一条、双周一条本来就是同一门课），
 * 并完之后仍有不同名的课抢同一格时，只画一块、右下角标出这格共几门；
 * 点开后整叠都在详情卡里，点中的那门排第一。
 * 叠课关系、截断后的课名、地点都在构建时算好，绘制与点击命中共用同一份模型。
 */
private class WeekGridBlock(
    val course: Course,
    val tone: CourseTone,
    /** 非本周的灰块：画在彩块下面。 */
    val dimmed: Boolean,
    /** 这一格还压着别的课：右下角标数字，提示点开会有多张卡。 */
    val stacked: Boolean,
    /** 这一格一共几门课（同名课算一门）：角标上的数字。 */
    val stackCount: Int,
    /** 点击这一块时整叠给详情卡的课程列表，点击的这门排第一。 */
    val stack: List<Course>,
    /**
     * 这叠课里「这一周不上」的那几条的行 id。
     *
     * 同一格可能同时压着本周课和其他周的非本周课，整叠不再是一个统一状态，
     * 详情卡按这份 id 逐张卡判断要不要挂「非本周」小标、要不要换灰调。
     */
    val stackOtherWeekIds: Set<Long>,
    /** 原始课程名；窄格省略在测量阶段按行预算现算（compactCourseName）。 */
    val courseName: String,
    /** 原始地点；窄格省略与保房号在测量阶段现算（compactCourseLocation）。 */
    val location: String,
)

/** 一天的课：灰块在前、彩块在后，绘制与命中共用同一顺序。 */
private class WeekGridColumn(
    val blocks: List<WeekGridBlock>,
)

/** 命中结果就是命中的那一块。 */
private typealias WeekGridHit = WeekGridBlock

/**
 * 画布排课时手指按住的那一段：第 [day] 天、第 [startPeriod]–[endPeriod] 节。
 *
 * [anchor] 是起手那一格，拖动时用它决定往上下哪个方向撑开（往回拖会缩）。
 * 抬手后这一段留在画面上，等用户点框角上的「＋」才写进课表。
 */
private data class GridSlotSelection(
    val day: Int,
    val anchor: Int,
    val startPeriod: Int,
    val endPeriod: Int,
)

/** 框里那颗加号的边长上限：再大就顶到框边，小屏列宽只有 37dp。 */
private val SlotAddIconMax: Dp = 23.dp

/**
 * 一段选区在网格坐标系里的矩形（px）。绘制与点击热区共用这一份，
 * 所以「看到的框」和「能点的范围」永远是同一个矩形。
 */
private class SlotRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private fun Density.slotRect(
    selection: GridSlotSelection,
    visuals: WeekGridVisuals,
    periodCount: Int,
): SlotRect {
    // 与课程块同一套内缩：1dp 让出块与块之间的缝，2.5dp / 5dp 让圆角边看起来在同一条线上。
    val inset = 1.dp.toPx()
    val left = visuals.timeW + (selection.day - 1) * visuals.colW + visuals.padCol + inset
    val width = (visuals.colW - visuals.padCol * 2 - inset * 2).coerceAtLeast(2.dp.toPx())
    val top = visuals.cell * (selection.startPeriod - 1) + 2.5.dp.toPx()
    val span = (selection.endPeriod - selection.startPeriod + 1).coerceIn(1, periodCount)
    val height = visuals.cell * span - 5.dp.toPx()
    return SlotRect(left, top, width, height)
}

/**
 * 已选中那一段的点击层：**整块选区都能点**，加号只是画在正中的记号（2026-12-18 用户要求
 * 「二次点击的时候不应该只是点击加号的位置，而是整个被选中的地方都可以」）。
 *
 * 为什么不做成浮在框外的 [RoundIconButton]：那颗是独立控件，向右下探出去会压住隔壁列的课块，
 * 读起来像「这一格旁边的按钮」。为什么不给加号套实心圆：框本身已经是一块带描边的选区，
 * 圆底会让框里再套一个按钮。
 *
 * 热区尺寸就是 [slotRect] 算出来的那个矩形，和绘制出的框逐像素一致；
 * 按下只让加号淡下去（框是 Canvas 画的，不受这里影响），不铺涟漪、不缩放。
 *
 * 长按拖动中与松手后**共用这一个函数**（[interactive] 区分）：拖动中手指还按着，
 * 不挂点击 / 按下态（免得提前挂 [clickable] 抢事件），但盒、居中、图标尺寸与松手后
 * 一字不差。2026-12-22 用户反馈「长按的加号很大、和松手后完全不一样」，根因就是以前
 * 拖动中另写了一份没有 [contentAlignment] 居中的布局。
 *
 * @param interactive 松手后为 true：整块可点、按下时加号淡到 0.55；拖动中为 false：纯展示。
 * @param tint 加号颜色，由调用方按撞课与否传：撞课传错误红、否则传强调色，
 *   和 Canvas 画的外框保持同色（框红号蓝会让人以为加号还安全）。
 */
@Composable
private fun SlotAddTarget(
    rect: SlotRect,
    tint: Color,
    interactive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val density = LocalDensity.current
    val boxModifier = modifier.size(
        width = with(density) { rect.width.toDp() },
        height = with(density) { rect.height.toDp() },
    )
    Box(
        modifier = boxModifier
            .graphicsLayer { alpha = if (interactive && pressed) 0.55f else 1f }
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        SlotAddIcon(
            rect = rect,
            tint = tint,
            contentDescription = if (interactive) "用这一段新建课程" else null,
        )
    }
}

/**
 * 选区中心那颗「＋」：长按拖动时和松手之后**同一份 [Icon] 组件**，不是 Canvas 里再画一遍。
 *
 * 2026-12-22 用户反馈「长按的时候加号边缘发虚、松手后会变粗」，以及「长按的加号很大、
 * 和松手后完全不一样」。拖动中与松手后现在都走 [SlotAddIcon] → `Icon(AppIcons.Plus)`：
 * 同一个 `VectorPainter`、同一套 `painter 位图 → 盒子` 的平台缩放管线、同一个盒尺寸公式
 * （[slotIconBoxPx]，靠 [SlotAddTarget] 的居中盒对齐）。以前拖动中在 Canvas 里另外
 * `withTransform` 缩放一份 `VectorPainter`、盒公式另抄一遍，两边各走各的，才有了这些差异。
 *
 * 松手前 `pickedSelection` 为 null，按 [dragSelection] 的框画；松手后 [SlotAddTarget]
 * 整块热区叠在同一个框上，点它新建课程。拖动中重新长按 / 松手之间切换，图标位置与尺寸不会跳。
 */
@Composable
private fun SlotAddIcon(
    rect: SlotRect,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val boxDp = with(density) { slotIconBoxPx(rect.width).toDp() }
    Icon(
        AppIcons.Plus,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(boxDp),
    )
}

/** 图标盒边长（px）：与「长按拖动」和「松手后」共用，宽屏封顶 [SlotAddIconMax]、窄屏按列宽收。 */
private fun Density.slotIconBoxPx(rectWidth: Float): Float =
    minOf(rectWidth, SlotAddIconMax.toPx()) * SlotAddIconRatio

/** 图标盒相对选区宽的占比（原 `0.72` 提成常量，两处按钮 drifted 的源头）。 */
private const val SlotAddIconRatio = 0.72f

private class WeekGridModel(val columns: List<WeekGridColumn>) {

    /** 命中测试：返回点击处命中的那一块；没点中返回 null。坐标为 px。 */
    fun hitTest(x: Float, y: Float, gridWidth: Float, density: Density): WeekGridHit? = with(density) {
        val cell = cellHeight(fontScale).toPx()
        val timeW = timeColumnWidth(fontScale).toPx()
        if (x < timeW) return null
        val colW = (gridWidth - timeW) / 7f
        val day = ((x - timeW) / colW).toInt().coerceIn(0, 6)
        val column = columns[day]
        val padCol = 1.5.dp.toPx()
        val left = timeW + day * colW + padCol
        val right = left + colW - padCol * 2
        // 同一格里后画的压在上面，倒着找：先命中的就是眼睛看到的那一块。
        for (block in column.blocks.asReversed()) {
            val span = block.course.endPeriod - block.course.startPeriod + 1
            val top = cell * (block.course.startPeriod - 1)
            val bottom = top + cell * span
            if (x in left..right && y in top..bottom) return block
        }
        return null
    }
}

private fun buildWeekGridModel(
    coursesByDay: Map<Int, List<Course>>,
    otherWeekByDay: Map<Int, List<Course>>,
    toneMap: Map<String, CourseTone>,
    dimmedTone: CourseTone,
    fallbackTone: CourseTone,
): WeekGridModel {
    return WeekGridModel(
        (1..7).map { day ->
            val dimmedCourses = otherWeekByDay[day].orEmpty()
            val currentCourses = coursesByDay[day].orEmpty()
            // 灰块先排、彩块后排：同一格里本周的课永远压在本周不上的灰块之上。
            val all = dimmedCourses + currentCourses
            // 先同名合并：同一门课的单周 / 双周两条记录本来就该是一块。
            // 不然两块钱同一格互相盖住，点开还是两张一模一样的卡。
            val groups = mergeSameNameBlocks(all)
            val blocks = groups.map { members ->
                val dimmed = members.all { m -> dimmedCourses.any { it.id == m.id } }
                // 这一块按「这一周真上」的那一行取名字 / 地点；整块都不上就是灰块。
                val anchor = if (dimmed) {
                    members.first()
                } else {
                    members.firstOrNull { m -> dimmedCourses.none { it.id == m.id } } ?: members.first()
                }
                // 节次取并集：单周 1-2 节、双周 1-4 节也能画成正确的高度。
                val start = members.minOf { it.startPeriod }
                val end = members.maxOf { it.endPeriod }
                val drawn = if (start == anchor.startPeriod && end == anchor.endPeriod) {
                    anchor
                } else {
                    anchor.copy(startPeriod = start, endPeriod = end)
                }
                // 同格压着的课都算进这一叠：本周课和其他周的非本周课撞在同一格时，
                // 点开也要能看到那门这周不上的课（它有自己单独的「非本周」小标），
                // 只是不能把它当成「本周还在上的一门」——所以每门课各自带上非本周状态。
                val others = groups.filter { group ->
                    group !== members &&
                        // 同名不同时段是这门课的另一段，不是「同格压着的另一门课」：
                        // 带进这一叠，详情卡会按课名把它们并回去，又把别的周次摊进来
                        // （2026-12-19 用户报「点开的卡里出现了别的周」）。
                        group.first().name != drawn.name &&
                        group.any { drawn.overlaps(it) }
                }
                // 点中的这门排第一：详情卡按这个顺序显示，不能让它被周次排序顶下去。
                val stack = (listOf(anchor) + members.filter { it.id != anchor.id } + others.flatten())
                    .distinctBy { it.id }
                val dimmedIds = dimmedCourses.map { it.id }.toSet()
                WeekGridBlock(
                    course = drawn,
                    tone = if (dimmed) dimmedTone else toneMap[drawn.name] ?: fallbackTone,
                    dimmed = dimmed,
                    // 时间上有别的课压着：右下角标数字，点开能看到整叠。
                    stacked = others.isNotEmpty(),
                    // 同名课算一门，所以数字是「几门不同的课」。
                    stackCount = others.size + 1,
                    stack = stack,
                    stackOtherWeekIds = stack.filter { it.id in dimmedIds }.map { it.id }.toSet(),
                    // 课名与地点留原文：窄格省略按「每行几个汉字 × 可用行数」在测量阶段现算
                    // （见 compactCourseName / compactCourseLocation，2026-12-22 省略号方案）。
                    courseName = drawn.name,
                    location = anchor.location,
                )
            }
            // 灰块排前面（画在下面），彩块压上去。同一格里节数长的排后面（后画=在上）：
            // 短课被长课盖住，靠右下角数字角标 + 详情卡找到，不切窄、不错位。
            WeekGridColumn(
                blocks = blocks.sortedWith(
                    compareByDescending<WeekGridBlock> { it.dimmed }
                        .thenBy { it.course.endPeriod - it.course.startPeriod },
                ),
            )
        },
    )
}

/**
 * 同一天里同名、且**起止节次完全一样**的课并成一组。
 *
 * 教务导出来的课常常一课多行：单周一条、双周一条，节次完全一样，那是同一段课。
 * **不能按「节次相交」并**：手动建的两条同名课（5-6 节 第 7 周、6-8 节 第 8 周）只相交一节，
 * 是两段不同的课；按相交并会画出一个 5-8 节的假块，点开还会把另一段的周次摊进同一张卡
 * （2026-12-19 用户报的问题）。
 */
internal fun mergeSameNameBlocks(courses: List<Course>): List<MutableList<Course>> {
    val groups = mutableListOf<MutableList<Course>>()
    courses.forEach { course ->
        val target = groups.firstOrNull { group ->
            val head = group.first()
            head.name == course.name &&
                head.startPeriod == course.startPeriod &&
                head.endPeriod == course.endPeriod
        }
        if (target != null) target.add(course) else groups.add(mutableListOf(course))
    }
    return groups
}

/**
 * 点中的这一叠课 → 详情卡要显示的课程列表。
 *
 * 「同名 + 同一天 + **同一时段**」的行算同一门课的同一段（单周 / 双周两条）：把它们都带上，
 * 详情卡按「星期 + 节次 + 钟点」去重后仍是一行时间，周次取并集。
 * 只并这一段：这门课在别的星期、别的节次的段不拉进来——点周一 1-2 节，卡片就只讲周一 1-2 节。
 * **节次只是相交（5-6 与 6-8）不算同一段**：那是两段不同的课，并起来会把别的周次摊进这张卡
 * （2026-12-19 用户报的问题）。课名不同的各成一门，点中的那门排第一。
 */
internal fun expandSameSlotRows(
    stack: List<Course>,
    semesterCourses: List<Course>,
    totalWeeks: Int,
): List<Course> {
    val handled = mutableSetOf<String>()
    val result = mutableListOf<Course>()
    stack.forEach { anchor ->
        if (!handled.add(anchor.name)) return@forEach
        val sameSlot = semesterCourses.filter { course ->
            course.name == anchor.name &&
                course.semesterId == anchor.semesterId &&
                course.dayOfWeek == anchor.dayOfWeek &&
                course.startPeriod == anchor.startPeriod &&
                course.endPeriod == anchor.endPeriod
        }
        result += anchor
        result += sortCoursesForDetail(sameSlot.filter { it.id != anchor.id }, totalWeeks)
    }
    return result.distinctBy { it.id }
}

/** cache 阶段算好的单块绘制数据：矩形、圆角与预排版的文字。 */
private class WeekGridBlockDraw(
    // 语义层要跟着同一块走：矩形、朗读文案与点击都指向这一个模型块。
    val day: Int,
    val block: WeekGridBlock,
    // 不再为每块持有一个 Path：一块一个 native Path，一周三四十个、翻周时三页同时在世，
    // 上百个 Path 常驻是纯内存与 GC 负担。绘制时用同一个 Path reset 复用即可，
    // 圆角仍由 clipPath 裁，视觉与原来逐像素一致。这里只留圆角半径。
    val radius: CornerRadius,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    /** 顶部色带的高度（单节 6dp / 连堂 9dp）。 */
    val bandH: Float,
    /** 右下角的叠课角标：这一格一共几门课的数字，null 表示只有这一门、不画。 */
    val badge: TextLayoutResult?,
    val badgeR: Float,
    val tone: CourseTone,
    val name: TextLayoutResult?,
    val place: TextLayoutResult?,
    val textLeft: Float,
    val textW: Float,
    val nameTop: Float,
    val placeTop: Float,
)

/**
 * 周课表网格：一页只有 1 个绘制节点。
 *
 * 节次列、列底色、虚线、所有课程块（含文字）都在一次 drawWithCache 里画完——
 * 文字用 TextMeasurer 预排版，排版结果缓存在 cache 块里，只有数据或尺寸变化才重排。
 * 翻周时 Pager 平移的是一整页图层，不再有每页三百多个节点的组合与逐节点录制，
 * 这是和「每块一个 Surface」版拉开帧差距的根本。
 */
@Composable
private fun WeekGrid(
    maxWidth: Dp,
    measurer: TextMeasurer,
    coursesByDay: Map<Int, List<Course>>,
    // 本学期有、但这一周不上的课：画成灰色块占位。这里收原始 Map，
    // 开关关掉时由本函数内部忽略它——保持调用处的引用稳定。
    otherWeekByDay: Map<Int, List<Course>>,
    // 是否画灰块。模型与绘制结果按此缓存两套，翻转时零重算。
    showOtherWeeks: Boolean,
    toneMap: Map<String, CourseTone>,
    dimmedTone: CourseTone,
    fallbackTone: CourseTone,
    periodTimes: List<PeriodTime>,
    // 画几行节次格：由调用方统一给出，保证各周网格等高。
    periodCount: Int,
    // 点一格拿到的可能是一叠课：同一时间撞了两门，上面那块会盖住下面那块。
    // 第二个参数是「这叠里哪些行是这一周不上的」——由块本身给出，不再靠课程 id 反查。
    onCourseClick: (List<Course>, Set<Long>) -> Unit,
    /**
     * 长按空白格、拖出一段之后抬手：把「第几天、第几节到第几节」交给上层去开新建课程。
     *
     * 只传节次，不在这里落库：新建课程仍然是那张表单（课名、周次、教室、老师），
     * 画布只负责把「什么时候上课」这一半填好。
     */
    onCreateCourseAt: (day: Int, startPeriod: Int, endPeriod: Int) -> Unit,
    /** 本页是第几周：读屏根节点的短摘要用「第X周课表」。 */
    week: Int,
    /** 本周没有课时根节点读出的那句话（有开学日「本周」，未知时「这一周」）。 */
    emptySummary: String,
    /** 读屏用户的手动添课兜底入口；与「+」菜单一致，没有学期时传 null 不提供。 */
    onOpenAddCourse: (() -> Unit)? = null,
    /** 文字样式与颜色，见 [WeekLook]。 */
    look: WeekLook,
    modifier: Modifier = Modifier,
) {
    // 两套模型 + 绘制结果都缓存下来：开关只是从这两套里挑一套用，
    // 来回切零重算。缓存的 key 不含 showOtherWeeks——它变了不能让 remember 失效。
    // 代价是内存多留一份（三页 × 两套），换来的是开关翻转那一帧不跑合并/叠块/文字排版。
    val modelCache = remember(coursesByDay, otherWeekByDay, toneMap) {
        mutableMapOf<Boolean, WeekGridModel>()
    }
    val model = modelCache.getOrPut(showOtherWeeks) {
        buildWeekGridModel(
            coursesByDay,
            if (showOtherWeeks) otherWeekByDay else emptyMap(),
            toneMap,
            dimmedTone,
            fallbackTone,
        )
    }
    // 读屏是否开启：Production 跟随系统触摸探索状态，测试可经 LocalAccessibilityNavigation 注入。
    // 关闭时下面整个语义层都不组合，节点树与性能都和原来一模一样。
    val a11yNavigation = LocalAccessibilityNavigation.current
        ?: rememberAccessibilityNavigationEnabled()
    val blockCount = remember(model) { model.columns.sumOf { it.blocks.size } }
    val summary = remember(week, blockCount, emptySummary) {
        gridSummary(week, blockCount, emptySummary)
    }

    // ---- 画布排课：长按空白格拖出一段，松手后框留在原地，点框角上的「＋」才去新建课程 ----
    // 分成两个状态，是为了让拖动期间**一次重组都不发生**：
    // - [dragSelection] 只在拖动过程中变，并且只在绘制阶段读 → 每挪一格只重绘这一层；
    // - [pickedSelection] 在抬手那一刻写一次，组合阶段读它决定挂不挂那颗「＋」。
    // 合成一个状态的话，手指每移动一格都要重组整个网格（含 7 列块与两套缓存模型）。
    var dragSelection by remember(model) { mutableStateOf<GridSlotSelection?>(null) }
    var pickedSelection by remember(model) { mutableStateOf<GridSlotSelection?>(null) }
    val haptic = LocalHapticFeedback.current
    val slotDensity = LocalDensity.current
    val slotTint = LocalAppColors.current.accent
    val slotDanger = LocalAppColors.current.dangerInk

    /**
     * 坐标 → 「第几天、第几节」，和 [WeekGridModel.hitTest] 共用同一套几何
     * （节次列 44dp、其余 7 等分、行高 62dp），两处不能各算一套。
     */
    fun slotAt(x: Float, y: Float, gridWidth: Float): Pair<Int, Int>? = with(slotDensity) {
        val cell = cellHeight(fontScale).toPx()
        val timeW = timeColumnWidth(fontScale).toPx()
        val colW = (gridWidth - timeW) / 7f
        if (colW <= 0f) return null
        val dayColumn = ((x - timeW) / colW).toInt()
        if (dayColumn !in 0..6) return null
        val period = (y / cell).toInt() + 1
        if (period !in 1..periodCount) return null
        (dayColumn + 1) to period
    }

    /**
     * 选区是否与本周已有课撞车：外框上色与加号上色共用这一判定，避免两处口径漂移。
     * 本周不上的灰块不在 [coursesByDay] 里，那块地方本周是空的，不算撞车。
     */
    fun selectionConflicts(sel: GridSlotSelection): Boolean =
        coursesByDay[sel.day].orEmpty().any { course ->
            course.startPeriod <= sel.endPeriod && course.endPeriod >= sel.startPeriod
        }

    // 节次列的预排版：一周之内完全不变，periodTimes 变了才重排。
    val periodRows = remember(periodTimes, periodCount, look.periodNumber, look.periodTime) {
        (1..periodCount).map { period ->
            val slot = periodTimes.firstOrNull { it.period == period }
            PeriodRow(
                number = measurer.measure(AnnotatedString("$period"), look.periodNumber),
                start = slot?.let {
                    measurer.measure(AnnotatedString(it.start.toString().take(5)), look.periodTime)
                },
                end = slot?.let {
                    measurer.measure(AnnotatedString(it.end.toString().take(5)), look.periodTime)
                },
            )
        }
    }

    // 文字排版提前到组合阶段：Pager 预组合相邻页时（页还在屏幕外）就把每个课程块的
    // 名字/地点排好，滑进视口那一帧只 draw 缓存结果。原来放在 drawWithCache 里，
    // 首次绘制才排版，正好压在整个翻页动画最吃紧的一帧上。
    val density = LocalDensity.current
    // 绘制结果同样按 model 缓存两套。visuals 里有文字排版和 Path，
    // 是这次卡顿的主要开销，命中缓存后开关翻转只剩一次 Canvas 重画。
    // 注意 key 不能带上 model：model 本身随开关在两套间切换，
    // 带上它等于翻转一次就把缓存整份丢掉。这里用 model 的原始依赖做 key，
    // 缓存才能在两套之间稳定留存。
    val visualsCache = remember(
        coursesByDay, otherWeekByDay, toneMap, maxWidth, density, measurer, periodCount,
    ) {
        mutableMapOf<Boolean, WeekGridVisuals>()
    }
    val visuals = visualsCache.getOrPut(showOtherWeeks) {
        buildWeekGridVisuals(model, maxWidth, density, measurer, periodCount)
    }

    // 逐课语义目标：矩形直接取绘制结果（[WeekGridBlockDraw]），不重算坐标；顺序按「天 → 节次」，
    // 而不是绘制顺序（灰块先画、长课压后），读屏沿一列从上往下走。读屏关闭时不分配。
    val a11yTargets = remember(visuals, periodTimes, a11yNavigation) {
        if (!a11yNavigation) {
            emptyList()
        } else {
            visuals.blocks.map { draw ->
                val block = draw.block
                WeekGridA11yTarget(
                    left = draw.left,
                    top = draw.top,
                    width = draw.width,
                    height = draw.height,
                    // 绘制列号从 0 起，朗读与排序用 1-7 的星期号。
                    day = draw.day + 1,
                    startPeriod = block.course.startPeriod,
                    endPeriod = block.course.endPeriod,
                    label = describeGridBlock(
                        course = block.course,
                        day = draw.day + 1,
                        periodTimes = periodTimes,
                        dimmed = block.dimmed,
                        stackCount = block.stackCount,
                    ),
                    stack = block.stack,
                    stackOtherWeekIds = block.stackOtherWeekIds,
                )
            }.sortedWith(compareBy({ it.day }, { it.startPeriod }, { it.endPeriod }))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(cellHeight(density.fontScale) * periodCount)
            .padding(start = WEEK_PAD_START, end = WEEK_PAD_END)
            // 画布本身没有真实节点：根节点只报周次 / 块数短摘要；逐课语义由 [WeekGridA11yLayer]
            // 在读屏开启时叠加，并挂一条「手动添课」兜底动作（长按拖选读屏做不了）。
            .semantics {
                if (a11yNavigation) {
                    contentDescription = summary
                    onOpenAddCourse?.let { add ->
                        customActions = listOf(
                            CustomAccessibilityAction("手动添课") {
                                add()
                                true
                            },
                        )
                    }
                }
            }
            .drawWithCache {
                // 绘制主体抽到 drawWeekGridBody：文字排版与绘制拆开，绘制时不再测量。
                onDrawBehind {
                    drawWeekGridBody(visuals, periodRows, look)
                    // 拖动中的框优先于已选定的框：重新长按时旧框要让位，不能两个一起画。
                    // 这两个 state 都只在绘制阶段读，手指每挪一格只重绘这一层，不重组整页。
                    // 框里的「＋」不在这里画：它和松手后的那颗是同一份 [Icon]（见 [SlotAddIcon]），
                    // 由下面组合阶段的子节点统一渲染，避免 Canvas 里二次缩放矢量位图。
                    (dragSelection ?: pickedSelection)?.let { selection ->
                        drawSlotSelection(
                            selection = selection,
                            visuals = visuals,
                            periodCount = periodCount,
                            // 这一格本周已经有课 = 撞车（与加号共用 selectionConflicts）。
                            conflict = selectionConflicts(selection),
                            tint = slotTint,
                            danger = slotDanger,
                        )
                    }
                }
            }
            // 课程块不再是真实节点，点击改为按坐标命中：位置本来就是公式算的。
            .pointerInput(model) {
                detectTapGestures { offset ->
                    // 点空白或点课程都算「不要这一段了」：选框留着只会让人以为还没处理。
                    pickedSelection = null
                    // 命中谁就打开谁的详情卡（那门排第一）；错位后每块都有自己的可见区。
                    model.hitTest(offset.x, offset.y, size.width.toFloat(), this)
                        ?.let { block -> onCourseClick(block.stack, block.stackOtherWeekIds) }
                }
            }
            // 画布排课：长按空白格 = 从这里开始画一段新课。
            // 长按落在课程块上不接管（保持「点开详情」的原有语义）；
            // 手指在长按时间到之前就滑走的，事件走不到这里，滚动 / 翻周照旧。
            .pointerInput(model, periodCount) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset ->
                        // 落在课程块上就不接管：那里的长按不该把人带进新建课程。
                        val slot = if (model.hitTest(offset.x, offset.y, size.width.toFloat(), this) == null) {
                            slotAt(offset.x, offset.y, size.width.toFloat())
                        } else {
                            null
                        }
                        if (slot != null) {
                            // 重新长按 = 重选：先撤掉上一段留下的框和「＋」。
                            pickedSelection = null
                            dragSelection = GridSlotSelection(
                                day = slot.first,
                                anchor = slot.second,
                                startPeriod = slot.second,
                                endPeriod = slot.second,
                            )
                            // 长按选中是「有东西发生了」的那一下，给一次触感；
                            // 之后拖动只改选区，不再每挪一格都震。
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onDrag = { change, _ ->
                        val current = dragSelection
                        if (current != null) {
                            // 必须消费：不消费的话父级竖向滚动会把这段拖动抢去滚课表。
                            change.consume()
                            val slot = slotAt(change.position.x, change.position.y, size.width.toFloat())
                            if (slot != null) {
                                // 只跟着起点那一列上下伸缩。跨列拖动时不改星期：
                                // 课表里没有「矩形选区」这种东西，手一斜就把落点换到别的天，
                                // 松手后的表单会预填一个起手时根本没看过的日期。
                                dragSelection = current.copy(
                                    startPeriod = minOf(current.anchor, slot.second),
                                    endPeriod = maxOf(current.anchor, slot.second),
                                )
                            }
                        }
                    },
                    onDragEnd = {
                        // 抬手不跳页：把这一段交给 picked，框留在原地，角上挂一颗「＋」。
                        // 加课是「会写进课表」的动作，值得多一次明确的点击；
                        // 而且抬手即跳时，用户想改选区就必须返回重来。
                        pickedSelection = dragSelection
                        dragSelection = null
                    },
                    onDragCancel = { dragSelection = null },
                )
            },
    ) {
        // 读屏逐课节点：只在触摸探索开启时组合，透明、不改绘制；点中走与画布命中同一个回调。
        // 空白格没有子节点，仍落到 Canvas 的单击 / 长按手势。
        if (a11yNavigation) {
            WeekGridA11yLayer(
                targets = a11yTargets,
                onCourseClick = { target ->
                    pickedSelection = null
                    onCourseClick(target.stack, target.stackOtherWeekIds)
                },
            )
        }
        // 选区里的「＋」：长按拖动中和松手后是**同一颗 [Icon]**，见 [SlotAddIcon]。
        // 松手后（pickedSelection 有值）再给整块选区叠一层可点热区 [SlotAddTarget]：
        // 点「这一整块」就去新建课程 —— 不是只有加号那一点能点。
        // 热区就是画出来的那个框（同一个 [slotRect]，绘制与命中不会错位）。
        //
        // 这里的两个 state 是**在组合阶段读的**：拖动中每挪一格只改 dragSelection 的长度
        // （改变的是同一份图标组件上的 [slotRect] 位置和尺寸，不走 Canvas 重绘整页），
        // 松手那一刻 pickedSelection 接棒、dragSelection 清空，位置落在同一个 rect 上，
        // 亲眼看不出「重排 / 重绘」的跳变。
        val activeSelection = dragSelection ?: pickedSelection
        if (activeSelection != null) {
            val rect = remember(activeSelection, visuals, periodCount) {
                with(slotDensity) { slotRect(activeSelection, visuals, periodCount) }
            }
            // 加号跟外框用同一判定：撞课一起转红，不能框红号蓝。
            val tint = if (selectionConflicts(activeSelection)) slotDanger else slotTint
            // 拖动中与松手后**同一个 [SlotAddTarget] 包装**（同一个 Box 盒、同一个居中、
            // 同一颗 [SlotAddIcon]），拖动中只是不挂点击 / 按下态，这样两边的布局上下文
            // 一字不差，不会出现「松手前大一号、位置还飘」的差异。
            SlotAddTarget(
                rect = rect,
                tint = tint,
                interactive = pickedSelection != null,
                onClick = {
                    pickedSelection = null
                    onCreateCourseAt(activeSelection.day, activeSelection.startPeriod, activeSelection.endPeriod)
                },
                modifier = Modifier.offset {
                    IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
                },
            )
        }
    }
}

/**
 * 课表网格的绘制主体：分隔虚线、节次列、课程块。
 *
 * 从 [WeekGrid] 的 drawWithCache 里抽出来，让文字排版与绘制分开。
 * 坐标原点在内容区左上角（8dp / 10dp 的内边距之内），与原来的绘制约定一致。
 */
private fun DrawScope.drawWeekGridBody(
    visuals: WeekGridVisuals,
    periodRows: List<PeriodRow>,
    look: WeekLook,
) {
    val cell = visuals.cell
    val timeW = visuals.timeW
    val dashStroke = Stroke(width = 1.dp.toPx(), pathEffect = DividerDash)
    val blocks = visuals.blocks
    // 整页共用一个 Path：每块画之前 reset 再填圆角矩形。
    // clipPath 只按当前 Path 设置裁剪，不长期持有引用，所以可以安全复用。
    val blockPath = Path()

    drawPath(visuals.dashPath, look.divider, style = dashStroke)

    // 节次列：第几节 + 起止时间，逐格垂直居中。
    val gap = 1.dp.toPx()
    periodRows.forEachIndexed { index, row ->
        val numberH = row.number.size.height.toFloat()
        val startH = row.start?.size?.height?.toFloat() ?: 0f
        val endH = row.end?.size?.height?.toFloat() ?: 0f
        val contentH = numberH + startH + endH +
            gap * (if (row.start != null) 1 else 0) +
            (if (row.end != null) 1 else 0)
        var y = index * cell + (cell - contentH) / 2f
        drawText(
            row.number,
            color = look.numberColor,
            topLeft = Offset((timeW - row.number.size.width) / 2f, y),
        )
        y += numberH
        row.start?.let {
            y += gap
            drawText(
                it,
                color = look.timeColor,
                topLeft = Offset((timeW - it.size.width) / 2f, y),
            )
            y += startH
        }
        row.end?.let {
            y += gap
            drawText(
                it,
                color = look.timeColor,
                topLeft = Offset((timeW - it.size.width) / 2f, y),
            )
        }
    }

    // 课程块：圆角底 + 顶部色带 + 叠课数字角标 + 居中文字。
    // 文字也放在 clip 里：块太矮放不下时被圆角边界裁掉，和原 Surface 一致。
    blocks.forEach { block ->
        blockPath.reset()
        blockPath.addRoundRect(
            RoundRect(
                block.left,
                block.top,
                block.left + block.width,
                block.top + block.height,
                block.radius,
            ),
        )
        clipPath(blockPath) {
            drawRect(
                block.tone.body,
                topLeft = Offset(block.left, block.top),
                size = Size(block.width, block.height),
            )
            drawRect(
                block.tone.header,
                topLeft = Offset(block.left, block.top),
                size = Size(block.width, block.bandH),
            )
            block.badge?.let { badge ->
                // 圆心从右下角往里收：压在顶点上会被圆角裁掉一块，
                // 数字挤在缺口里更难认。
                val cx = block.left + block.width - block.badgeR * 1.5f
                val cy = block.top + block.height - block.badgeR * 1.5f
                drawCircle(
                    color = block.tone.ink,
                    radius = block.badgeR,
                    center = Offset(cx, cy),
                )
                drawText(
                    badge,
                    topLeft = Offset(
                        cx - badge.size.width / 2f,
                        cy - badge.size.height / 2f,
                    ),
                )
            }
            block.name?.let {
                drawText(
                    it,
                    topLeft = Offset(
                        block.textLeft + (block.textW - it.size.width) / 2f,
                        block.nameTop,
                    ),
                )
            }
            block.place?.let {
                drawText(
                    it,
                    topLeft = Offset(
                        block.textLeft + (block.textW - it.size.width) / 2f,
                        block.placeTop,
                    ),
                )
            }
        }
    }
}

/** 一页课表在组合阶段就排好的绘制数据；绘制时只消费，不再测量文字。 */
/**
 * 画「长按拖选」的那一段：几何与课程块完全一致（同列宽、同 1dp 内缩、同 5dp 圆角），
 * 所以松手前看到的那块矩形，就是新建课程之后课程块会长出来的地方。
 *
 * 这一段本周已经有课 → 换成错误红。撞课不能等到表单里才说：
 * 手指还压在格子上时就要看得出来「这里已经有人了」。
 *
 * 这里只画外框和淡底；框正中的「＋」不归 Canvas 管——它和松手后那颗是同一份
 * [Icon]（[SlotAddIcon]），由组合阶段的子节点渲染（2026-12-22 用户反馈长按期的加号
 * 边缘发虚、松手变粗，根因就是 Canvas 里二次缩放 `VectorPainter` 的缓存位图）。
 */
private fun DrawScope.drawSlotSelection(
    selection: GridSlotSelection,
    visuals: WeekGridVisuals,
    periodCount: Int,
    conflict: Boolean,
    tint: Color,
    danger: Color,
) {
    // 与点击热区同一个矩形：改这里等于同时改「能点的范围」，永远不会画一块、点另一块。
    val rect = slotRect(selection, visuals, periodCount)
    val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
    val ink = if (conflict) danger else tint
    val outline = Path().apply {
        addRoundRect(
            RoundRect(rect.left, rect.top, rect.left + rect.width, rect.top + rect.height, radius),
        )
    }
    // 填入极淡的一层（0.12）而不是实色：底下的课块与虚线还要看得见，
    // 这一段只是「即将长出来的位置」，不是已经把课加上去了。
    drawPath(outline, color = ink.copy(alpha = 0.12f))
    drawPath(outline, color = ink, style = Stroke(width = 1.5.dp.toPx()))
}

private class WeekGridVisuals(
    val cell: Float,
    val timeW: Float,
    /** 单列宽度与列内左右留白：画「长按拖选」的选区时要和课程块用同一套几何。 */
    val colW: Float,
    val padCol: Float,
    val dashPath: Path,
    val blocks: List<WeekGridBlockDraw>,
)

/**
 * 把整页的几何与文字排版一次算完。放在组合阶段（remember）里，
 * Pager 预组合屏幕外的相邻页时就把这些做掉，滑进视口时只剩 draw。
 */
private fun buildWeekGridVisuals(
    model: WeekGridModel,
    maxWidth: Dp,
    density: Density,
    measurer: TextMeasurer,
    periodCount: Int,
): WeekGridVisuals = with(density) {
    val widthPx = (maxWidth - WEEK_PAD_START - WEEK_PAD_END).toPx()
    val cell = cellHeight(fontScale).toPx()
    val timeW = timeColumnWidth(fontScale).toPx()
    val colW = (widthPx - timeW) / 7f
    val padCol = 1.5.dp.toPx()
    val tintW = colW - padCol * 2
    val blockRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

    // 7 × (行数-1) 段分隔虚线合成一条 Path：绘制阶段一次调用。
    val dashPath = Path()
    for (day in 0 until 7) {
        val left = timeW + day * colW + padCol
        for (i in 1 until periodCount) {
            val y = cell * i
            dashPath.moveTo(left, y)
            dashPath.lineTo(left + tintW, y)
        }
    }

    // 每个课程块的矩形、圆角路径与文字排版，只在这里算一次。
    val textPad = 2.dp.toPx()
    val nameLinePx = with(density) { CourseNameLineHeight.toPx() }
    val placeLinePx = with(density) { CoursePlaceLineHeight.toPx() }
    val lineGapPx = with(density) { CourseTextGap.toPx() }
    val textTopPadPx = 2.dp.toPx()
    // 实测字形宽（2026-12-22 优化 1）：不再用 0.58 / 0.5 / 0.3 估算系数，按 11sp 当前字重的
    // 真实字形宽度折行——半角括号、@、字母数字各按实际宽度占位。课名 SemiBold、地点
    // Regular 各缓一份，重复字不重量（测量阶段用 TextMeasurer，符合它的使用约束）。
    val nameMeasureStyle = TextStyle(
        fontSize = CourseCellFontSize,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    )
    val placeMeasureStyle = TextStyle(
        fontSize = CourseCellFontSize,
        letterSpacing = 0.sp,
    )
    val nameWidthCache = HashMap<Char, Float>()
    val placeWidthCache = HashMap<Char, Float>()
    fun measuredWidth(ch: Char, style: TextStyle, cache: HashMap<Char, Float>): Float =
        cache.getOrPut(ch) {
            measurer.measure(
                AnnotatedString(ch.toString()),
                style,
                softWrap = false,
                maxLines = 1,
                constraints = Constraints(),
            ).size.width.toFloat()
        }
    val nameCharWidth: (Char) -> Float = { ch -> measuredWidth(ch, nameMeasureStyle, nameWidthCache) }
    val placeCharWidth: (Char) -> Float = { ch -> measuredWidth(ch, placeMeasureStyle, placeWidthCache) }
    val blocks = model.columns.flatMapIndexed { day, column ->
        column.blocks.map { block ->
            val course = block.course
            val span = course.endPeriod - course.startPeriod + 1
            val single = course.endPeriod == course.startPeriod
            val left = timeW + day * colW + padCol + 1.dp.toPx()
            val top = cell * (course.startPeriod - 1) + 2.5.dp.toPx()
            val width = (tintW - 2.dp.toPx()).coerceAtLeast(2.dp.toPx())
            val height = cell * span - 5.dp.toPx()
            val bandH = (if (single) 6.dp else 9.dp).toPx()
            val textW = width - textPad * 2
            // 块内可用高度：扣掉顶部色带与文字上边距。行数按剩余高度现算，
            // 宁可少放一行也不把半行裁在块底。
            val usable = height - bandH - textTopPadPx
            // 每行预算直接用文字区像素宽（向下取整，与 constraints.maxWidth 一致，
            // 实测宽度相加后不会再被渲染器折一次）。
            val lineW = textW.toInt().toFloat().coerceAtLeast(1f)
            // 这一块总共能放几行（行高 + 行间隙）。
            val totalLines = ((usable + lineGapPx) / (nameLinePx + lineGapPx)).toInt().coerceAtLeast(1)
            // 行数分配（2026-12-22 用户拍板）：地点保底 2 行——单节 3 行里课名 1 行 + 地点 2 行；
            // 连堂课名最多 4 行（用户：4 行已经足够），省下的行给地点，课名短时地点自动多拿行。
            val nameLineLimit = minOf(if (single) 1 else 4, (totalLines - 2).coerceAtLeast(1))
            val nameText = if (block.courseName.isBlank()) {
                ""
            } else {
                compactCourseName(block.courseName, nameLineLimit, lineW, nameCharWidth)
            }
            val nameLines = if (nameText.isEmpty()) 0 else nameText.count { it == '\n' } + 1
            val placeLineLimit = if (nameText.isEmpty()) totalLines else (totalLines - nameLines).coerceAtLeast(1)
            val placeText = if (block.location.isBlank()) {
                ""
            } else {
                compactCourseLocation(block.location, placeLineLimit, lineW, placeCharWidth)
            }
            val placeLines = if (placeText.isEmpty()) 0 else placeText.count { it == '\n' } + 1
            // 分行与省略都在上面算好（带 \n），这里只排版；overflow 用 Clip——正常路径不会再触发
            // 渲染器省略，避免出现第二个省略号或行首省略号。
            val nameLayout = if (nameText.isEmpty()) {
                null
            } else {
                measurer.measure(
                    AnnotatedString(nameText),
                    TextStyle(
                        fontSize = CourseCellFontSize,
                        lineHeight = CourseNameLineHeight,
                        letterSpacing = 0.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = block.tone.ink,
                        textAlign = TextAlign.Center,
                    ),
                    overflow = TextOverflow.Clip,
                    maxLines = nameLines,
                    constraints = Constraints(maxWidth = textW.toInt()),
                )
            }
            val nameH = nameLayout?.size?.height?.toFloat() ?: 0f
            val placeLayout = if (placeText.isEmpty()) {
                null
            } else {
                measurer.measure(
                    AnnotatedString(placeText),
                    TextStyle(
                        fontSize = CourseCellFontSize,
                        lineHeight = CoursePlaceLineHeight,
                        letterSpacing = 0.sp,
                        // 直接用实色 ink：原 alpha=0.70 把 12 色全压到 2.47–3.30:1。
                        // 课名与地点的层级交给字重 / 字号，不再用透明度（2026-12-21 C2）。
                        color = block.tone.ink,
                        textAlign = TextAlign.Center,
                    ),
                    overflow = TextOverflow.Clip,
                    maxLines = placeLines,
                    constraints = Constraints(maxWidth = textW.toInt()),
                )
            }
            // 叠课角标：写这一格一共有几门课。纯色小点看不出「这里还有课」，
            // 数字一眼就懂；块矮时缩到和块同高，不至于顶出圆角。
            val badgeR = minOf(6.5.dp.toPx(), width * 0.16f, height * 0.16f)
            val badge = if (!block.stacked) {
                null
            } else {
                measurer.measure(
                    AnnotatedString(block.stackCount.toString()),
                    TextStyle(
                        fontSize = (badgeR * 1.15f).toSp(),
                        lineHeight = (badgeR * 2f).toSp(),
                        letterSpacing = 0.sp,
                        fontWeight = FontWeight.Bold,
                        color = block.tone.body,
                    ),
                )
            }
            WeekGridBlockDraw(
                day = day,
                block = block,
                radius = blockRadius,
                left = left,
                top = top,
                width = width,
                height = height,
                bandH = bandH,
                badge = badge,
                badgeR = badgeR,
                tone = block.tone,
                name = nameLayout,
                place = placeLayout,
                textLeft = left + textPad,
                textW = textW,
                nameTop = top + bandH + textTopPadPx,
                placeTop = top + bandH + textTopPadPx + nameH + lineGapPx,
            )
        }
    }

    WeekGridVisuals(
        cell = cell,
        timeW = timeW,
        colW = colW,
        padCol = padCol,
        dashPath = dashPath,
        blocks = blocks,
    )
}

/** 两门课在节次上是否重叠（自己和自己不算，调用处先排除 id 相同）。 */
private fun Course.overlaps(other: Course): Boolean =
    startPeriod <= other.endPeriod && endPeriod >= other.startPeriod

/**
 * 一个空态注解都不在这里写了：日历线稿 + 一句话收在
 * [com.hischedule.app.ui.components.EmptyScheduleHint]，「本周没有课」「今天没有课」
 * 「还没有课表」共用同一套长相。
 */
