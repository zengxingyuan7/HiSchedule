package com.hischedule.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.TabularDigits
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.CardDivider
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.DimmedCourseTone
import com.hischedule.app.ui.theme.RowPressed
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.courseTone
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.confirmationHint

private val WEEKDAYS_FULL = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 一个时段：星期、节次（钟点 v4 定稿不展示）。 */
private data class TimeSlot(
    val day: String,
    val periods: String,
) {
    /**
     * 副题行开头的文字：「周二 · 第3-4节」「周二 · 第5节」（2026-12-22 方案 A）。
     * 「第」一律保留：单节剥成「5节」是裸数字没量词引导；且全 App 节次写法都带「第」
     * （新建课程「周一 第1-2节」、异动、读屏），详情面板是唯一剥「第」的地方，
     * 改回来对齐全局词汇表。间隔点与设计稿注释「周二 · 第3-4节」一致。
     */
    val periodLabel: String get() = "$day · $periods"
}

/**
 * 课程详情：贴底玻璃面板（2026-12-22 改版，v4 设计稿定稿）。
 *
 * **载体变了**：之前是独立 `Dialog` 窗口 + 居中悬浮卡 + dock 上方玻璃关闭圆钮；
 * 现在迁入 [GlassSheetHost]（`AppRoot` 的 `GlassSheetOverlay` 宿主绘制），
 * 玻璃能真采样身后的课表——这也是 `UI_STYLE.md` §6.2 挂账技术债的清账。
 * 形态是**贴底 sheet**（[GlassSheetCard] `connectedToBottom`）：零留缝、只圆上角、
 * 顶部抓柄（[SheetGrabber]），抓柄 / 下拉关闭 / 点遮罩 / 系统返回四个出口同走
 * [onDismiss]（HIG `sheets.md › Mobile`：grabber 属于贴底可拖面板；
 * `modality.md › Best practices`：模态要有明显出口）。
 *
 * **内容结构**（v4）：
 * - 标题行：课名 `AppType.Hero`(22sp) 加粗 + 课程色 8dp 圆点；尾缘「编辑」Accent 文字
 *   按钮（唯一出口动作，跳整门课详情；删除仍在那一页做，卡片本身不直接改）。
 * - 副题行：本周课只写「周二 · 第3-4节」——你在第几周看课表，页面上方已写明，
 *   卡片再报周次是复述；**非本周课**（整组都不在本周）才在副题最前写全部周次区间
 *   「第1-16周(单) · 周二 · 第3-4节」，课名后挂「非本周」描边小签、圆点转灰。
 * - 详情行：教室 / 老师 / 备注（+ 确认提示）直接坐在玻璃上；组内部的行与行只靠
 *   留白分层，**分割线只画在两门课之间**（组与组之间，通栏发丝线 `CardDivider`）；
 *   不铺第二层「面」（glass on glass 禁止）。
 * - 多门课同格：同名合一张内容组、不同名各占一组，组间留白分隔，不画线。
 *
 * **卡片只讲那一周**：教室 / 老师 / 备注只取 [currentWeekIds] 里的行（按周次换教室、
 * 换老师的课只显示这一周的地点）；周次上下文见副题行说明。
 */
@Composable
fun CourseDetailSheet(
    // 「点课」这个动作的序号（调用方每次点课 +1）：effect 的第一 key。
    // 面板开着时再点课格，点到的其实是遮罩（关闭面板），课后内容不变；
    // 用户紧接着再点同一门课时，courses 等状态写入因结构相等不触发重组，
    // 只看内容的 effect 会把这次点击整个吞掉——面板永远弹不出来。
    // 序号保证「再点一次」永远是新事件。
    tapSeq: Int,
    courses: List<Course>,
    semester: Semester?,
    periodTimes: List<PeriodTime> = DEFAULT_PERIOD_TIMES,
    // 课程配色，和课表格子共用同一份，保证面板和格子对得上；缺省时按课名稳定取色。
    toneMap: Map<String, CourseTone> = emptyMap(),
    // 这叠课里哪些行是「这一周不上」的：同一格可能同时压着本周课和其他周的非本周课，
    // 所以按行判断，逐组决定要不要「非本周」小签，不再整叠一个状态。
    otherWeekIds: Set<Long> = emptySet(),
    // 当前这一周真正在上的行 id（就是课表上画出来的那些）。
    // 教室 / 老师 / 备注只认这些行：同一门课同一格按周次换教室、换老师时，
    // 别的周次的地点不该出现在本周的面板里。
    // 为空（或点的本来就是非本周灰块）时退回用整组行。
    currentWeekIds: Set<Long> = emptySet(),
    // 右上角编辑入口：传整门课里任意一行即可，调用方跳转到整门课详情。
    onEdit: (Course) -> Unit,
    onDismiss: () -> Unit,
) {
    val host = LocalGlassSheetHost.current ?: return

    // 点开就 show 一张面板；关闭即丢弃（打开即初始化、关掉即扔的一次性对象）。
    // 宿主保证同一时刻只有一张：开着时再点另一门课，后开的替换先开的，
    // 内容直接换、入场动画不重播——和旧版「换内容不重播进场」的行为一致。
    // key 必须带 [tapSeq]：见参数注释，「再点一次同一门课」是内容不变的合法新事件。
    LaunchedEffect(tapSeq, courses, otherWeekIds, currentWeekIds) {
        if (courses.isNotEmpty()) {
            host.show { close ->
                CourseDetailContent(
                    courses = courses,
                    semester = semester,
                    periodTimes = periodTimes,
                    toneMap = toneMap,
                    otherWeekIds = otherWeekIds,
                    currentWeekIds = currentWeekIds,
                    onEdit = { course ->
                        // 先收面板再跳页：面板退场动画（180ms）和新页面进场并行，
                        // 面板不会停在新页面上方（与 ConfirmSheet.confirm 同一条次序）。
                        close()
                        onEdit(course)
                    },
                    onDismiss = close,
                )
            }
        } else {
            // 调用方清空选中态 = 关面板；retained 快照由宿主自己留，退场动画播完才丢。
            if (host.sheet != null) host.dismiss()
        }
    }
}

/**
 * 面板内容：贴底玻璃 sheet + 标题 / 副题 / 详情行。
 *
 * 由 [CourseDetailSheet] 在 `host.show { }` 里组合；关闭统一走 [onDismiss]
 * （抓柄下拉、点遮罩、系统返回由宿主接，编辑走 `onEdit` 里先 close 再跳）。
 */
@Composable
private fun CourseDetailContent(
    courses: List<Course>,
    semester: Semester?,
    periodTimes: List<PeriodTime>,
    toneMap: Map<String, CourseTone>,
    otherWeekIds: Set<Long>,
    currentWeekIds: Set<Long>,
    onEdit: (Course) -> Unit,
    onDismiss: () -> Unit,
) {
    GlassSheet(
        title = "",
        onDismiss = onDismiss,
        // 面板自带抓柄 + 贴底；标题区由内容自己画（课程卡有自己的标题层级，
        // 不用 GlassSheet 的居中标题 + 取消 / 确定按钮那套壳）。
        confirmText = null,
        cancelText = null,
        connectedToBottom = true,
    ) {
        // 内容区可滚（M4）：横屏 / 宽屏下面板被 GlassSheetCard 限高，多组详情放不下时在这里
        // 纵向滚动。weight(fill = false) 让它只占内容实际需要的高度、超出才滚动，竖屏观感不变；
        // 滚动区不接 LocalSheetDrag，下拉关闭仍只挂在抓柄 + 标题区，滑详情不会误关面板。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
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

/**
 * 课程详情的**纯内容体**（不含玻璃壳、不含滚动）：标题 / 副题 / 详情行 + 组间发丝线。
 *
 * 两处复用（M4-c）：
 * - 单栏：由 [CourseDetailContent] 包进贴底玻璃面板；
 * - 双栏（≥1000dp）：直接铺在课表右侧的详情栏里——那里已经是一块实色面板，
 *   不再叠第二层玻璃（遵守「玻璃里不叠玻璃」）。
 *
 * 滚动由调用方决定：面板里要 `weight + verticalScroll`，右栏自己 `verticalScroll`。
 */
@Composable
fun CourseDetailBody(
    courses: List<Course>,
    semester: Semester?,
    periodTimes: List<PeriodTime> = DEFAULT_PERIOD_TIMES,
    toneMap: Map<String, CourseTone> = emptyMap(),
    otherWeekIds: Set<Long> = emptySet(),
    currentWeekIds: Set<Long> = emptySet(),
    onEdit: (Course) -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalWeeks = semester?.totalWeeks ?: DEFAULT_SEMESTER_WEEKS

    // 按课名分组：同名课就是同一门课，一组说清全部；不同名才各自成组。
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

    Column(modifier = modifier.fillMaxWidth()) {
        groups.forEachIndexed { index, group ->
            // 分割线只在「两门课之间」：组与组之间画一条发丝线，组内部不画。
            if (index > 0) {
                Spacer(Modifier.height(AppSpacing.Xl))
                CourseGroupHairline()
                Spacer(Modifier.height(AppSpacing.Xl))
            }
            // 一组只讲一门课：它的行全都不在本周，才算「非本周」组。
            // 同格既压着本周课、又压着别的周的非本周课时，两组各自说各自的状态。
            val groupOtherWeek = group.courses.all { it.id in otherWeekIds }
            CourseDetailSection(
                group = group,
                totalWeeks = totalWeeks,
                periodTimes = periodTimes,
                // 同一门课的圆点取和课表格子一样的色；非本周统一用灰调。
                tone = if (groupOtherWeek) DimmedCourseTone
                       else toneMap[group.name] ?: courseTone(group.name, CourseTones),
                isOtherWeek = groupOtherWeek,
                currentWeekIds = currentWeekIds,
                onEdit = onEdit,
            )
        }
    }
}

/** 一组对应的「一门课」：同名课程的全部行，点中的那段排第一。 */
private class CourseGroup(
    val name: String,
    val courses: List<Course>,
)

/**
 * 单组课程内容：课名 + 「非本周」签 + 副题行 + 详情行。
 *
 * 副题行的周次策略（v3/v4 定稿）：本周课不写周次（页面上方已写明，写出来是复述）；
 * 非本周课在副题最前写这门课的**全部周次**——那一节这周本来就不上，
 * 用户要的是「它到底哪些周上」。
 */
@Composable
private fun CourseDetailSection(
    group: CourseGroup,
    totalWeeks: Int,
    periodTimes: List<PeriodTime>,
    tone: CourseTone,
    isOtherWeek: Boolean,
    currentWeekIds: Set<Long>,
    onEdit: (Course) -> Unit,
) {
    // 只讲这一周：这一周真上的行（非本周灰块没有本周行，退回整组）。
    // 教室 / 老师 / 备注一律只取这几行，不再退回同格其它行（单周 / 双周另一条）——
    // 面板说的是「这一节课」，不是「这门课平均长什么样」。
    val detailRows = if (isOtherWeek || currentWeekIds.isEmpty()) {
        group.courses
    } else {
        group.courses.filter { it.id in currentWeekIds }.ifEmpty { group.courses }
    }
    fun pick(field: (Course) -> String): String? =
        joinedValues(detailRows.map(field)).ifBlank { null }

    // 时段按时段拆开：同一段（同一天、同样节次）的多行先合并——
    // 单周一条、双周一条本来就是同一段。钟点（10:00–11:40）v4 定稿不展示。
    val timeSlots = group.courses
        .map { course ->
            TimeSlot(
                day = WEEKDAYS_FULL.getOrElse(course.dayOfWeek - 1) { "—" },
                periods = periodText(course),
            )
        }
        .distinctBy { it.day to it.periods }

    Column(modifier = Modifier.fillMaxWidth()) {
        // 标题行：课程色圆点 + 课名（Hero 22sp 加粗）+「非本周」签；尾缘「编辑」。
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp) // 与 Hero 行高对齐：圆点随首行文字的中轴。
                        .size(DotSize)
                        .clip(RoundedCornerShape(DotSize / 2))
                        .background(tone.ink),
                )
                Spacer(Modifier.width(AppSpacing.Sm))
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = AppType.Hero,
                        lineHeight = 28.sp,
                        letterSpacing = 0.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isOtherWeek) {
                    Spacer(Modifier.width(AppSpacing.Sm))
                    OtherWeekTag()
                }
            }
            Spacer(Modifier.width(AppSpacing.Xs))
            EditCourseAction(onClick = { onEdit(group.courses.first()) })
        }

        // 副题行：星期 + 节次（非本周课前置全部周次区间）。一个时段一行，
        // 多段课逐行排；等宽数字让「第3-4节」的短横在多行间上下对齐。
        // 颜色升为墨色 + Medium（2026-12-22 方案一）：时间不是辅助信息——点开面板
        // 问的就是「几点在哪上」，压灰等于把主角当脚注。课名 → 时间 → 地点/老师
        // 读成一条墨色主线，性质 / 确认提示仍留灰阶当上下文。
        timeSlots.forEach { slot ->
            Spacer(Modifier.height(if (slot === timeSlots.first()) AppSpacing.Xs else 2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(DotSize + AppSpacing.Sm))
                Text(
                    text = if (isOtherWeek) weeksPrefix(group, totalWeeks) + slot.periodLabel
                           else slot.periodLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = AppType.BodySmall,
                        lineHeight = 18.sp,
                        fontFeatureSettings = TabularDigits,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                    ),
                )
            }
        }

        // 性质并进详情行上方的一行小字：它是「这门课的上下文」，不单独占一枚标签。
        // 缩进对齐基准线 16dp（2026-12-22 方案 5a）：组内所有内容行统一挂在
        // 「圆点 8dp + 间距 8dp」的组合值上——课名圆点独属标题，其余左缘一条线。
        val nature = (detailRows + group.courses)
            .firstNotNullOfOrNull { it.nature.takeIf(String::isNotBlank) }
        val location = pick { it.location }
        val teacher = pick { it.teacher }
        val note = detailRows.firstNotNullOfOrNull { it.note.takeIf(String::isNotBlank) }
        val hint = detailRows.firstNotNullOfOrNull { it.confirmationHint() }

        val detailEntries = buildList {
            location?.let { add(DetailEntry(AppIcons.MapPin, "教室", it)) }
            teacher?.let { add(DetailEntry(AppIcons.User, "老师", it)) }
            note?.let { add(DetailEntry(AppIcons.Note, "备注", it)) }
        }

        nature?.let {
            Spacer(Modifier.height(AppSpacing.Md))
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = AppType.BodySmall,
                    lineHeight = 18.sp,
                    color = TextSecondary,
                ),
                modifier = Modifier.padding(start = DetailIndent),
            )
        }

        // 分割线只出现在「两门课之间」（组与组之间，见 CourseDetailContent）；
        // 一组内部的标题 / 副题 / 详情行之间只靠留白分层，不再画线。
        if (detailEntries.isNotEmpty()) {
            Spacer(Modifier.height(AppSpacing.Md))
            detailEntries.forEachIndexed { index, entry ->
                if (index > 0) Spacer(Modifier.height(AppSpacing.Md))
                DetailRow(entry)
            }
        }

        hint?.let {
            Spacer(Modifier.height(AppSpacing.Sm))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = AppType.Footnote,
                    lineHeight = 18.sp,
                    color = TextSecondary,
                ),
                modifier = Modifier.padding(start = DetailIndent),
            )
        }
    }
}

/** 非本周组副题最前的周次区间：「第1-16周(单) · 」。 */
private fun weeksPrefix(group: CourseGroup, totalWeeks: Int): String {
    val shown = WeekExpression.format(
        group.courses.flatMap { WeekExpression.parse(it.weeksExpr, totalWeeks) }.toSet(),
        totalWeeks,
    )
    if (shown.isBlank()) return ""
    // 「3-5,7-9周」→「第3-5周｜第7-9周」；尾部再接「 · 」与星期节次相连。
    val parts = shown.removeSuffix("周")
        .split(",")
        .filter(String::isNotBlank)
        .joinToString("｜") { part ->
            if ("(" in part) "第${part.substringBefore("(")}周${part.substringAfter("(")}"
            else "第${part}周"
        }
    return "$parts · "
}

/** 「非本周」描边小签：玻璃上不再多一层「面」，只画一圈边。
 *  字色随副题升墨（2026-12-22 方案一）：墨色副题旁灰签会读成漏改。
 *  字号 [AppType.Caption]（2026-12-23 R2：原 10sp 低于 HIG 最小 11pt）。 */
@Composable
private fun OtherWeekTag() {
    Text(
        text = "非本周",
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = AppType.Caption,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
        ),
        modifier = Modifier
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(AppRadius.Tag),
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** 课程色圆点直径：8dp，与设计稿一致。 */
private val DotSize = 8.dp

/**
 * 组内缩进基准线：16dp。副题行的既有缩进（圆点 8dp + Sm 8dp）定为全组基准——
 * 副题 / 性质 / 确认提示直接挂线，详情行图标挂线、文字留在图标后的第二列（方案 5a）。
 * 数值上等于 AppSpacing.Lg，但语义是「详情组的对齐线」，不拿间距 token 顶替语义。
 */
private val DetailIndent = DotSize + AppSpacing.Sm

/** 一条详情行：图标 + 值。标签只留给无障碍，界面上不重复写字。 */
private class DetailEntry(
    val icon: ImageVector,
    val label: String,
    val value: String,
)

/** 详情行：18dp 描边图标 + 值。三行同一档：值 TextPrimary、图标 TextSecondary，
 *  地点不再单独加深（用户 2026-12-22：与老师同等级）。
 *  图标挂在 16dp 缩进基准线上（方案 5a），文字维持「图标 + 10dp」的第二列——
 *  多段课的地点 / 老师换行列出时能竖着对齐。 */
@Composable
private fun DetailRow(entry: DetailEntry) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = DetailIndent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = entry.icon,
            contentDescription = entry.label,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(AppSpacing.Sm + 2.dp))
        Text(
            text = entry.value,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = AppType.RowTitle,
                lineHeight = 20.sp,
                color = TextPrimary,
            ),
        )
    }
}

/**
 * 组间发丝线（只在「两门课之间」画）：按 1 物理像素算（不是写死的 1dp——
 * 密度 3.x 上 1dp 会被画成 3 像素），通栏不缩进——它是分隔两门课的界线，
 * 不是组内某一行的归属。
 */
@Composable
private fun CourseGroupHairline() {
    val hairline = with(LocalDensity.current) { (1f / density).dp }
    HorizontalDivider(
        thickness = hairline,
        color = CardDivider,
    )
}

/** 星期节次：一节写「第3节」，连堂写「第3-4节」。 */
private fun periodText(course: Course): String =
    if (course.startPeriod == course.endPeriod) {
        "第${course.startPeriod}节"
    } else {
        "第${course.startPeriod}-${course.endPeriod}节"
    }

/** 多段课的教室 / 老师可能不一样：去重后换行列出，别只显示第一段；全空时返回空串。 */
private fun joinedValues(values: List<String>): String =
    values.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("\n")

/**
 * 详情组排序：周次早的排上面（取表达式里的最早一周，没写周次的按兜底全周算，
 * 最早第 1 周）；周次相同的按起始节次先后，再按结束节次。
 */
internal fun sortCoursesForDetail(courses: List<Course>, totalWeeks: Int): List<Course> =
    courses.sortedWith(
        compareBy<Course> {
            WeekExpression.parse(it.weeksExpr, totalWeeks).minOrNull() ?: Int.MAX_VALUE
        }.thenBy { it.startPeriod }.thenBy { it.endPeriod },
    )

/**
 * 详情面板右上角的编辑入口：44dp 点击区、22dp 铅笔图标，按下用整页同款灰块。
 * 尺寸对齐 HIG 控件默认 44×44（accessibility.md › Mobility，R3，2026-12-23）。
 *
 * 只负责跳到整门课详情，不在面板里直接改：面板仍然是一张「看」的面板，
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

private val EditActionSize = 44.dp
private val EditIconSize = 22.dp
