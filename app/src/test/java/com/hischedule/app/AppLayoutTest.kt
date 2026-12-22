package com.hischedule.app

import com.hischedule.app.ui.design.AppLayout
import com.hischedule.app.ui.design.AppWidthClass
import com.hischedule.app.ui.design.widthClassOf
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 窗口宽度分档的边界与常量（M4）。
 *
 * 分档是横屏 / 宽屏所有自适应行为的唯一开关：边界差 1dp 就会让手机横屏走错分支，
 * 所以把 599 / 600 / 839 / 840 四个点与双栏阈值 1000 锁死。
 */
class AppLayoutTest {

    @Test
    fun compactBelow600() {
        assertEquals(AppWidthClass.Compact, widthClassOf(0f))
        assertEquals(AppWidthClass.Compact, widthClassOf(360f))
        assertEquals(AppWidthClass.Compact, widthClassOf(599f))
        assertEquals(AppWidthClass.Compact, widthClassOf(599.9f))
    }

    @Test
    fun medium600To839() {
        assertEquals(AppWidthClass.Medium, widthClassOf(600f))
        assertEquals(AppWidthClass.Medium, widthClassOf(780f))
        assertEquals(AppWidthClass.Medium, widthClassOf(839f))
        assertEquals(AppWidthClass.Medium, widthClassOf(839.9f))
    }

    @Test
    fun expandedFrom840() {
        assertEquals(AppWidthClass.Expanded, widthClassOf(840f))
        assertEquals(AppWidthClass.Expanded, widthClassOf(1000f))
        assertEquals(AppWidthClass.Expanded, widthClassOf(1280f))
    }

    @Test
    fun layoutConstants() {
        // 版心 / 课表 / 面板 / dock 上限按顺序递增，避免某个页面限宽反超另一个。
        assertTrue(AppLayout.ContentMaxWidth < AppLayout.SheetMaxWidth)
        assertTrue(AppLayout.SheetMaxWidth < AppLayout.WeekMaxWidth)
        assertEquals(600.dp, AppLayout.ContentMaxWidth)
        assertEquals(840.dp, AppLayout.WeekMaxWidth)
        assertEquals(640.dp, AppLayout.SheetMaxWidth)
        assertEquals(252.dp, AppLayout.DockMaxWidth)
        // 双栏阈值要严格大于课表限宽，否则 840dp 竖屏平板会把课表挤窄。
        assertTrue(AppLayout.TwoPaneMinWidth > AppLayout.WeekMaxWidth)
        assertEquals(1000.dp, AppLayout.TwoPaneMinWidth)
        // 双栏阈值下，左课表在扣掉右栏与间隔后仍要有 ≥ 80dp/列。
        val leftWidth = AppLayout.TwoPaneMinWidth - AppLayout.DetailPaneWidth - AppLayout.TwoPaneGap
        assertTrue(leftWidth.value >= 600f)
    }
}
