package com.hischedule.app.domain

/**
 * 一次导课对账的结果。
 *
 * 三个数字都按**课程**计（同名多时段算一门），不按时段行：
 * 一门课从「周三 1-2 节」挪到「周五 3-4 节」，在用户眼里是**更新了一门课**，
 * 不是「删一门、加一门」。所以 [inserts] / [updates] / [deletes] 是给库用的行，
 * [addedCourses] / [updatedCourses] / [removedCourses] 是给人看的门数。
 */
data class CourseMergePlan(
    val inserts: List<Course>,
    val updates: List<Course>,
    val deletes: List<Course>,
    val addedCourses: Int = 0,
    val updatedCourses: Int = 0,
    val removedCourses: Int = 0,
    /**
     * 被「课表骤降守卫」拦下：这次**没有落库**，库里保持原样。
     *
     * 触发条件是教务这次只返回了一小部分课（见 [isCourseListShrunken]）。
     * 这种残缺课表一旦照常对账，没返回的那几十门会被当成「教务已删除」全部清掉。
     */
    val blockedByShrinkGuard: Boolean = false,
) {
    val added: Int get() = addedCourses
    val updated: Int get() = updatedCourses
    val removed: Int get() = removedCourses

    /** 三项全为 0：库里已经和教务一致，导入是个空操作。 */
    val unchanged: Boolean get() = added == 0 && updated == 0 && removed == 0
}

/**
 * 把教务这次拿到的 [incoming] 与库里已有的 [existing] 对账。
 *
 * **课程身份 = 课名**。同一门课在教务里可能排成好几行（单周 / 双周、连堂、
 * 中途换教室），本地也是同样的多行；按课名归成一组再逐行配对，同步完就是
 * 「这门课现在是教务最新的样子」。
 *
 * 组内配对顺序（都是为了不把「改了时间」误判成「删旧加新」）：
 * 1. 节次与周次都一致 → 正常同步，什么都不用改；
 * 2. 节次一致、周次不同 → 周次被改过，按最新值写回；
 * 3. 节次也变了 → 课程挪了时段，就地更新（保留 id / 颜色 / 备注）；
 * 4. 还剩下的教务行 → 新增（教务给这门课多排了一段）；
 * 5. 还剩下的本地行 → 教务不再有这一段：教务来的删掉（算这门课的一次更新），
 *    手动添的留着（手动课永不自动删）。
 *
 * 只要组内有任何一行变化，这门课就记一次「更新」。
 * 整门课只在教务里消失、本地又是教务来源的，才记「移除」。
 */
fun planCourseMerge(existing: List<Course>, incoming: List<Course>): CourseMergePlan {
    val pools = existing.groupBy(::courseKey).mapValues { (_, rows) -> rows.toMutableList() }
    val consumed = mutableSetOf<Long>()
    val inserts = mutableListOf<Course>()
    val updates = mutableListOf<Course>()
    val deletes = mutableListOf<Course>()
    var addedCourses = 0
    var updatedCourses = 0
    var removedCourses = 0
    val seen = mutableSetOf<String>()

    incoming
        // 教务偶尔会在同一格重复返回同一条记录，按「课名 + 节次 + 周次」去重。
        .filter { seen.add(fullIdentity(it)) }
        .groupBy(::courseKey)
        .forEach { (name, rows) ->
            val pool = pools[name].orEmpty()
            if (pool.isEmpty()) {
                addedCourses += 1
                rows.forEach { inserts += it.copy(origin = CourseOrigin.JW) }
                return@forEach
            }

            var changed = false
            val slotChanged = mutableListOf<Course>()
            val weeksChanged = mutableListOf<Course>()

            rows.forEach { course ->
                val hit = pool.firstOrNull {
                    it.id !in consumed && sameSlot(it, course) && sameWeeks(it, course)
                }
                if (hit == null) {
                    weeksChanged += course
                } else {
                    consumed += hit.id
                    if (applyMatch(hit, course, updates)) changed = true
                }
            }
            weeksChanged.forEach { course ->
                val hit = pool.firstOrNull { it.id !in consumed && sameSlot(it, course) }
                if (hit == null) {
                    slotChanged += course
                } else {
                    consumed += hit.id
                    if (applyMatch(hit, course, updates)) changed = true
                }
            }
            slotChanged.forEach { course ->
                val hit = pool.firstOrNull { it.id !in consumed }
                if (hit == null) {
                    inserts += course.copy(origin = CourseOrigin.JW)
                    changed = true
                } else {
                    consumed += hit.id
                    if (applyMatch(hit, course, updates)) changed = true
                }
            }
            // 这门课教务已经不再有的时段：教务来源的删掉，手动加的那一段留着。
            pool.filter { it.id !in consumed }.forEach { row ->
                consumed += row.id
                if (row.origin == CourseOrigin.JW) {
                    deletes += row
                    changed = true
                }
            }
            if (changed) updatedCourses += 1
        }

    // 本地有、这次教务完全没返回的课程。
    existing.filter { it.id !in consumed }
        .groupBy(::courseKey)
        .forEach { (_, rows) ->
            val jwRows = rows.filter { it.origin == CourseOrigin.JW }
            if (jwRows.isNotEmpty()) {
                deletes += jwRows
                removedCourses += 1
            }
            // 纯手动的课程留着：教务里本来就没有，删掉就是删用户的数据。
        }

    return CourseMergePlan(
        inserts = inserts,
        updates = updates,
        deletes = deletes,
        addedCourses = addedCourses,
        updatedCourses = updatedCourses,
        removedCourses = removedCourses,
    )
}

/**
 * 命中后的就地更新：时间、节次、周次、老师、地点、性质全部以教务这次返回的为准。
 *
 * 保留的只有本地属性：id（行身份）、颜色、备注。教务字段为空时（有些课页面不写
 * 老师 / 教室）不覆盖已有的非空值，避免解析缺失把数据抹成空。
 */
private fun applyMatch(current: Course, incoming: Course, updates: MutableList<Course>): Boolean {
    val merged = current.copy(
        dayOfWeek = incoming.dayOfWeek,
        startPeriod = incoming.startPeriod,
        endPeriod = incoming.endPeriod,
        weeksExpr = incoming.weeksExpr,
        teacher = incoming.teacher.ifBlank { current.teacher },
        location = incoming.location.ifBlank { current.location },
        nature = incoming.nature.ifBlank { current.nature },
    )
    if (merged == current) return false
    updates += merged
    return true
}

/** 课程身份：课名。教务和本地对「一门课」的划分就是这个名字。 */
/** 骤降守卫的门槛：旧课表至少这么多门才管——小学期、新生课只有三五门，不该被拦。 */
const val SHRINK_GUARD_MIN_COURSES = 6

/**
 * 新课表门数低于旧课表的这个比例，就当成「教务这次没取全」，而不是「真的删了这么多课」。
 *
 * 0.5 是保守值：学生退课不会一次退掉一半，而教务的残缺返回（会话半失效、限流、
 * 页面异常）通常只剩零头。
 */
const val SHRINK_GUARD_KEEP_RATIO = 0.5f

/**
 * 这次导入的课表是不是「骤降」了。
 *
 * 只数教务来源（[CourseOrigin.JW]）的课：手动添的课本来就不会被对账删掉，
 * 算进基数反而会让门槛变得莫名其妙。课名相同算一门（同名多时段是一节课）。
 *
 * 为什么需要它：对账的语义是「教务没返回 = 教务已删除」，这个前提在一次**完整**的
 * 拉取里成立；一旦教务只回了 3 门（而库里有 12 门），照常对账就会静默删掉 9 门，
 * 用户看到的是「刷新一下课全没了」。空课表是这种残缺的极端情况，这里一并盖住。
 */
fun isCourseListShrunken(existing: List<Course>, incoming: List<Course>): Boolean {
    val before = existing.filter { it.origin == CourseOrigin.JW }.distinctBy(::courseKey).size
    if (before < SHRINK_GUARD_MIN_COURSES) return false
    val after = incoming.distinctBy(::courseKey).size
    return after < before * SHRINK_GUARD_KEEP_RATIO
}

private fun courseKey(course: Course): String = course.name.trim()

/** 同一时段：星期与起止节次都一样。 */
private fun sameSlot(a: Course, b: Course): Boolean =
    a.dayOfWeek == b.dayOfWeek &&
        a.startPeriod == b.startPeriod &&
        a.endPeriod == b.endPeriod

/** 周次是否一致：空格不影响语义，去掉再比。 */
private fun sameWeeks(a: Course, b: Course): Boolean =
    a.weeksExpr.replace(" ", "").trim() == b.weeksExpr.replace(" ", "").trim()

/** 完整身份，只用于「教务同一格重复返回」的去重。 */
private fun fullIdentity(course: Course): String = buildString {
    append(courseKey(course))
    append('|').append(course.dayOfWeek)
    append('|').append(course.startPeriod)
    append('|').append(course.endPeriod)
    append('|').append(course.weeksExpr.replace(" ", "").trim())
}

/**
 * 一次导课的预览：把这些改动量摆给用户看，确认之后才真正落库。
 *
 * 和落库用的是同一个 [planCourseMerge]，所以预览里的数字就是写入后的结果，
 * 不会出现「确认卡说新增 3 门、导完变成 5 门」。
 */
data class CourseMergePreview(val terms: List<Term>) {

    data class Term(val semesterName: String, val plan: CourseMergePlan)

    val added: Int get() = terms.sumOf { it.plan.added }
    val updated: Int get() = terms.sumOf { it.plan.updated }
    val removed: Int get() = terms.sumOf { it.plan.removed }

    /** 三项全为 0：库里已经和教务一致，导入是个空操作。 */
    val unchanged: Boolean get() = added == 0 && updated == 0 && removed == 0
}
