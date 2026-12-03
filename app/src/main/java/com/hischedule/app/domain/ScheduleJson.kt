package com.hischedule.app.domain

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 课表 JSON 导出/导入。结构自包含（学期信息 + 全部课程），不带本地 id：
 * 导入时按学期名找已有学期覆盖，找不到就新建——同学之间互传文件即插即用。
 *
 * ```
 * {
 *   "app": "Hi课表",
 *   "version": 1,
 *   "exportedAt": "2026-12-03T08:40:00.000",
 *   "semester": { "name": "2026-2027 第1学期", "startDate": "2026-09-01", "totalWeeks": 20 },
 *   "courses": [ { "name": "...", "teacher": "...", "location": "...", "weeksExpr": "1-16周",
 *                  "dayOfWeek": 1, "startPeriod": 1, "endPeriod": 2, ... } ]
 * }
 * ```
 */
const val SCHEDULE_JSON_VERSION = 1

/** 把一个学期连同它的全部课程序列化成带缩进的 JSON 文本。 */
fun scheduleToJson(
    semester: Semester,
    courses: List<Course>,
    exportedAt: LocalDateTime = LocalDateTime.now(),
): String {
    val semesterJson = JSONObject()
        .put("name", semester.name)
        .put("startDate", semester.startDate.toString())
        .put("totalWeeks", semester.totalWeeks)
    val courseArray = JSONArray()
    courses.forEach { course ->
        courseArray.put(
            JSONObject()
                .put("name", course.name)
                .put("teacher", course.teacher)
                .put("location", course.location)
                .put("nature", course.nature)
                .put("colorArgb", course.colorArgb.toLong() and 0xFFFFFFFFL)
                .put("weeksExpr", course.weeksExpr)
                .put("dayOfWeek", course.dayOfWeek)
                .put("startPeriod", course.startPeriod)
                .put("endPeriod", course.endPeriod)
                .put("note", course.note),
        )
    }
    return JSONObject()
        .put("app", "Hi课表")
        .put("version", SCHEDULE_JSON_VERSION)
        .put("exportedAt", exportedAt.toString())
        .put("semester", semesterJson)
        .put("courses", courseArray)
        .toString(2)
}

/** 从 JSON 文本解析出的课表：学期定义 + 课程列表（id 待落库时重新分配）。 */
data class ImportedSchedule(val semester: Semester, val courses: List<Course>)

/**
 * 解析课表 JSON。字段尽量宽容：缺省都有兜底值，课程名为空的条目跳过；
 * 一门课都没有、或整个文件不是 JSON 时抛异常，由调用方统一提示。
 */
fun parseScheduleJson(text: String): ImportedSchedule {
    val root = JSONObject(text)
    val semesterJson = root.optJSONObject("semester") ?: JSONObject()
    val name = semesterJson.optString("name", "导入的课表").trim().ifBlank { "导入的课表" }
    val startDate = runCatching { LocalDate.parse(semesterJson.optString("startDate")) }
        .getOrDefault(LocalDate.now())
    val totalWeeks = semesterJson.optInt("totalWeeks", DEFAULT_SEMESTER_WEEKS)
        .coerceIn(1, MAX_SEMESTER_WEEKS)

    val courses = mutableListOf<Course>()
    val courseArray = root.optJSONArray("courses") ?: JSONArray()
    for (i in 0 until courseArray.length()) {
        val item = courseArray.optJSONObject(i) ?: continue
        val courseName = item.optString("name").trim()
        if (courseName.isEmpty()) continue
        // 节次上限取个宽松值（内置时间表 10 节，自建时间表可能更多），坏数据夹回范围即可。
        val startPeriod = item.optInt("startPeriod", 1).coerceIn(1, 30)
        val endPeriod = maxOf(startPeriod, item.optInt("endPeriod", startPeriod))
            .coerceIn(1, 30)
        courses.add(
            Course(
                id = 0,
                semesterId = "",
                name = courseName,
                teacher = item.optString("teacher"),
                location = item.optString("location"),
                nature = item.optString("nature"),
                // colorArgb 可能超出 Int 正数范围（0xFF…），导出时按无符号长整数存。
                colorArgb = item.optLong("colorArgb", 0xFFBBDEFB).toInt(),
                weeksExpr = item.optString("weeksExpr"),
                dayOfWeek = item.optInt("dayOfWeek", 1).coerceIn(1, 7),
                startPeriod = startPeriod,
                endPeriod = endPeriod,
                note = item.optString("note"),
            ),
        )
    }
    if (courses.isEmpty()) throw IllegalArgumentException("文件里没有课程")
    return ImportedSchedule(
        semester = Semester(id = "", name = name, startDate = startDate, totalWeeks = totalWeeks),
        courses = courses,
    )
}
