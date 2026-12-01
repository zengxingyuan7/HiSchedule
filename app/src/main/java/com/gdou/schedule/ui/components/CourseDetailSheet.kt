package com.gdou.schedule.ui.components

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gdou.schedule.domain.Course
import com.gdou.schedule.domain.DEFAULT_PERIOD_TIMES
import com.gdou.schedule.domain.PeriodTime
import com.gdou.schedule.domain.Semester
import com.gdou.schedule.domain.WeekExpression
import com.gdou.schedule.domain.confirmationHint
import com.gdou.schedule.ui.theme.Divider
import com.gdou.schedule.ui.theme.InteractionInk
import com.gdou.schedule.ui.theme.TextPrimary
import com.gdou.schedule.ui.theme.TextSecondary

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
 * 版式：首行「（非本周标签）课名 + 修改」→ 性质 → 三个信息块（星期节次 / 周次 / 钟点）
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
 * [courses] 是「同一格里的课」：课时撞在一起时课表里两块叠着，点一下只能点到上面那块，
 * 所以把整叠都传进来，一门课一张卡，谁都不藏着。
 */
@Composable
fun CourseDetailSheet(
    courses: List<Course>,
    semester: Semester?,
    periodTimes: List<PeriodTime> = DEFAULT_PERIOD_TIMES,
    // 点到的这叠课是否都是「非本周」的灰块。
    isOtherWeek: Boolean = false,
    // 右上角「修改」：把当前这门课交给上层去开课程详情页。
    onEdit: (Course) -> Unit = {},
    onDismiss: () -> Unit,
) {
    if (courses.isEmpty()) return
    val totalWeeks = semester?.totalWeeks ?: 20
    val multiple = courses.size > 1

    // 卡片排序：周次早的排上面；周次相同的按起始节次先后。
    val sortedCourses = remember(courses, totalWeeks) {
        sortCoursesForDetail(courses, totalWeeks)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp, vertical = 24.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                // 两张卡加起来会超一屏，整叠一起滚，不各自滚。
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            sortedCourses.forEachIndexed { index, course ->
                CourseDetailCard(
                    course = course,
                    totalWeeks = totalWeeks,
                    periodTimes = periodTimes,
                    isOtherWeek = isOtherWeek,
                    // 第一张是点中的那门课，从第二张起挂个暖色小标，点明「同时间还有一门」。
                    tag = if (multiple && index > 0) "同一时间的另一门课" else null,
                    onEdit = onEdit,
                )
            }
        }
    }
}

/** 单张课程卡：课名与「修改」同一行，非本周课时课名前挂黑底白字小标。 */
@Composable
private fun CourseDetailCard(
    course: Course,
    totalWeeks: Int,
    periodTimes: List<PeriodTime>,
    isOtherWeek: Boolean,
    tag: String?,
    onEdit: (Course) -> Unit,
) {
    val weeks = WeekExpression.display(course.weeksExpr, totalWeeks)
    val weekday = WEEKDAYS_FULL.getOrElse(course.dayOfWeek - 1) { "—" }
    val period = if (course.startPeriod == course.endPeriod) {
        "第${course.startPeriod}节"
    } else {
        "第${course.startPeriod}-${course.endPeriod}节"
    }
    // 上下课钟点来自当前作息表；作息里没有这两节时就不显示这段。
    val clock = run {
        val start = periodTimes.firstOrNull { it.period == course.startPeriod }?.start
        val end = periodTimes.firstOrNull { it.period == course.endPeriod }?.end
        if (start == null || end == null) null
        else "${start.toString().take(5)}–${end.toString().take(5)}"
    }
    // 时间行：星期｜节次｜钟点，缺哪段就少写哪段。
    val timeLine = listOfNotNull(
        weekday,
        period,
        clock,
    ).joinToString("｜")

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
                    text = course.name,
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
                EditPill(onClick = { onEdit(course) })
            }
            if (course.nature.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = TileBg,
                    contentColor = TextSecondary,
                ) {
                    Text(
                        text = course.nature,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        letterSpacing = 0.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }

            // 周次独立成行：课名下面深色一行，写成「第3-5周｜第7-9周」，
            // 不再和星期节次、钟点挤成一排灰胶囊。
            if (weeks.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = weeksText(weeks),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 14.sp,
                    letterSpacing = 0.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(7.dp))
            Text(
                text = timeLine,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.5.sp,
                letterSpacing = 0.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(14.dp))

            DetailLine(
                icon = Icons.Outlined.Place,
                label = "教室",
                value = course.location.ifBlank { "未填写" },
            )
            Spacer(Modifier.height(10.dp))
            DetailLine(
                icon = Icons.Outlined.Person,
                label = "老师",
                value = course.teacher.ifBlank { "未填写" },
            )

            if (course.note.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                DetailLine(
                    icon = Icons.Outlined.StickyNote2,
                    label = "备注",
                    value = course.note,
                )
            }

            course.confirmationHint()?.let { hint ->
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
