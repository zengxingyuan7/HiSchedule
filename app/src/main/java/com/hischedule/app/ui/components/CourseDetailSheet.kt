package com.hischedule.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.confirmationHint
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

private val WEEKDAYS_FULL = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/* 黑白灰：卡片里除了黑、白、中性灰不再出现第二种颜色。 */
/** 信息块底色：比卡片白沉一档的浅灰。 */
private val TileBg = Color(0xFFF3F4F6)
/** 图标、标签这类次要信息：中灰。 */
private val MutedGray = Color(0xFF8E949D)
/** 提示语：更淡的一档灰。 */
private val HintGray = Color(0xFFA8AEB7)

/** 冲突小标的浅暖底与字色，和添加课程页的冲突提醒是同一套。 */
private val ConflictTagBg = Color(0xFFFDF4E3)
private val ConflictTagInk = Color(0xFF8A5B12)

/**
 * 课程详情卡。
 *
 * 版式：首行「（非本周标签）课名 + 修改」→ 性质 → 周次 → 时段（可多行）
 * → 分隔线 → 教室、老师、备注三行带图标的明细。
 *
 * 这里只看不删：删除整门课、删某个时段都在「课程详情」页里做（参考添加课程界面的
 * 时段列表，每段数据完整展示、逐段可删），卡片上不放删除按钮，避免手滑。
 *
 * [isOtherWeek] 为 true 时课名前挂黑底白字「非本周」小标——开着「显示非本周课程」时
 * 点到的灰块就是这种，得让用户知道这门课这周不上。
 *
 * 配色是纯黑白灰：卡片白底、标题近黑、修改是黑底白字胶囊、信息块浅灰底 + 深灰字，
 * 次要信息（图标 / 标签 / 提示）用中灰压下去。不取这门课的课程色——
 * 课程色只留给课表格子，详情卡保持中性，长文字读起来更稳。
 *
 * [courses] 只能是「点中的那一个时段」的行：可能混着同一门课的多行（单周一条、双周一条，
 * 或导入时同一格重复的两条），同名就合到一张卡里，周次取并集，时段写这一格的那一段。
 * 课名不同的才算「同一时间的另一门课」，各占一张卡。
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
    // 点到的这叠课是否都是「非本周」的灰块。
    isOtherWeek: Boolean = false,
    // 当前这一周真正在上的行 id（就是课表上画出来的那些）。
    // 教室 / 老师 / 备注只认这些行：同一门课同一格按周次换教室、换老师时，
    // 别的周次的地点不该出现在本周的卡片里。
    // 为空（或点的本来就是非本周灰块）时退回用整组行。
    currentWeekIds: Set<Long> = emptySet(),
    // 右上角「修改」：把当前这门课交给上层去开课程详情页。
    onEdit: (Course) -> Unit = {},
    onDismiss: () -> Unit,
) {
    if (courses.isEmpty()) return
    val totalWeeks = semester?.totalWeeks ?: DEFAULT_SEMESTER_WEEKS

    // 按课名分组：同名课就是同一门课，一张卡说清全部；不同名才各自成卡。
    // 组序沿用传入顺序，点中的那门天然排第一。
    val groups = remember(courses, totalWeeks) {
        val byName = LinkedHashMap<String, MutableList<Course>>()
        courses.forEach { byName.getOrPut(it.name) { mutableListOf() }.add(it) }
        byName.values.map { rows ->
            CourseGroup(
                name = rows.first().name,
                // 点中的那段排第一，其余按时段先后。
                courses = rows.take(1) + sortCoursesForDetail(rows.drop(1), totalWeeks),
            )
        }
    }
    val multiple = groups.size > 1

    // 高度按屏幕比例给：三门课撞一起时整叠能滚到底，不再被切在半空。
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.84f).dp

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                // 整叠一起滚，不各自滚。
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            groups.forEachIndexed { index, group ->
                CourseDetailCard(
                    group = group,
                    totalWeeks = totalWeeks,
                    periodTimes = periodTimes,
                    isOtherWeek = isOtherWeek,
                    currentWeekIds = currentWeekIds,
                    // 第一张是点中的那门课，从第二张起挂个暖色小标，点明「同时间还有别的课」。
                    tag = if (multiple && index > 0) "同一时间的另一门课" else null,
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

/** 单张课程卡：课名与「修改」同一行，非本周课时课名前挂黑底白字小标。 */
@Composable
private fun CourseDetailCard(
    group: CourseGroup,
    totalWeeks: Int,
    periodTimes: List<PeriodTime>,
    isOtherWeek: Boolean,
    currentWeekIds: Set<Long>,
    tag: String?,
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
    // 时段行：星期｜节次｜钟点。同一段（同一天、同样的节次和钟点）的多行先合并成一行——
    // 单周一条、双周一条本来就是同一段，分开写会变成两行一模一样的时间。
    // 一段时周次已在上面写全，行尾不补；多段时每段一行，这一段自己的周次和整门课不一样
    // 才在行尾补上（典型就是单周 / 双周），不然并集会把差异盖掉。
    val timeRows = group.courses
        .map { course ->
            course to listOfNotNull(
                WEEKDAYS_FULL.getOrElse(course.dayOfWeek - 1) { "—" },
                periodText(course),
                clockText(course, periodTimes),
            ).joinToString("｜")
        }
        .distinctBy { it.second }
    val singleSlot = timeRows.size == 1
    val timeLines = timeRows.map { (course, line) ->
        val own = WeekExpression.format(
            WeekExpression.parse(course.weeksExpr, totalWeeks),
            totalWeeks,
        )
        if (!singleSlot && own.isNotBlank() && own != weeksShown) {
            "$line · ${weeksText(own)}"
        } else {
            line
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Divider, RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        // 与 app 里其它卡片同一支白（colorScheme.surface），不另造纯白。
        color = MaterialTheme.colorScheme.surface,
        contentColor = TextPrimary,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            // 一行装下「非本周 / 叠课小标 + 课名 + 修改」：课名占满剩余宽度，可换行，
            // 修改胶囊垂直居中挂在行尾——不再单独占一行「课程详情」标签。
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isOtherWeek) {
                    OtherWeekTag()
                    Spacer(Modifier.width(8.dp))
                } else if (tag != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ConflictTagBg,
                        contentColor = ConflictTagInk,
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            letterSpacing = 0.sp,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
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
                    modifier = Modifier.weight(1f),
                )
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

            // 周次独立成行：课名下面深色一行，写成「第3-5周｜第7-9周」，
            // 不再和星期节次、钟点挤成一排灰胶囊。多段课的这里是全部周次的并集。
            if (weeksShown.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = weeksText(weeksShown),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 14.sp,
                    letterSpacing = 0.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            timeLines.forEach { line ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.5.sp,
                    letterSpacing = 0.sp,
                    lineHeight = 19.sp,
                    color = TextSecondary,
                )
            }

            Spacer(Modifier.height(14.dp))

            DetailLine(
                icon = Icons.Outlined.Place,
                label = "教室",
                value = pick { it.location },
            )
            Spacer(Modifier.height(10.dp))
            DetailLine(
                icon = Icons.Outlined.Person,
                label = "老师",
                value = pick { it.teacher },
            )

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

/** 多段课的教室 / 老师可能不一样：去重后并成一串，别只显示第一段。 */
private fun joinedValues(values: List<String>): String =
    values.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        .joinToString(" / ")
        .ifBlank { "未填写" }

/** 「非本周」小标：黑底白字胶囊，与「修改」同一套黑，提示这门课本周不上。 */
@Composable
private fun OtherWeekTag() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = InteractionInk,
        contentColor = Color.White,
    ) {
        Text(
            text = "非本周",
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            letterSpacing = 0.sp,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

/** 右上角的「修改」：黑底白字胶囊，是卡片里唯一的实心块，视线一眼能找到。 */
@Composable
private fun EditPill(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(percent = 50),
        color = InteractionInk,
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "修改",
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.5.sp,
                letterSpacing = 0.sp,
            )
        }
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
