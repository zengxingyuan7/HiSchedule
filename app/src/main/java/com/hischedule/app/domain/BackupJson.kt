package com.hischedule.app.domain

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 完整备份（换机迁移）的文件格式。
 *
 * 与 `ScheduleJson.kt`（单张课表互传）是两件不同的东西，别合并：
 * - 单张课表：`semester` + `courses`，给同学之间传一张课表用；
 * - 完整备份：全部学期 + 课程 + 作息 + 考试 + 成绩 + 设置，整库搬走用。
 *
 * 这里**不含任何凭据**：密码（`JwCredentialStore`）、CAS 票据（`JwTicketStore`）、
 * 账号簿（`JwAccountStore`）、会话与学期缓存都不进文件。恢复后重登一次教务即可，
 * 换来的是「这份文件可以随便放网盘」。
 */
const val BACKUP_VERSION = 1

/** 文件里的固定标识：用来和单张课表区分，也是「这是不是我们的文件」的第一道判据。 */
const val BACKUP_KIND = "backup"

/** 导出文件名前缀，后面接日期，如 `Hi课表备份_2026-12-14.json`。 */
const val BACKUP_FILE_PREFIX = "Hi课表备份_"

/**
 * 备份文件读取上限：8 MB。
 *
 * 比单张课表的 4 MB 宽——历年成绩加考试也就几十 KB，但用户可能把好几年的备份叠在一起，
 * 留足余量；同时仍然拦住「选中一个视频文件」的情况（读之前先看大小，读时边读边数）。
 */
const val BACKUP_MAX_BYTES = 8L * 1024 * 1024

/**
 * 备份文件读不懂时抛的原因。**message 会原样显示给用户**，所以只能写人话。
 *
 * 继承 [IllegalArgumentException] 与 `ScheduleJsonException` 一致：解析层原本就用它
 * 表达「文件内容不合法」，调用方按类型取 `message` 显示。
 */
class BackupJsonException(message: String) : IllegalArgumentException(message)

/**
 * 一份可以跨设备搬走的设置。
 *
 * 只放「换了手机也应该跟着走」的项；`defaultSemesterCreated` 不在里面：
 * 恢复时一律写 true（见 [toUserSettings]），否则空库会触发「自动建默认学期」，
 * 恢复完凭空多出一张空课表。
 */
data class BackupSettings(
    val selectedSemesterId: String? = null,
    val notificationsEnabled: Boolean = false,
    val classReminderMinutes: Int = 10,
    val dailyReminderEnabled: Boolean = false,
    val dailyReminderTime: LocalTime = LocalTime.of(20, 30),
    val lastViewedWeek: Int = 1,
    val showOtherWeekCourses: Boolean = false,
    val autoCheckUpdate: Boolean = true,
    val releaseChannel: UpdateChannel = UpdateChannel.STABLE,
    val activeTemplateId: String? = null,
    /** 旧口径的作息兜底值（`settings.periodTimes`）；真源是 [BackupData.template]。 */
    val periodTimes: List<PeriodTime> = DEFAULT_PERIOD_TIMES,
)

/**
 * 一份完整备份。
 *
 * [courses] 不带课程的自增 id（[Course.id] 恒为 0）：库里的课程 id 没有任何跨行引用，
 * 恢复时让 Room 重新发号比搬运旧 id 安全。学期 id 是字符串且被
 * `courses.semesterId` / `settings.selectedSemesterId` 指向，必须原样保留。
 */
data class BackupData(
    val semesters: List<Semester> = emptyList(),
    val courses: List<Course> = emptyList(),
    val template: ScheduleTemplate? = null,
    val exams: List<Exam> = emptyList(),
    val grades: List<Grade> = emptyList(),
    val settings: BackupSettings = BackupSettings(),
    /** 文件里写的导出时刻；手写/改坏时为 null。 */
    val exportedAt: LocalDateTime? = null,
    /**
     * 解析时因结构不合法被**跳过**的条目数。
     *
     * 单条坏数据不该让整份备份作废（那样用户只能眼睁睁看着文件里大部分数据导入不了），
     * 但也不能悄悄吞掉——界面要念一句「已跳过 N 条异常数据」。
     */
    val skipped: Int = 0,
) {
    /** 展示用的「门数」：同名同时段的行算一门课，和课表管理页同一个口径。 */
    val courseCount: Int get() = courses.distinctBy { it.semesterId to it.name }.size
}

/** 备份里的时间统一用这个格式，可读、可手改、跨平台都能解析。 */
private val BACKUP_EXPORTED_AT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

private val BACKUP_SETTINGS_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** 把一份备份序列化成带缩进的 JSON 文本。 */
fun backupToJson(data: BackupData): String {
    val semesterArray = JSONArray()
    data.semesters.forEach { s ->
        val o = JSONObject()
            .put("id", s.id)
            .put("name", s.name)
            .put("totalWeeks", s.totalWeeks)
        // 开学日未知时不写这个键：写空串或假日期，恢复方都会当成真值用。
        s.startDate?.let { o.put("startDate", it.toString()) }
        s.jwTermKey?.let { o.put("jwTermKey", it) }
        semesterArray.put(o)
    }

    val courseArray = JSONArray()
    data.courses.forEach { c ->
        courseArray.put(
            JSONObject()
                .put("semesterId", c.semesterId)
                .put("name", c.name)
                .put("teacher", c.teacher)
                .put("location", c.location)
                .put("nature", c.nature)
                // 颜色可能超出 Int 正数范围（0xFF…），按无符号长整数存，和单张课表一致。
                .put("colorArgb", c.colorArgb.toLong() and 0xFFFFFFFFL)
                .put("weeksExpr", c.weeksExpr)
                .put("dayOfWeek", c.dayOfWeek)
                .put("startPeriod", c.startPeriod)
                .put("endPeriod", c.endPeriod)
                .put("note", c.note)
                .put("origin", c.origin.code),
        )
    }

    val examArray = JSONArray()
    data.exams.forEach { e ->
        val o = JSONObject()
            .put("id", e.id)
            .put("termKey", e.termKey)
            .put("termOrder", e.termOrder)
            .put("courseName", e.courseName)
            .put("courseCode", e.courseCode)
            .put("examType", e.examType)
            .put("rawTime", e.rawTime)
            .put("location", e.location)
            .put("seat", e.seat)
            .put("campus", e.campus)
            .put("invigilator", e.invigilator)
        e.date?.let { o.put("date", it.toString()) }
        e.start?.let { o.put("start", it.toString()) }
        e.end?.let { o.put("end", it.toString()) }
        examArray.put(o)
    }

    val gradeArray = JSONArray()
    data.grades.forEach { g ->
        val o = JSONObject()
            .put("id", g.id)
            .put("courseName", g.courseName)
            .put("courseCode", g.courseCode)
            .put("termKey", g.termKey)
            .put("termOrder", g.termOrder)
            .put("credit", g.credit)
            .put("scoreText", g.scoreText)
            .put("gpa", g.gpa)
            .put("category", g.category)
            .put("examNature", g.examNature)
            .put("teacher", g.teacher)
            .put("passed", g.passed)
            .put("gpaEstimated", g.gpaEstimated)
            .put("scoreEstimated", g.scoreEstimated)
            .put("jxbId", g.jxbId)
            .put("rawXnm", g.rawXnm)
            .put("rawXqm", g.rawXqm)
        // 等级制（优秀 / 及格）没有数值分：不写这个键，恢复出来仍是 null。
        g.score?.let { o.put("score", it) }
        if (g.subScores.isNotEmpty()) {
            val subArray = JSONArray()
            g.subScores.forEach { s ->
                subArray.put(
                    JSONObject()
                        .put("itemName", s.itemName)
                        .put("weightText", s.weightText)
                        .put("scoreText", s.scoreText),
                )
            }
            o.put("subScores", subArray)
        }
        gradeArray.put(o)
    }

    val templateJson = data.template?.let { t ->
        val periods = JSONArray()
        t.periodTimes.forEach { p ->
            periods.put(
                JSONObject()
                    .put("period", p.period)
                    .put("start", p.start.toString())
                    .put("end", p.end.toString()),
            )
        }
        JSONObject()
            .put("id", t.id)
            .put("classMinutes", t.classMinutes)
            .put("breakMinutes", t.breakMinutes)
            .put("groupSizes", JSONArray(t.groupSizes))
            .put("periods", periods)
    }

    return JSONObject()
        .put("app", "Hi课表")
        .put("kind", BACKUP_KIND)
        .put("version", BACKUP_VERSION)
        .put("exportedAt", (data.exportedAt ?: LocalDateTime.now()).format(BACKUP_EXPORTED_AT))
        .put("semesters", semesterArray)
        .put("courses", courseArray)
        .apply { templateJson?.let { put("template", it) } }
        .put("exams", examArray)
        .put("grades", gradeArray)
        .put("settings", settingsToJson(data.settings))
        .toString(2)
}

private fun settingsToJson(s: BackupSettings): JSONObject {
    val o = JSONObject()
        .put("notificationsEnabled", s.notificationsEnabled)
        .put("classReminderMinutes", s.classReminderMinutes)
        .put("dailyReminderEnabled", s.dailyReminderEnabled)
        .put("dailyReminderTime", s.dailyReminderTime.format(BACKUP_SETTINGS_TIME))
        .put("lastViewedWeek", s.lastViewedWeek)
        .put("showOtherWeekCourses", s.showOtherWeekCourses)
        .put("autoCheckUpdate", s.autoCheckUpdate)
        .put("releaseChannel", s.releaseChannel.name)
        .put("periods", s.periodTimes.joinToString(";") { "${it.period}|${it.start}|${it.end}" })
    s.selectedSemesterId?.let { o.put("selectedSemesterId", it) }
    s.activeTemplateId?.let { o.put("activeTemplateId", it) }
    return o
}

/**
 * 解析备份文本。
 *
 * 宽容策略分两层：
 * - **顶层**必须是本 App 的备份（`kind` 对得上、版本不超过本机支持的），否则整份拒绝；
 * - **条目**坏了（缺 id、星期越界、学分负数…）只跳过那一条并计入 [BackupData.skipped]。
 *
 * 「版本比本机新」必须拒绝而不是硬读：新版本可能换了字段含义，读进来会写出一份比原文件
 * 更残缺的库，比直接说「请先更新」更糟。
 */
fun parseBackup(text: String): BackupData {
    // 记事本 / 某些编辑器会写 BOM，JSONObject 会把它当非法字符：读得懂的文件被判成坏文件。
    val body = text.removePrefix("\uFEFF").trim()
    if (body.isEmpty()) throw BackupJsonException("文件是空的")
    val root = try {
        JSONObject(body)
    } catch (e: JSONException) {
        throw BackupJsonException("这不是备份文件")
    }

    if (root.optString("kind") != BACKUP_KIND) {
        // 单张课表的 JSON 是这里最容易撞上的误选：给它一条能照着走的提示，
        // 而不是笼统的「解析失败」。
        throw if (root.has("semester")) {
            BackupJsonException("这是单张课表文件，不是完整备份；请在课表页「更多 → 导入为 JSON」里导入它")
        } else {
            BackupJsonException("这不是备份文件")
        }
    }
    val version = root.optInt("version", 0)
    if (version > BACKUP_VERSION) {
        throw BackupJsonException("备份来自更新版本的 Hi 课表，请先更新 App 再恢复")
    }
    if (version < 1) throw BackupJsonException("这不是备份文件")

    var skipped = 0

    val semesters = mutableListOf<Semester>()
    root.optJSONArray("semesters")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o == null) {
                skipped++
                continue
            }
            val id = o.optString("id").trim()
            if (id.isEmpty()) {
                skipped++
                continue
            }
            semesters += Semester(
                id = id,
                name = o.optString("name").trim().ifBlank { "未命名学期" },
                // 解析不出来 = 不知道（见 Semester.startDate），不拿今天兜底。
                startDate = runCatching { LocalDate.parse(o.optString("startDate")) }.getOrNull(),
                totalWeeks = o.optInt("totalWeeks", DEFAULT_SEMESTER_WEEKS)
                    .coerceIn(1, MAX_SEMESTER_WEEKS),
                jwTermKey = o.optString("jwTermKey").trim().ifBlank { null },
            )
        }
    }

    // 课程挂在一个不存在的学期上是脏数据（正常导出不可能出现，手改文件会出现）：
    // 直接落库会被外键拒掉、连带整次恢复失败，所以在这里就拦下。
    val semesterIds = semesters.mapTo(HashSet()) { it.id }

    val courses = mutableListOf<Course>()
    root.optJSONArray("courses")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            val semesterId = o?.optString("semesterId")?.trim().orEmpty()
            val name = o?.optString("name")?.trim().orEmpty()
            val dayOfWeek = o?.optInt("dayOfWeek", 1) ?: 1
            if (o == null || name.isEmpty() || semesterId !in semesterIds || dayOfWeek !in 1..7) {
                skipped++
                continue
            }
            // 节次上限取宽松值（内置 10 节，自建作息可能更多），坏数据夹回范围即可。
            val startPeriod = o.optInt("startPeriod", 1).coerceIn(1, 30)
            val endPeriod = maxOf(startPeriod, o.optInt("endPeriod", startPeriod)).coerceIn(1, 30)
            courses += Course(
                id = 0,
                semesterId = semesterId,
                name = name,
                teacher = o.optString("teacher"),
                location = o.optString("location"),
                nature = o.optString("nature"),
                colorArgb = o.optLong("colorArgb", 0xFFBBDEFB).toInt(),
                weeksExpr = o.optString("weeksExpr"),
                dayOfWeek = dayOfWeek,
                startPeriod = startPeriod,
                endPeriod = endPeriod,
                note = o.optString("note"),
                origin = CourseOrigin.fromCode(o.optString("origin").ifBlank { null }),
            )
        }
    }

    val exams = mutableListOf<Exam>()
    root.optJSONArray("exams")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            val id = o?.optString("id")?.trim().orEmpty()
            val courseName = o?.optString("courseName")?.trim().orEmpty()
            if (o == null || id.isEmpty() || courseName.isEmpty()) {
                skipped++
                continue
            }
            exams += Exam(
                id = id,
                termKey = o.optString("termKey"),
                termOrder = o.optInt("termOrder", 0),
                courseName = courseName,
                courseCode = o.optString("courseCode"),
                examType = o.optString("examType"),
                // 时间本来就可能缺（教务写「时间待定」）：解析不出来留 null，界面显示 rawTime 原文，
                // 这不算脏数据，不计数。
                date = runCatching { LocalDate.parse(o.optString("date")) }.getOrNull(),
                start = runCatching { LocalTime.parse(o.optString("start")) }.getOrNull(),
                end = runCatching { LocalTime.parse(o.optString("end")) }.getOrNull(),
                rawTime = o.optString("rawTime"),
                location = o.optString("location"),
                seat = o.optString("seat"),
                campus = o.optString("campus"),
                invigilator = o.optString("invigilator"),
            )
        }
    }

    val grades = mutableListOf<Grade>()
    root.optJSONArray("grades")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            val id = o?.optString("id")?.trim().orEmpty()
            val courseName = o?.optString("courseName")?.trim().orEmpty()
            if (o == null || id.isEmpty() || courseName.isEmpty()) {
                skipped++
                continue
            }
            val credit = o.optDouble("credit", 0.0)
            if (credit.isNaN() || credit < 0) {
                skipped++
                continue
            }
            val gpa = o.optDouble("gpa", 0.0)
            grades += Grade(
                id = id,
                courseName = courseName,
                courseCode = o.optString("courseCode"),
                termKey = o.optString("termKey"),
                termOrder = o.optInt("termOrder", 0),
                credit = credit,
                scoreText = o.optString("scoreText"),
                // JSONObject 没有「值是 null」这回事：键不在 = 没有数值分。
                score = if (o.has("score") && !o.isNull("score")) o.optDouble("score") else null,
                gpa = if (gpa.isNaN()) 0.0 else gpa,
                category = o.optString("category"),
                examNature = o.optString("examNature"),
                teacher = o.optString("teacher"),
                passed = o.optBoolean("passed", false),
                gpaEstimated = o.optBoolean("gpaEstimated", false),
                scoreEstimated = o.optBoolean("scoreEstimated", false),
                jxbId = o.optString("jxbId"),
                rawXnm = o.optString("rawXnm"),
                rawXqm = o.optString("rawXqm"),
                subScores = parseSubScores(o.optJSONArray("subScores")),
            )
        }
    }

    val template = root.optJSONObject("template")?.let(::parseTemplate)

    return BackupData(
        semesters = semesters,
        courses = courses,
        template = template,
        exams = exams,
        grades = grades,
        settings = parseSettings(root.optJSONObject("settings")),
        exportedAt = runCatching { LocalDateTime.parse(root.optString("exportedAt"), BACKUP_EXPORTED_AT) }
            .getOrNull(),
        skipped = skipped,
    )
}

/**
 * 作息表：解析不出来就用内置默认值（`ScheduleTemplate` 的默认参数），
 * 但**不返回 null**——文件里写了作息却读成 null 会让用户以为「作息没备份」。
 */
private fun parseTemplate(o: JSONObject): ScheduleTemplate {
    val groups = o.optJSONArray("groupSizes")?.let { arr ->
        (0 until arr.length()).mapNotNull { arr.optInt(it, 0).takeIf { v -> v > 0 } }
    }
    val periods = mutableListOf<PeriodTime>()
    o.optJSONArray("periods")?.let { arr ->
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val number = p.optInt("period", 0)
            val start = runCatching { LocalTime.parse(p.optString("start")) }.getOrNull()
            val end = runCatching { LocalTime.parse(p.optString("end")) }.getOrNull()
            if (number > 0 && start != null && end != null) {
                periods += PeriodTime(number, start, end)
            }
        }
    }
    return ScheduleTemplate(
        id = o.optString("id").trim().ifBlank { DEFAULT_TEMPLATE_ID },
        classMinutes = o.optInt("classMinutes", 45).takeIf { it > 0 } ?: 45,
        breakMinutes = o.optInt("breakMinutes", 5).coerceAtLeast(0),
        groupSizes = groups?.takeIf { it.size == 3 } ?: listOf(4, 4, 2),
        periodTimes = periods.ifEmpty { DEFAULT_PERIOD_TIMES },
    )
}

private fun parseSettings(o: JSONObject?): BackupSettings {
    val defaults = BackupSettings()
    if (o == null) return defaults
    val time = runCatching { LocalTime.parse(o.optString("dailyReminderTime"), BACKUP_SETTINGS_TIME) }
        .getOrNull()
    val periods = o.optString("periods").split(";").mapNotNull { part ->
        val p = part.split("|")
        if (p.size == 3) {
            runCatching { PeriodTime(p[0].toInt(), LocalTime.parse(p[1]), LocalTime.parse(p[2])) }
                .getOrNull()
        } else null
    }
    return BackupSettings(
        selectedSemesterId = o.optString("selectedSemesterId").trim().ifBlank { null },
        notificationsEnabled = o.optBoolean("notificationsEnabled", defaults.notificationsEnabled),
        classReminderMinutes = o.optInt("classReminderMinutes", defaults.classReminderMinutes)
            .coerceIn(1, 60),
        dailyReminderEnabled = o.optBoolean("dailyReminderEnabled", defaults.dailyReminderEnabled),
        dailyReminderTime = time ?: defaults.dailyReminderTime,
        lastViewedWeek = o.optInt("lastViewedWeek", defaults.lastViewedWeek).coerceAtLeast(1),
        showOtherWeekCourses = o.optBoolean("showOtherWeekCourses", defaults.showOtherWeekCourses),
        autoCheckUpdate = o.optBoolean("autoCheckUpdate", defaults.autoCheckUpdate),
        releaseChannel = UpdateChannel.fromKey(o.optString("releaseChannel").ifBlank { null }),
        activeTemplateId = o.optString("activeTemplateId").trim().ifBlank { null },
        periodTimes = periods.ifEmpty { DEFAULT_PERIOD_TIMES },
    )
}

/** 导出时从当前设置里挑出该带走的那几项。 */
fun UserSettings.toBackupSettings(): BackupSettings = BackupSettings(
    selectedSemesterId = selectedSemesterId,
    notificationsEnabled = notificationsEnabled,
    classReminderMinutes = classReminderMinutes,
    dailyReminderEnabled = dailyReminderEnabled,
    dailyReminderTime = dailyReminderTime,
    lastViewedWeek = lastViewedWeek,
    showOtherWeekCourses = showOtherWeekCourses,
    autoCheckUpdate = autoCheckUpdate,
    releaseChannel = releaseChannel,
    activeTemplateId = activeTemplateId,
    periodTimes = periodTimes,
)

/**
 * 恢复时把备份里的设置还原成 [UserSettings]。
 *
 * `defaultSemesterCreated` **恒为 true**：备份里可能一张课表都没有（用户清空后备份的），
 * 若照原样写 false，App 下次启动会「很贴心」地自动建一张默认学期，恢复出来的空库
 * 就凭空多出一张空课表。
 */
fun BackupSettings.toUserSettings(): UserSettings = UserSettings(
    selectedSemesterId = selectedSemesterId,
    defaultSemesterCreated = true,
    notificationsEnabled = notificationsEnabled,
    classReminderMinutes = classReminderMinutes,
    dailyReminderEnabled = dailyReminderEnabled,
    dailyReminderTime = dailyReminderTime,
    activeTemplateId = activeTemplateId,
    periodTimes = periodTimes,
    lastViewedWeek = lastViewedWeek,
    showOtherWeekCourses = showOtherWeekCourses,
    autoCheckUpdate = autoCheckUpdate,
    releaseChannel = releaseChannel,
)

/** 备份里的分项明细：老备份没有这个键，读到 null 就当没有缓存，点开课程行时会重新抓。 */
private fun parseSubScores(array: JSONArray?): List<GradeSubScore> {
    if (array == null) return emptyList()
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
