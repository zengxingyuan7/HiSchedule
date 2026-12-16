package com.hischedule.app.domain

/**
 * 教务「空闲教室查询」返回的一间教室。
 *
 * 字段全部照教务原文保留，怎么显示由这一层的两个派生属性决定——页面上不要自己再裁字符串，
 * 否则「钟海楼03028」这种带楼栋前缀的写法会在不同地方被处理成两种样子。
 */
data class EmptyRoom(
    /** 教室编号（教务的 `cdbh`），同一栋楼里唯一，用来去重。 */
    val code: String,
    /** 教务给的教室名，可能是「钟海楼03028」也可能是「03028」。 */
    val name: String,
    /** 所属校区（`xqmc`），如「湖光校区」；教务没给时为空串。 */
    val campus: String,
    /** 所属教学楼（`jxlmc`，缺省时退回 `lh` 或从教室名里截）。 */
    val building: String,
    /**
     * 楼栋的查询主键（优先 `lh`，缺失时退回 `jxlmc` / 楼栋显示名）。
     *
     * 不显示；显示名始终看 [building]。现在楼栋只在结果区本地筛选，按显示名分组，
     * 这个键仅作归组 / 测试用。
     */
    val buildingKey: String = building,
    /** 楼层（`lch`），教务有时给「3」、有时给「3楼」，统一在 [floorText] 里收口。 */
    val floor: String,
    /** 教室类别（`cdlbmc`）：多媒体教室 / 机房 / 普通教室…… */
    val type: String,
    /** 座位数（`zws`），教务偶尔给空串，按 0 处理。 */
    val seats: Int,
) {
    /**
     * 行标题：去掉楼栋前缀的教室号。
     *
     * 分组标题已经写着「钟海楼」，行里再重复一遍「钟海楼」只会把真正的编号挤到右边。
     */
    val displayName: String
        get() {
            val trimmed = name.trim()
            val prefix = building.trim()
            return if (prefix.isNotEmpty() && trimmed.startsWith(prefix)) {
                trimmed.removePrefix(prefix).trim().ifEmpty { trimmed }
            } else {
                trimmed
            }
        }

    /** 楼层写成「3 楼」；教务给的是空串或「-」时整段不显示。 */
    val floorText: String?
        get() {
            val raw = floor.trim().trimEnd('楼').trim()
            return raw.takeIf { it.isNotEmpty() && it != "-" }?.let { "$it 楼" }
        }

    /** 副标题：「3 楼 · 多媒体教室」，两段都缺时为空串（行里就不画第二行）。 */
    val detail: String
        get() = listOfNotNull(floorText, type.trim().ifEmpty { null }).joinToString(" · ")

    /** 行尾读数：「60 座」。座位数未知时不显示，不写「0 座」骗人。 */
    val seatsText: String?
        get() = seats.takeIf { it > 0 }?.let { "$it 座" }
}

/**
 * 空教室筛选用的一个选项：校区（`xqh_id`）或楼栋（`lh`）。
 *
 * 两种下拉在教务那边是同一个形状（值 + 名字），共用这一份类型；
 * [id] 为 null 表示「全部」——接口对空串就是全查。
 */
data class EmptyRoomOption(val id: String, val name: String)

/**
 * 只保留当前校区的教室。
 *
 * 查询已经带 `xqh_id`，这里再兜一层，防止接口偶发混入别的校区。整批都没有
 * `xqmc` 时放行：那是老接口口径，严格筛会把教室全筛没。
 */
fun filterEmptyRoomsByCampus(rooms: List<EmptyRoom>, campusName: String): List<EmptyRoom> {
    val target = campusName.trim()
    if (target.isEmpty()) return rooms
    return if (rooms.any { it.campus.isNotBlank() }) {
        rooms.filter { it.campus.trim() == target }
    } else {
        rooms
    }
}

/**
 * 从一次查询结果里的教室推导楼栋选项，按 [EmptyRoom.buildingKey] 去重、按显示名排序。
 *
 * 空教室页的楼栋筛选条（`EmptyRoomBuildingRail`）按 [EmptyRoom.building] 显示名分组、
 * 并带上每栋的间数，不做服务端楼栋过滤，也不用这个函数。这里保留为归组工具与单测用。
 */
fun emptyRoomBuildingOptions(rooms: List<EmptyRoom>): List<EmptyRoomOption> {
    val namesByKey = LinkedHashMap<String, String>()
    rooms.forEach { room ->
        val key = room.buildingKey.trim().ifEmpty { room.building.trim() }
        val name = room.building.trim().ifEmpty { key }
        if (key.isEmpty() || name.isEmpty()) return@forEach
        val previous = namesByKey[key]
        if (previous == null || name.length < previous.length) namesByKey[key] = name
    }
    return namesByKey.map { (id, name) -> EmptyRoomOption(id = id, name = name) }
        .sortedWith(compareBy<EmptyRoomOption> { it.name }.thenBy { it.id })
}
