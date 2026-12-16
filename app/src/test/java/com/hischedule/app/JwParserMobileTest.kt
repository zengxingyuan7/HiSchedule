package com.hischedule.app

import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.scraper.JwParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WebVPN 移动端课表（xskbcxMobile）JSON 接口解析测试。
 * 样例数据取自 2026-2027 第1学期真实课表（WebVPN 页面截图）。
 */
class JwParserMobileTest {

    private fun mobileBody(vararg items: String): String {
        val list = items.joinToString(",") { "{${it}}" }
        return """{"xnm":"2026","xqm":"3","kbList":[$list]}"""
    }

    // ---------------------------------------------------------------- 学期代码

    @Test
    fun termIndexMapsZhengfangMobileCodes() {
        assertEquals(1, JwParser.mobileTermIndex("3"))
        assertEquals(2, JwParser.mobileTermIndex("12"))
        assertEquals(3, JwParser.mobileTermIndex("16"))
        // 个别部署直接给数字
        assertEquals(1, JwParser.mobileTermIndex("1"))
        assertEquals(2, JwParser.mobileTermIndex("2"))
        assertNull(JwParser.mobileTermIndex(""))
        assertNull(JwParser.mobileTermIndex("abc"))
    }

    @Test
    fun mobileSemesterBuildsFromXnmXqm() {
        val term1 = JwParser.mobileSemester("2026", "3")!!
        assertEquals("2026-2027 第1学期", term1.name)
        // 开学日不再猜：课表接口不给日期，校历没取到就是 null（界面不显示「第 X 周」），
        // 不再按 9 月 1 日 / 2 月 1 日塞占位值。
        assertNull(term1.startDate)
        assertEquals(DEFAULT_SEMESTER_WEEKS, term1.totalWeeks)

        val term2 = JwParser.mobileSemester("2026", "12")!!
        assertEquals("2026-2027 第2学期", term2.name)
        assertNull(term2.startDate)

        assertNull(JwParser.mobileSemester("abc", "3"))
        assertNull(JwParser.mobileSemester("2026", "99"))
    }

    // ---------------------------------------------------------------- kbList 解析

    /** 截图原样数据：周一第1-2节 计算机网络实验。 */
    @Test
    fun parsesScreenshotCourse() {
        val body = mobileBody(
            """"kcmc":"计算机网络实验","xqj":"1","jc":"1-2",
                "zcd":"5-7周(单),8-13周","xm":"郑苑丹",
                "cdmc":"湖光校区 明德楼A1201"""",
        )
        val term = JwParser.mobileSemester("2026", "3")!!
        val courses = JwParser.parseMobileKbList(body, term)

        assertEquals(1, courses.size)
        val course = courses[0]
        assertEquals("计算机网络实验", course.name)
        assertEquals(1, course.dayOfWeek)
        assertEquals(1, course.startPeriod)
        assertEquals(2, course.endPeriod)
        assertEquals("郑苑丹", course.teacher)
        assertEquals("湖光校区 明德楼A1201", course.location)
        assertEquals(term.id, course.semesterId)
        // 周次：5-7 单周(5,7) + 8-13 全周
        assertEquals(setOf(5, 7, 8, 9, 10, 11, 12, 13), WeekExpression.parse(course.weeksExpr, 20))
    }

    /** 「(多)」地点标记要统一成全角贴回末尾。 */
    @Test
    fun keepsMultiLocationMark() {
        val body = mobileBody(
            """"kcmc":"编译原理","xqj":"2","jc":"3-4",
                "zcd":"3-5周,7-9周","xm":"沈金伟",
                "cdmc":"湖光校区 明德楼B2401(多)"""",
        )
        val term = JwParser.mobileSemester("2026", "3")!!
        val courses = JwParser.parseMobileKbList(body, term)
        assertEquals(1, courses.size)
        assertEquals("湖光校区 明德楼B2401（多）", courses[0].location)
        assertEquals(setOf(3, 4, 5, 7, 8, 9), WeekExpression.parse(courses[0].weeksExpr, 20))
    }

    /** jc 带多段节次（1-2,5-6）时拆成两条。 */
    @Test
    fun splitsMultiSegmentPeriods() {
        val body = mobileBody(
            """"kcmc":"软件项目管理","xqj":"3","jc":"1-2,5-6",
                "zcd":"1-5周,7-12周","xm":"段兴",
                "cdmc":"湖光校区 明德楼B2502(多)"""",
        )
        val term = JwParser.mobileSemester("2026", "3")!!
        val courses = JwParser.parseMobileKbList(body, term)
        assertEquals(2, courses.size)
        assertEquals(listOf(1 to 2, 5 to 6), courses.map { it.startPeriod to it.endPeriod })
    }

    /** 课程名打记号（* / 【调】）与字段缺失的健壮性。 */
    @Test
    fun cleansNameAndSkipsBadRows() {
        val body = mobileBody(
            // 正常课，名字带必修 *
            """"kcmc":"操作系统*","xqj":"4","jc":"1-2","zcd":"1-16周","xm":"何凯","cdmc":"湖光校区 钟海楼02020"""",
            // 调课标记 + 多老师
            """"kcmc":"【调】数据库原理","xqj":"4","jc":"3-4","zcd":"1-9周,11-12周","xm":"何凯,李巍","cdmc":"湖光校区 钟海楼05030"""",
            // 星期几非法 → 跳过
            """"kcmc":"坏数据","xqj":"9","jc":"1-2","zcd":"1-16周","xm":"张三","cdmc":"教室"""",
            // 节次缺失 → 跳过
            """"kcmc":"坏数据2","xqj":"5","jc":"","zcd":"1-16周","xm":"张三","cdmc":"教室"""",
        )
        val term = JwParser.mobileSemester("2026", "3")!!
        val courses = JwParser.parseMobileKbList(body, term)
        assertEquals(2, courses.size)
        assertEquals("操作系统", courses[0].name)
        assertEquals("数据库原理", courses[1].name)
        assertEquals("何凯、李巍", courses[1].teacher)
    }

    /** 空串 / 非 JSON / 没有 kbList 时都返回空列表，不抛异常。 */
    @Test
    fun toleratesBadJson() {
        val term = JwParser.mobileSemester("2026", "3")!!
        assertTrue(JwParser.parseMobileKbList("", term).isEmpty())
        assertTrue(JwParser.parseMobileKbList("not json", term).isEmpty())
        assertTrue(JwParser.parseMobileKbList("""{"xnm":"2026","xqm":"3"}""", term).isEmpty())
        assertTrue(JwParser.parseMobileKbList("""{"kbList":[]}""", term).isEmpty())
    }

    /** 周次无法解析时跳过并给警告，不再把它当成「全周都有课」。 */
    @Test
    fun malformedWeeksAreSkippedWithWarning() {
        val body = mobileBody(
            """"kcmc":"坏周次","xqj":"5","jc":"1-2","zcd":"周次待定","xm":"张三","cdmc":"教室"""",
        )
        val term = JwParser.mobileSemester("2026", "3")!!
        val warnings = mutableListOf<String>()

        val courses = JwParser.parseMobileKbList(body, term, warnings)

        assertTrue(courses.isEmpty())
        assertEquals(1, warnings.size)
        assertTrue(warnings[0].contains("周次无法解析"))
    }

    /** cxXsKb 学期课表接口的真实格式：jc 带「节」后缀、单周课 zcd 写「第N周」。 */
    @Test
    fun parsesCxXsKbRealFormats() {
        val body = mobileBody(
            """"kcmc":"计算机网络实验","xqj":"1","jc":"1-2节",
                "zcd":"5-7周(单),8-13周","xm":"郑苑丹","cdmc":"明德楼A1201"""",
            """"kcmc":"劳动教育3","xqj":"7","jc":"9-10节",
                "zcd":"第4周","xm":"苏静","cdmc":"湖光校区"""",
            """"kcmc":"形势与政策教育5","xqj":"2","jc":"3-4节",
                "zcd":"第10周","xm":"","cdmc":"明德楼B2401(多)"""",
        )
        val term = JwParser.mobileSemester("2026", "3")!!
        val courses = JwParser.parseMobileKbList(body, term)
        assertEquals(3, courses.size)
        assertEquals("计算机网络实验", courses[0].name)
        assertEquals(1, courses[0].startPeriod)
        assertEquals("5-7周(单),8-13周", courses[0].weeksExpr)
        assertEquals("4周", courses[1].weeksExpr)
        assertEquals(7, courses[1].dayOfWeek)
        assertEquals("10周", courses[2].weeksExpr)
        assertEquals("（多）", courses[2].location.takeLast(3))
    }
}
