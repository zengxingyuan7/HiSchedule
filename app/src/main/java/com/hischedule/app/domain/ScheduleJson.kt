package com.hischedule.app.domain

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 课表 JSON 导出/导入。结构自包含（学期信息 + 全部课程），不带本地 id：
 * 导入时按学期身份（[Semester.jwTermKey] 优先，其次规范化的学期名）找已有学期覆盖，
 * 找不到就新建——同学之间互传文件即插即用。
 *
 * ```
 * {
 *   "app": "Hi课表",
 *   "version": 1,
 *   "exportedAt": "2026-12-03T08:40:00.000",
 *   "semester": { "name": "2026-2027 第1学期", "startDate": "2026-09-01", "totalWeeks": 20,
 *                 "jwTermKey": "2026-3" },
 *   "courses": [ { "name": "...", "teacher": "...", "location": "...", "weeksExpr": "1-16周",
 *                  "dayOfWeek": 1, "startPeriod": 1, "endPeriod": 2, ... } ]
 * }
 * ```
 */
const val SCHEDULE_JSON_VERSION = 1

/**
 * 导入失败的原因。**message 会原样显示给用户**，所以只能写人话。
 *
 * 存在的理由：org.json 的 `JSONObject(text)` 在文件不是 JSON（选了 txt / 图片 / 网页）
 * 时抛的是 `Value <!DOCTYPE html> of type java.lang.String cannot be converted to
 * JSONObject` 这种英文原文 —— 之前这串东西被 ViewModel 直接拼进「导入失败：…」，
 * snackbar 里会滚出一整行技术信息（2026-12-10 用户反馈「导入别的不相关文件，提示有点乱」）。
 *
 * 继承 [IllegalArgumentException] 而不是 Exception：解析层原本就用它表达「文件内容不合法」，
 * 已有调用方与测试按这个类型断言，换父类只会制造无谓的分叉。
 */
class ScheduleJsonException(message: String) : IllegalArgumentException(message)


/** 把一个学期连同它的全部课程序列化成带缩进的 JSON 文本。 */
fun scheduleToJson(
    semester: Semester,
    courses: List<Course>,
    exportedAt: LocalDateTime = LocalDateTime.now(),
): String {
    val semesterJson = JSONObject()
        .put("name", semester.name)
        .put("totalWeeks", semester.totalWeeks)
    // 开学日未知时不写这个键：写个空串或假日期，导入方都会当成真值用。
    semester.startDate?.let { semesterJson.put("startDate", it.toString()) }
    // 教务学期标识跟着文件走：换机、互传之后仍然认得「这是同一个学期」，
    // 不用退回只比学期名（见 ScheduleViewModel.sameTerm）。手建的学期没有这个键，不写。
    semester.jwTermKey?.let { semesterJson.put("jwTermKey", it) }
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
    // 记事本 / 部分编辑器会在开头写 BOM，JSONObject 会把它当成非法字符：
    // 一个读得懂的文件因此被判成坏文件。先去掉再解析。
    val body = text.removePrefix("\uFEFF").trim()
    if (body.isEmpty()) throw ScheduleJsonException("文件是空的")
    // 顶层必须是对象：不是 JSON（txt / 图片 / 网页另存）、顶层是数组，都会抛 JSONException。
    // 这里统一换成一句用户能读的话，不让 org.json 的英文原文漏出去。
    val root = try {
        JSONObject(body)
    } catch (e: JSONException) {
        throw ScheduleJsonException("这不是课表文件")
    }
    // 有 courses 键却不是数组：结构不对，按「不是课表」处理。
    // 不能落到下面「文件里没有课程」——那句话听起来像文件里的课程被清空了。
    if (root.has("courses") && root.optJSONArray("courses") == null) {
        throw ScheduleJsonException("这不是课表文件")
    }
    // 完整备份（`BackupJson.kt`）里也有 courses 数组，照单张课表读会把所有学期的课
    // 一股脑塞进一个「导入的课表」。这里先认出来，指回真正的入口。
    if (root.optString("kind") == BACKUP_KIND) {
        throw ScheduleJsonException("这是完整备份文件，请到「我的 → 数据 → 从备份恢复」还原")
    }
    val semesterJson = root.optJSONObject("semester") ?: JSONObject()
    val name = semesterJson.optString("name", "导入的课表").trim().ifBlank { "导入的课表" }
    // 文件里没有开学日（或写坏了）= 不知道，不再兜底成「今天」：那会凭空造出一个
    // 完全错误的第 1 周。留 null 由界面提示用户自己填（见 Semester.startDate）。
    val startDate = runCatching { LocalDate.parse(semesterJson.optString("startDate")) }
        .getOrNull()
    val totalWeeks = semesterJson.optInt("totalWeeks", DEFAULT_SEMESTER_WEEKS)
        .coerceIn(1, MAX_SEMESTER_WEEKS)
    // 老文件没有这个键：留空，落库时退回按规范化的学期名比对（见 ScheduleViewModel.sameTerm）。
    val jwTermKey = semesterJson.optString("jwTermKey").trim().ifBlank { null }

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
    // 是合法 JSON、但没有一门课：可能是别的 App 的配置，也可能是导出时被清空了。
    // 两种都不用更长的解释，「文件里没有课程」就能让人判断下一步。
    if (courses.isEmpty()) throw ScheduleJsonException("文件里没有课程")
    return ImportedSchedule(
        semester = Semester(
            id = "",
            name = name,
            startDate = startDate,
            totalWeeks = totalWeeks,
            jwTermKey = jwTermKey,
        ),
        courses = courses,
    )
}
