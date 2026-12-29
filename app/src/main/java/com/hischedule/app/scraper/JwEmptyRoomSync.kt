package com.hischedule.app.scraper

import android.content.Context
import com.hischedule.app.domain.EmptyRoom
import com.hischedule.app.domain.EmptyRoomOption
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.select.Elements
import java.io.IOException
import java.net.URLEncoder

/**
 * 教务「空闲教室查询」：正方 `cdjy` 模块。
 *
 * 三步：GET 桌面查询页读校区清单；按校区 POST 移动端楼栋接口拿该校区楼栋；再按
 * 校区 + 楼栋 + 周次 + 节次 POST 查询接口。
 *
 * **楼栋按校区取，且是查询条件**：桌面查询页的 `<select name=lh>` 是全校 33 栋写死、
 * 不随校区变，不能用；真正的按校区楼栋清单在移动端页面用的接口
 * `/cdjy/cdjyMobile_cxXqlhList.html`（`xqh_id` → `[{JXLDM, JXLMC}]`，真实网页里切换
 * 校区后就是调它重填楼栋选择器）。查询接口的 `lh` 传 `JXLDM`，服务端只返回该栋的
 * 空教室——一次一栋，不用再拉整校区几百条再本地筛。
 *
 * 这是**实时数据**，落库没有意义：这一秒空，下一节就可能有课。所以这里只做「查一次、
 * 返回一份列表」，不缓存、不排历史。
 *
 * 接口与参数口径照搬参考实现（`GDOU-haida-schedule` 的 `gdouEndpoints.ts` /
 * `campusToolsParser.ts`，GPL-3.0，© aoligei233666）及 2026-12-16 抓到的真实网页 JS。
 */
object JwEmptyRoomSync {

    /** 查询页：既是校区下拉的来源，也是接口的 Referer。 */
    private const val PAGE_PATH = "/cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&layout=default"

    /** 查询接口：同一路径加 `doType=query`。 */
    private const val QUERY_PATH = "/cdjy/cdjy_cxKxcdlb.html?doType=query&gnmkdm=N2155"

    /** 移动端网页按校区取楼栋清单用的接口（真实网页 `getLhxxList(xqh_id)`）。 */
    private const val BUILDINGS_PATH = "/cdjy/cdjyMobile_cxXqlhList.html"

    /** 教务单页最多返回的条数（`queryModel.showCount`）。 */
    private const val PAGE_SIZE = 200

    /** 翻页上限：200×50 足够覆盖单个校区一个时段，也防止接口异常时无限翻页。 */
    private const val MAX_PAGES = 50

    /** 查询页上的校区下拉。 */
    data class Options(
        val campuses: List<EmptyRoomOption>,
    )

    /**
     * 只读校区清单。
     *
     * 桌面查询页的楼栋下拉是全校 33 栋写死在一起、不随校区变，读它没有意义；楼栋
     * 改走 [fetchBuildings] 按校区取。教室类别（`cdlb_id`）对「哪儿能坐下」没有
     * 决定作用，不进界面。
     */
    fun fetchOptions(session: JwNativeSession): Options {
        val html = session.getPage(PAGE_PATH, refererPath = PAGE_PATH)
        if (session.isCasLoginPage(html) || html.contains("统一身份认证")) {
            throw JwSessionExpiredException("登录已过期，请重新登录")
        }
        val doc = Jsoup.parse(html)
        return Options(campuses = readOptions(doc.select("select[name=xqh_id] option")))
    }

    /**
     * 按校区读该校区真正有的楼栋（移动端网页切校区后调的就是这个接口）。
     *
     * 返回教务顺序（大致按 JXLDM 排），[EmptyRoomOption.id] 是 `JXLDM`，查询时原样
     * 传给 `lh`。湖光 32 栋、海滨 9 栋、霞山 5 栋、阳江 16 栋，各校区互不相同。
     */
    fun fetchBuildings(session: JwNativeSession, campusId: String): List<EmptyRoomOption> {
        val body = form("xqh_id" to campusId)
        val text = session.postApi(BUILDINGS_PATH, body, refererPath = PAGE_PATH)
        if (session.isCasLoginPage(text) || text.contains("统一身份认证")) {
            throw JwSessionExpiredException("登录已过期，请重新登录")
        }
        return parseBuildingsJson(text)
    }

    /** 纯解析入口，不依赖 Android `Context`，供 JVM 单测直接调用。 */
    internal fun parseBuildingsJson(text: String): List<EmptyRoomOption> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val root = runCatching { JSONTokener(trimmed).nextValue() }.getOrNull()
            ?: throw IOException("楼栋清单解析失败")
        val items = when (root) {
            is JSONArray -> root
            is JSONObject -> root.optJSONArray("items") ?: JSONArray()
            else -> throw IOException("楼栋清单解析失败")
        }
        val seen = LinkedHashSet<String>()
        return buildList {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val id = item.firstNonEmpty("JXLDM", "lh") ?: continue
                val name = item.firstNonEmpty("JXLMC", "jxlmc") ?: continue
                if (!seen.add(id)) continue
                add(EmptyRoomOption(id = id, name = name))
            }
        }
    }

    /**
     * 一组 `<option>` 收成选项列表。
     *
     * 值就是教务的主键（校区 / 楼栋）；空值是「全部」那一项，界面上单独画，这里丢掉。
     * 名字里带「全部 / 请选择」的是同一类占位项，一并丢掉——选项列表里只留真楼真校区。
     */
    private fun readOptions(options: Elements): List<EmptyRoomOption> {
        val seen = LinkedHashSet<String>()
        return options.mapNotNull { option ->
            val id = option.attr("value").trim()
            val name = option.text().trim()
            if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
            if (name.contains("全部") || name.contains("请选择")) return@mapNotNull null
            if (!seen.add(id)) return@mapNotNull null
            EmptyRoomOption(id = id, name = name)
        }
    }

    /**
     * 查某个学期第 [week] 周、周 [dayOfWeek]、[sections] 这几节全空的教室。
     *
     * [sections] 给的是具体节次（如 1、2、3、4），内部按位或成掩码；教务那边是
     * 「这些节次都没课」的交集筛选，不是并集。
     * [campusId] 直接写入 `xqh_id`，[buildingId]（`JXLDM`）写入 `lh`，服务端按
     * 「这个校区这栋楼」过滤——实测一栋楼通常几十间，单页 200 就够。
     *
     * 仍保留按 `currentPage` 翻页兜底（大教学楼高峰期可能超过 200 间），用短页 /
     * 总数 / 无新增判停，结果按教室编号去重合并。
     */
    fun query(
        session: JwNativeSession,
        context: Context,
        xnm: String,
        xqm: String,
        week: Int,
        dayOfWeek: Int,
        sections: List<Int>,
        campusId: String,
        buildingId: String,
    ): List<EmptyRoom> {
        val seen = LinkedHashSet<String>()
        val all = mutableListOf<EmptyRoom>()
        var total: Int? = null
        var pageIndex = 1
        while (pageIndex <= MAX_PAGES) {
            val body = queryBody(
                pageIndex = pageIndex,
                xnm = xnm,
                xqm = xqm,
                week = week,
                dayOfWeek = dayOfWeek,
                sections = sections,
                campusId = campusId,
                buildingId = buildingId,
            )
            val text = session.postApi(QUERY_PATH, body, refererPath = PAGE_PATH)
            if (session.isCasLoginPage(text) || text.contains("统一身份认证")) {
                throw JwSessionExpiredException("登录已过期，请重新登录")
            }
            val parsed = parsePayload(text) { saveDump(context, text) }
            total = parsed.total ?: total
            var added = 0
            parsed.rooms.forEach { room ->
                if (seen.add(room.code)) {
                    all += room
                    added++
                }
            }
            // 优先按教务报的总数判停：服务端可能把单页条数压到比 PAGE_SIZE 小，
            // 此时「短页 = 最后一页」会把后面的页悄悄丢掉。总数未知时才用短页兜底；
            // 这一页全是重复（服务端没认分页参数）或没有新增也停，避免无限翻页。
            if (shouldStopPaging(parsed.rooms.size, total, all.size, added)) break
            pageIndex++
        }
        // 按楼栋、教室号排：同一栋楼挨在一起，页面上正好一组一张卡。
        return all.sortedWith(compareBy({ it.building }, { it.name }))
    }

    /**
     * 一页查完后是否停止翻页。
     *
     * - 教务报了总数（[total]）：只看累计去重数是否够数，不看本页条数——服务端封顶
     *   `showCount` 时每页都短，短页不代表最后一页。
     * - 总数未知：本页条数少于请求的 [PAGE_SIZE] 才是最后一页。
     * - 本页一条新教室都没有（[added] == 0）：最后一页或服务端没认分页参数，停。
     */
    internal fun shouldStopPaging(pageCount: Int, total: Int?, collected: Int, added: Int): Boolean {
        if (added == 0) return true
        if (total != null) return collected >= total
        return pageCount < PAGE_SIZE
    }

    private fun queryBody(
        pageIndex: Int,
        xnm: String,
        xqm: String,
        week: Int,
        dayOfWeek: Int,
        sections: List<Int>,
        campusId: String,
        buildingId: String,
    ): String = form(
        "fwzt" to "cx",
        "xqh_id" to campusId,
        "xnm" to xnm,
        "xqm" to xqm,
        "cdlb_id" to "",
        "cdejlb_id" to "",
        "qszws" to "",
        "jszws" to "",
        "cdmc" to "",
        "lh" to buildingId,
        "jyfs" to "0",
        "cdjylx" to "",
        "sfbhkc" to "",
        "zcd" to bitmask(listOf(week), maxIndex = 30).toString(),
        "xqj" to dayOfWeek.toString(),
        "jcd" to bitmask(sections, maxIndex = 16).toString(),
        "_search" to "false",
        "nd" to System.currentTimeMillis().toString(),
        "queryModel.showCount" to PAGE_SIZE.toString(),
        "queryModel.currentPage" to pageIndex.toString(),
        "queryModel.sortName" to "cdbh",
        "queryModel.sortOrder" to "asc",
        "time" to "0",
    )

    /**
     * 解析查询结果。
     *
     * 正常是一段 JSON（`{"items":[...]}`）；被踢回登录页时会拿回整页 HTML，那种情况
     * 在 [query] 里已经拦掉了，这里再兜一次：解析不出来就当会话没了，而不是显示「没有空教室」。
     */
    fun parse(context: Context, text: String): List<EmptyRoom> =
        parsePayload(text) { saveDump(context, text) }.rooms

    /** 纯解析入口，不依赖 Android `Context`，供 JVM 单测直接调用。 */
    internal fun parseJson(text: String): List<EmptyRoom> = parsePayload(text) {}.rooms

    /** 一页响应：本页教室 + 教务报的总数（有就带上，用于判断翻页是否结束）。 */
    private data class ParsedPage(val rooms: List<EmptyRoom>, val total: Int?)

    private fun parsePayload(text: String, onInvalidRoot: () -> Unit): ParsedPage {
        val trimmed = text.trim()
        // 空响应 = 这一组条件确实没有空教室，不是错误。
        if (trimmed.isEmpty()) return ParsedPage(emptyList(), null)
        if (!trimmed.startsWith("{")) {
            throw IOException("教务返回的不是空教室数据（可能登录状态已失效）")
        }
        val root = runCatching { JSONTokener(trimmed).nextValue() }.getOrNull()
        if (root !is JSONObject) {
            onInvalidRoot()
            throw IOException("空教室数据解析失败")
        }
        val total = listOf("totalResult", "total", "totalCount", "records")
            .firstNotNullOfOrNull { key ->
                root.optInt(key, -1).takeIf { it >= 0 }
            }
        val items = when (val raw = root.opt("items") ?: root.opt("rows")) {
            is JSONArray -> raw
            else -> return ParsedPage(emptyList(), total)
        }
        val seen = LinkedHashSet<String>()
        val rooms = mutableListOf<EmptyRoom>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val name = item.firstNonEmpty("cdmc", "cdbh") ?: continue
            val code = item.firstNonEmpty("cdbh", "cd_id", "cdmc") ?: name
            if (!seen.add(code)) continue
            val buildingId = item.firstNonEmpty("lh")
            val building = item.firstNonEmpty("jxlmc", "lh")
                ?: name.takeWhile { !it.isDigit() }.ifEmpty { "未标注楼栋" }
            rooms += EmptyRoom(
                code = code,
                name = name,
                campus = item.optString("xqmc").trim(),
                building = building,
                buildingKey = buildingId ?: item.firstNonEmpty("jxlmc") ?: building,
                floor = item.optString("lch").orEmpty(),
                type = item.optString("cdlbmc").orEmpty(),
                seats = item.optString("zws").toIntOrNull() ?: 0,
            )
        }
        // 按楼栋、教室号排：同一栋楼挨在一起，页面上正好一组一张卡。
        return ParsedPage(
            rooms = rooms.sortedWith(compareBy({ it.building }, { it.name })),
            total = total,
        )
    }

    // ---------------------------------------------------------------- 工具

    /**
     * 正方筛选用位掩码：第 n 周 / 第 n 节 = `1 shl (n - 1)`，多选取并集。
     * 例如 1-2 与 3-4 节 → 1+2+4+8 = 15。
     */
    private fun bitmask(values: List<Int>, maxIndex: Int): Int =
        values.filter { it in 1..maxIndex }.fold(0) { acc, v -> acc or (1 shl (v - 1)) }

    private fun form(vararg fields: Pair<String, String>): String =
        fields.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }

    private fun JSONObject.firstNonEmpty(vararg keys: String): String? {
        keys.forEach { key ->
            val text = optString(key).trim()
            if (text.isNotEmpty()) return text
        }
        return null
    }
}
