package com.hischedule.app.ui.week

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.semesterWeekOneMonday
import com.hischedule.app.domain.compactCourseName
import com.hischedule.app.domain.shortLocation
import com.hischedule.app.glass.liquidPressTransform
import com.hischedule.app.ui.BrowsingState
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.AnimatedPopupMenu
import com.hischedule.app.ui.components.CourseDetailSheet
import com.hischedule.app.ui.components.GlassSheet
import com.hischedule.app.ui.components.LiquidActionButton
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.PopupMenuItem
import com.hischedule.app.ui.components.RoundButtonIconSize
import com.hischedule.app.ui.components.RoundButtonSize
import com.hischedule.app.ui.components.RoundIconButton
import com.hischedule.app.ui.components.RubberBandPagerBox
import com.hischedule.app.ui.components.RubberBandScrollBox
import com.hischedule.app.ui.components.WeekPickerGrid
import com.hischedule.app.ui.components.sortCoursesForDetail
import com.hischedule.app.ui.DOCK_BOTTOM_MARGIN
import com.hischedule.app.ui.DOCK_HEIGHT
import com.hischedule.app.ui.LocalTabVisible
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.DimmedCourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.LightAppColors
import com.hischedule.app.ui.theme.LocalAppColors
import com.hischedule.app.ui.theme.LocalDarkTheme
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.OnInteractionInk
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
import com.hischedule.app.ui.theme.Divider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import java.time.LocalDate

private val CELL_HEIGHT = 62.dp
private val TIME_COLUMN_WIDTH = 44.dp

// ── 课表内容的几何：页面与「保存为图片」共用，只此一份 ──────────────────────
// 页面的 padding、网格内部算列宽用的版心、导出图的白边，全部读这几个值。
// 以前同一个 8 / 10 在三处各写一遍，改一处另两处就悄悄错开，图上的列宽先从
// 「好像有点不一样」开始走样。
private val WEEK_PAD_START = 8.dp
private val WEEK_PAD_END = 10.dp

/** 表头上下留白：只作用于页面；导出图按内容高度直接排版。 */
private val WEEK_HEADER_PAD_TOP = 2.dp
private val WEEK_HEADER_PAD_BOTTOM = 6.dp

/** 星期字与日期圆之间的空隙、日期圆的直径。表头高度 = 星期字高 + 这两项。 */
private val WEEK_DATE_GAP = 2.dp
private val WEEK_DATE_DIAMETER = 26.dp

/**
 * 右下角「回到本周」胶囊：总宽比露出来的多一截，多出来的右端刻意留在屏幕外。
 *
 * [BACK_TO_WEEK_OVERHANG] 是往右推出的距离——胶囊右端越过屏幕边缘被裁掉，
 * 屏幕内只看到左半边的圆角和文字。这样整颗按钮贴着右边缘，右手拇指从边上滑进来
 * 第一个碰到的就是它，不用刻意往屏幕中间够。
 *
 * 可见宽度 = 宽度 - overhang = 96dp，装得下「回到本周」四个 14sp 字 + 左右各 12dp 留白。
 * 再大就占掉太多课表，且显得像枚主按钮——它只在离开本周时出现，是低频的回退操作。
 *
 * 翻进 / 翻出本周时从屏幕右缘滑进 / 滑出（见下方 slide）。胶囊本身保持组合，
 * 本周时只是滑到屏幕外且不接收触摸，这样返回本周再翻走时动画还能接着播。
 *
 * 显隐只用 offset 平移（布局阶段，不建绘制层），不用 graphicsLayer 的 alpha / scale /
 * translationX —— 那三个任一都会触发离屏合成层，backdrop 的阴影首帧按矩形边界合成、
 * 呈方角，之后再弹回圆角（用户实测的「闪一下」）。滑进滑出则透明度恒为 1，圆角始终正确。
 */
private val BACK_TO_WEEK_WIDTH = 120.dp
private val BACK_TO_WEEK_HEIGHT = 44.dp
private val BACK_TO_WEEK_OVERHANG = 24.dp

/** 隐藏时在探出量之外再右移多少：要 > 可见宽度 96dp，才把整颗胶囊推到屏幕外。 */
private val BACK_TO_WEEK_HIDDEN_SHIFT = 120.dp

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

/** 节次列「第几节」的字。导出的图片用同一份，免得两边字号各改各的。 */
@Composable
private fun periodNumberStyle(): TextStyle =
    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)

/** 节次列起止时间的字（9sp，一格里塞得下三行）。 */
@Composable
private fun periodTimeStyle(): TextStyle =
    MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)

/**
 * 课表页的全部外观：文字样式 + 文字与线条的颜色。
 *
 * 页面与「保存为图片」共用同一个对象，图片只调 [onLight] 换颜色，样式原样沿用。
 * 所以以后调字号、字重、行高，导出图会自动跟着变 —— 不需要再翻一遍画图代码，
 * 也不会出现「页面改了、图还是老样子」。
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
) {
    /**
     * 导出用：文字样式一并保留，颜色换成固定的浅色一套。
     *
     * 必须固定浅色：PNG 存进相册、发出去以后就没有「当前主题」了，深色那套浅色字
     * 画在白底上会直接读不出来。
     */
    fun onLight(): WeekLook = WeekLook(
        periodNumber = periodNumber,
        periodTime = periodTime,
        weekday = weekday,
        month = month,
        date = date,
        divider = LightAppColors.divider,
        numberColor = LightAppColors.textPrimary,
        timeColor = LightAppColors.textSecondary,
        monthColor = LightAppColors.textPrimary,
        weekdayColor = LightAppColors.textPrimary,
        dateColor = LightAppColors.textSecondary,
        todayCircleColor = LightAppColors.textPrimary,
        todayTextColor = LightAppColors.surface,
    )
}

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
    val dateStyle = MaterialTheme.typography.labelLarge.copy(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
    )
    val numberStyle = periodNumberStyle()
    val timeStyle = periodTimeStyle()
    val divider = Divider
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
 * 列与列之间只靠虚线分隔，和纸质课表一样。虚线颜色由绘制调用方传入：
 * 屏幕上取主题分割线，导出图固定取浅色（始终白底）。
 */
/** 分隔虚线的画笔复用一份：原来每帧每列都新建一个，切周重绘时白白分配几十个对象。 */
private val DividerDash = PathEffect.dashPathEffect(floatArrayOf(5f, 7f))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScreen(
    vm: ScheduleViewModel,
    onEditCourse: (Course) -> Unit = {},
    // 顶栏右侧「+」的三个入口：动作本身（导航 / 导入）留在 AppRoot，
    // 本页只负责把菜单摆出来、把点击转过去。
    onOpenSchoolImport: () -> Unit = {},
    onOpenAddCourse: () -> Unit = {},
    onImportJson: () -> Unit = {},
) {
    // 课表页画的是「正在浏览的那张课表」，不是「当前课表」：
    // 两者只在用户显式设为当前时才同步（见 ScheduleViewModel.browsing）。
    val semesters by vm.semesters.collectAsState()
    val browsing by vm.browsing.collectAsState(initial = BrowsingState(null, true))
    val semester = browsing.semester
    val courses by vm.browsingCourses.collectAsState()
    val dataReady by vm.dataReady.collectAsState()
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
    val tabVisible = LocalTabVisible.current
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
    // 冷启动的头几十毫秒：设置 / 学期还在从库里读，这期间 semester 是 null，算不出当前
    // 教学周，Pager 只能被建在第 1 页，等学期到了再 scrollToPage 滚到本周——用户看到的
    // 就是「打开先显示第一周，再跳成本周」。所以学期还没有定论之前连表头带网格都不画，
    // 只铺一层和 Scaffold 同色的白底（否则会先闪一行「还没有学期」）；定论之后再建 Pager，
    // 第一帧的落点直接就是本周。
    //
    // 判据用 semesters 而非 semester：「还没读到」和「确实没有学期」都是 null，
    // 只有 semesters 能分开它们——后者要照常画一周预览，前者得再等一帧。
    // 下面那些 collect 已经在上面订阅过了，这段等待不是白等：流的首条真实值正是在
    // 这几十毫秒里到位的。
    val semesterRows = semesters
    if (!dataReady || semesterRows == null || (semester == null && semesterRows.isNotEmpty())) {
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
    // 顶栏「更多」的按压状态由这里持有：按钮自己用它做形变，下面的灰幕用同一个实例
    // 把挖的洞跟着按钮一起偏移，洞边才不会在拖动时露出来。
    val moreHighlight = remember(scope) { InteractiveHighlight(scope) }
    // 右上角第二颗「导入」圆钮：和「更多」共用一套按压形变，灰幕也要按它俩的位置各挖一个洞。
    val importHighlight = remember(scope) { InteractiveHighlight(scope) }
    // 当前周不要在顶层直接读 currentPage：它每跨过半页就变一次，顶层读会让整个
    // WeekScreen（含 pager 与所有已组合的页）重新组合一遍，手指刚滑到一半就掉帧。
    // 改成派生值，谁需要谁在很小的范围里读。
    val selectedWeekState = remember(pagerState) { derivedStateOf { pagerState.currentPage + 1 } }

    // 点中的那一叠课：通常只有一节，课时撞在一起时会有两门（点到的 + 被它压住的）。
    var selectedCourses by remember { mutableStateOf<List<Course>>(emptyList()) }
    // 点到的这叠课里哪些行是这一周不上的：同一格可能压着本周课和其他周的非本周课，
    // 详情卡据此逐张卡判断「非本周」小标与灰调，而不是整叠一个状态。
    var selectedOtherWeekIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    // 点中的这一页里「这一周真上」的行 id：详情卡的教室 / 老师只认这些行，
    // 同一门课按周次换教室、换老师时，不会把别的周次的地点也列进本周的卡片。
    var selectedWeekIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var importMenuExpanded by remember { mutableStateOf(false) }
    // 「更多」会随课表一起消失（空课表时整颗收起），切到另一张也要收起：
    // 菜单状态若不复位，等再有了课表、这一支重新进入组合，它会自己弹出来。
    LaunchedEffect(semester?.id) {
        menuExpanded = false
        importMenuExpanded = false
    }
    // 周次面板由 AppRoot 的玻璃宿主来画（必须落在页面录制层外面，见 GlassSheet.kt）。
    val glassSheet = LocalGlassSheetHost.current

    // 从下拉/浮标跳周统一走这里：带动画滚到目标页，currentPage 变化自然带动表头与网格。
    val goToWeek: (Int) -> Unit = { week ->
        val target = week.coerceIn(1, totalWeeks) - 1
        if (target != pagerState.currentPage) scope.launch { pagerState.animateScrollToPage(target) }
    }

    // 左上角「第 X 周 ▾」点开周次面板：面板由 AppRoot 的玻璃宿主画在录制层外面，
    // 开关状态仍留在本页，不把 AppRoot 整个函数体牵进来重组。
    // 面板读的是「打开那一刻」的当前页：滚动停下才可能变，不会读到抖动的中间值。
    // 原「长按回本周」的入口已随 dock 左端按钮一起删除。
    val openWeekPicker: () -> Unit = {
        glassSheet?.show { close ->
            WeekPickerSheet(
                totalWeeks = totalWeeks,
                // 打开那一刻的当前周：derivedStateOf 不会因为滚动中间值反复触发。
                selectedWeek = selectedWeekState.value,
                currentWeek = todayWeek,
                onPick = {
                    goToWeek(it)
                    close()
                },
                onDismiss = close,
            )
        }
    }

    // ── 课表 JSON 导出 / 导入 ──────────────────────────────────────────────
    // 导出走系统「另存为」面板（CreateDocument），用户自己挑存到哪——
    // 既能存本机也能存到网盘，比 FileProvider + ACTION_SEND 少一套 paths.xml 配置。
    // JSON 文本先存在状态里，回调触发时再写盘：launcher 回调拿不到别的捕获变量以外的
    // 上下文，靠状态传递最直接。导入用 OpenDocument 挑文件，mime 放宽到 text/plain：
    // 有些文件管理器会把 .json 标成普通文本，只认 application/json 会灰掉选不了。
    val context = LocalContext.current
    var pendingExportJson by remember { mutableStateOf<Pair<String, String>?>(null) }
    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val (_, json) = pendingExportJson ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("无法写入所选位置")
            }.onFailure {
                vm.postMessage("导出失败：${it.message ?: "无法写入所选位置"}")
            }
        }
    }
    val exportScheduleJson: () -> Unit = {
        scope.launch {
            // 一张课表都没有时「更多」整颗不出现，这个入口点不到；这里静默返回，
            // 不弹「还没有课表」——提示要留给用户真的做了动作却没成的场合。
            val result = vm.exportBrowsingJson() ?: return@launch
            pendingExportJson = result
            // 文件名沿用学期名，但把文件系统不允许的字符换成下划线。
            val safeName = result.first.replace(Regex("""[\\/:*?"<>|]"""), "_")
            exportJsonLauncher.launch("Hi课表_${safeName}.json")
        }
    }

    LaunchedEffect(semester?.id, todayWeek, browsing.isCurrent) {
        // 回看 / 预看别的课表时从第 1 周开始：「第几周」和「上次浏览到第几周」
        // 都是当前课表的说法，套到另一张上只会落到一张旧课表的末几周。
        if (!browsing.isCurrent) {
            if (pagerState.currentPage != 0) pagerState.scrollToPage(0)
            return@LaunchedEffect
        }
        // 一次性读回上次浏览的周次，不要把它变成订阅状态：它一变整页就重组。
        val saved = vm.settings.first().lastViewedWeek
        val target = (todayWeek ?: saved).coerceIn(1, totalWeeks) - 1
        if (target != pagerState.currentPage) pagerState.scrollToPage(target)
    }
    // 只在翻页停稳后记一次，连续切换只写最后一次：滑动过程中不写盘，避免拖慢动画。
    // 只记当前课表的周次：回看旧课表时写进去，下次打开当前课表会莫名落到那一周。
    LaunchedEffect(pagerState, browsing.isCurrent) {
        snapshotFlow { pagerState.settledPage }
            .drop(1)
            .collectLatest { page ->
                if (!browsing.isCurrent) return@collectLatest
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
    val toneMap = remember(courses, currentCourseTones) {
        courseToneMap(courses.sortedBy { it.id }.map { it.name }, currentCourseTones)
    }
    // 所有 Pager 页共用一个 TextMeasurer：同一门课的名字/教室在不同周其实是同一段文字，
    // 共享后排版结果能跨页命中缓存。每页各建一个的话，滑进新页那一帧要重新排全部文字，
    // 那正是翻周掉帧的主要来源。这里只换缓存归属，不改文字样式与动画。
    val gridMeasurer = rememberTextMeasurer()

    // 课表外观（文字样式 + 颜色）只在这里取一次。页面与「保存为图片」共用这同一个
    // 对象，图片只调 onLight() 换颜色 —— 样式不可能各改各的。
    val weekLook = rememberWeekLook()

    // ── 保存为图片 ───────────────────────────────────────────────────────────
    // 点「保存为图片」时现画一张位图，再弹预览面板：面板由 AppRoot 的玻璃宿主画在
    // 录制层外面（见 GlassSheet.kt），关掉面板位图即丢弃，不常驻内存。
    val fontResolver = LocalFontFamilyResolver.current
    // 只有图片抬头（周次 / 课表名）是导出专有的；表头与网格的样式、颜色全部走 weekLook。
    val imageStyles = WeekImageStyles(
        title = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        caption = MaterialTheme.typography.labelMedium,
        titleColor = LightAppColors.textPrimary,
        captionColor = LightAppColors.textSecondary,
    )
    // 课程色同样固定浅色一套：深色课程块画在白底导出图上会糊成一团。
    val exportToneMap = remember(courses) {
        courseToneMap(courses.sortedBy { it.id }.map { it.name }, LightAppColors.courseTones)
    }
    // 现画一张再弹面板：画的就是手指停住的这一页，不是今天所在的周。
    // 没有课表时顶栏那颗「更多」整颗不出现（见 topBar），这个入口根本点不到；
    // 这里 `shown != null` 只是防御性判断，不再为它弹「还没有课表」——
    // 弹了反而像凭空冒出来的一句。
    val openWeekImage: () -> Unit = {
        val shown = semester
        if (shown != null) {
            // 开学日不用再拦：新建课表自带默认开学日，导课也会带校历；
            // 万一某张真的没有（教务没取到校历），表头退回「本周」的日期照样能画，
            // 不值得为这种边角情况单独弹一句提示。
            val week = selectedWeekState.value
            val data = weekCoursesMap[week]
            val bitmap = renderWeekImage(
                spec = WeekImageSpec(
                    week = week,
                    monday = weekOneMonday.plusWeeks((week - 1).toLong()),
                    today = today,
                    semesterName = shown.name,
                    coursesByDay = data?.byDay.orEmpty(),
                    toneMap = exportToneMap,
                    periodTimes = periodTimes,
                    periodCount = periodCount,
                ),
                styles = imageStyles,
                look = weekLook,
                fontResolver = fontResolver,
            )
            val fileName = weekImageFileName(shown.name, week)
            glassSheet?.show { close ->
                WeekImageSheet(
                    bitmap = bitmap,
                    week = week,
                    fileName = fileName,
                    onClose = close,
                    onSave = { name ->
                        withContext(Dispatchers.IO) {
                            runCatching { saveWeekImage(context, bitmap, name) }
                                .getOrDefault(false)
                        }
                    },
                    onSaveFailed = { vm.postMessage("保存失败，请重试") },
                )
            }
        }
    }

    // 底部留白 = 手势条 + dock 下方的缝 + dock 本身，正好是 dock 压在内容上的那一截。
    // 这个数不是拍出来的：滚动内容再往上，最后一节就停在 dock 的上沿 ——
    // 既不会被 dock 挡住，也不会被多留的空白顶得高高悬在 dock 上面。
    //
    // 再叠一段 [WEEK_BOTTOM_SLACK]：上面这三项只是「刚好不被挡住」，想让它离开
    // dock 上沿、留出一道呼吸缝，就得有额外的可滚动距离。
    val bottomSpacer = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        DOCK_BOTTOM_MARGIN + DOCK_HEIGHT + WEEK_BOTTOM_SLACK
    // 顶栏 = 状态栏 + 64dp 标题行。滚动区从屏幕顶端开始，表头可以一直滑进状态栏；
    // 静止时用同高的 Spacer 把表头顶回标题行下方。
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarRowHeight = 64.dp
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
    // 这层录制每帧都要把课表区域多画一遍，只在真的需要模糊时才挂上：
    // 滚起来立刻挂，滚回顶部延迟 220ms 再摘 —— 等模糊条 120ms 的淡出走完，
    // 不会在回顶的那一刻「啪」一下消失。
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
            // app 自绘顶栏：左上角「第 X 周 ▾」切周，右侧两颗圆钮 ——
            // 「更多」在左、「+」导入在右。透明底，不再用 Material TopAppBar。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(64.dp)
                    // 右边留 16dp，和二级页顶栏（PageTopBar 的返回圆钮 / 右侧胶囊）
                    // 同一个边距 —— 之前 8dp 时两个圆几乎贴住屏幕右边缘，像被挤出去。
                    .padding(start = 8.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    // 标题单独拎成一个 composable：只有它读当前周次，
                    // 切周时不会牵连课表整页重组。文字右侧的倒三角就是「可展开」的标记。
                    WeekTitle(
                        week = { selectedWeekState.value },
                        scrollState = gridScrollState,
                        // 周数下面那行灰字：正在看的这张课表叫什么。
                        semesterName = semester?.name,
                        // 开学日未知时没有「今天第几周」可言，改成一行「开学日未设置」，
                        // 不再显示按假日期算出来的周次（也就没有周次面板可点）。
                        showWeek = semester != null && hasStartDate,
                        showMissingStartDate = semester != null && !hasStartDate,
                        // 一张课表都没有时左上角也要有字，否则整页像没加载完。
                        showNoSemester = semester == null,
                        // 只要建了学期、且知道开学日就有周次可切（空课表也是整学期的空表）。
                        onClick = if (semester != null && hasStartDate) openWeekPicker else null,
                    )
                }
                // 一张课表都没有时，「保存为图片 / 导出为 JSON」没有对象可拿：
                // 整颗「更多」连菜单一起收起来。页面中间已经写着「还没有课表」，
                // 右上角再摆一个只能点了被拒的入口，等于自说自话。
                // 「+」不受影响，空课表正是它最需要出现的时候。
                if (semester != null) {
                    Box {
                        // 更多操作按钮：与导入、返回同一套液态玻璃圆钮。
                        RoundIconButton(
                            onClick = { menuExpanded = true },
                            highlight = moreHighlight,
                        ) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "更多操作",
                                tint = InteractionInk,
                                modifier = Modifier.size(RoundButtonIconSize),
                            )
                        }
                        // 自绘下拉菜单：保存为图片 / 导出 JSON 已从原分享按钮并进来。
                        if (menuExpanded) {
                            // 每个条目都先收起菜单再执行动作：动画结束才切界面，
                            // 否则切换后各 tab 页仍留在组合树里，这个 Popup 窗口会残留在新界面上。
                            // 菜单只负责「把课表拿出去」：保存为图片 / 导出为 JSON（从高频到低频）。
                            AnimatedPopupMenu(
                                items = listOf(
                                    PopupMenuItem("保存为图片") { openWeekImage() },
                                    PopupMenuItem("导出为 JSON") { exportScheduleJson() },
                                ),
                                onDismiss = { menuExpanded = false },
                                // 40dp 圆钮 + 14dp 间隙：默认 44dp 时菜单顶边离圆底只有 4dp，
                                // 看着像从圆里长出来的，手指也容易误点到第一行。
                                offsetY = 54.dp,
                            )
                        }
                    }
                    // 两颗圆钮之间留 12dp：8dp 时投影会连在一起，看着像一个长条按钮。
                    // 跟着「更多」一起收：只剩一颗圆钮时这 12dp 会变成右边多出的一条缝。
                    Spacer(Modifier.width(12.dp))
                }
                Box {
                    // 导入入口：原来挂在 dock 右侧，按新布局规则移到「更多」右边。
                    RoundIconButton(
                        onClick = { importMenuExpanded = true },
                        highlight = importHighlight,
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = "导入课表",
                            tint = InteractionInk,
                            modifier = Modifier.size(RoundButtonIconSize),
                        )
                    }
                    if (importMenuExpanded) {
                        AnimatedPopupMenu(
                            // 顺序即作用：教务导课能一次带进整学期，是填满课表的主路径，排第一；
                            // 手动添课用于补单节课；JSON 导入是换机/别人给备份时的备选。
                            items = buildList {
                                // 顺序即作用：教务导课能一次带进整学期，是填满课表的主路径，排第一；
                                // 手动添课用于补单节课；JSON 导入是换机/别人给备份时的备选。
                                add(PopupMenuItem("教务导课") { onOpenSchoolImport() })
                                // 一张课表都没有时「手动添课」无处落课：这一项直接不出现，
                                // 比点进去再弹一句「还没有课表」干净。
                                if (semester != null) {
                                    add(PopupMenuItem("手动添课") { onOpenAddCourse() })
                                }
                                add(PopupMenuItem("JSON 导入") { onImportJson() })
                            },
                            onDismiss = { importMenuExpanded = false },
                            width = 160.dp,
                            // 和「更多」的菜单同一个垂直间距，两处弹下来的位置感觉一致。
                            offsetY = 54.dp,
                        )
                    }
                }
            }
        },
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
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
                    // 顶部模糊条的采样层。挂在课表视口这一层，录到的就是屏幕上看得到的
                    // 那块内容；模糊条是它的兄弟节点，不在录制范围内。
                    .then(
                        if (topBlurAttached) Modifier.layerBackdrop(topBlurBackdrop)
                        else Modifier,
                    ),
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
                            RubberBandScrollBox(
                                modifier = Modifier.fillMaxSize(),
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
                                        NoCourseThisWeekHint(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .padding(top = CELL_HEIGHT * 2),
                                            // 开学日未知时没有「本周」可言，换成「这一周」。
                                            text = if (hasStartDate) "本周没有课" else "这一周没有课",
                                        )
                                    }

                                    // 还没有学期：周次无从算起，整张表是空的。
                                    // 顶栏已经写了「课表 / 还没有创建」，这里说的是另一件事——
                                    // 这张空表本身没有内容，位置跟着课表一起滚走。
                                    // 样式直接复用「本周没有课」那套日历线稿，两句话是同一类注解。
                                    if (semester == null) {
                                        NoCourseThisWeekHint(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .padding(top = CELL_HEIGHT * 2),
                                            text = "还没有课表",
                                        )
                                    }
                                }

                                // 拉到底时最后一节停在 dock 上沿再往上 [WEEK_BOTTOM_SLACK] 处。
                                // 这段留白只决定「还能再往上滑多少」，不参与任何定位：
                                // 没滚到底时它在视口外面，所以不会在课上完的周里多出一片空白。
                                Spacer(Modifier.height(bottomSpacer))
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
            // 圆钮圆心：顶栏行内垂直居中，距屏幕顶端 = 状态栏 + 32dp。
            buttonCenterY = statusBarHeight + topBarRowHeight / 2,
            // 圆钮各挖一个洞，圆心与按压状态一一对应，位置差一点都不行。
            // 从右往左：+（导入）距右 36dp，「更多」再往左一颗按钮 + 12dp。
            // 空课表时「更多」整颗收起，「+」仍在原位（这一排靠右对齐），
            // 所以只去掉它那一颗的洞，否则灰幕上会多出一块没有按钮的透明缺口。
            holes = buildList {
                add(ScrimHole(TopScrimHoleInset, importHighlight))
                if (semester != null) {
                    add(ScrimHole(TopScrimHoleInset + TopScrimButtonStep, moreHighlight))
                }
            },
        )
        // 灰幕铺到状态栏之后，深色图标会糊在深色底上：反白期间转成白色图标。
        StatusBarIconTone(
            scrollState = gridScrollState,
            pageVisible = tabVisible,
        )
        // 右下角「回到本周」：只在离开本周时出现。读周次放在按钮自己的作用域里，
        // 翻周时只重组这一颗，不会把带 Pager 的整页拉进来。
        BackToWeekPill(
            week = { selectedWeekState.value },
            todayWeek = todayWeek,
            onClick = { if (todayWeek != null) goToWeek(todayWeek) },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
        }
    }

    CourseDetailSheet(
        courses = selectedCourses,
        semester = semester,
        periodTimes = periodTimes,
        // 卡片取和课表格子同一份配色，保证点哪门课卡片就是那个颜色。
        toneMap = toneMap,
        // 这叠课里哪些行这周不上：逐张卡判断「非本周」小标，同格混排也不会判错。
        otherWeekIds = selectedOtherWeekIds,
        // 教室 / 老师只讲「这一周真上」的那几行：一周一换地点、换老师的课，
        // 别的周次的教室不该出现在本周的卡片上（关了「显示非本周课程」更是如此）。
        currentWeekIds = selectedWeekIds,
        // 先关掉卡片再跳课程详情页：卡片是独立窗口，不关会盖在详情页上。
        // 删除在详情页里做：整门课删、单个时段删都在那里，卡片只看不删。
        onEdit = { course ->
            selectedCourses = emptyList()
            selectedOtherWeekIds = emptySet()
            selectedWeekIds = emptySet()
            onEditCourse(course)
        },
    ) {
        selectedCourses = emptyList()
        selectedOtherWeekIds = emptySet()
        selectedWeekIds = emptySet()
    }
}

/**
 * 右下角「回到本周」胶囊：总宽比露出来的多一截，多出来的右端刻意留在屏幕外。
 *
 * [BACK_TO_WEEK_OVERHANG] 是往右推出的距离——胶囊右端越过屏幕边缘被裁掉，
 * 屏幕内只看到左半边的圆角和文字。这样整颗按钮贴着右边缘，右手拇指从边上滑进来
 * 第一个碰到的就是它，不用刻意往屏幕中间够。
 *
 * 可见宽度 = 宽度 - overhang = 96dp，装得下「回到本周」四个 14sp 字 + 左右各 12dp 留白。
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
            durationMillis = if (visible) 200 else 160,
            easing = FastOutSlowInEasing,
        ),
        label = "backToWeekPill",
    )
    // slide=1（本周）时整颗推到屏幕外；slide=0（离开本周）时停在探出 24dp 的就位位置。
    // offset 是布局阶段的平移，全程不建绘制层，玻璃阴影的圆角不会因为合成而闪一下。
    val shift = BACK_TO_WEEK_OVERHANG + BACK_TO_WEEK_HIDDEN_SHIFT * slide
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LiquidActionButton(
        text = "回到本周",
        onClick = onClick,
        // 滑出屏幕后点不到，但保留 enabled 关掉键盘 / 无障碍的无效命中。
        enabled = visible,
        modifier = modifier
            // 底部让开手势条 + dock，再留 72dp —— 24dp 时用户仍嫌太靠下。
            .padding(bottom = navBar + DOCK_BOTTOM_MARGIN + DOCK_HEIGHT + 72.dp)
            .width(BACK_TO_WEEK_WIDTH)
            .height(BACK_TO_WEEK_HEIGHT)
            // 右端探出屏幕被裁掉，露出左半边圆角和文字；slide 从右缘滑进 / 滑出。
            .offset(x = shift),
        // 文字左对齐：胶囊中心在屏幕外，居中会把字一起带出去。
        contentAlignment = Alignment.CenterStart,
        // 字号收回到 labelLarge(14sp)：离手近的回退胶囊，16sp 显得太抢眼。
        textStyle = MaterialTheme.typography.labelLarge,
        textPadding = PaddingValues(horizontal = 12.dp),
    )
}

/**
 * 顶栏标题：粗体的「第 X 周」+ 右侧实心倒三角，点整块就开周次面板；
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
 * 标题改显「课表 / 还没有创建」，结构与「第 X 周 / 课表名」完全同构。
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
    // 没有学期时没有周次可言，标题改显「还没有课表」，不响应点击也不显示倒三角。
    showWeek: Boolean = true,
    // 有学期但开学日未知（导课没拿到校历）：不显示「第 X 周」，改显一行小字说明。
    showMissingStartDate: Boolean = false,
    // 一张课表都没有：顶栏不能整块空着（用户反馈「左上角没有字感觉很空」）。
    // 显示「课表 / 还没有创建」，主副两行与有课表时的结构一致。
    showNoSemester: Boolean = false,
    // 为 null 表示还没有学期：不可点、无标记；非 null 时点文字/三角都开周次面板。
    onClick: (() -> Unit)? = null,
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
    // 两个颜色提到分支外面：三种标题形态（第 X 周 / 开学日未设置 / 还没有创建）
    // 共用同一对结果，任何一行字滑进灰幕都要一起翻色。之前只写在「第 X 周」分支里，
    // 空课表的「课表 / 还没有创建」和「开学日未设置」滚起来还是黑字（用户指出）。
    val dark = LocalDarkTheme.current
    val titleColor by animateColorAsState(
        targetValue = if (overTimetable && !dark) OnInteractionInk else InteractionInk,
        animationSpec = tween(durationMillis = 120),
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
        animationSpec = tween(durationMillis = 120),
        label = "weekSubtitleColor",
    )
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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
                    // 倒三角是「下拉选择器」的标记（不是全 App 通用的折角箭头）：
                    // 跟文字同色，反白时一起变白，点它和点文字是同一个动作。
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "选择周次",
                        tint = titleColor,
                        modifier = Modifier
                            .padding(start = 2.dp)
                            .size(20.dp),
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
            // 主标题用「课表」：这一行原本是「第 X 周」的位置，读作「课表：还没有创建」，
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
                text = "还没有创建",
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
 * 灰幕在圆钮位置挖洞的半径。
 *
 * 必须和按钮半径（20dp）一模一样，收边只留半个 dp：洞比按钮大一点，按钮四周就浮出
 * 一圈比远处更亮的「发光环」；洞的过渡带宽一点，边缘也会透出一条亮边。宁可让洞边界
 * 恰好压在按钮的圆边上，被按钮自己的边缘盖住。
 */
private val TopScrimHoleRadius = 20.dp

/** 圆钮圆心到屏幕右边缘的距离：右边距 16dp + 半径 20dp。 */
private val TopScrimHoleInset = 36.dp

/** 两颗顶栏圆钮的中心间距：一颗 40dp + 中间 12dp。 */
private val TopScrimButtonStep = RoundButtonSize + 12.dp

/**
 * 灰幕上的一个洞：圆心位置 + 驱动它偏转的按压状态。
 *
 * 洞不能只是「固定 20dp 的圆」——圆钮按下时会按 4dp/直径放大，拖动时会跟手偏移最多几个 dp，
 * 洞要是钉死，玻璃一移开那道边就露出来，看着像一圈比周围亮的月牙。
 */
private data class ScrimHole(
    /** 圆心到屏幕右边缘的距离（按钮静止时）。 */
    val centerInset: Dp,
    /** 和圆钮共用同一个实例，读它的按压进度与拖动偏移。 */
    val highlight: InteractiveHighlight,
)

/**
 * 反白时压在课表上的顶部灰幕：从屏幕顶端（含状态栏）开始，向下逐渐变透明。
 * 只负责把背景压暗，保证白色周标题有对比度，不画文字、不做模糊（模糊在 [TopBlurStrip]）；
 * 顶栏标题和那颗玻璃圆钮仍画在它上面。
 *
 * 圆钮的位置直接挖空（柔边圆洞）：玻璃是透明底子，灰幕会原样透上来把按钮染灰。
 * 挖洞比给玻璃垫白底干净 —— 按钮底下就是「模糊过但没压暗」的内容，玻璃仍是那块玻璃，
 * 只是周围变暗了，材质配方一个字都不用动。
 */
@Composable
private fun TopScrim(
    scrollState: ScrollState,
    height: Dp,
    buttonCenterY: Dp,
    holes: List<ScrimHole>,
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
        animationSpec = tween(durationMillis = 240),
        label = "topScrimAlpha",
    )
    if (alpha <= 0.001f) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                this.alpha = alpha
                // 挖洞用的是 DstIn，必须单独离屏合成，否则会削到同一窗口里别的图层。
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .background(Brush.verticalGradient(*TopScrimStops))
            .drawWithContent {
                drawContent()
                // 一个柔边圆洞，正好落在那颗玻璃圆钮底下：洞内灰幕彻底没有，
                // 洞外 14dp 内缓缓回到满浓度，看不出圆的轮廓。
                //
                // 洞必须和玻璃「同形」：位置、两轴缩放都取自 `liquidPressTransform`——
                // 和按钮那条 layerBlock 是同一个函数、同一组状态。只跟位移不跟缩放的话，
                // 玻璃被横向拉长时洞还是正圆，边上就露出来。
                // 这里在绘制阶段读，只触发重绘，不会重组整页。
                val cy = buttonCenterY.toPx()
                val holeRadius = TopScrimHoleRadius.toPx()
                val diameter = holeRadius * 2f
                holes.forEach { hole ->
                    val t = liquidPressTransform(
                        pressProgress = hole.highlight.pressProgress,
                        dragOffset = hole.highlight.offset,
                        width = diameter,
                        height = diameter,
                    )
                    // 先在本层坐标里算好圆心和大矩形，再进 withTransform：
                    // 那个 lambda 的接收者是 DrawTransform，不是 Density，里面取不到 dp.toPx()。
                    val holeX = size.width - hole.centerInset.toPx() + t.translationX
                    val holeY = cy + t.translationY
                    val bigW = size.width
                    val bigH = size.height
                    withTransform({
                        translate(holeX, holeY)
                        // 绕洞心缩放：按钮的 graphicsLayer 也是绕自身中心缩放的。
                        scale(t.scaleX, t.scaleY, Offset.Zero)
                    }) {
                        drawRect(
                            brush = Brush.radialGradient(
                                // 实心部分正好是按钮的圆（半径 20dp），外面只留半根头发的收边，
                                // 这一圈过渡会被按钮边缘自己盖住，不会透成亮边。
                                0f to Color.White.copy(alpha = 0f),
                                0.975f to Color.White.copy(alpha = 0f),
                                1f to Color.White,
                                center = Offset.Zero,
                                radius = holeRadius,
                            ),
                            // 画一块远大于屏幕的矩形：渐变半径之外是「保留灰幕」的白，
                            // 换色只在洞内发生，缩放之后也不会在边上留下没盖到的缺口。
                            topLeft = Offset(-bigW, -bigH),
                            size = Size(bigW * 2f, bigH * 2f),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
            },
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
        animationSpec = tween(durationMillis = 120),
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

/** 周次选择：底部玻璃面板，按 6 列网格排周次，点一下直接跳过去。 */
@Composable
private fun WeekPickerSheet(
    totalWeeks: Int,
    selectedWeek: Int,
    currentWeek: Int?,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(
        title = "选择周次",
        onDismiss = onDismiss,
        // 点某一周就跳过去，没有第二步：确定和关闭都不画（见 GlassSheet 的
        // confirmText / cancelText），关掉靠点遮罩、手势返回或选中某一周。
        confirmText = null,
        cancelText = null,
    ) {
        // 和添加课程页共用同一套周次网格，但两种面板的选中态画法不同：
        // 这里是单选，只有一颗落点，用蓝色实心圆（默认 Solid）——「我在看第几周」要一眼看到；
        // 添课的「课程周期」是多选，那边画空心环，免得连选十几周积成一堵色块。
        // 当前周本来就占着一个位置，所以传 currentWeek 让那一圈蓝描边出来。
        WeekPickerGrid(
            totalWeeks = totalWeeks,
            isSelected = { it == selectedWeek },
            onPick = onPick,
            currentWeek = currentWeek,
        )
    }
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
    // 没有日期那排就不留它的高度：空着一条反而像表头画了一半。
    // 这一段高度和导出图（renderWeekImage 里的 headerHeight）用的是同一组常量。
    val contentHeight = weekdayHeight + if (showDates) {
        with(density) { (WEEK_DATE_GAP + WEEK_DATE_DIAMETER).toPx() }
    } else {
        0f
    }
    // 自绘后没有真实 Text 节点，先拼好给读屏的一句话，不必每次重组再拼。
    val description = remember(monday, selectedWeek, showDates) {
        if (!showDates) {
            "第${selectedWeek}周，开学日未设置"
        } else {
            val last = monday.plusDays(6)
            "第${selectedWeek}周，${monday.monthValue}月${monday.dayOfMonth}日" +
                "至${last.monthValue}月${last.dayOfMonth}日"
        }
    }

    // 绘制常量（列宽、7 个圆心、月份纵向位置）全部进 cache 块：尺寸或内容变了才重算，
    // 重绘时只消费。
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = WEEK_PAD_START,
                end = WEEK_PAD_END,
                top = WEEK_HEADER_PAD_TOP,
                bottom = WEEK_HEADER_PAD_BOTTOM,
            )
            .height(with(density) { contentHeight.toDp() })
            .semantics { contentDescription = description }
            .drawWithCache {
                // 与网格同理：表头画法也只留一份，「保存为图片」直接复用。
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

/**
 * 表头的绘制主体：左侧竖排月份、7 列星期字与日期、今天那枚实心圆。
 *
 * 和 [drawWeekGridBody] 一样，为「保存为图片」抽出来 —— 导出图上的表头必须与页面一致。
 * [contentWidth] / [contentHeight] 由调用方给：页面传 `size`，导出时传图片的版心。
 */
private fun DrawScope.drawWeekHeaderBody(
    header: WeekHeaderVisuals,
    weekdayHeight: Float,
    contentWidth: Float,
    contentHeight: Float,
    look: WeekLook,
) {
    val timeW = TIME_COLUMN_WIDTH.toPx()
    val colW = (contentWidth - timeW) / 7f
    val gap = WEEK_DATE_GAP.toPx()
    val circleSize = WEEK_DATE_DIAMETER.toPx()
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
    val compactName: String,
    val place: String,
)

/** 一天的课：灰块在前、彩块在后，绘制与命中共用同一顺序。 */
private class WeekGridColumn(
    val blocks: List<WeekGridBlock>,
)

private class WeekGridModel(val columns: List<WeekGridColumn>) {

    /** 命中测试：返回点击处命中的块（整叠课 + 这叠里哪些是非本周）；没点中任何块返回 null。坐标为 px。 */
    fun hitTest(x: Float, y: Float, gridWidth: Float, density: Density): WeekGridBlock? {
        val cell = with(density) { CELL_HEIGHT.toPx() }
        val timeW = with(density) { TIME_COLUMN_WIDTH.toPx() }
        if (x < timeW) return null
        val colW = (gridWidth - timeW) / 7f
        val day = ((x - timeW) / colW).toInt().coerceIn(0, 6)
        val column = columns[day]
        // 同一格里后画的压在上面，倒着找：先命中的就是眼睛看到的那一块，
        // 它自己的 stack 又以它为第一门，视觉与点击必然一致。
        val padCol = with(density) { 1.5.dp.toPx() }
        val left = timeW + day * colW + padCol
        val right = left + colW - padCol * 2
        for (block in column.blocks.asReversed()) {
            val span = block.course.endPeriod - block.course.startPeriod + 1
            val top = cell * (block.course.startPeriod - 1)
            val bottom = top + cell * span
            if (x in left..right && y in top..bottom) return block
        }
        return null
    }

    /** 无障碍朗读：整页课表的一句话摘要。 */
    fun describe(): String {
        val parts = columns.mapIndexedNotNull { index, column ->
            val courses = column.blocks.map { it.course }
            if (courses.isEmpty()) {
                null
            } else {
                WEEKDAYS[index] + "：" + courses.joinToString("，") { it.name }
            }
        }
        return if (parts.isEmpty()) "本周没有课" else parts.joinToString("；")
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
                val others = groups.filter { g -> g !== members && g.any { drawn.overlaps(it) } }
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
                    // 一节的格子太矮，名字少占一行才能把地点露出来（原 CourseBlock 的规则）。
                    compactName = compactCourseName(
                        drawn.name,
                        if (start == end) 6 else 13,
                    ),
                    place = shortLocation(anchor.location),
                )
            }
            // 灰块排前面（画在下面），彩块压上去。
            WeekGridColumn(blocks = blocks.sortedByDescending { it.dimmed })
        },
    )
}

/**
 * 同一天里同名且节次相交的课并成一组。
 *
 * 教务导出来的课常常一课多行：单周一条、双周一条，节次完全一样。
 * 它们本来就是同一门课，画成两块只会互相盖住、点开又是一堆同名卡片。
 */
private fun mergeSameNameBlocks(courses: List<Course>): List<MutableList<Course>> {
    val groups = mutableListOf<MutableList<Course>>()
    courses.forEach { course ->
        val target = groups.firstOrNull { group ->
            group.first().name == course.name &&
                group.any { it.startPeriod <= course.endPeriod && it.endPeriod >= course.startPeriod }
        }
        if (target != null) target.add(course) else groups.add(mutableListOf(course))
    }
    return groups
}

/**
 * 点中的这一叠课 → 详情卡要显示的课程列表。
 *
 * 「同名 + 同一天 + 节次相交」的行算同一门课的同一段：把它们都带上，详情卡把周次并起来，
 * 单周 / 双周两条并完正好是「第1-16周」，而不是只显示这周真正上的那一条。
 * 只并这一段：这门课在别的星期、别的节次的段不拉进来——点周一 1-2 节，卡片就只讲周一 1-2 节，
 * 不再把整周三门课的时段全摊开。课名不同的各成一门，点中的那门排第一。
 */
private fun expandSameSlotRows(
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
                course.startPeriod <= anchor.endPeriod &&
                course.endPeriod >= anchor.startPeriod
        }
        result += anchor
        result += sortCoursesForDetail(sameSlot.filter { it.id != anchor.id }, totalWeeks)
    }
    return result.distinctBy { it.id }
}

/** cache 阶段算好的单块绘制数据：矩形、圆角与预排版的文字。 */
private class WeekGridBlockDraw(
    // 不再为每块持有一个 Path：一块一个 native Path，一周三四十个、翻周时三页同时在世，
    // 上百个 Path 常驻是纯内存与 GC 负担。绘制时用同一个 Path reset 复用即可，
    // 圆角仍由 clipPath 裁，视觉与原来逐像素一致。这里只留圆角半径。
    val radius: CornerRadius,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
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
    /** 文字样式与颜色：与「保存为图片」共用同一个对象，见 [WeekLook]。 */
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
    val description = remember(model) { model.describe() }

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

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(CELL_HEIGHT * periodCount)
            .padding(start = WEEK_PAD_START, end = WEEK_PAD_END)
            // 整页是画出来的，读屏软件读不到，补一句摘要说明这一周有哪些课。
            .semantics { contentDescription = description }
            .drawWithCache {
                // 绘制主体抽到 drawWeekGridBody：「保存为图片」用同一份代码画到离屏 Bitmap 上，
                // 两边不会各写一套画法而慢慢走样。
                onDrawBehind {
                    drawWeekGridBody(visuals, periodRows, look)
                }
            }
            // 课程块不再是真实节点，点击改为按坐标命中：位置本来就是公式算的。
            .pointerInput(model) {
                detectTapGestures { offset ->
                    model.hitTest(offset.x, offset.y, size.width.toFloat(), this)
                        ?.let { block -> onCourseClick(block.stack, block.stackOtherWeekIds) }
                }
            },
    )
}

/**
 * 课表网格的绘制主体：分隔虚线、节次列、课程块。
 *
 * 从 [WeekGrid] 的 drawWithCache 里原样搬出来，是为了让「保存为图片」能用同一份画法
 * 画到离屏 Bitmap 上 —— 导出的图必须和屏幕上看到的一模一样，不能维护两套。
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
private class WeekGridVisuals(
    val cell: Float,
    val timeW: Float,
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
    val cell = CELL_HEIGHT.toPx()
    val timeW = TIME_COLUMN_WIDTH.toPx()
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
            val nameLayout = if (block.compactName.isBlank()) {
                null
            } else {
                measurer.measure(
                    AnnotatedString(block.compactName),
                    TextStyle(
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        letterSpacing = 0.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = block.tone.ink,
                        textAlign = TextAlign.Center,
                    ),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = if (single) 2 else 5,
                    constraints = Constraints(maxWidth = textW.toInt()),
                )
            }
            val placeLayout = if (block.place.isBlank()) {
                null
            } else {
                measurer.measure(
                    AnnotatedString("@${block.place}"),
                    TextStyle(
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        letterSpacing = 0.sp,
                        color = block.tone.ink.copy(alpha = 0.70f),
                        textAlign = TextAlign.Center,
                    ),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = if (single) 3 else 5,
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
                nameTop = top + bandH + 2.dp.toPx(),
                placeTop = top + bandH + 2.dp.toPx() +
                    (nameLayout?.size?.height?.toFloat() ?: 0f) + 1.dp.toPx(),
            )
        }
    }

    WeekGridVisuals(
        cell = cell,
        timeW = timeW,
        dashPath = dashPath,
        blocks = blocks,
    )
}

/** 两门课在节次上是否重叠（自己和自己不算，调用处先排除 id 相同）。 */
private fun Course.overlaps(other: Course): Boolean =
    startPeriod <= other.endPeriod && endPeriod >= other.startPeriod

/**
 * 本周没有课：课表里有课，只是这一周不上。
 *
 * 形态照系统空状态排：一枚细线符号 + 一句 13sp 中等字重，不加卡片、不加按钮、不做浮层。
 * 位置贴在表头下方两节，而不是网格正中 —— 整张表居中会落到第六节附近，读起来像页面
 * 中段弹了个系统提示；贴着表头，它才是「这一周这张表」的注解。
 */
@Composable
private fun NoCourseThisWeekHint(
    modifier: Modifier = Modifier,
    // 同一套样式（日历线稿 + 13sp 中粗灰字）也用在「还没有课表」上，
    // 两句话在页面里是同一类注解，只有文案不同。
    text: String = "本周没有课",
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 日历线稿自己画，不用 Material 的 CalendarMonth：那一枚是实心填充、24dp 起步，
        // 放在一整片留白里比字还重，和首页那个日历线稿也不是同一套笔触。
        val hintColor = TextSecondary.copy(alpha = 0.55f)
        Canvas(Modifier.size(width = 18.dp, height = 18.dp)) {
            val stroke = 1.2.dp.toPx()
            val color = hintColor
            // 框体整体下移，给上方两条装订环留位置——Canvas 会裁掉画到边界外的部分。
            val top = 3.6.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(stroke / 2f, top),
                size = Size(size.width - stroke, size.height - top - stroke / 2f),
                cornerRadius = CornerRadius(3.5.dp.toPx()),
                style = Stroke(width = stroke),
            )
            // 表头横线：把日历和「一块板」区分开的那一条。
            val headerY = top + 4.8.dp.toPx()
            drawLine(
                color = color,
                start = Offset(stroke / 2f, headerY),
                end = Offset(size.width - stroke / 2f, headerY),
                strokeWidth = stroke,
            )
            // 两条装订环，从框顶往上探出 2.4dp。
            listOf(5.4.dp.toPx(), size.width - 5.4.dp.toPx()).forEach { x ->
                drawLine(
                    color = color,
                    start = Offset(x, top - 2.4.dp.toPx()),
                    end = Offset(x, top + 2.4.dp.toPx()),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = TextSecondary,
        )
    }
}


// ── 课表图片：导出、预览、保存 ─────────────────────────────────────────────
// 导出的永远只是「这一周实际上什么课」，不受屏幕滚动位置、也不受「显示非本周课程」
// 开关影响。图片由与页面同一份绘制代码画到离屏 Bitmap，外观由同一个 [WeekLook] 给出。
//
// **一致性契约**：图片不另画一套。任何新增的视觉元素（底色、边框、图标、新文字）
// 都必须加进 [drawWeekHeaderBody] / [drawWeekGridBody]，或者在 [WeekLook] 里补一项；
// 只写在 [WeekGrid] 的组合式 / Modifier 上（背景、描边、叠层）只会出现在屏幕上，
// 图片会悄悄漏掉 —— 要改课表长什么样，就改这两个绘制函数。

/** 导出图的版心宽度（dp）：与手机屏幕同宽，列宽比例才和页面上一致。 */
private const val IMAGE_DESIGN_WIDTH_DP = 393

/** 导出倍率：393 × 2.75 ≈ 1080px。微信里看不会糊，一张 PNG 也就几百 KB。 */
private const val IMAGE_SCALE = 2.75f

/** 把某一周画成图片所需的全部数据。 */
private class WeekImageSpec(
    val week: Int,
    val monday: LocalDate,
    val today: LocalDate,
    val semesterName: String?,
    val coursesByDay: Map<Int, List<Course>>,
    val toneMap: Map<String, CourseTone>,
    val periodTimes: List<PeriodTime>,
    val periodCount: Int,
)

/** 导出图用到的文字样式与颜色：与页面上那几处一一对应，不另立一套视觉。 */
/**
 * 导出图专有的那部分外观：只有抬头（周次 + 课表名）用的两段字。
 * 表头、节次列、网格虚线与课程块一律走页面同一个 [WeekLook]（颜色调 onLight），
 * 所以这里只放「页面上没有」的东西，不重复定义任何一处页面样式。
 */
private class WeekImageStyles(
    val title: TextStyle,
    val caption: TextStyle,
    val titleColor: Color,
    val captionColor: Color,
)

/** 相册里的文件名：课表名 + 第几周，文件系统不认的字符换成下划线。 */
private fun weekImageFileName(semesterName: String?, week: Int): String {
    val prefix = semesterName?.replace(Regex("""[\\/:*?"<>|]"""), "_") ?: "课表"
    return "Hi课表_${prefix}_第${week}周"
}

/**
 * 把某一周画成位图：标题（第几周 + 课表名）、表头、网格。
 *
 * 外观不在这里另立一套：[look] 就是屏幕上那个对象，只调 [WeekLook.onLight] 换颜色，
 * 然后把同一份样式交给页面用的两个绘制函数（[drawWeekHeaderBody] / [drawWeekGridBody]）。
 * 所以页面改字号、列宽、圆点大小，图片自动跟着变。
 *
 * 区别只在画布：离屏 Bitmap 没有视口限制，12 节课也不会被屏幕下沿截断 ——
 * 导出「这一周的课表」要的是整张表，不是当前滚到的那一屏。
 *
 * **固定不含非本周课程**：`otherWeekByDay` 传 `emptyMap()`，不论页面上的开关是开是关，
 * 导出的永远是「这一周实际上什么课」。
 */
private fun renderWeekImage(
    spec: WeekImageSpec,
    styles: WeekImageStyles,
    look: WeekLook,
    fontResolver: FontFamily.Resolver,
): Bitmap {
    val density = Density(IMAGE_SCALE)
    // 按目标密度新建测量器：文字直接以 2.75 倍排版，位图放大后笔画仍是实的。
    val measurer = TextMeasurer(fontResolver, density, LayoutDirection.Ltr, 16)
    val exportLook = look.onLight()

    val widthPx = (IMAGE_DESIGN_WIDTH_DP * IMAGE_SCALE).roundToInt()
    val width = widthPx.toFloat()
    val widthDp = with(density) { widthPx.toDp() }
    // 和页面同一个内边距：列宽比例才与屏幕上一致。
    val padLeft = with(density) { WEEK_PAD_START.toPx() }
    val padRight = with(density) { WEEK_PAD_END.toPx() }
    val contentWidth = width - padLeft - padRight

    val title = measurer.measure(AnnotatedString("第${spec.week}周"), styles.title)
    // 副标题只写课表名。日期区间不写：表头那七列已经逐日写了日期，
    // 再在标题底下补一行「X月X日 - X月X日」是把同一件事说两遍。
    val caption = spec.semesterName?.let {
        measurer.measure(AnnotatedString(it), styles.caption)
    }

    val days = (0..6).map { spec.monday.plusDays(it.toLong()) }
    val header = WeekHeaderVisuals(
        month = measurer.measure(
            AnnotatedString("${spec.monday.monthValue}\n月"),
            exportLook.month,
        ),
        weekdays = WEEKDAYS.map { measurer.measure(AnnotatedString(it), exportLook.weekday) },
        dates = days.map {
            measurer.measure(AnnotatedString(it.dayOfMonth.toString()), exportLook.date)
        },
        days = days,
        todayIndex = days.indexOf(spec.today),
    )
    val weekdayHeight = header.weekdays.maxOf { it.size.height }.toFloat()
    // 与 WeekHeader 的 contentHeight 完全同一算法（同一组常量）：
    // 星期字高 + 日期圆上方的间隙 + 日期圆直径。
    val headerHeight = weekdayHeight + with(density) {
        (WEEK_DATE_GAP + WEEK_DATE_DIAMETER).toPx()
    }

    // 灰块一律不画：这是分享图，只留本周真上的课。
    val model = buildWeekGridModel(
        spec.coursesByDay,
        emptyMap(),
        spec.toneMap,
        LightAppColors.dimmedCourseTone,
        LightAppColors.courseTones[0],
    )
    val visuals = buildWeekGridVisuals(model, widthDp, density, measurer, spec.periodCount)

    val periodRows = (1..spec.periodCount).map { period ->
        val slot = spec.periodTimes.firstOrNull { it.period == period }
        PeriodRow(
            number = measurer.measure(AnnotatedString("$period"), exportLook.periodNumber),
            start = slot?.let {
                measurer.measure(
                    AnnotatedString(it.start.toString().take(5)),
                    exportLook.periodTime,
                )
            },
            end = slot?.let {
                measurer.measure(
                    AnnotatedString(it.end.toString().take(5)),
                    exportLook.periodTime,
                )
            },
        )
    }

    val topPad = with(density) { 18.dp.toPx() }
    val captionGap = with(density) { 3.dp.toPx() }
    val headerGap = with(density) { 14.dp.toPx() }
    // 没有课表名时副标题整块不占位，否则会留下「3dp 空隙 + 一行零高文字」，
    // 让标题和表头之间比平时近一截。
    val captionHeight = if (caption != null) captionGap + caption.size.height.toFloat() else 0f
    val headerTop = topPad + title.size.height + captionHeight + headerGap
    // 表头到网格的距离取页面上那段底部留白：图片和屏幕上看起来一样紧。
    val gridTop = headerTop + headerHeight + with(density) { WEEK_HEADER_PAD_BOTTOM.toPx() }
    val gridHeight = with(density) { CELL_HEIGHT.toPx() } * spec.periodCount
    val heightPx = ceil(gridTop + gridHeight + with(density) { 20.dp.toPx() }).toInt()
    val titleLeft = with(density) { 20.dp.toPx() }

    val image = ImageBitmap(widthPx, heightPx)
    val canvas = ComposeCanvas(image)
    CanvasDrawScope().draw(
        density = density,
        layoutDirection = LayoutDirection.Ltr,
        canvas = canvas,
        size = Size(width, heightPx.toFloat()),
    ) {
        // 底色刷白：PNG 透明底在聊天软件里会被压到深色气泡上，课表就看不清了。
        drawRect(LightAppColors.surface)
        drawText(title, color = styles.titleColor, topLeft = Offset(titleLeft, topPad))
        if (caption != null) {
            drawText(
                caption,
                color = styles.captionColor,
                topLeft = Offset(titleLeft, topPad + title.size.height + captionGap),
            )
        }
        // 表头与网格的坐标原点都在内容区左上角（让开左右内边距）。
        translate(left = padLeft, top = headerTop) {
            drawWeekHeaderBody(
                header = header,
                weekdayHeight = weekdayHeight,
                contentWidth = contentWidth,
                contentHeight = headerHeight,
                look = exportLook,
            )
        }
        translate(left = padLeft, top = gridTop) {
            drawWeekGridBody(visuals, periodRows, exportLook)
        }
    }
    return image.asAndroidBitmap()
}

/** 存到系统相册（Pictures/Hi课表）。minSdk 31，走 MediaStore 不需要申请任何权限。 */
private fun saveWeekImage(context: Context, bitmap: Bitmap, name: String): Boolean {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(
            MediaStore.Images.Media.RELATIVE_PATH,
            "${Environment.DIRECTORY_PICTURES}/Hi课表",
        )
        // 先标记 pending，写完再转正：否则相册可能在文件写一半时先扫到一张空图。
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    val written = runCatching {
        resolver.openOutputStream(uri)?.use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        } ?: false
    }.getOrDefault(false)
    if (!written) {
        runCatching { resolver.delete(uri, null, null) }
        return false
    }
    values.clear()
    values.put(MediaStore.Images.Media.IS_PENDING, 0)
    resolver.update(uri, values, null, null)
    return true
}

/**
 * 「保存为图片」的预览面板：整张图铺在玻璃卡片里（超出一屏可以上下滚），
 * 底部是「取消 / 保存到相册」两枚纯文字按钮——面板本身已经是玻璃，
 * 里面不再叠第二层材质按钮（Apple 的 glass on glass）。
 *
 * 一定先预览再存：课表是「一眼看整张」的东西，直接扔进相册用户没法确认抓到的是哪一周。
 */
@Composable
private fun WeekImageSheet(
    bitmap: Bitmap,
    week: Int,
    fileName: String,
    onClose: () -> Unit,
    onSave: suspend (String) -> Boolean,
    onSaveFailed: () -> Unit,
) {
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    GlassSheet(
        title = "第 ${week} 周课表",
        onDismiss = onClose,
        cancelText = "取消",
        confirmText = if (saving) "保存中…" else "保存到相册",
        confirmEnabled = !saving,
        note = "只显示本周实际上课的课程",
        onConfirm = {
            if (!saving) {
                saving = true
                scope.launch {
                    val saved = onSave(fileName)
                    saving = false
                    // 存成功不提示：面板收起就是完成信号；只有失败才需要说一句。
                    if (saved) onClose() else onSaveFailed()
                }
            }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                // 图片圆角只裁它自己，不碰外面那层玻璃。
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Divider, RoundedCornerShape(14.dp))
                .verticalScroll(rememberScrollState()),
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "第${week}周课表图片预览",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(bitmap.width.toFloat() / bitmap.height),
            )
        }
    }
}
