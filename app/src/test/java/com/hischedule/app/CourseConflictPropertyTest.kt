package com.hischedule.app

import com.hischedule.app.PropertyTestSupport.forAll
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.findCourseConflicts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * [findCourseConflicts] 的随机化属性测试。
 *
 * 判定标准不照抄实现里的「区间比较 + 集合求交」，而是换一套**不同构**的口径：
 * 把一门课展开成「星期 × 周次 × 节次」的占用点集，冲突 ⟺ 两门课的占用点集有交集。
 * 一个用区间算术、一个用点集，两边算出来不一致就是真 bug —— 抄一遍实现是发现不了的。
 *
 * 周次也必须走独立口径（[independentWeeks]）：期望值若调用被测的 WeekExpression.parse，
 * 解析器自身出错时期望值和实际值会一起错，属性测试永远是绿的。这里用逐字符扫描重写了一遍，
 * 只认本类造得出来的那几种写法，认不出的照样回退成全部教学周（与产品契约一致）。
 *
 * 覆盖范围：`dayOfWeek ∈ 1..7`、周次落在 `1..totalWeeks`，节次**含反序**（`startPeriod > endPeriod`）——
 * 旧版本对已存在课程那一侧不做归一化，反序课会漏报冲突；2026-12-18 修复后两侧都取 min/max，
 * 这里的随机课程有 1/6 概率是反序，专门守住这条。
 */
class CourseConflictPropertyTest {

    private val totalWeeks = 20

    // ---------------------------------------------------------------- 独立口径：周次

    /**
     * 独立口径的周次解析：**不调用 WeekExpression**，用逐字符扫描重新实现。
     *
     * 只覆盖 [randomWeeksExpr] 造得出来的写法（`1周` / `1-8周` / `1-8周(单)` / `1-8周单` /
     * `1-8周,8周`），外加空串与「周次待定」。认不出任何数字时返回全部教学周——
     * 这是产品里「解析不出 = 全周都有课，避免课程凭空消失」的契约，不是随意兜底。
     */
    private fun independentWeeks(expr: String, total: Int): Set<Int> {
        if (total <= 0) return emptySet()
        val text = expr
            .replace("第", "")
            .replace("周", "")
            .replace("（", "(")
            .replace("）", ")")
            .trim()
        if (text.isEmpty()) return (1..total).toSet()

        val out = sortedSetOf<Int>()
        for (raw in text.split(',', '，', '、', ';', '；', ' ', '\t')) {
            var seg = raw.trim()
            if (seg.isEmpty()) continue
            var parity = -1
            if (seg.endsWith("(单)") || seg.endsWith("单")) {
                parity = 1
                seg = seg.removeSuffix("(单)").removeSuffix("单")
            } else if (seg.endsWith("(双)") || seg.endsWith("双")) {
                parity = 0
                seg = seg.removeSuffix("(双)").removeSuffix("双")
            }
            seg = seg.trim('(', ')', ' ')
            if (seg.isEmpty()) {
                for (w in 1..total) if (parity < 0 || w % 2 == parity) out.add(w)
                continue
            }
            val dash = seg.indexOfFirst { it == '-' || it == '~' || it == '—' }
            val head = (if (dash >= 0) seg.substring(0, dash) else seg).trim()
            val tail = if (dash >= 0) seg.substring(dash + 1).trim() else ""
            val from = head.toIntOrNull() ?: continue
            val to = tail.toIntOrNull() ?: from
            val lo = from.coerceIn(1, total)
            val hi = to.coerceIn(lo, total)
            for (w in lo..hi) if (parity < 0 || w % 2 == parity) out.add(w)
        }
        return if (out.isEmpty()) (1..total).toSet() else out
    }

    // ---------------------------------------------------------------- 独立口径：占用点集

    /** 把「某天 · 若干周 · 第 from–to 节」展开成点集；空周次 = 不上课 = 空集。 */
    private fun occupiedPoints(day: Int, start: Int, end: Int, weeks: Set<Int>): Set<Triple<Int, Int, Int>> {
        if (weeks.isEmpty() || day !in 1..7) return emptySet()
        val from = min(start, end)
        val to = max(start, end)
        val out = HashSet<Triple<Int, Int, Int>>((to - from + 1) * weeks.size)
        for (week in weeks) for (period in from..to) out.add(Triple(day, week, period))
        return out
    }

    private fun coursePoints(course: Course): Set<Triple<Int, Int, Int>> =
        occupiedPoints(
            course.dayOfWeek,
            course.startPeriod,
            course.endPeriod,
            independentWeeks(course.weeksExpr, totalWeeks),
        )

    // ---------------------------------------------------------------- 随机输入

    /** 覆盖 WeekExpression 认得的几种写法，外加空串与乱码（后两者都回退成「全部教学周」）。 */
    private fun randomWeeksExpr(rng: Random): String {
        val a = rng.nextInt(1, totalWeeks + 1)
        val b = rng.nextInt(a, totalWeeks + 1)
        return when (rng.nextInt(7)) {
            0 -> ""
            1 -> "周次待定"
            2 -> "${a}周"
            3 -> "${a}-${b}周"
            4 -> "${a}-${b}周(${if (rng.nextBoolean()) "单" else "双"})"
            5 -> "${a}-${b}周,${b}周"
            else -> "${a}-${b}周${if (rng.nextBoolean()) "单" else "双"}"
        }
    }

    /**
     * 课名刻意只有 4 种：同名课必须合并成一条，是 [findCourseConflicts] 的明确契约。
     * id 有 1/4 概率给 0（新建未落库），用来覆盖「id 为 0 时不参与排除」这个分支。
     * 节次有 1/6 概率反序（start > end），用来守住归一化那条修复。
     */
    private fun randomCourses(rng: Random, count: Int): List<Course> = (0 until count).map { i ->
        val a = rng.nextInt(1, 13)
        val b = rng.nextInt(a, 13)
        val reversed = rng.nextInt(6) == 0
        Course(
            id = if (rng.nextInt(4) == 0) 0L else (i + 1).toLong(),
            semesterId = "s1",
            name = "课程${rng.nextInt(1, 5)}",
            weeksExpr = randomWeeksExpr(rng),
            dayOfWeek = rng.nextInt(1, 8),
            startPeriod = if (reversed) b else a,
            endPeriod = if (reversed) a else b,
        )
    }

    private fun randomWeeks(rng: Random): Set<Int> = when (rng.nextInt(4)) {
        0 -> emptySet()
        1 -> setOf(rng.nextInt(1, totalWeeks + 1))
        2 -> independentWeeks(randomWeeksExpr(rng), totalWeeks)
        else -> (1..totalWeeks).filter { rng.nextBoolean() }.ifEmpty { listOf(1) }.toSet()
    }

    // ---------------------------------------------------------------- 属性

    @Test
    fun `冲突当且仅当占用点集相交`() {
        forAll("findCourseConflicts 与占用点集等价", trials = 300, seed = 0xC0FFEEL) { rng, _ ->
            val courses = randomCourses(rng, rng.nextInt(1, 7))
            val day = rng.nextInt(1, 8)
            val start = rng.nextInt(1, 13)
            val end = rng.nextInt(start, 13)
            val weeks = randomWeeks(rng)
            val candidate = occupiedPoints(day, start, end, weeks)

            val expected = courses
                .filter { course -> coursePoints(course).any { it in candidate } }
                .map { it.name }
                .toSet()
            val actual = findCourseConflicts(courses, day, start, end, weeks, totalWeeks)
                .map { it.course.name }
                .toSet()

            assertEquals(
                "候选：第 $day 天 第 $start-$end 节 周次 $weeks；课程 ${courses.map { it.name + it.weeksExpr }}",
                expected,
                actual,
            )
        }
    }

    @Test
    fun `每条冲突只报真正重叠的周次且课名不重复`() {
        forAll("冲突周次是双向子集", trials = 300, seed = 0xC0FFEEL xor 1L) { rng, _ ->
            val courses = randomCourses(rng, rng.nextInt(1, 7))
            val day = rng.nextInt(1, 8)
            val start = rng.nextInt(1, 13)
            val end = rng.nextInt(start, 13)
            val weeks = randomWeeks(rng)

            val hits = findCourseConflicts(courses, day, start, end, weeks, totalWeeks)

            assertEquals(
                "同名课必须合并成一条，不能一条课报三遍",
                hits.map { it.course.name }.distinct().size,
                hits.size,
            )
            hits.forEach { hit ->
                val courseWeeks = independentWeeks(hit.course.weeksExpr, totalWeeks)
                assertTrue("冲突周次不能为空", hit.weeks.isNotEmpty())
                assertTrue("报出的周次必须落在候选周次里：${hit.weeks} ⊄ $weeks", weeks.containsAll(hit.weeks))
                assertTrue("报出的周次必须落在课程周次里：${hit.weeks} ⊄ $courseWeeks", courseWeeks.containsAll(hit.weeks))
                assertEquals("同一天", day, hit.course.dayOfWeek)
            }
        }
    }

    @Test
    fun `候选周次为空时永不报冲突`() {
        forAll("空周次短路", trials = 200, seed = 0xC0FFEEL xor 2L) { rng, _ ->
            val courses = randomCourses(rng, rng.nextInt(1, 7))
            val hits = findCourseConflicts(
                courses,
                rng.nextInt(1, 8),
                rng.nextInt(1, 13),
                rng.nextInt(1, 13),
                emptySet(),
                totalWeeks,
            )
            assertTrue("周次为空等于不上课，不该撞任何课", hits.isEmpty())
        }
    }

    @Test
    fun `排除的课程永远不出现在结果里`() {
        forAll("排除自己", trials = 300, seed = 0xC0FFEEL xor 3L) { rng, _ ->
            val courses = randomCourses(rng, rng.nextInt(2, 7))
            val excluded = courses[rng.nextInt(courses.size)]
            // id 为 0 的课按契约不参与排除（新建未落库，本来也不可能出现在库列表里）。
            if (excluded.id == 0L) return@forAll

            val hits = findCourseConflicts(
                courses,
                excluded.dayOfWeek,
                excluded.startPeriod,
                excluded.endPeriod,
                independentWeeks(excluded.weeksExpr, totalWeeks),
                totalWeeks,
                excludeId = excluded.id,
            )
            assertTrue(
                "改自己的时段不该和自己撞：${excluded.name}",
                hits.none { it.course.id == excluded.id },
            )
        }
    }

    @Test
    fun `冲突按课程在列表中的首次出现顺序排列`() {
        forAll("顺序稳定", trials = 200, seed = 0xC0FFEEL xor 4L) { rng, _ ->
            val courses = randomCourses(rng, rng.nextInt(2, 7))
            val day = rng.nextInt(1, 8)
            val start = rng.nextInt(1, 13)
            val end = rng.nextInt(start, 13)
            val weeks = randomWeeks(rng)

            val expectedOrder = courses
                .filter { it.dayOfWeek == day }
                .map { it.name }
                .distinct()
            val actualOrder = findCourseConflicts(courses, day, start, end, weeks, totalWeeks)
                .map { it.course.name }

            // actualOrder 必须保持 expectedOrder 的相对顺序（是它的保序子序列）。
            var cursor = 0
            actualOrder.forEach { name ->
                val idx = expectedOrder.subList(cursor, expectedOrder.size).indexOf(name)
                assertTrue("结果顺序应与课程列表顺序一致：$actualOrder ⊄ $expectedOrder", idx >= 0)
                cursor += idx + 1
            }
        }
    }

    /**
     * 2026-12-18 修复的回归：已存在课程如果是 `startPeriod > endPeriod`（旧数据/脏数据），
     * 以前会按「第 a 节开始」去比，把实际占用的第 b–a 节漏掉，撞课报不出来。
     */
    @Test
    fun `反序节次的课程按实际占用区间判定`() {
        forAll("反序节次归一化", trials = 300, seed = 0xC0FFEEL xor 5L) { rng, _ ->
            val hi = rng.nextInt(2, 13)
            val lo = rng.nextInt(1, hi)
            val course = Course(
                id = 1,
                semesterId = "s1",
                name = "反序课",
                weeksExpr = randomWeeksExpr(rng),
                dayOfWeek = rng.nextInt(1, 8),
                startPeriod = hi,
                endPeriod = lo,
            )
            val weeks = independentWeeks(course.weeksExpr, totalWeeks)
            val start = rng.nextInt(1, 13)
            val end = rng.nextInt(start, 13)

            val shouldHit = occupiedPoints(course.dayOfWeek, hi, lo, weeks)
                .any { it in occupiedPoints(course.dayOfWeek, start, end, weeks) }
            val hits = findCourseConflicts(listOf(course), course.dayOfWeek, start, end, weeks, totalWeeks)

            assertEquals(
                "反序课（第 $hi-$lo 节）对候选（第 $start-$end 节）",
                shouldHit,
                hits.isNotEmpty(),
            )
        }
    }
}
