package com.hischedule.app

import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester
import com.hischedule.app.scraper.JwParser
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * 用教务系统抓下来的真实页面（2026-2027 第1学期，25 门课）做回归。
 *
 * 以前改解析规则只能靠猜：造一个小 HTML，断言几个字段，真实页面一换就白测。
 * 这里存的是整页快照 `fixtures/real_schedule.html`，断言的是「每一门课、每一个字段」，
 * 解析改动只要漏掉任何一门、或者地点/教师被顶成了别的字段，测试就会挂。
 */
class JwParserRealPageTest {

    private val semester = Semester(
        id = "2026-2027-1",
        name = "2026-2027 第1学期",
        startDate = LocalDate.of(2026, 9, 1),
        totalWeeks = 20,
    )

    private fun fixture(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "找不到测试样本 fixtures/$name"
        }.bufferedReader().readText()

    private data class Row(
        val day: Int,
        val start: Int,
        val end: Int,
        val name: String,
        val weeks: String,
        val location: String,
        val teacher: String,
    )

    private fun rows(courses: List<Course>): List<Row> = courses
        .map { Row(it.dayOfWeek, it.startPeriod, it.endPeriod, it.name, it.weeksExpr, it.location, it.teacher) }
        .sortedWith(
            compareBy({ it.day }, { it.start }, { it.end }, { it.name }, { it.weeks }, { it.location }, { it.teacher })
        )

    /**
     * 从真实页面逐格抄下来的期望值：周几 / 起止节 / 课名 / 周次 / 地点 / 教师。
     *
     * 地点末尾的「（多）」是教室带了多媒体设备时页面自己的标记，解析器原样保留，
     * 所以期望值里也带着——这不是格式噪声，是教务页面的真实内容。
     */
    private val expected = listOf(
        Row(1, 1, 2, "计算机网络实验", "5-7周(单),8-13周", "湖光校区 明德楼A1201", "郑苑丹"),
        Row(1, 3, 4, "劳动教育3", "4周", "湖光校区 钟海楼02016（多）", "许光润"),
        Row(1, 3, 4, "软件项目管理实验", "5-12周", "湖光校区 钟海楼04019", "段兴"),
        Row(1, 5, 6, "软件构造与体系结构", "1-12周", "湖光校区 钟海楼06030（多）", "岳川"),
        Row(2, 1, 2, "编译原理", "3-5周,7-9周", "湖光校区 明德楼B2401（多）", "沈金伟"),
        Row(2, 3, 4, "计算机网络", "1-2周,4周,8-10周(双),11-12周", "湖光校区 钟海楼05030（多）", "郑苑丹"),
        Row(2, 3, 4, "计算机网络", "3-9周(单)", "湖光校区 网络教学平台3", "郑苑丹"),
        Row(2, 5, 6, "软件构造与体系结构", "1-5周,7-12周", "湖光校区 钟海楼03027（多）", "岳川"),
        Row(3, 1, 2, "软件项目管理", "1-5周,7-12周", "湖光校区 明德楼B2502（多）", "段兴"),
        Row(3, 9, 10, "社会调查与思想政治课社会实践", "2-4周", "湖光校区 明德楼B1302（多）", "赵璐"),
        Row(4, 1, 2, "计算机网络", "1-9周,11-12周", "湖光校区 钟海楼02020（多）", "郑苑丹"),
        Row(4, 1, 2, "计算机网络", "10周", "湖光校区 网络教学平台3", "郑苑丹"),
        Row(4, 3, 4, "软件工程专业英语", "1-2周", "湖光校区 明德楼B2501（多）", "苏静"),
        Row(4, 3, 4, "软件工程专业英语", "3-6周", "湖光校区 钟海楼04029（多）", "苏静"),
        Row(4, 5, 6, "软件构造与体系结构实验", "5-12周", "湖光校区 钟海楼04017", "岳川"),
        Row(4, 9, 10, "形势与政策教育5", "6-9周", "湖光校区 广学楼231（多）", "张玉屏"),
        Row(5, 1, 2, "软件项目管理", "1-12周", "湖光校区 钟海楼06027（多）", "段兴"),
        Row(5, 3, 4, "软件构造与体系结构实验", "5-12周", "湖光校区 钟海楼04017", "岳川"),
        Row(5, 5, 6, "软件工程专业英语", "1-6周", "湖光校区 钟海楼03035（多）", "苏静"),
        Row(6, 1, 2, "编译原理", "7-10周", "湖光校区 明德楼B2203（多）", "沈金伟"),
        Row(6, 1, 2, "软件项目管理", "6周", "湖光校区 明德楼B2502（多）", "段兴"),
        Row(7, 1, 2, "编译原理", "3周", "湖光校区 明德楼B2401（多）", "沈金伟"),
        Row(7, 1, 2, "编译原理", "6-10周", "湖光校区 明德楼B2301（多）", "沈金伟"),
        Row(7, 3, 4, "计算机网络", "3周", "湖光校区 钟海楼05030（多）", "王全辉、郑苑丹"),
        Row(7, 5, 6, "软件构造与体系结构", "3周", "湖光校区 钟海楼03027（多）", "岳川"),
    )

    /** 只保留列表视图 / 只保留表格视图，两条路径都必须还原出同一份课表。 */
    private fun pageWithOnly(listView: Boolean): String {
        val doc = Jsoup.parse(fixture("real_schedule.html"))
        doc.select("table")
            .filter { it.select("td[id^=jc_]").isNotEmpty() != listView }
            .forEach { it.remove() }
        return doc.outerHtml()
    }

    @Test
    fun `real page is parsed completely and exactly`() {
        val courses = JwParser.parse(fixture("real_schedule.html"), semester)
        assertEquals("课程条数（25 门）", 25, courses.size)
        assertEquals(expected, rows(courses))
    }

    @Test
    fun `real page semester is detected`() {
        val term = JwParser.parseSemester(fixture("real_schedule.html"))
        assertEquals("2026-2027 第1学期", term?.name)
    }

    /** 列表视图（字段带标签）单独跑，结果必须完全一致。 */
    @Test
    fun `list view alone gives the same result`() {
        val courses = JwParser.parse(pageWithOnly(listView = true), semester)
        assertEquals(25, courses.size)
        assertEquals(expected, rows(courses))
    }

    /** 表格视图（用户眼前那张表）单独跑，结果必须完全一致。 */
    @Test
    fun `grid view alone gives the same result`() {
        val courses = JwParser.parse(pageWithOnly(listView = false), semester)
        assertEquals(25, courses.size)
        assertEquals(expected, rows(courses))
    }

    /** 页面上的每个字段都要被认出：没有空老师、没有课程代码混进地点。 */
    @Test
    fun `no field is left empty or polluted`() {
        val courses = JwParser.parse(fixture("real_schedule.html"), semester)
        courses.forEach { c ->
            assertEquals("${c.name} 缺少教师", true, c.teacher.isNotBlank())
            assertEquals("${c.name} 缺少地点", true, c.location.isNotBlank())
            assertEquals("${c.name} 周次为空", true, c.weeksExpr.isNotBlank())
            assertEquals("${c.name} 地点混进了课程代码", false, c.location.contains("2026-2027"))
            assertEquals("${c.name} 教师是考核方式", false, c.teacher.contains("考"))
            assertEquals("${c.name} 地点混进了教师", false, c.location.contains(c.teacher))
        }
    }
}
