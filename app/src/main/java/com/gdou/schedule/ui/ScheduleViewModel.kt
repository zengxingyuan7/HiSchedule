package com.gdou.schedule.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gdou.schedule.data.ScheduleRepository
import com.gdou.schedule.domain.Course
import com.gdou.schedule.domain.DEFAULT_TEMPLATE_ID
import com.gdou.schedule.domain.ScheduleTemplate
import com.gdou.schedule.domain.Semester
import com.gdou.schedule.domain.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScheduleViewModel(private val repo: ScheduleRepository) : ViewModel() {

    val semesters = repo.semesters.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings = repo.userSettings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserSettings(),
    )

    val currentSemester: Flow<Semester?> = combine(semesters, settings) { list, prefs ->
        list.find { it.id == prefs.currentSemesterId } ?: list.firstOrNull()
    }

    val courses = currentSemester.flatMapLatest { semester ->
        if (semester == null) flowOf(emptyList()) else repo.courses(semester.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val templates = repo.templates.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    fun addSemester(name: String, startDate: LocalDate, totalWeeks: Int = 20) {
        viewModelScope.launch {
            val id = "$startDate-$name"
            repo.ensureSemester(Semester(id, name, startDate, totalWeeks))
            repo.setCurrentSemester(id)
            _messages.tryEmit("已创建并切换到 $name")
        }
    }

    /**
     * 手动创建/重建学期：「手动创建空白课表」专用。
     * 同名学期已存在时先删掉旧学期（课程一并删除）再建空白学期并切换，
     * 保证结果一定是空课表；不存在时行为与 [addSemester] 一致。
     */
    fun recreateSemester(name: String, startDate: LocalDate, totalWeeks: Int = 20) {
        viewModelScope.launch {
            val existing = repo.semesters.first().firstOrNull { it.name == name }
            val replaced = existing != null
            if (existing != null) repo.deleteSemester(existing.id)
            val id = "$startDate-$name"
            repo.ensureSemester(Semester(id, name, startDate, totalWeeks))
            repo.setCurrentSemester(id)
            _messages.tryEmit(
                if (replaced) "已删除「$name」原课表，已重建空白学期"
                else "已创建并切换到 $name",
            )
        }
    }

    fun switchSemester(id: String) {
        viewModelScope.launch { repo.setCurrentSemester(id) }
    }

    /** 删学期；删的正好是当前学期时，自动切到剩下的第一个（没有就置空）。 */
    fun deleteSemester(id: String) {
        viewModelScope.launch {
            // 以设置里的真实值判断是不是当前学期，别用可能还没更新的缓存状态。
            val currentId = repo.userSettings.first().currentSemesterId
            val wasCurrent = currentId == id || (currentId == null && semesters.value.firstOrNull()?.id == id)
            val removedName = semesters.value.firstOrNull { it.id == id }?.name
            repo.deleteSemester(id)
            if (wasCurrent) {
                val next = repo.semesters.first().firstOrNull()
                repo.setCurrentSemester(next?.id)
                _messages.tryEmit(
                    when {
                        removedName == null -> "已删除该学期"
                        next == null -> "「$removedName」已删除，当前没有学期"
                        else -> "「$removedName」已删除，已切换到「${next.name}」"
                    },
                )
            } else {
                _messages.tryEmit("已删除「${removedName ?: "该学期"}」")
            }
        }
    }

    /** 每个学期下的课程数，响应式——删课/删学期/重建学期后卡片数字立即跟着变。 */
    val courseCounts = repo.courseCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /**
     * 识别导课：学期由教务页面里的学年学期决定，不依赖用户事先创建。
     * 同名（学年+第几学期）学期已存在时只覆盖它的课程；不存在则自动创建并切换过去。
     */
    fun importFromJw(semester: Semester, list: List<Course>, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val existing = repo.semesters.first().firstOrNull { sameTerm(it, semester) }
                val target = existing ?: semester
                repo.ensureSemester(target)
                repo.replaceCourses(target.id, list.map { it.copy(semesterId = target.id) })
                repo.setCurrentSemester(target.id)
                target.name
            }.onSuccess { name ->
                _messages.tryEmit("已导入 ${list.size} 门课程到「$name」")
                onDone(true)
            }.onFailure { error ->
                _messages.tryEmit("导入失败：${error.message ?: "未知错误"}")
                onDone(false)
            }
        }
    }

    private val termKeyRe = Regex("""(20\d{2})\s*[-–—]\s*(20\d{2}).*?([一二两12])\s*学期""")

    /** 学年+第几学期相同就视为同一个学期，不受「第1学期/第一学期」写法差异影响。 */
    private fun sameTerm(a: Semester, b: Semester): Boolean {
        fun key(semester: Semester): String? {
            val match = termKeyRe.find(semester.name) ?: return null
            val term = when (match.groupValues[3]) {
                "一", "1" -> 1
                "二", "两", "2" -> 2
                else -> return null
            }
            return "${match.groupValues[1]}-${match.groupValues[2]}-$term"
        }
        val ka = key(a)
        val kb = key(b)
        return if (ka != null && kb != null) ka == kb else a.id == b.id
    }

    fun addCourse(course: Course) {
        viewModelScope.launch {
            val semester = resolveTargetSemester()
            repo.addCourse(course.copy(semesterId = semester.id))
            _messages.tryEmit("已添加课程：${course.name}")
        }
    }

    /** 一次加多段上课时间的同一门课，只提示一次。 */
    fun addCourses(courses: List<Course>) {
        if (courses.isEmpty()) return
        viewModelScope.launch {
            // 课程表有外键约束：semesterId 必须指向真实存在的学期。
            // 没导入过课表时（一个学期都没有），这里先建一个兜底学期再落库，
            // 否则手动添加的课程永远存不进去。
            val semester = resolveTargetSemester()
            courses.forEach { repo.addCourse(it.copy(semesterId = semester.id)) }
            val name = courses.first().name
            _messages.tryEmit(
                if (courses.size == 1) "已添加课程：$name"
                else "已添加课程：$name（${courses.size} 个上课时间）",
            )
        }
    }

    /**
     * 找到课程该落进哪个学期：优先当前学期，其次第一个学期；
     * 一个学期都没有时自动创建「我的课表」（开学日默认本周周一，20 周，可在开学日设置里调整）。
     */
    private suspend fun resolveTargetSemester(): Semester {
        repo.userSettings.first().currentSemesterId
            ?.let { id -> repo.semesters.first().firstOrNull { it.id == id } }
            ?.let { return it }
        repo.semesters.first().firstOrNull()?.let { return it }
        val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val semester = Semester(id = "$monday-我的课表", name = "我的课表", startDate = monday, totalWeeks = 20)
        repo.ensureSemester(semester)
        repo.setCurrentSemester(semester.id)
        _messages.tryEmit("已创建学期「我的课表」（开学日默认本周周一，可在设置里调整）")
        return semester
    }

    fun deleteCourse(course: Course) {
        viewModelScope.launch {
            repo.deleteCourse(course)
            _messages.tryEmit("已删除课程：${course.name}")
        }
    }

    /**
     * 保存「修改课程」的全部时段：[courses] 与 [originalIds] 一一对应，
     * id 为空的时段按新增落库，id 非空的按原行更新；
     * 同名同学期里没出现在保留集合里的旧行，就是这轮被删掉的时段，一并清掉。
     * [originalName] 用改动前的课名找旧行——课名可能也被改了。
     */
    fun saveCourseSlots(
        originalName: String,
        originalIds: List<Long?>,
        courses: List<Course>,
        onDone: () -> Unit = {},
    ) {
        if (courses.isEmpty()) return
        viewModelScope.launch {
            val base = courses.first()
            val keptIds = originalIds.filterNotNull().toSet()
            // 被删掉的时段：同名同学期、id 不在保留集合里的行。
            repo.courses(base.semesterId).first()
                .filter { it.name == originalName && it.id !in keptIds }
                .forEach { repo.deleteCourse(it) }
            courses.forEachIndexed { index, course ->
                val id = originalIds.getOrNull(index)
                if (id != null) {
                    repo.updateCourse(course.copy(id = id))
                } else {
                    // 新时段：id 归零让 Room 自增，避免撞上已有行的主键。
                    repo.addCourse(course.copy(id = 0))
                }
            }
            _messages.tryEmit("已保存：${base.name}")
            onDone()
        }
    }

    /** 删除整门课（含全部时段）；[onDone] 在落库完成后回调页面关闭。 */
    fun deleteCourseEntirely(course: Course, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repo.courses(course.semesterId).first()
                .filter { it.name == course.name }
                .forEach { repo.deleteCourse(it) }
            _messages.tryEmit("已删除课程：${course.name}")
            onDone()
        }
    }

    /** 保存「修改课程」的结果；成功后回调页面，让编辑页自己关掉。 */
    fun updateCourse(course: Course, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repo.updateCourse(course)
            _messages.tryEmit("已保存：${course.name}")
            onDone()
        }
    }

    fun setNotifications(enabled: Boolean) {
        viewModelScope.launch { repo.setNotifications(enabled) }
    }

    fun setClassReminderMinutes(minutes: Int) {
        viewModelScope.launch { repo.setClassReminderMinutes(minutes) }
    }

    fun setDailyReminder(enabled: Boolean) {
        viewModelScope.launch { repo.setDailyReminder(enabled) }
    }

    fun setDailyReminderTime(daysBefore: Int, time: LocalTime) {
        viewModelScope.launch { repo.setDailyReminderTime(daysBefore, time) }
    }

    fun setLastViewedWeek(week: Int) {
        viewModelScope.launch { repo.setLastViewedWeek(week) }
    }

    fun setShowOtherWeekCourses(enabled: Boolean) {
        viewModelScope.launch { repo.setShowOtherWeekCourses(enabled) }
    }

    fun setAutoCheckUpdate(enabled: Boolean) {
        viewModelScope.launch { repo.setAutoCheckUpdate(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { repo.setHapticsEnabled(enabled) }
    }

    fun setPeriodTime(period: Int, start: LocalTime, end: LocalTime) {
        viewModelScope.launch { repo.setPeriodTime(period, start, end) }
    }

    fun ensureDefaultTemplate() {
        viewModelScope.launch { repo.ensureDefaultTemplate() }
    }

    fun saveTemplate(template: ScheduleTemplate, activate: Boolean = true) {
        viewModelScope.launch {
            // 内置时间表是只读的：界面已经不给保存，这里再挡一层。
            if (template.id == DEFAULT_TEMPLATE_ID) return@launch
            repo.saveTemplate(template, activate)
            _messages.tryEmit(if (activate) "已保存并使用「${template.name}」" else "已保存「${template.name}」")
        }
    }

    fun useTemplate(id: String) {
        viewModelScope.launch { repo.useTemplate(id) }
    }

    fun clearActiveTemplate() {
        viewModelScope.launch { repo.clearActiveTemplate() }
    }

    fun deleteTemplate(id: String) {
        viewModelScope.launch {
            // 内置时间表是课表兜底的作息，任何时候都不删：
            // 删掉只会被 ensureDefaultTemplate 原样建回来，还容易让人以为课表坏了。
            if (id == DEFAULT_TEMPLATE_ID) return@launch
            repo.deleteTemplate(id)
        }
    }

    fun setStartDate(date: LocalDate) {
        viewModelScope.launch {
            val id = repo.userSettings.first().currentSemesterId
                ?: repo.semesters.first().firstOrNull()?.id
            if (id == null) {
                _messages.tryEmit("还没有学期，请先到「课表管理」导入或创建")
            } else {
                // 成功就不打扰：页面点确认即返回，周数在课表页一眼可见。
                repo.setStartDate(id, date)
            }
        }
    }
}
