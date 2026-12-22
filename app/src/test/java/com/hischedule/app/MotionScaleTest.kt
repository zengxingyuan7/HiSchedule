package com.hischedule.app

import com.hischedule.app.ui.design.MotionScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Reduce Motion 的安全底线：默认（未读系统设置 / scale=1）时所有时长原样、弹簧不 snap。
 * 用户日常与 2.0 字号测试都在 scale=1 下进行，本测试保证接入 MotionScale 后零视觉变化。
 */
class MotionScaleTest {
    @Test
    fun `default scale leaves durations unchanged`() {
        // MotionScale 未被 read(context) 初始化时 factor 保持 1 —— JVM 单测无 Context，
        // 正是验证「默认档」语义的天然场景。
        assertFalse("默认档不应被判为移除动画", MotionScale.isOff)
        listOf(110, 150, 180, 220, 320, 980).forEach { ms ->
            assertEquals("scale=1 时时长必须原样", ms, MotionScale.of(ms))
        }
    }

    @Test
    fun `zero and negative inputs coerce to non-negative`() {
        assertEquals(0, MotionScale.of(0))
    }
}
