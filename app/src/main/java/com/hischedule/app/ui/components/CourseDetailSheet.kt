package com.hischedule.app.ui.components

import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.confirmationHint
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.IdleCell
import com.hischedule.app.ui.theme.DimmedCourseTone
import com.hischedule.app.ui.theme.courseTone
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val WEEKDAYS_FULL = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 读不到窗口实际 dim 时的退路：Android 对话框遮罩的传统值，只在异常分支生效。 */
private const val FALLBACK_WINDOW_DIM = 0.6f

/* 黑白灰：卡片里除了黑、白、中性灰不再出现第二种颜色。 */
/** 信息块底色：比卡片沉一档的中性灰。 */
private val TileBg: Color
    @Composable get() = IdleCell
/** 图标、标签这类次要信息：次级文字色。 */
private val MutedGray: Color
    @Composable get() = TextSecondary
/** 提示语：再淡一档。 */
private val HintGray: Color
    @Composable get() = TextSecondary.copy(alpha = 0.8f)

/**
 * 课程详情卡。
 *
 * 版式：首行「（非本周标签）课名 + 修改」→ 性质 → 周次 → 时段（可多行）
 * → 分隔线 → 教室、老师、备注三行带图标的明细。
 *
 * 这里只看不删：删除整门课、删某个时段都在「课程详情」页里做（参考添加课程界面的
 * 时段列表，每段数据完整展示、逐段可删），卡片上不放删除按钮，避免手滑。
 *
 * [otherWeekIds] 里的行是「这一周不上」的：这一整门课都落在里面时，卡片换灰调、色点变灰，
 * 课名前挂「非本周」浅灰小标——开着「显示非本周课程」时点到的灰块就是这种。
 * 同一格里本周课和其他周的非本周课撞在一起时，两张卡各自判断，不会互相带偏。
 *
 * 配色是纯黑白灰：卡片白底、标题近黑、修改是描边胶囊、信息块浅灰底 + 深灰字，
 * 次要信息（图标 / 标签 / 提示）用中灰压下去。不取这门课的课程色——
 * 课程色只留给课表格子，详情卡保持中性，长文字读起来更稳。
 *
 * [courses] 只能是「点中的那一个时段」的行：可能混着同一门课的多行（单周一条、双周一条，
 * 或导入时同一格重复的两条），同名就合到一张卡里，周次取并集，时段写这一格的那一段。
 * 课名不同的各占一张卡，卡上不再挂「同一时间的另一门课」标签。
 * 同一门课在别的星期、别的节次的段由调用方另行处理，不在这里摊开。
 *
 * 周次和时段讲的是「这一格整学期的样子」，教室 / 老师 / 备注讲的是「这一周」：
 * 只取 [currentWeekIds] 里的行。按周次换教室、换老师的课（第10周线上、第13周换楼）
 * 不会在本周的卡片上列出别的周次的地点。
 */
@Composable
fun CourseDetailSheet(
    courses: List<Course>,
    semester: Semester?,
    periodTimes: List<PeriodTime> = DEFAULT_PERIOD_TIMES,
    // 课程配色，和课表格子共用同一份，保证卡片和格子对得上；缺省时按课名稳定取色。
    toneMap: Map<String, CourseTone> = emptyMap(),
    // 这叠课里哪些行是「这一周不上」的：同一格可能同时压着本周课和其他周的非本周课，
    // 所以按行判断，逐张卡决定要不要灰调 + 「非本周」小标，不再整叠一个状态。
    otherWeekIds: Set<Long> = emptySet(),
    // 当前这一周真正在上的行 id（就是课表上画出来的那些）。
    // 教室 / 老师 / 备注只认这些行：同一门课同一格按周次换教室、换老师时，
    // 别的周次的地点不该出现在本周的卡片里。
    // 为空（或点的本来就是非本周灰块）时退回用整组行。
    currentWeekIds: Set<Long> = emptySet(),
    // 右上角「修改」：把当前这门课交给上层去开课程详情页。
    onEdit: (Course) -> Unit = {},
    onDismiss: () -> Unit,
) {
    // 独立窗口的 Dialog 没有系统进出场动画：选中一清空就 return，窗口会「啪」地消失。
    // 所以留一份快照，把退场播完再真正拆窗口——和 AppDialogOverlay / GlassSheetOverlay
    // 同一条做法（retained + Animatable），只是这里动画的是窗口里的卡片本身。
    val open = courses.isNotEmpty()
    var retained by remember { mutableStateOf<DetailSnapshot?>(null) }

    // 打开期间改点另一门课只换内容、不重播进场，所以快照单独更新，不挂在动画那个 effect 上。
    LaunchedEffect(courses, otherWeekIds, currentWeekIds) {
        if (courses.isNotEmpty()) {
            retained = DetailSnapshot(courses, otherWeekIds, currentWeekIds)
        }
    }

    val progress = remember { Animatable(0f) }
    // 遮罩的暗度进度。只在**退场**时驱动窗口；进场基本不碰（见下面的分支）。
    val dim = remember { Animatable(1f) }
    // 窗口在 Dialog 内容组合之后才拿得到，而退场动画在外面跑，所以要传出来。
    var dialogWindow by remember { mutableStateOf<Window?>(null) }
    // 系统给这张卡片的遮罩暗度。只在窗口第一次出现时读一次：退场会把它改写，
    // 之后不能再从窗口身上读——读回来是自己刚写下去的进度，不是基准。
    var baseDim by remember { mutableStateOf(FALLBACK_WINDOW_DIM) }
    LaunchedEffect(open) {
        if (open) {
            progress.snapTo(0f)
            // 退场播到一半又点开（150ms 内）：遮罩停在半暗，这里补回满。
            // 首次打开时 dim 本来就是 1，不会走这一步，也就不会「先亮一下再变暗」。
            if (dim.value < 1f) dialogWindow?.setDimAmount(baseDim)
            dim.snapTo(1f)
            progress.animateTo(1f, tween(AppMotion.SheetIn))
        } else if (retained != null) {
            // 卡片和遮罩同时到底：只淡卡片的话，卡片透过全黑的遮罩淡成空气，最后窗口
            // 一拆屏幕「啪」一下变亮，读起来是先没了内容、再亮了屏。
            val window = dialogWindow
            coroutineScope {
                launch { progress.animateTo(0f, tween(AppMotion.SheetOut)) }
                launch {
                    if (window == null) {
                        dim.animateTo(0f, tween(AppMotion.SheetOut))
                    } else {
                        // 逐帧把暗度写回窗口：内容动画管不到 dim behind。
                        dim.animateTo(0f, tween(AppMotion.SheetOut)) {
                            window.setDimAmount(value * baseDim)
                        }
                    }
                }
            }
            retained = null
        }
    }

    // 窗口遮罩由系统画，没有过渡；卡片自己淡入 + 轻微放大，把「出现」这件事说清楚。
    val snapshot = retained ?: return
    val totalWeeks = semester?.totalWeeks ?: DEFAULT_SEMESTER_WEEKS

    // 按课名分组：同名课就是同一门课，一张卡说清全部；不同名才各自成卡。
    // 组序沿用传入顺序，点中的那门天然排第一。
    val groups = remember(snapshot, totalWeeks) {
        val byName = LinkedHashMap<String, MutableList<Course>>()
        snapshot.courses.forEach { byName.getOrPut(it.name) { mutableListOf() }.add(it) }
        byName.values.map { rows ->
            CourseGroup(
                name = rows.first().name,
                // 点中的那段排第一，其余按时段先后。
                courses = rows.take(1) + sortCoursesForDetail(rows.drop(1), totalWeeks),
            )
        }
    }

    // 窗口仍是「内容多大就多大」：一张卡时由 Dialog 自己居中；长内容则长到整屏，
    // 上限就是屏幕高度（不再只给 84%），所以跨多段的课不会被切，也不会贴顶。
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp
    Dialog(
        onDismissRequest = onDismiss,
        // 关掉系统栏 inset：窗口长到整屏时，卡片可以一直画到状态栏后面。
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // 遮罩是窗口属性（dim behind），不在 Compose 内容里，卡片自己怎么淡它都不动。
        // 这里只把窗口和它的原始暗度交给外层：退场时按进度写回去。**进场一概不动**——
        // 窗口刚出现时系统已经把遮罩画满了，再写一帧只会先亮再暗。
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        val darkTheme = isSystemInDarkTheme()
        LaunchedEffect(window, darkTheme) {
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
                baseDim = window.attributes.dimAmount.takeIf { it > 0.01f } ?: FALLBACK_WINDOW_DIM
                dialogWindow = window
            }
        }

        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(
            modifier = Modifier
                // 0.96 → 1 的放大配淡入：只做淡入会像贴纸，加一点缩放才有「弹出来」的实感。
                .graphicsLayer {
                    alpha = progress.value
                    val scale = 0.96f + 0.04f * progress.value
                    scaleX = scale
                    scaleY = scale
                }
                .fillMaxWidth()
                // 整叠一起滚，不各自滚。高度只按内容长，最多一屏：
                // 短内容保持居中卡片，长内容长到整屏后仍可滚到底，系统栏留白只避让文字。
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = statusBarTop + 20.dp,
                    bottom = navBarBottom + 20.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            groups.forEach { group ->
                // 一张卡只讲一门课：它的行全都不在本周，才算「非本周」卡。
                // 同格既压着本周课、又压着别的周的非本周课时，两张卡各自说各自的状态。
                val groupOtherWeek = group.courses.all { it.id in snapshot.otherWeekIds }
                CourseDetailCard(
                    group = group,
                    totalWeeks = totalWeeks,
                    periodTimes = periodTimes,
                    // 同一门课的卡片取和课表格子一样的色；非本周统一用灰调。
                    tone = if (groupOtherWeek) DimmedCourseTone
                           else toneMap[group.name] ?: courseTone(group.name, CourseTones),
                    isOtherWeek = groupOtherWeek,
                    currentWeekIds = snapshot.currentWeekIds,
                    onEdit = onEdit,
                )
            }
        }
    }
}

/** 一张卡对应的「一门课」：同名课程的全部行，点中的那段排第一。 */
private class CourseGroup(
    val name: String,
    val courses: List<Course>,
)

/**
 * 退场期间要留住的那一份内容。
 *
 * 调用方一关卡片就把 `selectedCourses` / `otherWeekIds` / `currentWeekIds` 清空，
 * 只留 `courses` 会让退场那 150ms 里的卡片突然变样（非本周标签消失、教室行换掉）。
 * 所以三个一起截下来，窗口拆掉才丢。
 */
private class DetailSnapshot(
    val courses: List<Course>,
    val otherWeekIds: Set<Long>,
    val currentWeekIds: Set<Long>,
)

/** 一个时段：星期、节次、钟点，以及多段课时这一段自己的周次（和整门课不同时才写）。 */
private data class TimeSlot(
    val day: String,
    val periods: String,
    val clock: String?,
    val weeks: String?,
) {
    /** 胶囊文字：效果图里的「周二 1-8节」。 */
    val periodLabel: String get() = "$day ${periods.removePrefix("第")}"
}

/** 单张课程卡：课名与「修改」同一行，非本周课时课名前挂浅灰小标。 */
@Composable
private fun CourseDetailCard(
    group: CourseGroup,
    totalWeeks: Int,
    periodTimes: List<PeriodTime>,
    tone: CourseTone,
    isOtherWeek: Boolean,
    currentWeekIds: Set<Long>,
    onEdit: (Course) -> Unit,
) {
    // 点中的那段代表这张卡：修改、性质、备注都取它。
    val primary = group.courses.first()
    // 这一周真上的行：教室里写三个地点，多半就是这门课按周次换教室
    // （第10周线上、第13周换楼），那不是「本周有三个教室」。
    // 非本周灰块没有本周行，退回整组，卡片上已有「非本周」小标说明情况。
    val detailRows = if (isOtherWeek || currentWeekIds.isEmpty()) {
        group.courses
    } else {
        group.courses.filter { it.id in currentWeekIds }.ifEmpty { group.courses }
    }
    // 某一列在本周这几行里全空（导进来的数据缺列，比如换楼那一段没写老师），
    // 才退回整组取同样的字段：宁可显示这门课的老师，也别写「未填写」——
    // 那看起来像把这门课的老师删了。教室同理。
    fun pick(field: (Course) -> String): String {
        val own = joinedValues(detailRows.map(field))
        return if (own == "未填写") joinedValues(group.courses.map(field)) else own
    }
    // 整门课的周次 = 所有时段并起来。这才是「这门课哪些周上」，
    // 单周 / 双周两条记录并完正好是连续区间。
    val allWeeks = group.courses
        .flatMap { WeekExpression.parse(it.weeksExpr, totalWeeks) }
        .toSet()
    val weeksShown = WeekExpression.format(allWeeks, totalWeeks)
    // 时段按「星期 + 节次 + 钟点」结构化拆开：周次单独一行，节次做成胶囊，钟点另起一行。
    // 同一段（同一天、同样节次钟点）的多行先合并——单周一条、双周一条本来就是同一段。
    val uniqueSlots = group.courses
        .map { course ->
            course to Triple(
                WEEKDAYS_FULL.getOrElse(course.dayOfWeek - 1) { "—" },
                periodText(course),
                clockText(course, periodTimes),
            )
        }
        .distinctBy { it.second }
    val singleSlot = uniqueSlots.size == 1
    val timeSlots = uniqueSlots.map { (course, parts) ->
        val own = WeekExpression.format(
            WeekExpression.parse(course.weeksExpr, totalWeeks),
            totalWeeks,
        )
        // 多段时这一段自己的周次若和整门课并集不同，补在钟点行尾（典型单周 / 双周）。
        TimeSlot(
            day = parts.first,
            periods = parts.second,
            clock = parts.third,
            weeks = if (!singleSlot && own.isNotBlank() && own != weeksShown) weeksText(own) else null,
        )
    }

    // 卡片底色、灰描边、左侧课程色带交给 DetailCardSurface 一次画完：色带画在描边之上，
    // 且沿圆角弯曲，不会被 1dp 灰边盖住、也不会在圆角前断掉。
    CompositionLocalProvider(LocalContentColor provides TextPrimary) {
    DetailCardSurface(tone = tone) {
        Column(
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
        ) {
            // 一行装下「课程色点 + 课名 +（非本周）小标 + 修改」：课名占满剩余宽度，
            // 可换行；非本周小标跟在课名后面，修改胶囊挂在行尾。
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(tone.ink),
                )
                Spacer(Modifier.width(8.dp))
                // 课名和「非本周」小标包在一组里占满剩余宽度：小标紧跟课名，修改胶囊留在行尾。
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 17.sp,
                        letterSpacing = 0.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isOtherWeek) {
                        Spacer(Modifier.width(8.dp))
                        OtherWeekTag()
                    }
                }
                Spacer(Modifier.width(10.dp))
                EditPill(onClick = { onEdit(primary) })
            }
            val nature = (detailRows + group.courses)
                .firstNotNullOfOrNull { it.nature.takeIf(String::isNotBlank) }
            if (nature != null) {
                Spacer(Modifier.height(7.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = TileBg,
                    contentColor = TextSecondary,
                ) {
                    Text(
                        text = nature,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        letterSpacing = 0.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }

            // 分隔线：设置页同款发丝线（按 1 物理像素算，不是写死的 1dp——
            // 这台机器密度 3.x，1dp 会被画成 3 像素，像一条实线把卡片割成两块）。
            Spacer(Modifier.height(8.dp))
            val hairline = with(LocalDensity.current) { (1f / density).dp }
            HorizontalDivider(thickness = hairline, color = Divider)

            // 周次和第一个时段的节次胶囊同一行（严格对齐效果图）：周次深色在前，
            // 节次浅灰胶囊紧跟其后；钟点另起一行淡灰。多段课时后续段的节次补在各自钟点行前。
            Spacer(Modifier.height(11.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (weeksShown.isNotBlank()) {
                    Text(
                        text = weeksText(weeksShown),
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 13.sp,
                        letterSpacing = 0.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                timeSlots.firstOrNull()?.let { slot ->
                    Spacer(Modifier.width(8.dp))
                    PeriodCapsule(slot.periodLabel)
                }
            }
            timeSlots.forEachIndexed { index, slot ->
                if (slot.clock == null && index == 0) return@forEachIndexed
                Spacer(Modifier.height(5.dp))
                Text(
                    text = buildString {
                        if (index > 0) append("${slot.periodLabel} · ")
                        append(slot.clock.orEmpty())
                        slot.weeks?.let { append(" · $it") }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.5.sp,
                    letterSpacing = 0.sp,
                    lineHeight = 18.sp,
                    color = MutedGray,
                )
            }

            Spacer(Modifier.height(15.dp))

            // 教室、老师两列并排：图标 + 标签在上，值在下，比原来的三列横排更聚拢。
            Row(modifier = Modifier.fillMaxWidth()) {
                DetailCell(
                    icon = Icons.Outlined.Place,
                    label = "教室",
                    value = pick { it.location },
                    modifier = Modifier.weight(1f),
                )
                DetailCell(
                    icon = Icons.Outlined.Person,
                    label = "老师",
                    value = pick { it.teacher },
                    modifier = Modifier.weight(1f),
                )
            }

            val note = detailRows.firstNotNullOfOrNull { it.note.takeIf(String::isNotBlank) }
            if (note != null) {
                Spacer(Modifier.height(10.dp))
                DetailLine(
                    icon = Icons.Outlined.StickyNote2,
                    label = "备注",
                    value = note,
                )
            }

            detailRows.firstNotNullOfOrNull { it.confirmationHint() }?.let { hint ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    letterSpacing = 0.sp,
                    lineHeight = 15.sp,
                    color = HintGray,
                )
            }
            }
        }
    }
}

/** 黑灰描边的圆角卡片 + 左侧沿圆角弯曲收细的课程色带，同一支画笔按「白底→灰边→色带」顺序画。 */
@Composable
private fun DetailCardSurface(
    tone: CourseTone,
    content: @Composable ColumnScope.() -> Unit,
) {
    val radius = 24.dp
    val shape = RoundedCornerShape(radius)
    // 颜色要在 Composable 作用域取，drawBehind 的 DrawScope 不是 Composable 上下文。
    val cardColor = MaterialTheme.colorScheme.surface
    val dividerColor = Divider
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .drawBehind {
                val r = radius.toPx()
                // 卡片自己的圆角轮廓：白底、描边、色带都基于它算。
                val cardPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = 0f,
                            right = size.width,
                            bottom = size.height,
                            cornerRadius = CornerRadius(r),
                        ),
                    )
                }
                val barArea = courseBarArea(cornerRadius = r)
                // 1) 卡片白底——把色带覆盖的区域减掉再画。
                //    白底和色带贴着同一条圆角边界时，抗锯齿会让边界像素里残留一半白，
                //    色带叠上去就成了一圈浅色亮边（弯尾拐弯处最明显）。减掉之后边界像素里
                //    只剩色带和背景，收尾是干净的深色。
                drawPath(
                    path = Path.combine(PathOperation.Difference, cardPath, barArea),
                    color = cardColor,
                )
                // 2) 1dp 灰描边（贴着裁切边界画，正好被 clip 裁成内半圈）
                drawRect(
                    color = dividerColor,
                    style = Stroke(width = 1.dp.toPx()),
                )
                // 3) 课程色带：中间一段贴左边缘笔直走，两端各接一段半径比卡片圆角更大的弧。
                //    弧比圆角平缓，色带从直段末端起就一点点往卡片外偏，被卡片自己的圆角
                //    裁得越来越细，最后收成尖消失在边界上——纯几何，不用透明度。
                //    画在灰描边之上，盖住左侧那段灰边。
                drawPath(path = barArea, color = tone.ink)
            },
    ) {
        Column(content = content)
    }
}

/** 课程色带宽度。 */
private val BarWidth = 5.dp

/**
 * 弯尾圆弧半径 = 卡片圆角半径 × 这个倍数。
 *
 * 必须是大于 1 的数：弧比卡片圆角平缓，色带才会越走越往外偏、被圆角裁细到消失。
 * 越接近 1，色带贴得越紧、弯得越久才消失；越大，越早离开卡片、尾巴越短。
 */
private const val BAR_TAIL_RADIUS_SCALE = 1.35f

/** 弯尾扫过的角度：画到整条完全越出卡片为止，多画的部分反正会被裁掉。 */
private const val BAR_TAIL_SWEEP = 80f

/**
 * 左侧课程色带的**填充面积**（不是中心线）：中间贴左边缘笔直走，上下两端各接一段半径更大的弧。
 *
 * 整条色带是一笔连续的路径，两处衔接点切线连续，所以不会出现断口、台阶或粗细突变。
 * 用 [android.graphics.Paint.getFillPath] 把描边换算成实心轮廓，好让它能和卡片轮廓做布尔运算——
 * 白底要减掉这块面积，边界像素里才不会混进白色。
 */
private fun DrawScope.courseBarArea(cornerRadius: Float): Path {
    // 宽度取整像素：5dp 在某些密度下是 17.5px，内缘正好压在半个像素上，
    // 抗锯齿会把那条边抹成一条淡色细线（看着像白边）。取整后边缘就干净了。
    val barWidth = BarWidth.toPx().roundToInt().toFloat()
    val r = cornerRadius
    // 外缘往卡片外多探 1px：边界完全交给卡片裁切，色带自己的抗锯齿不参与。
    val outerEdge = -1f
    val centerX = outerEdge + barWidth / 2f
    // 弯尾半径比圆角大：圆心与直段相切于 (centerX, r)，往右偏一个弯尾半径。
    val tailRadius = r * BAR_TAIL_RADIUS_SCALE
    val ovalSize = Size(tailRadius * 2f, tailRadius * 2f)

    val centerline = Path()
    // 上弯尾：从弧尾倒着画回直段起点 (centerX, r)，接上直段。
    centerline.arcTo(
        Rect(Offset(centerX, r - tailRadius), ovalSize),
        180f + BAR_TAIL_SWEEP,
        -BAR_TAIL_SWEEP,
        true,
    )
    // 直段：贴左边缘，从上圆角起点走到下圆角起点。
    centerline.lineTo(centerX, size.height - r)
    // 下弯尾：往下拐出去。
    centerline.arcTo(
        Rect(Offset(centerX, size.height - r - tailRadius), ovalSize),
        180f,
        -BAR_TAIL_SWEEP,
        false,
    )

    // 描边 → 实心轮廓，和 Compose 的 drawPath(Stroke) 是同一套光栅规则。
    val area = android.graphics.Path()
    android.graphics.Paint().apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = barWidth
        strokeJoin = android.graphics.Paint.Join.ROUND
    }.getFillPath(centerline.asAndroidPath(), area)
    return area.asComposePath()
}

/** 星期节次：一节写「第3节」，连堂写「第3-4节」。 */
private fun periodText(course: Course): String =
    if (course.startPeriod == course.endPeriod) {
        "第${course.startPeriod}节"
    } else {
        "第${course.startPeriod}-${course.endPeriod}节"
    }

/** 上下课钟点，取自当前作息表；作息里没有这两节时返回 null。 */
private fun clockText(course: Course, periodTimes: List<PeriodTime>): String? {
    val start = periodTimes.firstOrNull { it.period == course.startPeriod }?.start
    val end = periodTimes.firstOrNull { it.period == course.endPeriod }?.end
    return if (start == null || end == null) null
    else "${start.toString().take(5)}–${end.toString().take(5)}"
}

/** 多段课的教室 / 老师可能不一样：去重后换行列出，别只显示第一段。 */
private fun joinedValues(values: List<String>): String =
    values.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        .joinToString("\n")
        .ifBlank { "未填写" }

/** 「非本周」小标：浅灰底 + 中灰字，和节次胶囊同一套，提示这门课本周不上。 */
@Composable
private fun OtherWeekTag() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = TileBg,
        contentColor = TextSecondary,
    ) {
        Text(
            text = "非本周",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            letterSpacing = 0.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** 右上角的「修改」：纯文字描边胶囊，不再用实心黑块抢课名的视线。 */
@Composable
private fun EditPill(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = 50),
        color = Color.Transparent,
        contentColor = MutedGray,
        border = BorderStroke(1.dp, Divider),
    ) {
        Text(
            text = "修改",
            style = MaterialTheme.typography.labelMedium,
            fontSize = 11.sp,
            letterSpacing = 0.sp,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

/**
 * 详情卡排序：周次早的排上面（取表达式里的最早一周，没写周次的按兜底全周算，
 * 最早第 1 周）；周次相同的按起始节次先后，再按结束节次。
 */
internal fun sortCoursesForDetail(courses: List<Course>, totalWeeks: Int): List<Course> =
    courses.sortedWith(
        compareBy<Course> {
            WeekExpression.parse(it.weeksExpr, totalWeeks).minOrNull() ?: Int.MAX_VALUE
        }.thenBy { it.startPeriod }.thenBy { it.endPeriod },
    )

/**
 * 周次展示文案：把 display 的「3-5,7-9周」写成「第3-5周｜第7-9周」，
 * 「13周」写成「第13周」，「1-16周(单)」写成「第1-16周(单)」。
 */
private fun weeksText(shown: String): String {
    if (shown.isBlank()) return ""
    return shown.removeSuffix("周")
        .split(",")
        .filter { it.isNotBlank() }
        .joinToString("｜") { part ->
            if ("(" in part) "第${part.substringBefore("(")}周${part.substringAfter("(")}"
            else "第${part}周"
        }
}

/** 节次胶囊：周次那一行紧跟在后面的浅灰小块。 */
@Composable
private fun PeriodCapsule(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = TileBg,
        contentColor = TextSecondary,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            letterSpacing = 0.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** 两列布局里的一格：图标 + 标签一行小灰字，值单独一行近黑。 */
@Composable
private fun DetailCell(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MutedGray,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.5.sp,
                letterSpacing = 0.sp,
                color = MutedGray,
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            letterSpacing = 0.sp,
            lineHeight = 18.sp,
            color = TextPrimary,
        )
    }
}

/** 「教室  xxx」一行：图标 + 标签用中灰，值用近黑，靠明度差分层。 */
@Composable
private fun DetailLine(
    icon: ImageVector,
    label: String,
    value: String,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MutedGray,
            modifier = Modifier
                .size(15.dp)
                .padding(top = 1.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.widthIn(min = 30.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.5.sp,
                letterSpacing = 0.sp,
                lineHeight = 17.sp,
                color = MutedGray,
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.5.sp,
            letterSpacing = 0.sp,
            lineHeight = 17.sp,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}
