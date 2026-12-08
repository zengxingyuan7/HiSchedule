package com.hischedule.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hischedule.app.data.ScheduleRepository
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.parseScheduleJson
import com.hischedule.app.domain.scheduleToJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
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

    /**
     * 首屏数据是否就绪：设置、学期、当前学期的课程都各读过一次之后才变 true。
     *
     * 课表页靠它决定「现在就画」还是「再等一帧」。冷启动的头几十毫秒里学期还在
     * 从库里读，这段时间算不出当前教学周，Pager 只能先建在第 1 页，等学期到了再
     * 滚到本周——用户看到的就是「打开先闪一下第一周，再变成本周」。等数据齐了
     * 再建 Pager，第一帧画出来的就是本周。
     */
    private val _dataReady = MutableStateFlow(false)
    val dataReady: StateFlow<Boolean> = _dataReady.asStateFlow()

    init {
        // App 打开时按当前日期推断学年学期，自动建一个默认空课表并切换过去。
        // 这样主页的周次、日期胶囊从第一屏就是对的，不用先去「课表管理」手动建学期。
        // 推断的开学日只是估值（与教务导入同一套约定），导课或开学日设置随时可以覆盖。
        //
        // 只发生一次：default_semester_created 标记写入后，用户哪怕把学期删光也不再
        // 自动重建——删光多半是想清空重来，自作主张反而添乱。已经有学期时（老用户
        // 升级、导入、手动建过）顺手补写标记，效果一致。
        viewModelScope.launch {
            try {
                val prefs = repo.userSettings.first()
                val list = ensureDefaultSemester(prefs)
                // 再把课表页第一帧要用的最后一份数据读一次（当前学期的课程）。
                // 读完这一轮，UI 那几条流也都已经拿到真实值了。
                val semester = list.find { it.id == prefs.currentSemesterId } ?: list.firstOrNull()
                if (semester != null) repo.courses(semester.id).first()
            } finally {
                // 哪怕中途抛错或被取消也要放行：宁可先画一张空表，
                // 也不能让课表页一直停在白屏上。
                _dataReady.value = true
            }
        }
    }

    /**
     * 没有学期时按当前日期自动建一个，返回之后库里实际有的学期列表。
     *
     * 抽成函数只为了一件事：让「首屏就绪」排在它后面——默认学期是它建的，
     * 建完之前算出的学期是空的，那几帧课表页就只能画成「还没有学期」。
     */
    private suspend fun ensureDefaultSemester(prefs: UserSettings): List<Semester> {
        val list = repo.semesters.first()
        if (list.isNotEmpty()) {
            if (!prefs.defaultSemesterCreated) repo.setDefaultSemesterCreated()
            return list
        }
        if (prefs.defaultSemesterCreated) return list
        val (name, startDate) = inferDefaultSemester(LocalDate.now())
        val id = "$startDate-$name"
        repo.ensureSemester(Semester(id, name, startDate))
        repo.setCurrentSemester(id)
        repo.setDefaultSemesterCreated()
        return repo.semesters.first()
    }

    /**
     * 学期列表：**null 表示还没从库里读到**，空列表表示确实没有学期。
     *
     * 这两种情况在界面上必须分开：冷启动那几十毫秒里，课表页要知道自己是
     * 「还不知道该停在第几周」（再等一帧）还是「压根没有学期」（照常画一周预览）。
     * 只看 `List` 是分不出来的——两者都是空列表，于是课表页会先按「第 1 周」画一屏，
     * 等学期到了再跳到本周，看起来就是「打开先闪一下第一周」。
     */
    val semesters: StateFlow<List<Semester>?> = repo.semesters.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null,
    )
    val settings = repo.userSettings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserSettings(),
    )

    val currentSemester: Flow<Semester?> = combine(semesters, settings) { list, prefs ->
        list?.find { it.id == prefs.currentSemesterId } ?: list?.firstOrNull()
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

    /** 全 App 唯一那套作息；还没建出来时为 null，[ensureTimetable] 会补上。 */
    val timetable = repo.timetable.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // 缓冲区给足：短时连续操作（如连续导入）不能把中间那条提示挤掉。
    // 收集端按事件逐条处理，所以这里发同样的文案两次也会弹两次。
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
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
        }
    }

    /** 改某个学期的教学周数（课表管理 → 管理）：只在设置里改，不动课程。 */
    fun setSemesterWeeks(id: String, weeks: Int) {
        viewModelScope.launch {
            repo.setSemesterWeeks(id, weeks)
        }
    }

    /**
     * 改某个学期的开学日期 + 教学周数（课表管理 → 卡片右上角设置）。
     * 两项一起写、只发一条提示：用户是在同一张卡里一次改完的，不该弹两条 toast。
     * 改开学日会连带改变「今天是第几周」，提醒调度由监听学期数据的 effect 自己重排。
     */
    fun updateSemesterSettings(id: String, startDate: LocalDate, weeks: Int) {
        viewModelScope.launch {
            repo.setStartDate(id, startDate)
            repo.setSemesterWeeks(id, weeks)
        }
    }

    fun switchSemester(id: String) {
        viewModelScope.launch { repo.setCurrentSemester(id) }
    }

    /**
     * 删学期（课表管理里多选之后一次删掉若干张）；删的里面有当前学期时，
     * 自动切到剩下的第一个（没有就置空）。
     *
     * 批量删除只发一条提示：用户是一次操作删掉的，不该收到一串「已删除」。
     */
    fun deleteSemesters(ids: List<String>) {
        if (ids.isEmpty()) return
        val targets = ids.toSet()
        viewModelScope.launch {
            // 以设置里的真实值判断是不是当前学期，别用可能还没更新的缓存状态。
            val currentId = repo.userSettings.first().currentSemesterId
            val all = semesters.value.orEmpty()
            val wasCurrent = if (currentId != null) {
                currentId in targets
            } else {
                // 还没设过当前学期时，列表第一条就是「当前」那张（与页面的判断同口径）。
                all.firstOrNull()?.id?.let { it in targets } == true
            }
            val removed = all.filter { it.id in targets }
            targets.forEach { repo.deleteSemester(it) }
            val next = if (wasCurrent) {
                val rest = repo.semesters.first().firstOrNull()
                repo.setCurrentSemester(rest?.id)
                rest
            } else {
                null
            }
            _messages.tryEmit(
                when {
                    removed.isEmpty() -> "已删除课表"
                    removed.size == 1 -> buildString {
                        append("「${removed.first().name}」已删除")
                        if (wasCurrent) {
                            append(if (next == null) "，当前没有课表" else "，已切换到「${next.name}」")
                        }
                    }
                    else -> buildString {
                        append("已删除 ${removed.size} 张课表")
                        if (wasCurrent) {
                            append(if (next == null) "，当前没有课表" else "，已切换到「${next.name}」")
                        }
                    }
                },
            )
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
            }.onSuccess { (_, weeks, widened) ->
                _messages.tryEmit(
                    if (widened) "已导入 ${list.size} 门课程，周数扩至 $weeks"
                    else "已导入 ${list.size} 门课程",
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
                .onSuccess { (_, count) ->
                    _messages.tryEmit("已导入 $count 门课程")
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
        return semester
    }

    fun deleteCourse(course: Course) {
        viewModelScope.launch {
            repo.deleteCourse(course)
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
            onDone()
        }
    }

    /** 删除整门课（含全部时段）；[onDone] 在落库完成后回调页面关闭。 */
    fun deleteCourseEntirely(course: Course, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repo.courses(course.semesterId).first()
                .filter { it.name == course.name }
                .forEach { repo.deleteCourse(it) }
            onDone()
        }
    }

    /** 保存「修改课程」的结果；成功后回调页面，让编辑页自己关掉。 */
    fun updateCourse(course: Course, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repo.updateCourse(course)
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

    /** 进「上课时间」前先确保那唯一一套作息已经在库里（旧库也在这里收敛成一行）。 */
    fun ensureTimetable() {
        viewModelScope.launch { repo.ensureTimetable() }
    }

    fun saveTimetable(
        classMinutes: Int,
        breakMinutes: Int,
        groupSizes: List<Int>,
        periodTimes: List<PeriodTime>,
    ) {
        viewModelScope.launch {
            repo.saveTimetable(classMinutes, breakMinutes, groupSizes, periodTimes)
        }
    }

    fun setStartDate(date: LocalDate) {
        viewModelScope.launch {
            val id = repo.userSettings.first().currentSemesterId
                ?: repo.semesters.first().firstOrNull()?.id
            if (id == null) {
                _messages.tryEmit("还没有课表，请先到「课表管理」导入或新建")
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
                _messages.tryEmit("还没有课表，请先到「课表管理」导入或新建")
            } else {
                repo.setSemesterWeeks(id, weeks)
            }
        }
    }
}
