package com.hischedule.app.data

import android.content.Context
import com.hischedule.app.domain.BACKUP_FILE_PREFIX
import com.hischedule.app.domain.BackupData
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseMergePlan
import com.hischedule.app.domain.CourseOrigin
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.DEFAULT_TEMPLATE_ID
import com.hischedule.app.domain.DEFAULT_TEMPLATE_NAME
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.Grade
import com.hischedule.app.domain.GradeSubScore
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.normalizeSemesterName
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.isCourseListShrunken
import com.hischedule.app.domain.planCourseMerge
import com.hischedule.app.domain.ScheduleTemplate
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.backupToJson
import com.hischedule.app.domain.toBackupSettings
import com.hischedule.app.domain.toUserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class ScheduleRepository(
    private val dao: ScheduleDao,
    private val settings: SettingsDataStore,
) {
    val semesters: Flow<List<Semester>> = dao.semesters().map { list -> list.map(SemesterEntity::toDomain) }
    val userSettings: Flow<com.hischedule.app.domain.UserSettings> = settings.settings
    /** 全 App 唯一的那套作息；旧库里还留着多行时优先取内置那行。 */
    val timetable: Flow<ScheduleTemplate?> = dao.templates().map { list ->
        list.firstOrNull { it.id == DEFAULT_TEMPLATE_ID }?.toDomain() ?: list.firstOrNull()?.toDomain()
    }

    fun courses(semesterId: String): Flow<List<Course>> =
        dao.courses(semesterId).map { list -> list.map(CourseEntity::toDomain) }

    /**
     * 全部考试：按学期从新到旧，同学期按开考时间从早到晚，没有日期的排在最后
     * （「时间待定」不该挤在最前）。
     *
     * 取全表而不是按课表过滤：一次刷新会把历年考试一起抓回来，页面自己按「学年 / 学期」切换，
     * 和成绩页同一套入口。这里排好序，切学期时不用再排。
     */
    val exams: Flow<List<Exam>> = dao.exams().map { list ->
        list.map(ExamEntity::toDomain).sortedWith(
            compareByDescending<Exam> { it.termOrder }
                .thenBy { it.date ?: LocalDate.MAX }
                .thenBy { it.start ?: LocalTime.MAX },
        )
    }

    /** 成绩：按学期从新到旧，同学期按学分从大到小。 */
    val grades: Flow<List<Grade>> = dao.grades().map { list ->
        list.map(GradeEntity::toDomain)
            .sortedWith(compareByDescending<Grade> { it.termOrder }.thenByDescending { it.credit })
    }

    suspend fun replaceExams(exams: List<Exam>) = dao.replaceExams(exams.map(Exam::toEntity))

    suspend fun replaceGrades(grades: List<Grade>) = dao.replaceGrades(grades.map(Grade::toEntity))

    /** 清掉上一个学生的成绩 / 考试缓存（换人登录时调用；课表按学期保留）。 */
    suspend fun clearStudentResults() {
        dao.clearGrades()
        dao.clearExams()
    }

    /** 点开课程行抓到分项明细后只回写这一行，不动成绩本身和汇总。 */
    suspend fun saveGradeSubScores(id: String, subScores: List<GradeSubScore>) =
        dao.updateGradeSubScores(id, encodeSubScores(subScores))

    suspend fun ensureSemester(semester: Semester) {
        dao.upsertSemester(semester.toEntity())
    }

    /** 记住用户选中的「当前课表」；null 表示还没选（或选中的那张被删了）。 */
    suspend fun setSelectedSemester(id: String?) = settings.setSelectedSemester(id)

    /** 最近一次同步的课表异动；没有 / 已读过是 null。 */
    val courseChangeReport = settings.courseChangeReport

    suspend fun setCourseChangeReport(report: com.hischedule.app.domain.CourseChangeReport?) =
        settings.setCourseChangeReport(report)

    /** 旧版「当前 / 正在看」合并成「当前」的一次性迁移，返回迁移后选中的 id。 */
    suspend fun migrateSelection(validIds: Set<String>): String? = settings.migrateSelection(validIds)

    /** 导入只覆盖当前学期，其他学期不受影响。 */
    suspend fun replaceCourses(semesterId: String, courses: List<Course>) {
        // 清空 + 重写在同一个事务里（见 ScheduleDao.replaceCoursesFor）：中途失败不留空表。
        dao.replaceCoursesFor(semesterId, courses.map { it.copy(semesterId = semesterId).toEntity() })
    }

    /**
     * 教务同步：按身份对账，不清空。
     *
     * 手动添的课（[com.hischedule.app.domain.CourseOrigin.MANUAL]）永远不删；
     * 只有「上次从教务来、这次教务没返回」的课程会被移除。返回的 [CourseMergePlan]
     * 里带着三个数字，界面拿它报「新增 / 更新 / 移除」。
     */
    suspend fun mergeCourses(
        semesterId: String,
        incoming: List<Course>,
        /**
         * 是否启用「课表骤降守卫」。
         *
         * 用户已经在确认卡上看过删除量并点了确认（手动导课）时传 false：那是他知情的选择，
         * 不该在落库这一步被静默推翻。静默路径（登录自动导入、立即刷新）保持 true。
         */
        guardShrink: Boolean = true,
    ): CourseMergePlan {
        val existing = dao.courses(semesterId).first().map(CourseEntity::toDomain)
        val plan = planCourseMerge(existing, incoming.map { it.copy(semesterId = semesterId) })
        // 教务这次只回了一小部分课：不落库，库里保持原样。
        // 照常对账会把「没返回」当成「已删除」，用户看到的是刷新一下课全没了。
        if (guardShrink && isCourseListShrunken(existing, incoming)) {
            return plan.copy(
                inserts = emptyList(),
                updates = emptyList(),
                deletes = emptyList(),
                addedCourses = 0,
                updatedCourses = 0,
                removedCourses = 0,
                blockedByShrinkGuard = true,
            )
        }
        // 删 / 改 / 增三步一个事务：对账本身就是「一删一插」成对出现的，拆开写会留下半截。
        dao.writeCourseChanges(
            deletes = plan.deletes.map { it.toEntity() },
            updates = plan.updates.map { it.toEntity() },
            inserts = plan.inserts.map { it.toEntity() },
        )
        return plan
    }

    /**
     * 新增一批时段（手动添课）：重复判断与落库都在一个事务里，连点保存不会写两遍。
     * @return 实际插入的行数；0 表示这些时段本来就在课表里。
     */
    suspend fun addCourseSlots(semesterId: String, courses: List<Course>): Int =
        dao.insertCoursesDeduped(
            semesterId,
            courses.map { it.copy(semesterId = semesterId).toEntity() },
        )

    /**
     * 「修改课程」整组重写：[originalIds] 与 [courses] 一一对应，id 为空的按新增落库；
     * 同名同学期里没出现在保留集合里的旧行一并清掉。删除、更新、插入同一事务。
     */
    suspend fun saveCourseSlots(
        originalName: String,
        originalIds: List<Long?>,
        courses: List<Course>,
    ) {
        val base = courses.first()
        val updates = mutableListOf<CourseEntity>()
        val inserts = mutableListOf<CourseEntity>()
        courses.forEachIndexed { index, course ->
            val id = originalIds.getOrNull(index)
            if (id != null) {
                updates += course.copy(id = id).toEntity()
            } else {
                // 新时段：id 归零让 Room 自增，避免撞上已有行的主键。
                inserts += course.copy(id = 0).toEntity()
            }
        }
        dao.rewriteCourseGroup(
            semesterId = base.semesterId,
            originalName = originalName,
            keptIds = originalIds.filterNotNull(),
            updates = updates,
            inserts = inserts,
        )
    }

    /** 删整门课（同名全部时段），同一事务。 */
    suspend fun deleteCourseGroup(semesterId: String, name: String) =
        dao.deleteCourseGroup(semesterId, name)

    suspend fun addCourse(course: Course): Long = dao.insertCourse(course.toEntity())

    /** 按主键整行覆盖：手动「修改课程」只改这一条，不会牵动同一门课的其它上课时间。 */
    suspend fun updateCourse(course: Course) = dao.upsertCourses(listOf(course.toEntity()))

    suspend fun deleteCourse(course: Course) = dao.deleteCourse(course.toEntity())

    /** 删学期：先清掉该学期课程，再删学期本身（不依赖 SQLite 是否开启了外键级联）。 */
    suspend fun deleteSemester(id: String) {
        dao.clearCourses(id)
        dao.deleteSemester(id)
    }

    /** semesterId -> 课程门数（按课名去重，多时段只算一门），响应式：课程增删或学期重建时自动重发。 */
    fun courseCounts(): Flow<Map<String, Int>> =
        dao.courseCounts().map { list -> list.associate { it.semesterId to it.count } }

    suspend fun courseCount(semesterId: String): Int = dao.courseCount(semesterId)

    /**
     * 保证「唯一那套作息」存在，并把旧库里的多行收敛成一行。
     *
     * 旧版本允许多套时间表并存，用户库里可能躺着好几行。这里按优先级留一行：
     * 正在用的那套 → 内置那套 → 随便一行；留下的统一改成 [DEFAULT_TEMPLATE_ID]，
     * 其余全部删掉。一行都没有时用当前作息建出来（新装用户走这条）。
     */
    suspend fun ensureTimetable() {
        val rows = dao.templates().first()
        val settingsNow = settings.settings.first()
        val keep = rows.firstOrNull { it.id == settingsNow.activeTemplateId }
            ?: rows.firstOrNull { it.id == DEFAULT_TEMPLATE_ID }
            ?: rows.firstOrNull()

        if (keep == null) {
            dao.upsertTemplate(
                ScheduleTemplateEntity(
                    id = DEFAULT_TEMPLATE_ID,
                    name = DEFAULT_TEMPLATE_NAME,
                    createdAt = LocalDateTime.now().format(TEMPLATE_TIME_FORMAT),
                    classMinutes = 45,
                    breakMinutes = 5,
                    groupSizes = "4,4,2",
                    periods = encodeTemplatePeriods(settingsNow.periodTimes),
                ),
            )
        } else {
            rows.filter { it.id != keep.id }.forEach { dao.deleteTemplate(it.id) }
            if (keep.id != DEFAULT_TEMPLATE_ID) {
                // 把留下的那行改挂到固定 id 上：之后所有读写都只认这一行。
                dao.upsertTemplate(keep.copy(id = DEFAULT_TEMPLATE_ID))
                dao.deleteTemplate(keep.id)
            }
        }

        if (settingsNow.activeTemplateId != DEFAULT_TEMPLATE_ID) {
            settings.setActiveTemplate(DEFAULT_TEMPLATE_ID)
        }
    }

    /**
     * 保存那唯一一套作息，并立刻生效。
     *
     * 节次同时写进 settings：课表、导入解析都读 settings.periodTimes，
     * 不能只改库里的那一行。
     */
    suspend fun saveTimetable(
        classMinutes: Int,
        breakMinutes: Int,
        groupSizes: List<Int>,
        periodTimes: List<PeriodTime>,
    ) {
        val createdAt = dao.templates().first().firstOrNull()?.createdAt
            ?: LocalDateTime.now().format(TEMPLATE_TIME_FORMAT)
        dao.upsertTemplate(
            ScheduleTemplateEntity(
                id = DEFAULT_TEMPLATE_ID,
                name = DEFAULT_TEMPLATE_NAME,
                createdAt = createdAt,
                classMinutes = classMinutes,
                breakMinutes = breakMinutes,
                groupSizes = groupSizes.joinToString(","),
                periods = encodeTemplatePeriods(periodTimes),
            ),
        )
        settings.setPeriodTimes(periodTimes)
        settings.setActiveTemplate(DEFAULT_TEMPLATE_ID)
    }

    // ── 完整备份 / 恢复 ────────────────────────────────────────────────────────

    /**
     * 把整库读成一份备份文本。返回 (文件名, JSON)。
     *
     * 空库也照样导出：那是「我这里真的是空的」的凭据，恢复它等于清空本机——
     * 界面会照实念「0 张课表」，由用户自己判断要不要按下去。
     */
    suspend fun exportBackup(): Pair<String, String> {
        val templates = dao.templatesOnce()
        val data = BackupData(
            semesters = dao.semestersOnce().map(SemesterEntity::toDomain),
            courses = dao.allCoursesOnce().map(CourseEntity::toDomain),
            // 全 App 只有一套作息：优先内置那行，旧库里多行时退回第一行（和 ensureTimetable 同序）。
            template = (templates.firstOrNull { it.id == DEFAULT_TEMPLATE_ID } ?: templates.firstOrNull())
                ?.toDomain(),
            exams = dao.examsOnce().map(ExamEntity::toDomain),
            grades = dao.gradesOnce().map(GradeEntity::toDomain),
            settings = settings.settings.first().toBackupSettings(),
            exportedAt = LocalDateTime.now(),
        )
        return "$BACKUP_FILE_PREFIX${LocalDate.now()}.json" to backupToJson(data)
    }

    /**
     * 用一份备份整库覆盖。
     *
     * 库与设置是两套存储（Room / DataStore），没法放进同一个事务，所以顺序固定为
     * **先库、后设置**：库写成功后设置写失败，用户看到的是「课表换了、设置没换」——
     * 再恢复一次就好；反过来会出现「选中的课表 id 指向一张不存在的课表」，课表页直接空掉，
     * 用户不知道该怎么办。
     *
     * 作息只留一行（id 固定为 [DEFAULT_TEMPLATE_ID]），`activeTemplateId` 指回它：
     * 否则恢复后第一次 `ensureTimetable()` 还得再收敛一次，中间那一瞬读到的是旧作息。
     */
    suspend fun restoreBackup(data: BackupData) {
        val template = data.template
        dao.restoreAll(
            semesters = data.semesters.map(Semester::toEntity),
            // 备份里不带课程 id，落库时让 Room 重新发号（见 BackupData 的说明）。
            courses = data.courses.map { it.copy(id = 0).toEntity() },
            templates = template?.let { listOf(it.toEntity()) }.orEmpty(),
            exams = data.exams.map(Exam::toEntity),
            grades = data.grades.map(Grade::toEntity),
        )
        // 节次时间以库里的作息为准：课表、导入解析读的都是 settings.periodTimes。
        val periods = template?.periodTimes ?: data.settings.periodTimes
        settings.restore(
            data.settings.copy(
                periodTimes = periods,
                activeTemplateId = if (template != null) DEFAULT_TEMPLATE_ID else null,
            ).toUserSettings(),
        )
    }

    /** 最近一次导出完整备份的日期；没导过就是 null。 */
    val lastBackupAt: Flow<String?> = settings.lastBackupAt

    /** 导出成功后记下日期（用户取消「另存为」时不该调这个）。 */
    suspend fun markBackupExported(date: LocalDate = LocalDate.now()) =
        settings.setLastBackupAt(date.toString())

    suspend fun setStartDate(semesterId: String, date: LocalDate) =
        dao.setSemesterStartDate(semesterId, date.toString())

    /**
     * 改某个学期的教学周数：课表管理里逐学期设，上限 [MAX_SEMESTER_WEEKS]。
     * 下限 1 周——0 周的学期连「第1周」都没有，周次选择器会空掉。
     */
    suspend fun setSemesterWeeks(semesterId: String, weeks: Int) =
        dao.setSemesterWeeks(semesterId, weeks.coerceIn(1, MAX_SEMESTER_WEEKS))
    suspend fun setLastViewedWeek(week: Int) = settings.setLastViewedWeek(week)
    suspend fun setShowOtherWeekCourses(enabled: Boolean) = settings.setShowOtherWeekCourses(enabled)
    suspend fun setHapticsEnabled(enabled: Boolean) = settings.setHapticsEnabled(enabled)

    suspend fun setAutoCheckUpdate(enabled: Boolean) = settings.setAutoCheckUpdate(enabled)

    suspend fun setReleaseChannel(channel: com.hischedule.app.domain.UpdateChannel) =
        settings.setReleaseChannel(channel)

    suspend fun setDownloadSource(source: com.hischedule.app.domain.DownloadSource) =
        settings.setDownloadSource(source)

    /** 标记「默认学期已经建过一次」，之后删光学期也不会再自动重建。 */
    suspend fun setDefaultSemesterCreated() = settings.setDefaultSemesterCreated()
    suspend fun setPeriodTime(period: Int, start: java.time.LocalTime, end: java.time.LocalTime) =
        settings.setPeriodTime(period, start, end)

    companion object {
        @Volatile
        private var instance: ScheduleRepository? = null

        fun get(context: Context): ScheduleRepository = instance ?: synchronized(this) {
            val app = context.applicationContext
            ScheduleRepository(AppDatabase.get(app).dao(), SettingsDataStore(app)).also { instance = it }
        }
    }
}

private val TEMPLATE_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun SemesterEntity.toDomain() =
    // 空串 = 开学日未知（见 Semester.startDate）：以前从教务导入但没校历的学期就是这样。
    Semester(id, name, runCatching { LocalDate.parse(startDate) }.getOrNull(), totalWeeks, jwTermKey)

private fun Semester.toEntity() =
    // 写入时就把学期名收口成「2026-2027 第1学期」：新建、教务导入、备份恢复都经过这里，
    // 以后库里不会再出现「2026-2027学年第一学期」这类原始写法。
    SemesterEntity(id, normalizeSemesterName(name), startDate?.toString().orEmpty(), totalWeeks, jwTermKey)

private fun ScheduleTemplateEntity.toDomain() = ScheduleTemplate(    id = id,
    classMinutes = classMinutes,
    breakMinutes = breakMinutes,
    groupSizes = groupSizes.split(",").mapNotNull { it.trim().toIntOrNull() }
        .takeIf { it.size == 3 } ?: listOf(4, 4, 2),
    periodTimes = decodeTemplatePeriods(periods),
)

/**
 * 作息写回实体：id 固定为 [DEFAULT_TEMPLATE_ID]、名字用旧库那行（界面已不显示名字）。
 *
 * 恢复备份时不能沿用文件里的 id：全 App 只认这一行，写进别的 id 之后
 * `ensureTimetable()` 还得再搬一次，中间那一瞬读到的是旧作息。
 */
private fun ScheduleTemplate.toEntity() = ScheduleTemplateEntity(
    id = DEFAULT_TEMPLATE_ID,
    name = DEFAULT_TEMPLATE_NAME,
    createdAt = LocalDateTime.now().format(TEMPLATE_TIME_FORMAT),
    classMinutes = classMinutes,
    breakMinutes = breakMinutes,
    groupSizes = groupSizes.joinToString(","),
    periods = encodeTemplatePeriods(periodTimes),
)

private fun encodeTemplatePeriods(list: List<PeriodTime>): String = list.joinToString(";") {
    "${it.period}|${it.start}|${it.end}"
}

private fun decodeTemplatePeriods(raw: String): List<PeriodTime> = raw.split(";").mapNotNull { part ->
    val p = part.split("|")
    if (p.size == 3) {
        runCatching { PeriodTime(p[0].toInt(), LocalTime.parse(p[1]), LocalTime.parse(p[2])) }.getOrNull()
    } else null
}.ifEmpty { DEFAULT_PERIOD_TIMES }

private fun CourseEntity.toDomain() = Course(
    id = id,
    semesterId = semesterId,
    name = name,
    teacher = teacher,
    location = location,
    nature = nature,
    colorArgb = colorArgb,
    weeksExpr = weeksExpr,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    note = note,
    origin = CourseOrigin.fromCode(origin),
)

private fun Course.toEntity() = CourseEntity(
    id = id,
    semesterId = semesterId,
    name = name,
    teacher = teacher,
    location = location,
    // 校区已是历史列（Room 不升版本就不删列），统一写空，信息全部放在 location 里。
    campus = "",
    nature = nature,
    colorArgb = colorArgb,
    weeksExpr = weeksExpr,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    note = note,
    origin = origin.code,
)

private fun ExamEntity.toDomain() = Exam(
    id = id,
    termKey = termKey,
    termOrder = termOrder,
    courseName = courseName,
    courseCode = courseCode,
    examType = examType,
    examMode = examMode,
    examName = examName,
    // 空串 = 那次没解析出日期 / 时间；解析失败就留 null，界面显示 rawTime 原文。
    date = runCatching { LocalDate.parse(date) }.getOrNull(),
    start = runCatching { LocalTime.parse(startTime) }.getOrNull(),
    end = runCatching { LocalTime.parse(endTime) }.getOrNull(),
    rawTime = rawTime,
    location = location,
    seat = seat,
    campus = campus,
    invigilator = invigilator,
)

private fun Exam.toEntity() = ExamEntity(
    id = id,
    courseName = courseName,
    courseCode = courseCode,
    examType = examType,
    date = date?.toString().orEmpty(),
    startTime = start?.toString().orEmpty(),
    endTime = end?.toString().orEmpty(),
    rawTime = rawTime,
    location = location,
    seat = seat,
    campus = campus,
    invigilator = invigilator,
    examMode = examMode,
    examName = examName,
    termKey = termKey,
    termOrder = termOrder,
)

private fun GradeEntity.toDomain() = Grade(
    id = id,
    courseName = courseName,
    courseCode = courseCode,
    termKey = termKey,
    termOrder = termOrder,
    credit = credit,
    scoreText = scoreText,
    score = score,
    gpa = gpa,
    category = category,
    examNature = examNature,
    teacher = teacher,
    passed = passed,
    gpaEstimated = gpaEstimated,
    scoreEstimated = scoreEstimated,
    pending = pending,
    jxbId = jxbId,
    xhId = xhId,
    rawXnm = rawXnm,
    rawXqm = rawXqm,
    subScores = decodeSubScores(subScores),
)

private fun Grade.toEntity() = GradeEntity(
    id = id,
    courseName = courseName,
    courseCode = courseCode,
    termKey = termKey,
    termOrder = termOrder,
    credit = credit,
    scoreText = scoreText,
    score = score,
    gpa = gpa,
    category = category,
    examNature = examNature,
    teacher = teacher,
    passed = passed,
    gpaEstimated = gpaEstimated,
    scoreEstimated = scoreEstimated,
    pending = pending,
    jxbId = jxbId,
    xhId = xhId,
    rawXnm = rawXnm,
    rawXqm = rawXqm,
    subScores = encodeSubScores(subScores),
)

/** 分项明细在库里存一列 JSON 文本：只有几行小数据，单列比再开一张子表省一层 join。 */
private fun encodeSubScores(list: List<GradeSubScore>): String {
    if (list.isEmpty()) return ""
    val array = JSONArray()
    list.forEach { s ->
        array.put(
            JSONObject()
                .put("itemName", s.itemName)
                .put("weightText", s.weightText)
                .put("scoreText", s.scoreText),
        )
    }
    return array.toString()
}

private fun decodeSubScores(text: String): List<GradeSubScore> {
    if (text.isBlank()) return emptyList()
    val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
    return (0 until array.length()).mapNotNull { i ->
        val o = array.optJSONObject(i) ?: return@mapNotNull null
        val name = o.optString("itemName").trim()
        if (name.isEmpty()) return@mapNotNull null
        GradeSubScore(
            itemName = name,
            weightText = o.optString("weightText").ifBlank { "-" },
            scoreText = o.optString("scoreText").ifBlank { "-" },
        )
    }
}
