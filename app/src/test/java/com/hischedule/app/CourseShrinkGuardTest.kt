package com.hischedule.app

import com.hischedule.app.PropertyTestSupport.forAll
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseOrigin
import com.hischedule.app.domain.SHRINK_GUARD_KEEP_RATIO
import com.hischedule.app.domain.SHRINK_GUARD_MIN_COURSES
import com.hischedule.app.domain.isCourseListShrunken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 「课表骤降守卫」[isCourseListShrunken] 的测试。
 *
 * 背景：对账的语义是「教务这次没返回 = 教务已删除」。这个前提只在一次**完整**的拉取里成立；
 * 一旦教务只回了 3 门（会话半失效、限流、页面异常），照常对账就会静默删掉库里剩下的几十门，
 * 用户看到的是「刷新一下课全没了」。空课表是这种残缺的极端情况。
 *
 * 这个文件钉三件事：阈值取在哪、手动课不算基数、边界（正好一半）不拦。
 */
class CourseShrinkGuardTest {

    private fun course(name: String, origin: CourseOrigin = CourseOrigin.JW) = Course(
        id = 1L,
        semesterId = "s1",
        name = name,
        dayOfWeek = 1,
        startPeriod = 1,
        endPeriod = 2,
        origin = origin,
    )

    private fun jw(count: Int) = (1..count).map { course("课程$it") }

    @Test
    fun `十二条砍到三条要拦`() {
        assertTrue(isCourseListShrunken(jw(12), jw(3)))
    }

    @Test
    fun `完整返回不拦`() {
        assertFalse(isCourseListShrunken(jw(12), jw(12)))
        // 教务加了课，更不能拦。
        assertFalse(isCourseListShrunken(jw(12), jw(15)))
    }

    @Test
    fun `正好一半不拦`() {
        // 12 → 6：不算骤降，可能真的退了几门。
        assertFalse(isCourseListShrunken(jw(12), jw(6)))
        // 12 → 5：低于一半，拦。
        assertTrue(isCourseListShrunken(jw(12), jw(5)))
    }

    @Test
    fun `小学期课本来就少不拦`() {
        // 只有三五门课时，任何下降都不该被当成「没取全」——小学期、新生第一学期就是这样。
        assertFalse(isCourseListShrunken(jw(SHRINK_GUARD_MIN_COURSES - 1), jw(0)))
        assertFalse(isCourseListShrunken(jw(2), jw(1)))
        assertFalse(isCourseListShrunken(emptyList(), emptyList()))
    }

    @Test
    fun `手动课不算进旧课表基数`() {
        val existing = jw(12) + (1..10).map { course("手动课$it", CourseOrigin.MANUAL) }
        // 基数仍是 12（不是 22）：12 → 8 不该拦，12 → 3 才拦。
        assertFalse(isCourseListShrunken(existing, jw(8)))
        assertTrue(isCourseListShrunken(existing, jw(3)))
    }

    @Test
    fun `判定只看教务课门数与比例`() {
        forAll("shrink guard 阈值", trials = 300, seed = 0x5A17_0001L) { rng, _ ->
            val beforeCount = rng.nextInt(0, 20)
            val afterCount = rng.nextInt(0, 25)
            // 手动课数量怎么变都不该影响判定结果。
            val manualCount = rng.nextInt(0, 8)
            val existing = jw(beforeCount) + (1..manualCount).map {
                course("手动课$it", CourseOrigin.MANUAL)
            }
            val expected = beforeCount >= SHRINK_GUARD_MIN_COURSES &&
                afterCount < beforeCount * SHRINK_GUARD_KEEP_RATIO

            assertEquals(
                "旧 $beforeCount 门（另有 $manualCount 门手动课）→ 新 $afterCount 门",
                expected,
                isCourseListShrunken(existing, jw(afterCount)),
            )
        }
    }
}
