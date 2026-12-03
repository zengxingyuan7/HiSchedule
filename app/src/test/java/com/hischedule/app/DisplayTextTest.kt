package com.hischedule.app

import com.hischedule.app.domain.compactCourseName
import com.hischedule.app.domain.shortLocation
import org.junit.Assert.assertEquals
import org.junit.Test

/** 课表格子里的文字压缩：地点去校区、长课名掐中段。 */
class DisplayTextTest {

    @Test
    fun `short name is left untouched`() {
        assertEquals("编译原理", compactCourseName("编译原理", 13))
        // 刚好等于上限也不动
        assertEquals("软件构造与体系结构实验", compactCourseName("软件构造与体系结构实验", 13))
    }

    @Test
    fun `long name keeps head and the last two chars`() {
        val long = "毛泽东思想和中国特色社会主义理论体系概论"
        // 13 个字 = 开头 10 个字 + 省略号 + 结尾「概论」
        assertEquals("毛泽东思想和中国特色…概论", compactCourseName(long, 13))
    }

    @Test
    fun `single period block keeps the lab suffix visible`() {
        // 单节块只有两行，压到 6 个字，但「实验」两个字必须留着
        assertEquals("软件构…实验", compactCourseName("软件构造与体系结构实验", 6))
    }

    @Test
    fun `campus prefix is stripped from location`() {
        assertEquals("明德楼A1201", shortLocation("湖光校区 明德楼A1201"))
        assertEquals("网络教学平台3", shortLocation("湖光校区 网络教学平台3"))
        // 只有校区时不要变成空串
        assertEquals("湖光校区", shortLocation("湖光校区"))
    }
}
