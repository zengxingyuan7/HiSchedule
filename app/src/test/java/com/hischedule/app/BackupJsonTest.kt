package com.hischedule.app

import com.hischedule.app.domain.BackupData
import com.hischedule.app.domain.BackupJsonException
import com.hischedule.app.domain.BackupSettings
import com.hischedule.app.domain.BACKUP_VERSION
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseOrigin
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.DownloadSource
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.Grade
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.ScheduleTemplate
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.UpdateChannel
import com.hischedule.app.domain.backupToJson
import com.hischedule.app.domain.parseBackup
import com.hischedule.app.domain.toBackupSettings
import com.hischedule.app.domain.toUserSettings
import com.hischedule.app.domain.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 完整备份的序列化 / 解析。重点不是「能转成字符串」，而是**往返之后每个字段都没变**
 * 和**坏文件必须给出一句人话**：恢复是破坏性操作，读错一点都不行。
 */
class BackupJsonTest {

    private val autumn = Semester(
        id = "2026-09-01-2026-2027 第1学期",
        name = "2026-2027 第1学期",
        startDate = LocalDate.of(2026, 9, 1),
        totalWeeks = 20,
        jwTermKey = "2026-3",
    )

    /** 开学日未知的学期：从教务导过、但那次没取到校历。 */
    private val spring = Semester(
        id = "unknown-2026-2027 第2学期",
        name = "2026-2027 第2学期",
        startDate = null,
        totalWeeks = 18,
    )

    private fun richBackup() = BackupData(
        semesters = listOf(autumn, spring),
        courses = listOf(
            Course(
                semesterId = autumn.id,
                name = "数据库应用实践",
                teacher = "李老师",
                location = "湖光校区明德楼A1201",
                nature = "必修",
                colorArgb = 0xFFBBDEFB.toInt(),
                weeksExpr = "1-16周",
                dayOfWeek = 1,
                startPeriod = 3,
                endPeriod = 4,
                note = "带笔记本",
                origin = CourseOrigin.JW,
            ),
            Course(
                semesterId = autumn.id,
                name = "通识选修·海洋文化",
                weeksExpr = "1-8,10-16周",
                dayOfWeek = 5,
                startPeriod = 9,
                endPeriod = 10,
                origin = CourseOrigin.MANUAL,
            ),
            Course(
                semesterId = spring.id,
                name = "大学英语听说",
                weeksExpr = "2-16周(双)",
                dayOfWeek = 3,
                startPeriod = 1,
                endPeriod = 2,
            ),
        ),
        template = ScheduleTemplate(
            id = "builtin-hi",
            classMinutes = 45,
            breakMinutes = 5,
            groupSizes = listOf(4, 4, 2),
            periodTimes = DEFAULT_PERIOD_TIMES,
        ),
        exams = listOf(
            Exam(
                id = "exam-1",
                termKey = "2026-2027 第1学期",
                termOrder = 20261,
                courseName = "数据库应用实践",
                courseCode = "B0301",
                examType = "期末考",
                date = LocalDate.of(2027, 1, 5),
                start = LocalTime.of(9, 0),
                end = LocalTime.of(11, 0),
                rawTime = "2027-01-05(09:00-11:00)",
                location = "明德楼A301",
                seat = "12",
                campus = "湖光校区",
                invigilator = "王老师",
                examMode = "闭卷",
                examName = "2026-2027-1学院安排考试（湖光、海滨校区）",
            ),
            // 时间待定的考试：日期时间全空，只留原文。
            Exam(
                id = "exam-2",
                termKey = "2026-2027 第1学期",
                termOrder = 20261,
                courseName = "体育",
                courseCode = "",
                examType = "考查",
                date = null,
                start = null,
                end = null,
                rawTime = "时间待定",
                location = "",
                seat = "",
                campus = "",
                invigilator = "",
            ),
        ),
        grades = listOf(
            Grade(
                id = "grade-1",
                courseName = "高等数学",
                courseCode = "A0101",
                termKey = "2025-2026 第1学期",
                termOrder = 20251,
                credit = 3.0,
                scoreText = "优秀",
                score = null,
                gpa = 4.0,
                category = "必修",
                examNature = "考试",
                teacher = "张老师",
                passed = true,
                gpaEstimated = true,
                scoreEstimated = true,
                jxbId = "JXB-1",
                xhId = "XH-1",
            ),
            Grade(
                id = "grade-2",
                courseName = "大学物理",
                courseCode = "A0201",
                termKey = "2025-2026 第1学期",
                termOrder = 20251,
                credit = 2.5,
                scoreText = "88",
                score = 88.0,
                gpa = 3.3,
                category = "必修",
                examNature = "考试",
                teacher = "陈老师",
                passed = true,
            ),
            Grade(
                id = "grade-3",
                courseName = "线性代数",
                courseCode = "A0301",
                termKey = "2025-2026 第1学期",
                termOrder = 20251,
                credit = 2.0,
                scoreText = "缓考",
                score = null,
                gpa = 0.0,
                category = "必修",
                examNature = "正常考试",
                teacher = "李老师",
                passed = false,
                pending = true,
                jxbId = "JXB-3",
                xhId = "XH-1",
            ),
        ),
        settings = BackupSettings(
            selectedSemesterId = autumn.id,
            lastViewedWeek = 7,
            showOtherWeekCourses = true,
            hapticsEnabled = false,
            autoCheckUpdate = false,
            releaseChannel = UpdateChannel.PRE_RELEASE,
            downloadSource = DownloadSource.GITHUB,
            activeTemplateId = "builtin-hi",
            periodTimes = listOf(PeriodTime(1, LocalTime.of(8, 0), LocalTime.of(8, 45))),
        ),
        exportedAt = LocalDateTime.of(2026, 12, 14, 20, 30, 5),
    )

    @Test
    fun `完整往返：学期、课程、作息、考试、成绩、设置逐项不变`() {
        val original = richBackup()
        val parsed = parseBackup(backupToJson(original))

        assertEquals(original.semesters, parsed.semesters)
        assertEquals(original.courses, parsed.courses)
        assertEquals(original.template, parsed.template)
        assertEquals(original.exams, parsed.exams)
        assertEquals(original.grades, parsed.grades)
        assertEquals(original.settings, parsed.settings)
        assertEquals(original.exportedAt, parsed.exportedAt)
        assertEquals(0, parsed.skipped)
    }

    @Test
    fun `开学日未知的学期往返后仍是 null`() {
        val parsed = parseBackup(backupToJson(richBackup()))
        val restored = parsed.semesters.first { it.id == spring.id }
        assertNull(restored.startDate)
        // 键不写进文件：免得不认「空串 = 未知」的读取方把它当成一个真日期。
        assertFalse(backupToJson(richBackup()).contains("\"startDate\" : \"\""))
    }

    @Test
    fun `等级制成绩的估算标记不丢`() {
        val parsed = parseBackup(backupToJson(richBackup()))
        val grade = parsed.grades.first { it.id == "grade-1" }
        assertNull(grade.score)
        assertTrue(grade.gpaEstimated)
        assertTrue(grade.scoreEstimated)
        assertEquals("JXB-1", grade.jxbId)
        assertEquals("XH-1", grade.xhId)
        assertTrue(parsed.grades.first { it.id == "grade-3" }.pending)
        assertFalse(parsed.grades.first { it.id == "grade-2" }.gpaEstimated)
    }

    @Test
    fun `课名里的引号、换行与 emoji 转义后能读回来`() {
        val tricky = Course(
            semesterId = autumn.id,
            name = "设计\"模式\"\n与 🐟 实验",
            dayOfWeek = 2,
            startPeriod = 1,
            endPeriod = 2,
        )
        val data = BackupData(semesters = listOf(autumn), courses = listOf(tricky))
        assertEquals(tricky.name, parseBackup(backupToJson(data)).courses.single().name)
    }

    @Test
    fun `版本比本机新时拒绝，并提示先更新`() {
        val text = backupToJson(richBackup())
            .replace("\"version\": $BACKUP_VERSION", "\"version\": ${BACKUP_VERSION + 1}")
        val error = runCatching { parseBackup(text) }.exceptionOrNull()
        assertTrue(error is BackupJsonException)
        assertTrue(error!!.message!!.contains("更新"))
    }

    @Test
    fun `误选旧版单张课表文件时给出可照做的提示`() {
        // 单张课表 JSON 互传入口已删除，但用户手里可能还有旧版导出的这种文件。
        // 它没有 kind 字段、只有 semester，恢复时仍要给出明确指引而非笼统的解析失败。
        val single = """
            {"app":"Hi课表","version":1,"semester":{"name":"2026-2027 第1学期"},"courses":[]}
        """.trimIndent()
        val error = runCatching { parseBackup(single) }.exceptionOrNull()
        assertTrue(error is BackupJsonException)
        assertTrue(error!!.message!!.contains("单张课表"))
    }

    @Test
    fun `不是 JSON 或空文件时给一句人话`() {
        listOf("", "   ", "<!DOCTYPE html><html></html>", "[1,2,3]").forEach { text ->
            val error = runCatching { parseBackup(text) }.exceptionOrNull()
            assertTrue("text=$text", error is BackupJsonException)
            assertNotNull(error!!.message)
            assertFalse(error.message!!.contains("Exception"))
        }
    }

    @Test
    fun `坏条目只跳过自己并计数`() {
        val text = backupToJson(richBackup())
            // 星期越界、挂在不存在学期上、缺课程名、学分负数：各一条。
            .replaceFirst("\"dayOfWeek\": 1", "\"dayOfWeek\": 9")
            .replaceFirst("\"semesterId\": \"${spring.id}\"", "\"semesterId\": \"不存在的学期\"")
        val parsed = parseBackup(text)
        // 第一条课（dayOfWeek 9）与那条挂错学期的课都被跳过。
        assertEquals(2, parsed.skipped)
        assertEquals(1, parsed.courses.size)
    }

    @Test
    fun `空库也能往返并计数为 0 门课`() {
        val empty = BackupData()
        val parsed = parseBackup(backupToJson(empty))
        assertTrue(parsed.semesters.isEmpty())
        assertTrue(parsed.courses.isEmpty())
        assertNull(parsed.template)
        assertEquals(0, parsed.courseCount)
    }

    @Test
    fun `门数按同名课程去重，和课表管理页同口径`() {
        val data = richBackup().copy(
            courses = richBackup().courses + Course(
                semesterId = autumn.id,
                name = "数据库应用实践",
                dayOfWeek = 3,
                startPeriod = 5,
                endPeriod = 6,
            ),
        )
        assertEquals(3, data.courseCount)
    }

    @Test
    fun `恢复设置时强制标记默认学期已建过`() {
        val settings = richBackup().settings.toUserSettings()
        assertTrue(settings.defaultSemesterCreated)
        // 导出的设置项要与 UserSettings 一一对得上，别在搬运途中丢字段。
        val roundTrip = UserSettings(
            selectedSemesterId = "s1",
            defaultSemesterCreated = false,
            activeTemplateId = "builtin-hi",
            periodTimes = DEFAULT_PERIOD_TIMES,
            lastViewedWeek = 3,
            showOtherWeekCourses = true,
            hapticsEnabled = false,
            autoCheckUpdate = false,
            releaseChannel = UpdateChannel.PRE_RELEASE,
            downloadSource = DownloadSource.GITHUB,
        )
        val carried = roundTrip.toBackupSettings().toUserSettings()
        assertEquals(roundTrip.copy(defaultSemesterCreated = true), carried)
    }
}
