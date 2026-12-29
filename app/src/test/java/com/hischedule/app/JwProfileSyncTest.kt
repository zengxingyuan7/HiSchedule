package com.hischedule.app

import com.hischedule.app.scraper.JwProfileSync
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JwProfileSyncTest {

    /**
     * 学籍 JSON 的展示白名单：广海把学院全称、专业名、班级名直接填在 `jg_id` / `zyh_id` /
     * `bh_id` 里（不是代码），年级在 `njdm_id`，统一补一个「级」。
     */
    @Test
    fun `profile parser reads real response field names`() {
        val json = JSONObject(
            """
            {"xm":"测试学生","xh":"202400000000","jg_id":"测试学院","zyh_id":"软件工程",
             "bh_id":"软件2401","njdm_id":"2024","zjhm":"000000000000000000","sjhm":"13800000000"}
            """.trimIndent(),
        )

        val profile = JwProfileSync.parse(json, "202400000000")!!

        assertEquals("202400000000", profile.studentId)
        assertEquals("测试学生", profile.name)
        assertEquals("测试学院", profile.college)
        assertEquals("软件工程", profile.major)
        assertEquals("软件2401", profile.className)
        assertEquals("2024级", profile.grade)
    }

    /** 年级已在文本里带「级」时不重复拼接；缺失时从入学日期或学号前 4 位兜底。 */
    @Test
    fun `grade suffix is not doubled and falls back to enroll date or student id`() {
        val alreadySuffixed = JwProfileSync.parse(
            JSONObject("""{"xm":"测试学生","njdm_id":"2024级"}"""),
            "202400000000",
        )!!
        assertEquals("2024级", alreadySuffixed.grade)

        val fromEnrollDate = JwProfileSync.parse(
            JSONObject("""{"xm":"测试学生","rxrq":"2023-09-01"}"""),
            "test-account",
        )!!
        assertEquals("2023级", fromEnrollDate.grade)

        val fromAccount = JwProfileSync.parse(
            JSONObject("""{"xm":"测试学生"}"""),
            "202200000000",
        )!!
        assertEquals("2022级", fromAccount.grade)
    }

    /** 白名单字段全空、账号前缀也推不出年级时返回 null，不用空资料覆盖旧缓存。 */
    @Test
    fun `payload without any usable field yields null`() {
        assertNull(JwProfileSync.parse(JSONObject("{}"), "test-account"))
        assertNull(JwProfileSync.parse(JSONObject("""{"xh":"test-account"}"""), "test-account"))
    }
}
