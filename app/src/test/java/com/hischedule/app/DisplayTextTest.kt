package com.hischedule.app

import com.hischedule.app.domain.compactCourseLocation
import com.hischedule.app.domain.compactCourseName
import com.hischedule.app.domain.shortLocation
import com.hischedule.app.domain.wrapCourseCellLines
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 课表格子里的窄格排版：每行 3 个汉字宽、课名中段省略保头尾、地点保房号。
 *
 * 字宽来源注入 [cellCharWidth]（生产里由 TextMeasurer 实测字形宽，单测用假宽度，
 * 一行预算 3 单位 ≈ 3 个汉字）——排版逻辑与具体字体无关。
 */
class DisplayTextTest {

    /** 假宽度：汉字 1、ASCII 字母数字 0.58、其它半角符号（含括号 / @）0.5、空格 0.3、… 1。 */
    private fun cellCharWidth(ch: Char): Float = when {
        ch == ' ' -> 0.3f
        ch == '…' -> 1f
        ch.code < 0x80 -> if (ch.isLetterOrDigit()) 0.58f else 0.5f
        else -> 1f
    }

    @Test
    fun `short name wraps by per-line width without truncation`() {
        assertEquals("体育", compactCourseName("体育", 5, 3f, ::cellCharWidth))
        // 4 个字一行放 3 个，换行显示，不省略
        assertEquals("编译原\n理", compactCourseName("编译原理", 5, 3f, ::cellCharWidth))
    }

    @Test
    fun `full-width symbols are narrowed for the week cell`() {
        // 全角括号不再独占一个汉字宽；存储的课程名不变，只在课格显示时窄化
        assertEquals("高等数\n学(上)", compactCourseName("高等数学（上）", 5, 3f, ::cellCharWidth))
    }

    @Test
    fun `long name omits middle part inline and keeps balanced head and tail`() {
        val long = "毛泽东思想和中国特色社会主义理论体系概论"
        // 5 行 × 3 字：头 8 字 + … + 尾 6 字，头尾尽量均衡，省略号贴在头部行尾
        assertEquals("毛泽东\n思想和\n中国…\n理论体\n系概论", compactCourseName(long, 5, 3f, ::cellCharWidth))
        // 连堂上限 4 行（2026-12-22 用户拍板）：头 5 字 + … + 尾 6 字，省略号落在中间那行尾部
        assertEquals("毛泽东\n思想…\n理论体\n系概论", compactCourseName(long, 4, 3f, ::cellCharWidth))
        // 2 行：同样中段省略，首尾各留一段
        assertEquals("毛泽…\n系概论", compactCourseName(long, 2, 3f, ::cellCharWidth))
    }

    @Test
    fun `single line name keeps head and tail with middle ellipsis`() {
        // 单节块只有 1 行课名（用户拍板：课名 1 行 + 地点 2 行）：一行 3 字宽时
        // 中间省略保首尾各一字（两字后缀放不下就退末字）；格宽够时可保住两字后缀。
        assertEquals("软…验", compactCourseName("软件构造与体系结构实验", 1, 3f, ::cellCharWidth))
        assertEquals("毛…论", compactCourseName("毛泽东思想和中国特色社会主义理论体系概论", 1, 3f, ::cellCharWidth))
        assertEquals("软…实验", compactCourseName("软件构造与体系结构实验", 1, 4f, ::cellCharWidth))
        // 格宽不足 3 字，放不下「头 + … + 尾」，退回「头 + …」
        assertEquals("软…", compactCourseName("软件构造与体系结构实验", 1, 2f, ::cellCharWidth))
    }

    @Test
    fun `line wrapping follows injected glyph widths`() {
        // 宽度完全由 charWidth 决定：半角字符若窄到 0.5，一行 3 宽能放 6 个字符
        val half = { _: Char -> 0.5f }
        assertEquals("ABCDEF\nGHIJKL", compactCourseName("ABCDEFGHIJKL", 2, 3f, half))
    }

    @Test
    fun `location keeps room number when truncating`() {
        // 单节地点 2 行：楼名中段省略，房号 A1201 完整保留在最后一行
        assertEquals("@明…\nA1201", compactCourseLocation("湖光校区 明德楼A1201", 2, 3f, ::cellCharWidth))
        // 楼名放得下就完整显示，房号单独一行
        assertEquals("@主楼\nA101", compactCourseLocation("主楼A101", 2, 3f, ::cellCharWidth))
    }

    @Test
    fun `location separates five-digit room from building name`() {
        // 钟海楼04019：旧正则只咬到最后 4 位「4019」，前导 0 粘在「楼」后面成了「楼0」
        assertEquals("@钟海\n楼\n04019", compactCourseLocation("湖光校区 钟海楼04019", 3, 3f, ::cellCharWidth))
        // 只给 2 行时楼名省略，房号仍完整独占最后一行
        assertEquals("@钟…\n04019", compactCourseLocation("湖光校区 钟海楼04019", 2, 3f, ::cellCharWidth))
    }

    @Test
    fun `location keeps parenthesized tag with room on its own lines`() {
        // 钟海楼02020（多）：旧正则被尾部「(多)」挡住整串不匹配，5 位房号被硬切成「0202 / 0(多)」
        assertEquals(
            "@钟海\n楼\n02020\n(多)",
            compactCourseLocation("湖光校区 钟海楼02020（多）", 4, 3f, ::cellCharWidth),
        )
        // 明德楼B2502（多）：字母 + 4 位数字识别为房号，「(多)」放不下时另起一行，不切房号
        assertEquals(
            "@明德\n楼\nB2502\n(多)",
            compactCourseLocation("湖光校区 明德楼B2502（多）", 4, 3f, ::cellCharWidth),
        )
    }

    @Test
    fun `location puts parenthesized tag on its own bottom line when a spare line exists`() {
        // 行宽够宽时「02020(多)」本可与房号同处一行；但还剩多余行时，(多) 单独放最下面
        assertEquals(
            "@钟海楼\n02020\n(多)",
            compactCourseLocation("湖光校区 钟海楼02020（多）", 4, 5f, ::cellCharWidth),
        )
        // 多余行用尽是 3 行：楼名占 1 行 + 房号 1 行 + 标记 1 行，仍可单独放最下面
        assertEquals(
            "@钟海楼\n02020\n(多)",
            compactCourseLocation("湖光校区 钟海楼02020（多）", 3, 5f, ::cellCharWidth),
        )
        // 只剩 2 行（楼名 + 房号标记一行），没有多余行就保持和房号同一行
        assertEquals(
            "@钟海楼\n02020(多)",
            compactCourseLocation("湖光校区 钟海楼02020（多）", 2, 5f, ::cellCharWidth),
        )
    }

    @Test
    fun `location keeps room when only one line is available`() {
        assertEquals("A1201", compactCourseLocation("主楼A1201", 1, 3f, ::cellCharWidth))
    }

    @Test
    fun `location without room number keeps tail when multi-line`() {
        assertEquals("@东区\n田径场", compactCourseLocation("湖光校区 东区田径场", 2, 3f, ::cellCharWidth))
        // 2 行：无房号地点中段省略保最后两个字，「台3」完整留在第二行
        assertEquals("@网…\n台3", compactCourseLocation("湖光校区 网络教学平台3", 2, 3f, ::cellCharWidth))
        // 只有 1 行、装不下「头 + … + 尾」时退回尾省略
        assertEquals("@网…", compactCourseLocation("湖光校区 网络教学平台3", 1, 3f, ::cellCharWidth))
    }

    @Test
    fun `alphanumeric runs are not split across lines`() {
        // B208 整体换行：旧逐字折行会得到「室B20 / 8」
        assertEquals("室\nB208", wrapCourseCellLines("室B208", 3f, ::cellCharWidth).joinToString("\n"))
        assertEquals("明德\nA1201", wrapCourseCellLines("明德A1201", 3f, ::cellCharWidth).joinToString("\n"))
        // 单个字母数字串比整行还宽时才逐字硬切，保证不溢出
        val half = { _: Char -> 0.5f }
        assertEquals("ABCDEFG\nHIJK", wrapCourseCellLines("ABCDEFGHIJK", 3.5f, half).joinToString("\n"))
    }

    @Test
    fun `campus prefix is stripped from location`() {
        assertEquals("明德楼A1201", shortLocation("湖光校区 明德楼A1201"))
        assertEquals("网络教学平台3", shortLocation("湖光校区 网络教学平台3"))
        // 只有校区时不要变成空串
        assertEquals("湖光校区", shortLocation("湖光校区"))
    }
}
