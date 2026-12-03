package com.hischedule.app.domain

/** 一条冲突：撞上的那门课，以及真正重叠的周次（用来告诉用户「哪几周撞了」）。 */
data class CourseConflict(
    val course: Course,
    val weeks: Set<Int>,
)

/**
 * 找出与「星期 [dayOfWeek]、第 [startPeriod]–[endPeriod] 节、[weeks] 这些周」重叠的已有课程。
 *
 * 三重判定缺一不可：
 * 1. 同一天 —— 不同星期永远不冲突；
 * 2. 节次区间相交 —— `start > to || end < from` 就是完全错开；
 * 3. 周次集合有交集 —— 「1-8 周」和「9-16 周」同一时间是两门不同的课，不该报冲突。
 *
 * [excludeId] / [excludeIds] 用于修改课程：自己和自己的时段永远不算冲突。
 * 同一门课可能有多段（单周一条、双周一条、多次导入）：按课名合成一条，周次取并集。
 */
fun findCourseConflicts(
    courses: List<Course>,
    dayOfWeek: Int,
    startPeriod: Int,
    endPeriod: Int,
    weeks: Set<Int>,
    totalWeeks: Int,
    excludeId: Long? = null,
    excludeIds: Set<Long> = emptySet(),
): List<CourseConflict> {
    if (weeks.isEmpty()) return emptyList()
    val from = minOf(startPeriod, endPeriod)
    val to = maxOf(startPeriod, endPeriod)

    return courses.mapNotNull { course ->
        if (course.id != 0L && (course.id == excludeId || course.id in excludeIds)) return@mapNotNull null
        if (course.dayOfWeek != dayOfWeek) return@mapNotNull null
        if (course.startPeriod > to || course.endPeriod < from) return@mapNotNull null

        val overlap = WeekExpression.parse(course.weeksExpr, totalWeeks).intersect(weeks)
        if (overlap.isEmpty()) null else CourseConflict(course, overlap)
    }
        // 同名课就是同一门课（单周一条、双周一条）：合一条报出去，周次取并集。
        // 不然冲突卡里会把同一门课列两三遍，看起来像三门课撞了。
        .groupBy { it.course.name }
        .map { (_, list) ->
            CourseConflict(list.first().course, list.flatMap { it.weeks }.toSet())
        }
}
