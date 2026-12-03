package com.hischedule.app.data

import android.content.Context
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.DEFAULT_TEMPLATE_ID
import com.hischedule.app.domain.DEFAULT_TEMPLATE_NAME
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.ScheduleTemplate
import com.hischedule.app.domain.Semester
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    val templates: Flow<List<ScheduleTemplate>> = dao.templates().map { list -> list.map(ScheduleTemplateEntity::toDomain) }

    fun courses(semesterId: String): Flow<List<Course>> =
        dao.courses(semesterId).map { list -> list.map(CourseEntity::toDomain) }

    suspend fun ensureSemester(semester: Semester) {
        dao.upsertSemester(semester.toEntity())
    }

    suspend fun setCurrentSemester(id: String?) = settings.setCurrentSemester(id)

    /** 导入只覆盖当前学期，其他学期不受影响。 */
    suspend fun replaceCourses(semesterId: String, courses: List<Course>) {
        dao.clearCourses(semesterId)
        dao.upsertCourses(courses.map { it.copy(semesterId = semesterId).toEntity() })
    }

    suspend fun addCourse(course: Course): Long = dao.insertCourse(course.toEntity())

    /** 按主键整行覆盖：手动「修改课程」只改这一条，不会牵动同一门课的其它上课时间。 */
    suspend fun updateCourse(course: Course) = dao.upsertCourses(listOf(course.toEntity()))

    suspend fun deleteCourse(course: Course) = dao.deleteCourse(course.toEntity())

    /** 删学期：先清掉该学期课程，再删学期本身（不依赖 SQLite 是否开启了外键级联）。 */
    suspend fun deleteSemester(id: String) {
        dao.clearCourses(id)
        dao.deleteSemester(id)
    }

    /** semesterId -> 课程数，响应式：课程增删或学期重建时自动重发。 */
    fun courseCounts(): Flow<Map<String, Int>> =
        dao.courseCounts().map { list -> list.associate { it.semesterId to it.count } }

    suspend fun courseCount(semesterId: String): Int = dao.courseCount(semesterId)

    /**
     * 保证「广海时间表」存在并处于使用中（App 默认作息）。
     *
     * 只有一套都没建过时才从当前作息固化；如果用户把内置那套删了，
     * 这里会凭 [DEFAULT_TEMPLATE_ID] 按同一份作息重建，并重新标为使用中。
     */
    suspend fun ensureDefaultTemplate() {
        val all = dao.templates().first()
        val settingsNow = settings.settings.first()
        val builtin = all.firstOrNull { it.id == DEFAULT_TEMPLATE_ID }

        if (builtin == null) {
            val periods = settingsNow.periodTimes
            dao.upsertTemplate(
                ScheduleTemplateEntity(
                    id = DEFAULT_TEMPLATE_ID,
                    name = DEFAULT_TEMPLATE_NAME,
                    createdAt = LocalDateTime.now().format(TEMPLATE_TIME_FORMAT),
                    classMinutes = 45,
                    breakMinutes = 5,
                    groupSizes = "4,4,2",
                    periods = encodeTemplatePeriods(periods),
                ),
            )
        }

        // 用户在别的套之间切换过就尊重他的选择；没选（null）时默认用广海时间表。
        if (settingsNow.activeTemplateId == null) {
            dao.templates().first().firstOrNull { it.id == DEFAULT_TEMPLATE_ID }
                ?.let { settings.setActiveTemplate(DEFAULT_TEMPLATE_ID) }
        }
    }

    /** 保存一套时间表；activate=true 时同时切成当前使用。 */
    suspend fun saveTemplate(template: ScheduleTemplate, activate: Boolean = false) {
        dao.upsertTemplate(template.toEntity())
        if (activate) applyTemplate(template)
    }

    /** 切换使用某套时间表：节次同步写入 settings，供课表与提醒读取。 */
    suspend fun useTemplate(id: String) {
        val entity = dao.templates().first().firstOrNull { it.id == id } ?: return
        applyTemplate(entity.toDomain())
    }


    /** 删一套时间表；删掉的正好在用，就回落到默认的「广海时间表」，不留「没有在用的时间表」这种状态。 */
    suspend fun deleteTemplate(id: String) {
        dao.deleteTemplate(id)
        if (settings.settings.first().activeTemplateId == id) {
            settings.setActiveTemplate(null)
            ensureDefaultTemplate()
        }
    }

    private suspend fun applyTemplate(template: ScheduleTemplate) {
        settings.setPeriodTimes(template.periodTimes)
        settings.setActiveTemplate(template.id)
    }

    suspend fun setNotifications(enabled: Boolean) = settings.setNotifications(enabled)
    suspend fun setClassReminderMinutes(minutes: Int) = settings.setClassReminderMinutes(minutes)
    suspend fun setDailyReminder(enabled: Boolean) = settings.setDailyReminder(enabled)
    suspend fun setDailyReminderTime(time: java.time.LocalTime) =
        settings.setDailyReminderTime(time)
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

    suspend fun setAutoCheckUpdate(enabled: Boolean) = settings.setAutoCheckUpdate(enabled)

    suspend fun setReleaseChannel(channel: com.hischedule.app.domain.UpdateChannel) =
        settings.setReleaseChannel(channel)

    suspend fun setHapticsEnabled(enabled: Boolean) = settings.setHapticsEnabled(enabled)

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

private fun SemesterEntity.toDomain() = Semester(id, name, LocalDate.parse(startDate), totalWeeks)
private fun Semester.toEntity() = SemesterEntity(id, name, startDate.toString(), totalWeeks)

private fun ScheduleTemplateEntity.toDomain() = ScheduleTemplate(
    id = id,
    name = name,
    createdAt = runCatching { LocalDateTime.parse(createdAt, TEMPLATE_TIME_FORMAT) }
        .getOrDefault(LocalDateTime.now()),
    classMinutes = classMinutes,
    breakMinutes = breakMinutes,
    groupSizes = groupSizes.split(",").mapNotNull { it.trim().toIntOrNull() }
        .takeIf { it.size == 3 } ?: listOf(4, 4, 2),
    periodTimes = decodeTemplatePeriods(periods),
)

private fun ScheduleTemplate.toEntity() = ScheduleTemplateEntity(
    id = id,
    name = name,
    createdAt = createdAt.format(TEMPLATE_TIME_FORMAT),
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
)
