package com.hischedule.app

import com.hischedule.app.PropertyTestSupport.forAll
import com.hischedule.app.domain.WeekExpression
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeekExpressionTest {

    @Test
    fun `display keeps odd weeks as odd parity instead of full range`() {
        assertEquals("1-15周(单)", WeekExpression.display("1,3,5,7,9,11,13,15", 20))
        assertEquals("2-16周(双)", WeekExpression.display("2,4,6,8,10,12,14,16", 20))
    }

    @Test
    fun `display compresses consecutive ranges and gaps`() {
        assertEquals("1-16周", WeekExpression.display("1-16", 20))
        assertEquals("1-8,10-16周", WeekExpression.display("1-8,10-16", 20))
        assertEquals("5周", WeekExpression.display("5", 20))
    }

    @Test
    fun `parse handles parity markers`() {
        assertEquals(setOf(1, 3, 5), WeekExpression.parse("1-5周(单)", 20))
        assertEquals(setOf(1, 2, 3, 4, 5), WeekExpression.parse("1-5周", 20))
        // 双周以前被解析成「全部周次」（parity 记成 2，和 周次%2 永远对不上），这里钉住。
        assertEquals(setOf(2, 4, 6, 8), WeekExpression.parse("2-8周(双)", 20))
        assertEquals(setOf(2, 4, 6, 8), WeekExpression.parse("2-8周双", 20))
    }

    @Test
    fun `parseExplicit rejects malformed expressions without changing parse fallback`() {
        assertNull(WeekExpression.parseExplicit("周次待定", 20))
        assertNull(WeekExpression.parseExplicit("", 20))
        assertEquals((1..20).toSet(), WeekExpression.parse("周次待定", 20))
        assertEquals(setOf(1, 3), WeekExpression.parseExplicit("1-3周(单)", 20))
    }

    /** 周次面板写回的是 format 的产物，再 parse/display 一遍必须回到同一个集合。 */
    @Test
    fun `format round trips through parse and display`() {
        val sets = listOf(
            (1..20).toSet(),
            (1..16).toSet(),
            (1..16).filter { it % 2 == 1 }.toSet(),
            (2..16).filter { it % 2 == 0 }.toSet(),
            setOf(1, 3),
            setOf(1, 3, 8),
            setOf(5),
            setOf(1, 2, 3, 10, 11, 20),
        )
        sets.forEach { set ->
            val expr = WeekExpression.format(set, 20)
            assertEquals(set, WeekExpression.parse(expr, 20))
            assertEquals(expr, WeekExpression.display(expr, 20))
        }
    }

    @Test
    fun `format of nothing selected is blank`() {
        assertEquals("", WeekExpression.format(emptySet(), 20))
        // 超出学期范围的周次直接丢掉，不会写出「第 30 周」这种课程。
        assertEquals("1周", WeekExpression.format(setOf(1, 30), 20))
    }

    /**
     * 上面那条往返测试是手挑的 8 组集合，切不出边角组合（三段以上、带长空档、单双周段接普通段）。
     * 这里对任意周次子集随机验证同一条规律，并把「幂等」也一并钉住：
     * 写一次 → 读回来 → 再写一次，必须逐字相同，否则周次面板每保存一次字符串就会漂一次。
     */
    @Test
    fun `format round trips for any random week subset`() {
        forAll("WeekExpression 任意周次子集往返", trials = 300, seed = 0xFEED_C0DEL) { rng, _ ->
            val weeks = (1..20).filter { rng.nextBoolean() }.toSet()
            if (weeks.isEmpty()) return@forAll

            val expr = WeekExpression.format(weeks, 20)
            assertEquals("第 $expr 解析不回原集合 $weeks", weeks, WeekExpression.parse(expr, 20))
            assertEquals("第 $expr 二次格式化不幂等", expr, WeekExpression.format(WeekExpression.parse(expr, 20), 20))
            assertEquals("取值范围外不该出现别的周次：$expr", weeks, WeekExpression.parse(expr, 20).intersect(1..20))
        }
    }
}
