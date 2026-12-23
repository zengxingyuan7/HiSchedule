package com.hischedule.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

/** 聚焦卡主视觉时刻：课前放大开始、课中放大结束，缺时刻时安全回退。 */
class FocusMetricTest {
    private val start = LocalTime.of(19, 30)
    private val end = LocalTime.of(21, 10)

    @Test
    fun `before class shows start time with end as unit`() {
        assertEquals("19:30" to "– 21:10", focusMetric(start, end, ongoing = false))
    }

    @Test
    fun `during class shows end time with label`() {
        assertEquals("21:10" to "下课", focusMetric(start, end, ongoing = true))
        assertEquals("21:10" to "结束", focusMetric(start, end, ongoing = true, endLabel = "结束"))
    }

    @Test
    fun `during class without end falls back to start time`() {
        assertEquals("19:30" to null, focusMetric(start, null, ongoing = true))
    }

    @Test
    fun `missing start never reports bogus range`() {
        assertEquals("--:--" to null, focusMetric(null, end, ongoing = false))
        assertEquals("待定" to null, focusMetric(null, end, ongoing = true, missingStart = "待定"))
    }
}
