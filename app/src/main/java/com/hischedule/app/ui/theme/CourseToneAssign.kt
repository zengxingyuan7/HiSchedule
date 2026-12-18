package com.hischedule.app.ui.theme

import com.hischedule.app.domain.Course
import com.hischedule.app.domain.WeekExpression

/**
 * 课程色号分配：按「课程创建先后」逐门挑第一个**不与已分配课程同屏**的色号。
 *
 * 「同屏」= 周次有交集。周表是七天一屏铺开的，翻到某一周时，那一周里有课的所有课程
 * 都同时在屏幕上；所以判别单位是「周」，不是「一个格子」。
 * 只在同一格才换色的话，一周里七门不同天的课会全部拿到 0 号色，整张表一片蓝
 * （2026-12-18 真机验证时踩到过，别再改回去）。
 *
 * 周次不相交的课允许同色：单周课与双周课轮流上同一节，任何一周只出现一门，
 * 永远不会同屏，没必要白占一个色号。
 *
 * 为什么不再用「index % 色板长度」：第 13 门课起必然与第 1 门同色，而 12 门课以上的学期
 * 恰恰是课表最密的那些；同色的两门课挨在一起时，颜色就完全失去识别作用。
 * 为什么也不用「课名哈希」：哈希不可控，八门课里撞两次很常见，而且改动课名会让颜色整体漂移。
 *
 * 无法解决时（12 色都被同周课程占满）退回顺序分配，结果不会比改之前更差。
 *
 * @param courses 当前学期的全部课程行（同一门课可能有多行：单周/双周/多个时段）。
 * @param totalWeeks 学期总周数，用来把周次表达式解析成位掩码。
 * @param paletteSize 色板容量（[AppColors.courseTones] 的长度）。
 * @return 课名 → 色号（`0 until paletteSize`）。课名为空的课程不进结果。
 */
fun assignCourseColorIndexes(
    courses: List<Course>,
    totalWeeks: Int,
    paletteSize: Int,
): Map<String, Int> {
    if (paletteSize <= 0) return emptyMap()
    // 创建顺序：id 只增，sortedBy(id) 就是「先建的课先排」。同一门课的多行合并成一条，
    // 否则单周/双周两条会被当成两门课各自发色。
    val order = courses.sortedBy { it.id }.map { it.name }.filter { it.isNotBlank() }.distinct()
    if (order.isEmpty()) return emptyMap()

    val occupancy = HashMap<String, OccupiedCourse>(order.size)
    for (course in courses) {
        if (course.name.isBlank()) continue
        val courseWeeks = weekMask(course.weeksExpr, totalWeeks)
        val occupied = occupancy.getOrPut(course.name) { OccupiedCourse(course.name) }
        // 同一门课的多行取周次并集：单周一条、双周一条，合起来才是它整学期占的周。
        occupied.weeks = occupied.weeks or courseWeeks
    }

    val result = LinkedHashMap<String, Int>(order.size)
    val assigned = ArrayList<OccupiedCourse>(order.size)
    for ((position, name) in order.withIndex()) {
        val current = occupancy[name]
        val banned = BooleanArray(paletteSize)
        if (current != null) {
            for (other in assigned) {
                if (!other.collidesWith(current)) continue
                val otherIndex = result[other.name] ?: continue
                banned[otherIndex] = true
            }
        }
        // 第一个没被「同周出现」的课程占用的色号；全被占满时退回顺序分配。
        result[name] = banned.indexOfFirst { !it }.takeIf { it >= 0 } ?: (position % paletteSize)
        if (current != null) assigned += current
    }
    return result
}

/** 课名 → 配色。与 [assignCourseColorIndexes] 同一口径，课表页 / 今日页 / 桌面挂件共用。 */
fun courseToneMap(
    courses: List<Course>,
    tones: List<CourseTone>,
    totalWeeks: Int,
): Map<String, CourseTone> {
    if (tones.isEmpty()) return emptyMap()
    return assignCourseColorIndexes(courses, totalWeeks, tones.size)
        .mapValues { (_, index) -> tones[index] }
}

/** 一门课在课表上占下的周次（多行取并集）。 */
private class OccupiedCourse(val name: String) {
    /** 位掩码：第 n 周 = 第 n 位。0 = 周次未知。 */
    var weeks = 0L

    /**
     * 两门课会不会同时出现在**同一屏**上。
     *
     * 判定只比周次，不比星期和节次：周表是七天一屏铺开的，不同天的课并排站着，
     * 只按「同一格子才换色」的话，一周里七门不同天的课会全部拿到 0 号色——整张表一片蓝。
     * 「同一周有课」= 翻到那一周时两门课同时在屏幕上，这才是需要不同色的边界。
     *
     * 单周课与双周课因此可以同色：任何一周只出现一门，永远不会同屏。
     */
    fun collidesWith(other: OccupiedCourse): Boolean {
        // 周次掩码为 0 = 拿不到周次信息（学期总周数未知、表达式解析不出）。
        // 这种情况当作「可能重叠」：宁可多换一个颜色，也不要让两门课糊成一片。
        if (weeks == 0L || other.weeks == 0L) return true
        return (weeks and other.weeks) != 0L
    }
}

/**
 * 周次表达式 → 位掩码（第 n 周 = 第 n 位）。解析不出任何周次时返回 0，调用方按「未知」处理。
 *
 * 一个学期不会有 62 周，超出的位直接丢弃：位掩码只用于「有没有交集」，丢位只会让判定更宽松
 * （少判一次撞格），不会让两门真的同格的课被当成不重叠而漏判——超出的周次本来也不存在。
 */
private fun weekMask(expr: String?, totalWeeks: Int): Long {
    if (totalWeeks <= 0) return 0L
    var mask = 0L
    for (week in WeekExpression.parse(expr, totalWeeks)) {
        if (week in 1..MAX_MASK_WEEK) mask = mask or (1L shl week)
    }
    return mask
}

private const val MAX_MASK_WEEK = 62
