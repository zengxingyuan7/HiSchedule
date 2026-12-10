package com.hischedule.app

import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.SemesterPhase
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.semesterPhase
import com.hischedule.app.domain.semesterWeekOneMonday
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 教学周的起点必须落在周一：教务给的开学日经常是报到日（如 2026-09-01 周二），
 * 直接按「开学日 + 7 天」切周，表头的星期就会整体错开一天。
 */
class TeachingWeekTest {

    private fun semester(start: String) =
        Semester(id = "test", name = "测试学期", startDate = LocalDate.parse(start), totalWeeks = 20)

    @Test
    fun `unknown start date means no teaching week`() {
        // 导课没拿到校历：startDate 为 null，算不出第几周，界面也就不显示「第 X 周」。
        val sem = Semester(id = "test", name = "2026-2027 第1学期", startDate = null)
        assertEquals(null, currentTeachingWeek(sem, LocalDate.of(2026, 11, 30)))
        assertEquals(SemesterPhase.NOT_STARTED, semesterPhase(sem, LocalDate.of(2026, 11, 30)))
    }

    @Test
    fun `week one monday is shifted to next monday when term starts mid week`() {
        // 2026-09-01 是周二，第 1 周应从 09-07 周一算起
        assertEquals(LocalDate.of(2026, 9, 7), semesterWeekOneMonday(LocalDate.of(2026, 9, 1)))
        // 已经是周一时不动
        assertEquals(LocalDate.of(2026, 9, 7), semesterWeekOneMonday(LocalDate.of(2026, 9, 7)))
        // 周日开学要顺延到下一天
        assertEquals(LocalDate.of(2026, 9, 14), semesterWeekOneMonday(LocalDate.of(2026, 9, 13)))
    }

    @Test
    fun `monday belongs to its own week and header date matches calendar`() {
        val sem = semester("2026-09-01")
        // 2026-11-30 是周一，属于第 13 周，且这周从 11-30 开始
        assertEquals(13, currentTeachingWeek(sem, LocalDate.of(2026, 11, 30)))
        val monday = semesterWeekOneMonday(sem.startDate!!).plusWeeks(12)
        assertEquals(LocalDate.of(2026, 11, 30), monday)
        assertEquals(java.time.DayOfWeek.MONDAY, monday.dayOfWeek)

        // 同一周里，周日仍然是第 13 周
        assertEquals(13, currentTeachingWeek(sem, LocalDate.of(2026, 12, 6)))
        // 下一周的周一进第 14 周
        assertEquals(14, currentTeachingWeek(sem, LocalDate.of(2026, 12, 7)))
    }

    @Test
    fun `week number is unchanged when term starts on monday`() {
        val sem = semester("2026-09-07")
        assertEquals(1, currentTeachingWeek(sem, LocalDate.of(2026, 9, 13)))
        assertEquals(2, currentTeachingWeek(sem, LocalDate.of(2026, 9, 14)))
    }

    @Test
    fun `phase distinguishes not started from ended`() {
        val sem = semester("2026-09-01") // 第 1 周周一 = 09-07，共 20 周
        // 第一周周一之前：还没开学
        assertEquals(SemesterPhase.NOT_STARTED, semesterPhase(sem, LocalDate.of(2026, 9, 6)))
        assertEquals(null, currentTeachingWeek(sem, LocalDate.of(2026, 9, 6)))
        // 第一周当天起：在读周
        assertEquals(SemesterPhase.ONGOING, semesterPhase(sem, LocalDate.of(2026, 9, 7)))
        assertEquals(1, currentTeachingWeek(sem, LocalDate.of(2026, 9, 7)))
        // 最后一周（第 20 周）的周日仍在学期内
        val lastSunday = semesterWeekOneMonday(sem.startDate!!).plusWeeks(19).plusDays(6)
        assertEquals(SemesterPhase.ONGOING, semesterPhase(sem, lastSunday))
        assertEquals(20, currentTeachingWeek(sem, lastSunday))
        // 第 20 周结束后的周一：已结束
        val dayAfter = lastSunday.plusDays(1)
        assertEquals(SemesterPhase.ENDED, semesterPhase(sem, dayAfter))
        assertEquals(null, currentTeachingWeek(sem, dayAfter))
    }
}
