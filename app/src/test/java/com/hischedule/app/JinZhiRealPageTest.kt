package com.hischedule.app

import com.hischedule.app.domain.Semester
import com.hischedule.app.scraper.JinZhiJwAdapter
import com.hischedule.app.scraper.JwAdapters
import com.hischedule.app.scraper.JwParser
import com.hischedule.app.scraper.ZfMobileJwAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 金智教务真实页面回归：`fixtures/jinzhi_schedule.html` 是从「个人课表查询」页
 * （jw.gdou.edu.cn 的 kbcx/xskbcx_cxXskbcxIndex.html，经 WebVPN 包裹）抓下来的整页快照，
 * 含 kbgrid_table_0 网格视图与 kblist_table 列表视图各一份，共 25 门课。
 *
 * 这套页面是金智教务（JinZhiJwAdapter）的解析对象；页面改版时用新快照替换
 * fixtures 后对着这里逐字段修断言。
 */
class JinZhiRealPageTest {

    private val semester = Semester(
        id = "2026-2027-1",
        name = "2026-2027 第1学期",
        startDate = LocalDate.of(2026, 9, 1),
        totalWeeks = 20,
    )

    private fun fixture(): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/jinzhi_schedule.html")) {
            "找不到测试样本 fixtures/jinzhi_schedule.html"
        }.bufferedReader().readText()

    private val courses by lazy { JwParser.parse(fixture(), semester) }

    // ---------------------------------------------------------------- 适配器

    @Test
    fun `页面特征命中金智适配器`() {
        val html = fixture()
        assertTrue(JinZhiJwAdapter.matches("https://wfw.gdou.edu.cn/https/xxx/kbcx/xx.html", html))
        assertEquals(JinZhiJwAdapter, JwAdapters.find("https://wfw.gdou.edu.cn/x", html))
    }

    @Test
    fun `正方移动端页面命中正方适配器且优先于金智`() {
        val zfMobile = """
            <html><body>
            <input type="hidden" id="xnm_hide" value="2026">
            <input type="hidden" id="xqm_hide" value="3">
            </body></html>
        """.trimIndent()
        assertEquals(ZfMobileJwAdapter, JwAdapters.find("https://jwglxt.example.com/xskbcx", zfMobile))
    }

    @Test
    fun `普通页面不命中任何适配器`() {
        assertNull(JwAdapters.find("https://example.com/", "<html><body>hello</body></html>"))
    }

    // ---------------------------------------------------------------- 学期

    @Test
    fun `从页面标题行识别学年学期`() {
        assertEquals("2026-2027 第1学期", JwParser.parseSemester(fixture())?.name)
    }

    // ---------------------------------------------------------------- 课程

    @Test
    fun `两条视图路径合计解析出全部课程`() {
        // 快照里 kblist_table 25 个课程块、kbgrid_table_0 网格块若干；取最大路径应得 25 门。
        assertEquals(25, courses.size)
    }

    @Test
    fun `课名去掉调课标记与必修实验记号`() {
        val names = courses.map { it.name }.distinct()
        // 页面里原文是「【调】计算机网络*」「计算机网络实验$」
        assertTrue(names.contains("计算机网络"))
        assertTrue(names.contains("计算机网络实验"))
        assertTrue(names.contains("编译原理"))
        assertTrue(names.contains("软件项目管理"))
        assertTrue(names.contains("软件构造与体系结构"))
        assertTrue(names.contains("软件工程专业英语"))
        assertTrue(names.none { it.contains("【") || it.contains("*") || it.contains("$") })
    }

    @Test
    fun `单双周与多段周次完整保留`() {
        val exp = courses.first {
            it.name == "计算机网络实验" && it.dayOfWeek == 1
        }
        assertEquals(1, exp.startPeriod)
        assertEquals(2, exp.endPeriod)
        assertEquals("5-7周(单),8-13周", exp.weeksExpr)
    }

    @Test
    fun `地点含校区楼栋与多个地点标记`() {
        val exp = courses.first { it.name == "劳动教育3" }
        assertEquals("湖光校区 钟海楼02016（多）", exp.location)
    }

    @Test
    fun `网课地点是授课平台名`() {
        // 「【调】计算机网络」第 10 周调到网络教学平台上
        val exp = courses.first { it.name == "计算机网络" && it.weeksExpr == "10周" }
        assertEquals("湖光校区 网络教学平台3", exp.location)
    }

    @Test
    fun `多位教师统一顿号分隔`() {
        val exp = courses.first { it.name == "计算机网络" && it.dayOfWeek == 7 }
        assertEquals("王全辉、郑苑丹", exp.teacher)
    }

    @Test
    fun `调课补课的临时课位不丢`() {
        // 周日 1-2 编译原理（第3周）、周日 3-4 计算机网络（第3周）都是调课产生的课位；
        // extractWeeks 会把「第3周」归一成「3周」。
        assertTrue(courses.any { it.name == "编译原理" && it.dayOfWeek == 7 && it.weeksExpr == "3周" })
        assertTrue(courses.any { it.name == "计算机网络" && it.dayOfWeek == 7 && it.weeksExpr == "3周" })
    }
}
