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
