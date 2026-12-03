package com.hischedule.app

import com.hischedule.app.ui.settings.displayVersion
import org.junit.Assert.assertEquals
import org.junit.Test

/** 关于页把 versionName 的后缀整理成统一的英文写法：Alpha / Beta / RC。 */
class VersionLabelTest {

    @Test
    fun `alpha suffix stays english`() {
        assertEquals("1.0.0 Alpha1", displayVersion("1.0.0-alpha01"))
        assertEquals("1.0.0 Alpha10", displayVersion("1.0.0-alpha10"))
        assertEquals("1.0.0 Alpha1", displayVersion("1.0.0-alpha.1"))
    }

    @Test
    fun `beta and rc are capitalised`() {
        assertEquals("1.0.0 Beta2", displayVersion("1.0.0-beta02"))
        assertEquals("1.0.0 RC1", displayVersion("1.0.0-rc1"))
    }

    @Test
    fun `released version is untouched`() {
        assertEquals("1.0.0", displayVersion("1.0.0"))
        // 不是渠道后缀的也给原样，不能把人家的字符串吃掉
        assertEquals("1.0.0-gdou", displayVersion("1.0.0-gdou"))
    }

    @Test
    fun `no chinese characters in label`() {
        listOf("1.0.0-alpha01", "1.0.0-beta02", "1.0.0-rc1", "1.0.0").forEach { raw ->
            val label = displayVersion(raw)
            assertEquals(label, label.filter { it.code < 128 })
        }
    }
}
