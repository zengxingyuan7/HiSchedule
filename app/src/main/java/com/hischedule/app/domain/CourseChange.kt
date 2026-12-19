package com.hischedule.app.domain

import org.json.JSONArray
import org.json.JSONObject

/** 一次同步里某门课的变动类型。 */
enum class ChangeType {
    /** 教务新排进来一门课。 */
    ADDED,

    /** 同一门课的时段 / 教室被改了（也可能是一段被撤、另一段被加）。 */
    MOVED,

    /** 教务不再有这门课。 */
    REMOVED,
}

/**
 * 一门课这次的变化。
 *
 * [detail] 是直接给人看的一句话，例如：
 * - `周三 第3-4节 明德楼A203`（新增 / 取消时的位置）
 * - `周一 第1-2节 明德楼A203 → 周三 第3-4节 明德楼B105`（调课）
 */
data class CourseChange(
    val type: ChangeType,
    val courseName: String,
    val detail: String,
)

/**
 * 最近一次同步产生的变更汇总。存一条、显示一条——用户只关心「这次刷新动了什么」。
 *
 * 只留最近一次而不是历史列表：这是「刚发生了什么」的提示，不是审计日志。
 * 历史看课表本身就有。
 */
data class CourseChangeReport(
    val semesterId: String,
    val semesterName: String,
    val atMillis: Long,
    val changes: List<CourseChange>,
)

/** 一门课「在哪儿上」的签名：星期 + 起止节次 + 地点。老师变了不算课表异动。 */
private fun slotSignature(course: Course): String =
    "${course.dayOfWeek}|${course.startPeriod}|${course.endPeriod}|${course.location}"

/** 提示里的展示顺序：调课 → 新增 → 取消。 */
private val CHANGE_ORDER = mapOf(
    ChangeType.MOVED to 0,
    ChangeType.ADDED to 1,
    ChangeType.REMOVED to 2,
)

private val WEEKDAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

private fun slotText(course: Course): String = buildString {
    append(WEEKDAY_NAMES.getOrElse(course.dayOfWeek - 1) { "周?" })
    append(' ')
    append(
        if (course.startPeriod == course.endPeriod) {
            "第${course.startPeriod}节"
        } else {
            "第${course.startPeriod}-${course.endPeriod}节"
        },
    )
    if (course.location.isNotBlank()) {
        append(' ')
        append(course.location)
    }
}

/**
 * 逐门比对同一学期的两份课表，产出「新增 / 调课 / 取消」。
 *
 * 课程身份 = 课名（和对账 `planCourseMerge` 同一口径）：一门课从周三挪到周五，
 * 在用户眼里是「这门课改时间了」，不是「删了一门又加了一门」。
 *
 * [existing] 为空时返回空列表：那是**首次导入**，30 门课全都会是「新增」，
 * 报出来只是噪声——用户本来就知道自己刚导了一张课表。
 *
 * 只看「在哪上」（星期 / 节次 / 地点）：换老师、改周次范围不报，
 * 那些不属于「课表异动」让人意外的那一类，报了反而让提示变吵。
 *
 * 只比**教务来源**（[CourseOrigin.JW]）的课：手动添加的课不会被合并逻辑删掉，教务里
 * 也本来就没有它们；拿整张课表去比，每次同步都会把手动课误报成「取消」，把用户手动
 * 给教务课补的时段误报成「调课」。库里一门教务课都没有时等同于首次导入，返回空。
 *
 * 注意 [incoming] 不按 origin 过滤：它来自教务解析，解析层不填 origin（默认 MANUAL），
 * 要等入库合并时 `planCourseMerge` 才标成 JW。按 origin 滤掉会把新取回的课全滤没，
 * 旧课反而全被报成「取消」。
 */
fun diffCourses(existing: List<Course>, incoming: List<Course>): List<CourseChange> {
    val oldJw = existing.filter { it.origin == CourseOrigin.JW }
    if (oldJw.isEmpty()) return emptyList()
    val oldGroups = oldJw.groupBy { it.name.trim() }
    val newGroups = incoming.groupBy { it.name.trim() }
    val out = mutableListOf<CourseChange>()

    newGroups.forEach { (name, rows) ->
        val old = oldGroups[name]
        if (old == null) {
            out += CourseChange(ChangeType.ADDED, name, slotText(rows.first()))
            return@forEach
        }
        val oldSignatures = old.mapTo(HashSet()) { slotSignature(it) }
        val newSignatures = rows.mapTo(HashSet()) { slotSignature(it) }
        if (oldSignatures == newSignatures) return@forEach

        // 一对一取代表行：一门课多段时，只报第一处「旧有今无」与第一处「今有旧无」，
        // 把整门课的所有时段都堆进一句话会溢出提示条。
        val gone = old.firstOrNull { slotSignature(it) !in newSignatures }
        val added = rows.firstOrNull { slotSignature(it) !in oldSignatures }
        val detail = when {
            gone != null && added != null -> "${slotText(gone)} → ${slotText(added)}"
            gone != null -> "取消 ${slotText(gone)}"
            added != null -> "增加 ${slotText(added)}"
            else -> ""
        }
        out += CourseChange(ChangeType.MOVED, name, detail)
    }

    oldGroups.forEach { (name, rows) ->
        if (name !in newGroups) {
            out += CourseChange(ChangeType.REMOVED, name, slotText(rows.first()))
        }
    }

    // 调课最该先看（它要求用户改计划），然后是新增，最后是取消。
    // 用显式权重而不是 `type.ordinal`：枚举的声明顺序是数据模型的语义（ADDED 在最前），
    // 和「谁最该被先看到」不是一回事——按 ordinal 排会把新增顶到调课前面。
    return out.sortedWith(compareBy({ CHANGE_ORDER[it.type] ?: 3 }, { it.courseName }))
}

// ---------------------------------------------------------------- 存储编解码

/**
 * 变更汇总 → JSON 字符串（存 DataStore 用）。
 *
 * 手写而不是引序列化框架：这一个结构不值得为它加依赖，编解码也更容易对着测。
 */
fun CourseChangeReport.toJson(): String = JSONObject().apply {
    put("semesterId", semesterId)
    put("semesterName", semesterName)
    put("at", atMillis)
    put("changes", JSONArray().apply {
        changes.forEach { change ->
            put(
                JSONObject().apply {
                    put("type", change.type.name)
                    put("name", change.courseName)
                    put("detail", change.detail)
                },
            )
        }
    })
}.toString()

/** 解析失败 / 字段缺失一律返回 null：这条提示本来就是附带的，坏数据不该拦住启动。 */
fun parseCourseChangeReport(raw: String?): CourseChangeReport? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        val root = JSONObject(raw)
        val array = root.optJSONArray("changes") ?: JSONArray()
        val changes = (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val name = item.optString("name")
            if (name.isBlank()) return@mapNotNull null
            val type = runCatching { ChangeType.valueOf(item.optString("type")) }.getOrNull()
                ?: ChangeType.MOVED
            CourseChange(type, name, item.optString("detail"))
        }
        if (changes.isEmpty()) return null
        CourseChangeReport(
            semesterId = root.optString("semesterId"),
            semesterName = root.optString("semesterName"),
            atMillis = root.optLong("at"),
            changes = changes,
        )
    }.getOrNull()
}
