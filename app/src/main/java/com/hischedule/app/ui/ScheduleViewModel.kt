package com.hischedule.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hischedule.app.data.ScheduleRepository
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.DEFAULT_TEMPLATE_ID
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.ScheduleTemplate
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.parseScheduleJson
import com.hischedule.app.domain.scheduleToJson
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
import java.time.LocalDate
import java.time.LocalTime

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScheduleViewModel(private val repo: ScheduleRepository) : ViewModel() {

    init {
        // App 打开时按当前日期推断学年学期，自动建一个默认空课表并切换过去。
        // 这样主页的周次、日期胶囊从第一屏就是对的，不用先去「课表管理」手动建学期。
        // 推断的开学日只是估值（与教务导入同一套约定），导课或开学日设置随时可以覆盖。
        //
        // 只发生一次：default_semester_created 标记写入后，用户哪怕把学期删光也不再
        // 自动重建——删光多半是想清空重来，自作主张反而添乱。已经有学期时（老用户
        // 升级、导入、手动建过）顺手补写标记，效果一致。
        viewModelScope.launch {
            val prefs = repo.userSettings.first()
            if (repo.semesters.first().isNotEmpty()) {
                if (!prefs.defaultSemesterCreated) repo.setDefaultSemesterCreated()
                return@launch
            }
            if (prefs.defaultSemesterCreated) return@launch
            val (name, startDate) = inferDefaultSemester(LocalDate.now())
            val id = "$startDate-$name"
            repo.ensureSemester(Semester(id, name, startDate))
            repo.setCurrentSemester(id)
            repo.setDefaultSemesterCreated()
        }
    }

    val semesters = repo.semesters.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings = repo.userSettings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserSettings(),
    )

    val currentSemester: Flow<Semester?> = combine(semesters, settings) { list, prefs ->
        list.find { it.id == prefs.currentSemesterId } ?: list.firstOrNull()
    }

    /**
     * 问候语的「数据就绪」信号：设置与学期的首条真实数据到齐（有学期时还会等
     * 第一份课程列表）。刚启动的头几百毫秒里这些还在从库里读，算出来的问候语
     * 是时段问候（早上好），数据到位后变成「上课中」就得删掉重打，看起来像
     * 两句话在打架。问候语等它变 true 再开口，第一句就是最终答案。
     */
    val greetingReady: Flow<Boolean> = combine(repo.userSettings, repo.semesters) { prefs, list ->
        val semester = list.find { it.id == prefs.currentSemesterId } ?: list.firstOrNull()
        if (semester != null) repo.courses(semester.id).first()
        true
    }

    val courses = currentSemester.flatMapLatest { semester ->
        if (semester == null) flowOf(emptyList()) else repo.courses(semester.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val templates = repo.templates.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    /**
     * 按当前日期推断默认学期（名字与开学日）。开学日与「创建学期」弹窗同一套约定：
     * 第 1 学期 9 月 1 日开学、第 2 学期 3 月 1 日开学。
     *
     * - 8-12 月：秋季学期刚开始或进行中 → 学年「今年-明年」第 1 学期；
     * - 1 月：秋季学期还没放完（期末在 1 月）→ 学年「去年-今年」第 1 学期；
     * - 2-7 月：春季学期 → 学年「去年-今年」第 2 学期。
     */
    internal fun inferDefaultSemester(today: LocalDate): Pair<String, LocalDate> {
        val (startYear, endYear, term) = when (today.monthValue) {
            in 8..12 -> Triple(today.year, today.year + 1, 1)
            1 -> Triple(today.year - 1, today.year, 1)
            else -> Triple(today.year - 1, today.year, 2)
        }
        val startDate = if (term == 1) LocalDate.of(startYear, 9, 1) else LocalDate.of(endYear, 3, 1)
        return "$startYear-$endYear 第${term}学期" to startDate
    }

    fun addSemester(name: String, startDate: LocalDate, totalWeeks: Int = DEFAULT_SEMESTER_WEEKS) {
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
    fun recreateSemester(name: String, startDate: LocalDate, totalWeeks: Int = DEFAULT_SEMESTER_WEEKS) {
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

    /** 改某个学期的教学周数（课表管理 → 管理）：只在设置里改，不动课程。 */
    fun setSemesterWeeks(id: String, weeks: Int) {
        viewModelScope.launch {
            repo.setSemesterWeeks(id, weeks)
            val name = semesters.value.firstOrNull { it.id == id }?.name ?: "该学期"
            _messages.tryEmit("「$name」已设为 $weeks 周")
        }
    }

    /**
     * 改某个学期的开学日期 + 教学周数（课表管理 → 卡片右上角设置）。
     * 两项一起写、只发一条提示：用户是在同一张卡里一次改完的，不该弹两条 toast。
     * 改开学日会连带改变「今天是第几周」，提醒调度由监听学期数据的 effect 自己重排。
     */
    fun updateSemesterSettings(id: String, startDate: LocalDate, weeks: Int) {
        viewModelScope.launch {
            val name = semesters.value.firstOrNull { it.id == id }?.name ?: "该学期"
            repo.setStartDate(id, startDate)
            repo.setSemesterWeeks(id, weeks)
            _messages.tryEmit(
                "「$name」已改为 ${startDate.monthValue}月${startDate.dayOfMonth}日开学，共 $weeks 周",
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
                // 默认 20 周；导入的课排到 21-25 周（集中实践、重修、考试）时把学期周数跟着撑开，
                // 否则这些课会因为超出范围被裁掉，看起来像「导入漏课」。
                val wasWeeks = existing?.totalWeeks ?: semester.totalWeeks
                val needWeeks = maxOf(wasWeeks, weeksCovering(list)).coerceIn(1, MAX_SEMESTER_WEEKS)
                val target = (existing ?: semester).copy(totalWeeks = needWeeks)
                repo.ensureSemester(target)
                repo.replaceCourses(target.id, list.map { it.copy(semesterId = target.id) })
                repo.setCurrentSemester(target.id)
                Triple(target.name, needWeeks, needWeeks > wasWeeks)
            }.onSuccess { (name, weeks, widened) ->
                _messages.tryEmit(
                    if (widened) "已导入 ${list.size} 门课程到「$name」，教学周数扩到 $weeks 周"
                    else "已导入 ${list.size} 门课程到「$name」",
                )
                onDone(true)
            }.onFailure { error ->
                _messages.tryEmit("导入失败：${error.message ?: "未知错误"}")
                onDone(false)
            }
        }
    }

    /** 导入数据里排到的最晚教学周；周次为空（= 全周）的课不参与，免得把学期顶到上限。 */
    private fun weeksCovering(courses: List<Course>): Int =
        courses
            .filter { !it.weeksExpr.isNullOrBlank() }
            .mapNotNull { WeekExpression.parse(it.weeksExpr, MAX_SEMESTER_WEEKS).maxOrNull() }
            .maxOrNull() ?: 0

    /**
     * 把当前学期连同全部课程序列化成 JSON（分享/导出用）。
     * 返回 (学期名, JSON 文本)；还没有学期时返回 null，由调用方提示。
     */
    suspend fun exportCurrentJson(): Pair<String, String>? {
        val semester = currentSemester.first() ?: return null
        val courses = repo.courses(semester.id).first()
        return semester.name to scheduleToJson(semester, courses)
    }

    /**
     * 导入课表 JSON：按学期名找已有学期（找到就覆盖它的课程），找不到就新建；
     * 导入完成自动切换到该学期。开学日以文件为准，教学周数取「现有与文件中较大者」，
     * 再按课程排到的最晚周撑开，避免导入漏课。
     */
    fun importScheduleJson(text: String) {
        viewModelScope.launch {
            runCatching { parseScheduleJson(text) }
                .mapCatching { imported ->
                    val fileSemester = imported.semester
                    val existing = repo.semesters.first().firstOrNull { it.name == fileSemester.name }
                    val id = existing?.id ?: "${fileSemester.startDate}-${fileSemester.name}"
                    val weeks = maxOf(
                        existing?.totalWeeks ?: fileSemester.totalWeeks,
                        fileSemester.totalWeeks,
                        weeksCovering(imported.courses),
                    ).coerceIn(1, MAX_SEMESTER_WEEKS)
                    val target = (existing ?: fileSemester).copy(
                        id = id,
                        startDate = fileSemester.startDate,
                        totalWeeks = weeks,
                    )
                    repo.ensureSemester(target)
                    repo.replaceCourses(id, imported.courses.map { it.copy(semesterId = id) })
                    repo.setCurrentSemester(id)
                    target.name to imported.courses.size
                }
                .onSuccess { (name, count) ->
                    _messages.tryEmit("已导入「$name」的 $count 门课程，并切换到该学期")
                }
                .onFailure { error ->
                    _messages.tryEmit(
                        "导入失败：${error.message ?: "不是有效的课表 JSON 文件"}",
                    )
                }
        }
    }

    /** 页面自产的提示（如导出成功/失败）也走同一个 Snackbar 通道。 */
    fun postMessage(text: String) {
        _messages.tryEmit(text)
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
     * 一个学期都没有时按当前日期推断建默认学期（与 init 的自动建学期同一套推断、
     * 同一个 id，ensureSemester 是 upsert，两边并发也不会重复建）。
     */
    private suspend fun resolveTargetSemester(): Semester {
        repo.userSettings.first().currentSemesterId
            ?.let { id -> repo.semesters.first().firstOrNull { it.id == id } }
            ?.let { return it }
        repo.semesters.first().firstOrNull()?.let { return it }
        val (name, startDate) = inferDefaultSemester(LocalDate.now())
        val semester = Semester(id = "$startDate-$name", name = name, startDate = startDate)
        repo.ensureSemester(semester)
        repo.setCurrentSemester(semester.id)
        repo.setDefaultSemesterCreated()
        _messages.tryEmit("已创建学期「$name」，开学日默认 ${startDate.monthValue}月${startDate.dayOfMonth}日，可在设置里调整")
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

    fun setDailyReminderTime(time: LocalTime) {
        viewModelScope.launch { repo.setDailyReminderTime(time) }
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

    fun setReleaseChannel(channel: com.hischedule.app.domain.UpdateChannel) {
        viewModelScope.launch { repo.setReleaseChannel(channel) }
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
        viewModelScope.launch {
            repo.useTemplate(id)
            val name = templates.value.firstOrNull { it.id == id }?.name ?: "该时间表"
            _messages.tryEmit("已使用「$name」")
        }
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
                _messages.tryEmit("还没有学期，请先到「学期管理」导入或创建")
            } else {
                // 成功就不打扰：页面点确认即返回，周数在课表页一眼可见。
                repo.setStartDate(id, date)
            }
        }
    }

    /**
     * 改当前学期的教学周数（设置页 → 教学周数）。
     *
     * 只改学期本身的总周数：课程的周次表达式按新范围重新求值，
     * 排到范围外的课会被裁掉，所以下限必须 ≥ 1、上限走 [MAX_SEMESTER_WEEKS]。
     */
    fun setTotalWeeks(weeks: Int) {
        viewModelScope.launch {
            val id = repo.userSettings.first().currentSemesterId
                ?: repo.semesters.first().firstOrNull()?.id
            if (id == null) {
                _messages.tryEmit("还没有学期，请先到「学期管理」导入或创建")
            } else {
                repo.setSemesterWeeks(id, weeks)
            }
        }
    }
}
