package com.hischedule.app

import com.hischedule.app.domain.EmptyRoom
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.emptyRoomBuildingOptions
import com.hischedule.app.domain.filterEmptyRoomsByCampus
import com.hischedule.app.scraper.JwEmptyRoomSync
import com.hischedule.app.ui.emptyroom.clampEmptyRoomDefaultDate
import java.io.IOException
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmptyRoomTest {

    @Test
    fun `parser keeps building key separate from display name`() {
        val rooms = JwEmptyRoomSync.parseJson(
            """
            {"items":[
              {"cdbh":"BH0201","cdmc":"博文楼0201","lh":"BW","jxlmc":"博文楼","xqmc":"湖光校区","zws":"60"},
              {"cdbh":"ZH0302","cdmc":"钟海楼0302","lh":"ZH","jxlmc":"钟海楼","xqmc":"湖光校区","zws":"80"}
            ]}
            """.trimIndent(),
        )

        assertEquals(listOf("博文楼", "钟海楼"), rooms.map { it.building })
        assertEquals(listOf("BW", "ZH"), rooms.map { it.buildingKey })
    }

    @Test
    fun `building key falls back to display name when lh is missing`() {
        val rooms = JwEmptyRoomSync.parseJson(
            """
            {"items":[
              {"cdbh":"ZL402","cdmc":"主教学楼402","jxlmc":"主教学楼","xqmc":"湖光校区","zws":"80"}
            ]}
            """.trimIndent(),
        )

        assertEquals("主教学楼", rooms.single().buildingKey)
    }

    @Test
    fun `building list from campus endpoint keeps JXLDM as query id`() {
        val options = JwEmptyRoomSync.parseBuildingsJson(
            """
            [
              {"XQH_ID":"1","JXLDM":"17","JXLMC":"钟海楼"},
              {"XQH_ID":"1","JXLDM":"41","JXLMC":"博文楼"},
              {"XQH_ID":"1","JXLDM":"17","JXLMC":"钟海楼"}
            ]
            """.trimIndent(),
        )

        assertEquals(listOf("17" to "钟海楼", "41" to "博文楼"), options.map { it.id to it.name })
    }

    @Test
    fun `building options are derived from current result and deduplicated`() {
        val rooms = listOf(
            room(code = "ZH0301", building = "钟海楼", buildingKey = "ZH"),
            room(code = "ZH0302", building = "钟海楼", buildingKey = "ZH"),
            room(code = "BW0101", building = "博文楼", buildingKey = "BW"),
        )

        val options = emptyRoomBuildingOptions(rooms)

        assertEquals(listOf("BW" to "博文楼", "ZH" to "钟海楼"), options.map { it.id to it.name })
    }

    @Test
    fun `campus filter drops mixed campus rooms`() {
        val rooms = listOf(
            room(code = "ZH0301", campus = "湖光校区", building = "钟海楼", buildingKey = "ZH"),
            room(code = "YJ0101", campus = "阳江校区", building = "阳江楼", buildingKey = "YJ"),
        )

        val filtered = filterEmptyRoomsByCampus(rooms, "湖光校区")

        assertEquals(listOf("ZH0301"), filtered.map { it.code })
    }

    @Test
    fun `campus filter allows legacy payload without campus labels`() {
        val rooms = listOf(
            room(code = "ZH0301", campus = "", building = "钟海楼", buildingKey = "ZH"),
            room(code = "ZH0302", campus = "", building = "钟海楼", buildingKey = "ZH"),
        )

        assertEquals(rooms, filterEmptyRoomsByCampus(rooms, "湖光校区"))
    }

    @Test
    fun `pagination trusts total instead of short page`() {
        // 服务端把单页封顶在 15 条时，短页并不代表最后一页：按总数继续翻。
        assertTrue(!JwEmptyRoomSync.shouldStopPaging(pageCount = 15, total = 41, collected = 15, added = 15))
        assertTrue(!JwEmptyRoomSync.shouldStopPaging(pageCount = 15, total = 41, collected = 30, added = 15))
        assertTrue(JwEmptyRoomSync.shouldStopPaging(pageCount = 15, total = 41, collected = 41, added = 11))
        // 总数未知时才退回「短页 = 末页」。
        assertTrue(JwEmptyRoomSync.shouldStopPaging(pageCount = 15, total = null, collected = 15, added = 15))
        assertTrue(!JwEmptyRoomSync.shouldStopPaging(pageCount = 200, total = null, collected = 200, added = 200))
        // 本页没有新增（服务端不认分页）就停，防止无限翻页。
        assertTrue(JwEmptyRoomSync.shouldStopPaging(pageCount = 15, total = 41, collected = 15, added = 0))
    }

    @Test
    fun `default date after last day of term clamps back to today`() {
        val semester = Semester(
            id = "s1",
            name = "2026-2027 第1学期",
            startDate = LocalDate.of(2026, 9, 7),
            totalWeeks = 20,
        )
        val lastDay = LocalDate.of(2027, 1, 24)
        val tomorrow = lastDay.plusDays(1)

        assertEquals(lastDay, clampEmptyRoomDefaultDate(lastDay, lastDay, semester))
        assertEquals(lastDay, clampEmptyRoomDefaultDate(tomorrow, lastDay, semester))
        // 开学日未知：不判断范围，原样返回。
        assertEquals(tomorrow, clampEmptyRoomDefaultDate(tomorrow, lastDay, semester.copy(startDate = null)))
    }

    @Test
    fun `empty items are valid but malformed payload throws`() {
        assertTrue(JwEmptyRoomSync.parseJson("""{"items":[]}""").isEmpty())
        try {
            JwEmptyRoomSync.parseJson("<html>统一身份认证</html>")
        } catch (expected: IOException) {
            return
        }
        throw AssertionError("非 JSON 应抛出 IOException")
    }

    private fun room(
        code: String,
        campus: String = "湖光校区",
        building: String,
        buildingKey: String,
    ) = EmptyRoom(
        code = code,
        name = "$building$code",
        campus = campus,
        building = building,
        buildingKey = buildingKey,
        floor = "1",
        type = "普通教室",
        seats = 60,
    )
}
