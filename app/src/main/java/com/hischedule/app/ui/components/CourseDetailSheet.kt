package com.hischedule.app.ui.components

import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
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
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTag
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.confirmationHint
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.DimmedCourseTone
import com.hischedule.app.ui.theme.courseTone
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val WEEKDAYS_FULL = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 读不到窗口实际 dim 时的退路：Android 对话框遮罩的传统值，只在异常分支生效。 */
private const val FALLBACK_WINDOW_DIM = 0.6f

/* 黑白灰：卡片里除了黑、白、中性灰不再出现第二种颜色。 */

/**
 * 课程详情卡。
 *
 * 版式：首行「课名 + 右上角编辑入口」→ 时间（星期 + 节次为主，钟点跟随，可多段）
 * → 周次 · 性质 → 分隔线 → 教室 / 老师 / 备注三行图标 + 值 → 提示。
 * 文字只分两档：主信息 `TextPrimary`，其余 `TextSecondary`，层级靠字号和字重，
 * 不再用 `copy(alpha)` 叠出第三档灰。
 *
 * 卡片上只放一个跳转入口：右上角的编辑图标跳到整门课详情（全部时段铺开），
 * 删除整门课、删某个时段仍然只在那一页做，卡片本身不提供直接修改。

 * [otherWeekIds] 里的行是「这一周不上」的：这一整门课都落在里面时，卡片换灰调，
 * 课名前挂「非本周」`AppTag`——开着「显示非本周课程」时点到的灰块就是这种。
 * 同一格里本周课和其他周的非本周课撞在一起时，两张卡各自判断，不会互相带偏。
 *
 * 配色是纯黑白灰：卡片白底、标题近黑，主信息近黑、次要信息中灰。
 * 不取这门课的课程色——课程色只留给课表格子和左侧色带，详情卡保持中性，
 * 长文字读起来更稳。
 *
 * [courses] 只能是「点中的那一个时段」的行：可能混着同一门课的多行（单周一条、双周一条，
 * 或导入时同一格重复的两条），同名就合到一张卡里，时段写这一格的那一段。
 * 课名不同的各占一张卡，卡上不再挂「同一时间的另一门课」标签。
 * 同一门课在别的星期、别的节次的段由调用方另行处理，不在这里摊开。
 *
 * **卡片只讲那一周**：周次写 [week]（第几周），不写整门课的周次区间；
 * 教室 / 老师 / 备注也只取 [currentWeekIds] 里的行，不再退回同格其它行兜底。
 * 按周次换教室、换老师的课（第10周线上、第13周换楼）只显示这一周的地点。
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
    // 点开卡片时正在看第几周：卡片只讲这一周，周次就写这个数字，不再列整门课的周次区间。
    week: Int? = null,
    // 右上角编辑入口：传整门课里任意一行即可，调用方跳转到整门课详情。
    onEdit: (Course) -> Unit,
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
                    week = week,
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

/** 一个时段：星期、节次、钟点。 */
private data class TimeSlot(
    val day: String,
    val periods: String,
    val clock: String?,
) {
    /** 时间行开头的文字：「周二 1-8节」。 */
    val periodLabel: String get() = "$day ${periods.removePrefix("第")}"
}

/** 单张课程卡：课名加「非本周」小标；右上角编辑入口跳到整门课详情，卡片本身不直接改。 */
@Composable
private fun CourseDetailCard(
    group: CourseGroup,
    week: Int?,
    totalWeeks: Int,
    periodTimes: List<PeriodTime>,
    tone: CourseTone,
    isOtherWeek: Boolean,
    currentWeekIds: Set<Long>,
    onEdit: (Course) -> Unit,
) {
    // 只讲这一周：这一周真上的行（非本周灰块没有本周行，退回整组）。
    // 教室 / 老师 / 备注一律只取这几行，不再退回同格其它行（单周 / 双周另一条）——
    // 卡片说的是「这一节课」，不是「这门课平均长什么样」。
    val detailRows = if (isOtherWeek || currentWeekIds.isEmpty()) {
        group.courses
    } else {
        group.courses.filter { it.id in currentWeekIds }.ifEmpty { group.courses }
    }
    fun pick(field: (Course) -> String): String? =
        joinedValues(detailRows.map(field)).ifBlank { null }
    // 时段按「星期 + 节次 + 钟点」拆开：同一段（同一天、同样节次钟点）的多行
    // 先合并——单周一条、双周一条本来就是同一段。
    val timeSlots = group.courses
        .map { course ->
            TimeSlot(
                day = WEEKDAYS_FULL.getOrElse(course.dayOfWeek - 1) { "—" },
                periods = periodText(course),
                clock = clockText(course, periodTimes),
            )
        }
        .distinctBy { Triple(it.day, it.periods, it.clock) }

    // 卡片底色、灰描边、左侧课程色带交给 DetailCardSurface 一次画完：色带画在描边之上，
    // 且沿圆角弯曲，不会被 1dp 灰边盖住、也不会在圆角前断掉。
    CompositionLocalProvider(LocalContentColor provides TextPrimary) {
    DetailCardSurface(tone = tone) {
        Column(
            modifier = Modifier.padding(AppSpacing.Lg),
        ) {
            // 课程色只保留左侧色带，标题前不再放色点：同一门课不需要两个颜色入口。
            // 卡片本身不直接改：右上角只留一个编辑入口，跳到整门课详情（全部时段铺开），
            // 删除也仍然在那一页做。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = AppType.Title,
                            letterSpacing = 0.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isOtherWeek) {
                        Spacer(Modifier.width(AppSpacing.Sm))
                        AppTag("非本周")
                    }
                }
                Spacer(Modifier.width(AppSpacing.Xs))
                EditCourseAction(onClick = { onEdit(group.courses.first()) })
            }
            // 性质并入周次一行：它们属于同一层「这门课的上下文」，
            // 不再单独占一枚灰标签，也不再和课名抢视线。
            val nature = (detailRows + group.courses)
                .firstNotNullOfOrNull { it.nature.takeIf(String::isNotBlank) }
            // 本周的卡只写「第几周」；非本周的卡写这门课的**全部周次**——
            // 那一节这周本来就不上，写「第 N 周」等于说了句废话，用户要的是「它到底哪些周上」。
            val weeksShown = if (isOtherWeek) {
                WeekExpression.format(
                    group.courses.flatMap { WeekExpression.parse(it.weeksExpr, totalWeeks) }.toSet(),
                    totalWeeks,
                )
            } else {
                ""
            }
            val meta = listOfNotNull(
                if (isOtherWeek) weeksText(weeksShown).takeIf(String::isNotBlank)
                else week?.let { "第${it}周" },
                nature,
            ).joinToString(" · ")
            val location = pick { it.location }
            val teacher = pick { it.teacher }
            val note = detailRows.firstNotNullOfOrNull { it.note.takeIf(String::isNotBlank) }
            val hint = detailRows.firstNotNullOfOrNull { it.confirmationHint() }
            val hasDetail = location != null || teacher != null || note != null || hint != null

            // 时间是一个整体：星期 + 节次为主，钟点跟随；多段课逐段一行，
            // 不再拆成「周次深色 + 节次胶囊 + 钟点淡灰」三层。
            timeSlots.forEachIndexed { index, slot ->
                Spacer(Modifier.height(if (index == 0) AppSpacing.Sm else AppSpacing.Xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = slot.periodLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = AppType.RowTitle,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                        ),
                    )
                    slot.clock?.let { clock ->
                        Spacer(Modifier.width(AppSpacing.Sm))
                        Text(
                            text = clock,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = AppType.BodySmall,
                                lineHeight = 18.sp,
                                color = TextSecondary,
                            ),
                        )
                    }
                }
            }

            if (meta.isNotBlank()) {
                Spacer(Modifier.height(AppSpacing.Xs))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = AppType.BodySmall,
                        lineHeight = 18.sp,
                        color = TextSecondary,
                    ),
                )
            }

            if (hasDetail) {
                // 分隔线：设置页同款发丝线（按 1 物理像素算，不是写死的 1dp——
                // 这台机器密度 3.x，1dp 会被画成 3 像素，像一条实线把卡片割成两块）。
                // 位置从「标题下」下移到「时间 / 地点」之间，才是真正的语义分组。
                Spacer(Modifier.height(AppSpacing.Md))
                val hairline = with(LocalDensity.current) { (1f / density).dp }
                HorizontalDivider(thickness = hairline, color = Divider)
                Spacer(Modifier.height(AppSpacing.Md))

                // 教室 / 老师 / 备注统一成图标 + 值的一行：不再重复写两个小字标签，
                // 重要程度只靠色阶和字重区分——教室主色，老师 / 备注次级色。
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm)) {
                    location?.let { value ->
                        DetailRow(
                            icon = AppIcons.MapPin,
                            label = "教室",
                            value = value,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = AppType.Body,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextPrimary,
                            ),
                        )
                    }
                    teacher?.let { value ->
                        DetailRow(
                            icon = AppIcons.User,
                            label = "老师",
                            value = value,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = AppType.Body,
                                lineHeight = 20.sp,
                                color = TextSecondary,
                            ),
                        )
                    }
                    note?.let { value ->
                        DetailRow(
                            icon = AppIcons.Note,
                            label = "备注",
                            value = value,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = AppType.BodySmall,
                                lineHeight = 18.sp,
                                color = TextSecondary,
                            ),
                        )
                    }
                    hint?.let { value ->
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = AppType.Footnote,
                                lineHeight = 18.sp,
                                color = TextSecondary,
                            ),
                        )
                    }
                }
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
    val radius = AppRadius.Card
    val shape = RoundedCornerShape(radius)
    // 颜色要在 Composable 作用域取，drawWithCache 的 CacheDrawScope 不是 Composable 上下文。
    val cardColor = MaterialTheme.colorScheme.surface
    val dividerColor = Divider
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .drawWithCache {
                // 卡片轮廓、色带面积、布尔运算结果都只跟尺寸与圆角有关，缓存在这一层：
                // 面板展开/收起的每一帧不再重建 Path、android.graphics.Paint 和 getFillPath。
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
                val barArea = courseBarArea(density = this, size = size, cornerRadius = r)
                // 白底——把色带覆盖的区域减掉再画。
                // 白底和色带贴着同一条圆角边界时，抗锯齿会让边界像素里残留一半白，
                // 色带叠上去就成了一圈浅色亮边（弯尾拐弯处最明显）。减掉之后边界像素里
                // 只剩色带和背景，收尾是干净的深色。
                val cardWithoutBar = Path.combine(PathOperation.Difference, cardPath, barArea)
                val borderWidth = 1.dp.toPx()
                onDrawBehind {
                    // 1) 卡片白底（已挖掉色带）
                    drawPath(path = cardWithoutBar, color = cardColor)
                    // 2) 1dp 灰描边（贴着裁切边界画，正好被 clip 裁成内半圈）
                    drawRect(
                        color = dividerColor,
                        style = Stroke(width = borderWidth),
                    )
                    // 3) 课程色带：中间一段贴左边缘笔直走，两端各接一段半径比卡片圆角更大的弧。
                    //    弧比圆角平缓，色带从直段末端起就一点点往卡片外偏，被卡片自己的圆角
                    //    裁得越来越细，最后收成尖消失在边界上——纯几何，不用透明度。
                    //    画在灰描边之上，盖住左侧那段灰边。
                    drawPath(path = barArea, color = tone.ink)
                }
            },
    ) {
        Column(content = content)
    }
}

/** 详情卡右上角编辑入口：40dp 点击区，20dp 铅笔图标。 */
private val EditActionSize = 40.dp
private val EditIconSize = 20.dp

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
private fun courseBarArea(density: Density, size: Size, cornerRadius: Float): Path {
    // 宽度取整像素：5dp 在某些密度下是 17.5px，内缘正好压在半个像素上，
    // 抗锯齿会把那条边抹成一条淡色细线（看着像白边）。取整后边缘就干净了。
    val barWidth = with(density) { BarWidth.toPx().roundToInt().toFloat() }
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

/** 多段课的教室 / 老师可能不一样：去重后换行列出，别只显示第一段；全空时返回空串。 */
private fun joinedValues(values: List<String>): String =
    values.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("\n")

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
 * 周次展示文案：把 [WeekExpression.format] 的「3-5,7-9周」写成「第3-5周｜第7-9周」，
 * 「13周」写成「第13周」，「1-16周(单)」写成「第1-16周(单)」。非本周的卡才用。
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

/**
 * 详情卡右上角的编辑入口：40dp 点击区、20dp 铅笔图标，按下用整页同款灰块。
 *
 * 只负责跳到整门课详情，不在卡片里直接改：卡片仍然是一张「看」的卡，
 * 编辑 / 删除在详情页统一做。
 */
@Composable
private fun EditCourseAction(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(EditActionSize)
            .clip(RoundedCornerShape(AppRadius.Media))
            .clickable(
                interactionSource = null,
                indication = pressHighlight(RowPressed),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = AppIcons.Edit,
            contentDescription = "编辑课程",
            tint = TextSecondary,
            modifier = Modifier.size(EditIconSize),
        )
    }
}

/**
 * 详情行：图标 + 值。
 *
 * 标签只留给无障碍（[label]），界面上不再重复写「教室 / 老师」两个小字；
 * 重要程度靠 [style] 的色阶与字重分层：教室用主色，老师 / 备注用次级色。
 */
@Composable
private fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String,
    style: TextStyle,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = TextSecondary,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(AppSpacing.Sm))
        Text(
            text = value,
            style = style,
            modifier = Modifier.weight(1f),
        )
    }
}
