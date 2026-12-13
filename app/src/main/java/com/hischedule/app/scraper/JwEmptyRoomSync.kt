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
 * 教务「空闲教室查询」：正方 `cdjy` 模块，和海大课表用的是同一个官方接口。
 *
 * 它分两步：先 GET 查询页，从 `<select>` 里读校区 / 楼栋 / 教室类别（接口本身不返回
 * 这份清单）；再 POST 同一个地址带 `doType=query`，按位掩码筛周次与节次。
 *
 * 这是**实时数据**，落库没有意义：这一秒空，下一节就可能有课。所以这里只做「查一次、
 * 返回一份列表」，不缓存、不排历史。
 *
 * 接口与参数口径照搬参考实现（`GDOU-haida-schedule` 的 `gdouEndpoints.ts` /
 * `campusToolsParser.ts`，GPL-3.0，© aoligei233666）；本文件是同一行为的 Kotlin 重写。
 */
object JwEmptyRoomSync {

    /** 查询页：既是下拉选项的来源，也是接口的 Referer。 */
    private const val PAGE_PATH = "/cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&layout=default"

    /** 查询接口：同一路径加 `doType=query`。 */
    private const val QUERY_PATH = "/cdjy/cdjy_cxKxcdlb.html?doType=query&gnmkdm=N2155"

    /** 查询页上的两份下拉：校区与楼栋。 */
    data class Options(
        val campuses: List<EmptyRoomOption>,
        val buildings: List<EmptyRoomOption>,
    )

    /**
     * 读校区与楼栋清单。
     *
     * 必须带校区：不传 `xqh_id` 时教务按「全部校区」查，湖光、海滨、阳江的教室会混在
     * 一张列表里（还有「网络教学平台」这类虚拟教室），找自习位时全是噪音。
     * 教室类别（`cdlb_id`）对「哪儿能坐下」没有决定作用，先不进界面。
     */
    fun fetchOptions(session: JwNativeSession, campusId: String? = null): Options {
        // 楼栋下拉是服务端按校区渲染的：带上 `xqh_id` 才会只列这个校区的楼。
        // 不带校区时拿到的是全校楼栋，选别的校区配湖光的楼名会查出一份空结果。
        val pagePath = if (campusId.isNullOrBlank()) PAGE_PATH else "$PAGE_PATH&xqh_id=$campusId"
        val html = session.getPage(pagePath, refererPath = PAGE_PATH)
        if (session.isCasLoginPage(html)) {
            throw JwSessionExpiredException("登录已过期，请重新登录")
        }
        val doc = Jsoup.parse(html)
        return Options(
            campuses = readOptions(doc.select("select[name=xqh_id] option")),
            buildings = readOptions(doc.select("select[name=lh] option")),
        )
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
     * [buildingId] 为 null 表示全部楼栋。
     */
    fun query(
        session: JwNativeSession,
        context: Context,
        xnm: String,
        xqm: String,
        week: Int,
        dayOfWeek: Int,
        sections: List<Int>,
        buildingId: String?,
    ): List<EmptyRoom> {
        val body = form(
            "fwzt" to "cx",
            // 校区不在这里筛：教务按 `xqh_id` 过滤后，楼栋清单不会跟着变（都返回全校楼栋），
            // 于是「海滨 + 湖光的楼」会查出一片假空。改成取回教室自带的 `xqmc`，由页面本地筛。
            "xqh_id" to "",
            "xnm" to xnm,
            "xqm" to xqm,
            "cdlb_id" to "",
            "cdejlb_id" to "",
            "qszws" to "",
            "jszws" to "",
            "cdmc" to "",
            "lh" to buildingId.orEmpty(),
            "jyfs" to "0",
            "cdjylx" to "",
            "sfbhkc" to "",
            "zcd" to bitmask(listOf(week), maxIndex = 30).toString(),
            "xqj" to dayOfWeek.toString(),
            "jcd" to bitmask(sections, maxIndex = 16).toString(),
            "_search" to "false",
            "nd" to System.currentTimeMillis().toString(),
            "queryModel.showCount" to "200",
            "queryModel.currentPage" to "1",
            "queryModel.sortName" to "cdbh",
            "queryModel.sortOrder" to "asc",
            "time" to "0",
        )
        val text = session.postApi(QUERY_PATH, body, refererPath = PAGE_PATH)
        if (session.isCasLoginPage(text) || text.contains("统一身份认证")) {
            throw JwSessionExpiredException("登录已过期，请重新登录")
        }
        return parse(context, text)
    }

    /**
     * 解析查询结果。
     *
     * 正常是一段 JSON（`{"items":[...]}`）；被踢回登录页时会拿回整页 HTML，那种情况
     * 在 [query] 里已经拦掉了，这里再兜一次：解析不出来就当会话没了，而不是显示「没有空教室」。
     */
    fun parse(context: Context, text: String): List<EmptyRoom> {
        val trimmed = text.trim()
        // 空响应 = 这一组条件确实没有空教室，不是错误。
        if (trimmed.isEmpty()) return emptyList()
        if (!trimmed.startsWith("{")) {
            throw IOException("教务返回的不是空教室数据（可能登录状态已失效）")
        }
        val root = runCatching { JSONTokener(trimmed).nextValue() }.getOrNull()
        if (root !is JSONObject) {
            saveDump(context, text)
            throw IOException("空教室数据解析失败")
        }
        val items = when (val raw = root.opt("items") ?: root.opt("rows")) {
            is JSONArray -> raw
            else -> return emptyList()
        }
        val seen = LinkedHashSet<String>()
        val rooms = mutableListOf<EmptyRoom>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val name = item.firstNonEmpty("cdmc", "cdbh") ?: continue
            val code = item.firstNonEmpty("cdbh", "cd_id", "cdmc") ?: name
            if (!seen.add(code)) continue
            val building = item.firstNonEmpty("jxlmc", "lh")
                ?: name.takeWhile { !it.isDigit() }.ifEmpty { "未标注楼栋" }
            rooms += EmptyRoom(
                code = code,
                name = name,
                campus = item.optString("xqmc").trim(),
                building = building,
                floor = item.optString("lch").orEmpty(),
                type = item.optString("cdlbmc").orEmpty(),
                seats = item.optString("zws").toIntOrNull() ?: 0,
            )
        }
        // 按楼栋、教室号排：同一栋楼挨在一起，页面上正好一组一张卡。
        return rooms.sortedWith(
            compareBy({ it.building }, { it.name }),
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
