package com.hischedule.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import android.util.Log
import com.hischedule.app.data.RestoreRollback
import com.hischedule.app.data.RollbackStore
import com.hischedule.app.data.ScheduleRepository
import com.hischedule.app.domain.BackupData
import com.hischedule.app.domain.BackupJsonException
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseMergePreview
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.EmptyRoom
import com.hischedule.app.domain.EmptyRoomOption
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.Grade
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.filterEmptyRoomsByCampus
import com.hischedule.app.domain.parseBackup
import com.hischedule.app.domain.CourseChangeReport
import com.hischedule.app.domain.displayName
import com.hischedule.app.domain.diffCourses
import com.hischedule.app.domain.planCourseMerge
import com.hischedule.app.domain.activeSemesterFor
import com.hischedule.app.domain.semesterCoveringToday
import com.hischedule.app.scraper.JwEmptyRoomSync
import com.hischedule.app.scraper.JwExamGradeSync
import com.hischedule.app.scraper.JwNotSignedInException
import com.hischedule.app.scraper.JwSessionExpiredException
import com.hischedule.app.scraper.JwTerm
import com.hischedule.app.scraper.JwNativeSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 教务账号真实状态：全 App 唯一口径。
 *
 * 成绩 / 考试 / 空教室 / 我的 / 学生账号都只读 [ScheduleViewModel.accountStatus]，
 * 不再各页自己拿「存过账号」「本机有票据」去猜在线还是过期。
 */
enum class AccountStatus {
    /** 本机没存过账号：未登录。 */
    NotSignedIn,

    /** 本次进程尚未完成核验（启动 / 进页正在真实请求教务）。 */
    Unknown,

    /** 实际请求教务成功（或刚登录 / 续期成功）：在线。 */
    Online,

    /** 教务明确判定会话不可用（请求打回登录页 / 票据被拒 / 无票据可续）：离线，需重新登录。 */
    Offline,
}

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
    /**
     * 最近一次同步的课表异动：课表页顶部那条提示读它。
     *
     * 只在「库里原来就有这门课」的同步之后才会有值——首次导课不算异动（30 门全是新增，
     * 报出来只是噪声）；用户点开提示或换学期后清零。
     */
    val courseChangeReport: StateFlow<CourseChangeReport?> = repo.courseChangeReport
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _dataReady = MutableStateFlow(false)
    val dataReady: StateFlow<Boolean> = _dataReady.asStateFlow()

    /**
     * 本次进程启动时恢复出来的「当前课表」id。
     *
     * 课表页只在它身上还原「上次浏览到第几周」；用户后来自己切到别的课表时一律
     * 从那张自己的位置开始（今天在范围内就是本周，否则第 1 周）。
     */
    var startupSelectedId: String? = null
        private set

    init {
        // 首次打开自动建一张默认课表：按当前日期推断学年学期（见 [inferDefaultSemester]），
        // 开学日先按 9/1 或 3/1 占位，建完直接设为当前——跳过欢迎页也能马上看到表、添课。
        // 只建这一次（落盘标记 [UserSettings.defaultSemesterCreated]）：之后用户自己把课表
        // 删光了就停在空态，不再替他重建；已有课表的用户（升级 / 恢复备份）只补写标记。
        // 导课进来时按 [sameTerm] 认领这张，把占位开学日换成校历里的真值，不会多出一张。
        viewModelScope.launch {
            try {
                val list = repo.semesters.first()
                val userSettings = repo.userSettings.first()
                // 旧版把「正在看」和「当前」分开存，先迁移成一个「当前」，再恢复它。
                // 迁移在设置流首次发射之前完成，界面不会先画一张再跳过去。
                val migrated = repo.migrateSelection(list.map { it.id }.toSet())
                val saved = migrated ?: userSettings.selectedSemesterId
                var valid = saved?.takeIf { id -> list.any { it.id == id } }
                if (!userSettings.defaultSemesterCreated) {
                    if (list.isEmpty()) {
                        val (name, startDate) = inferDefaultSemester(LocalDate.now())
                        val id = "$startDate-$name"
                        repo.ensureSemester(Semester(id, name, startDate))
                        repo.setSelectedSemester(id)
                        valid = id
                    }
                    repo.setDefaultSemesterCreated()
                }
                if (saved != null && valid == null) {
                    // 那张已经被删了：清掉记录，停在空态等用户重新选。
                    repo.setSelectedSemester(null)
                }
                selectedSemesterId.value = valid
                startupSelectedId = valid
                // 先把它第一帧要用的课程读一次：课表页第一帧就停在用户选的那张上。
                if (valid != null) repo.courses(valid).first()
            } finally {
                // 哪怕中途抛错或被取消也要放行：宁可先画一张空表，
                // 也不能让课表页一直停在白屏上。
                _dataReady.value = true
            }
        }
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

    /**
     * 「今天」：跨天后今日页要跟着换到下一张正在上的课表、表头的日期与今天高亮也要重算，
     * 所以日期本身得是个会变的源，而不是某个回调里读一次的 LocalDate.now()。
     *
     * 前台每分钟对一次表，日期没变就不发新值（不会引起任何重组）；
     * App 在后台被冻结时定时器停下，回到前台后的第一次检查就会补齐。
     */
    private val today = MutableStateFlow(LocalDate.now())

    /**
     * 用户选中的「当前课表」id：课表页、「我的」页、加课都按它走，没有别的口径。
     *
     * 只存在内存里的这一份负责让「点一下立刻换」，同时落盘（`current_semester_id`），
     * 退出软件再打开还是这张。null 表示一张课表都没有（首次打开建的默认课表已被删光，
     * 或恢复的空备份）——这时页面停在空态，等用户自己建一张，不再替他按日期猜。
     */
    private val selectedSemesterId = MutableStateFlow<String?>(null)

    /** 当前课表：用户选的那张；id 指向的学期被删掉时是 null。 */
    val selectedSemester: StateFlow<Semester?> = combine(semesters, selectedSemesterId) { list, id ->
        list?.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * 今日页与挂件该按哪张课表看课：选中的那张今天还在范围内就用它，否则用今天正在上的那张。
     *
     * 见 [activeSemesterFor]。所以「当前」只剩用户自己点的意思，换一张旧课表
     * 也不会把今天显示的内容换掉——旧学期今天早就不在范围内。
     */
    val activeSemester: StateFlow<Semester?> =
        combine(semesters, today, selectedSemesterId) { list, day, id ->
            list?.activeSemesterFor(id, day)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 切换「当前课表」：内存里立刻生效，同时落盘，退出软件也不掉。 */
    fun selectSemester(id: String) {
        selectedSemesterId.value = id
        viewModelScope.launch { repo.setSelectedSemester(id) }
    }

    /** 清掉选择：只剩「选中的那张被删了」这一种情况，页面回到空态。 */
    private fun clearSelection() {
        selectedSemesterId.value = null
        viewModelScope.launch { repo.setSelectedSemester(null) }
    }

    /** 当前课表的课程：课表页、加课/改课、「我的」页都按它画。 */
    val selectedCourses = selectedSemester.flatMapLatest { semester ->
        if (semester == null) flowOf(emptyList()) else repo.courses(semester.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 今日页 / 挂件用的课程：和 [activeSemester] 同一张课表。 */
    val activeCourses = activeSemester.flatMapLatest { semester ->
        if (semester == null) flowOf(emptyList()) else repo.courses(semester.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 全 App 唯一那套作息；还没建出来时为 null，[ensureTimetable] 会补上。 */
    val timetable = repo.timetable.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // 轻提示统一走进程级的 [MessageCenter]：导入页、关于页、更新下载器这些拿不到
    // ViewModel 的地方也发同一条通道，界面上始终是同一种提示，不再混着系统 Toast。
    val messages = MessageCenter.messages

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
            // 刚建完就把它设为当前：用户想看的就是它。
            // 新建成功本身不用再提示：列表里立刻多出一行、标着「当前」，课表页也跟着换了。
            selectSemester(id)
        }
    }

    /**
     * 删学期（课表管理里多选之后一次删掉若干张）。
     *
     * 删除前已经弹过确认框、删完列表立刻重排。选中的那张被删掉时清空选择：
     * 课表页回到空态，由用户重新挑一张，不再替他自动落到别的课表上。
     */
    fun deleteSemesters(ids: List<String>) {
        if (ids.isEmpty()) return
        val targets = ids.toSet()
        viewModelScope.launch {
            targets.forEach { repo.deleteSemester(it) }
            if (selectedSemesterId.value in targets) clearSelection()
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
                val target = (existing ?: semester).copy(
                    totalWeeks = needWeeks,
                    // 开学日只认校历（semester.startDate 来自校历，没有就是 null）；
                    // 拿不到时别把已有学期记着的真日期清掉。
                    startDate = semester.startDate ?: existing?.startDate,
                    // 老学期（v10 之前导入的）没有这个键，顺手补上，下次匹配就不用再猜名字。
                    jwTermKey = semester.jwTermKey ?: existing?.jwTermKey,
                )
                repo.ensureSemester(target)
                // 对账，不清空：手动添的课不在教务里，清掉就是删用户的数据。
                repo.mergeCourses(target.id, list.map { it.copy(semesterId = target.id) })
                // 刚导进来的这张就是用户此刻想看的：直接设为当前。
                // 成功不再弹「同步完成」——课表当场变了就是反馈（2026-12-19 删轻提示）。
                selectSemester(target.id)
            }.onSuccess {
                onDone(true)
            }.onFailure { error ->
                MessageCenter.post("导入失败：${error.message ?: "未知错误"}")
                onDone(false)
            }
        }
    }

    /**
     * 一键同步的批量导入：一次落多个学期的课表。
     *
     * 和单学期 [importFromJw] 的区别只有两处：
     * 1. 每个学期各写各的，互不覆盖（同名学期仍然只覆盖它自己）；
     * 2. 开学日以**校历**为准（[JwNativeSync.Bundle.weekOne]），拿不到就留空（未知），
     *    不再拿「9 月 1 日 / 次年 2 月 1 日」的占位值顶上。
     *
     * 导入完切到其中「今天正在上」的那张；都不在今天范围内就切到最后导入的一张。
     *
     * 开学日为什么要覆盖：旧代码按「9 月 1 日 / 次年 2 月 1 日」占位，而广海实测
     * 2025-2026 第 2 学期第 1 周是 2026-03-02，占位值整整差一个月，历史学期的
     * 「第 X 周」会全部错位。校历给的是第 1 周周一，直接采信。
     */
    fun importFromJwBatch(
        items: List<JwNativeSync.Bundle>,
        /** true = 「立刻刷新当前学期」：不切换选中的课表（成功不再弹提示）。 */
        refreshed: Boolean = false,
        /**
         * 是否启用「课表骤降守卫」。
         *
         * 手动导课在确认卡上已经列了删除量、用户点过确认，那条路径传 false；
         * 静默路径（登录自动导入、立即刷新）用默认 true。
         */
        guardShrink: Boolean = true,
        onDone: (Boolean) -> Unit,
    ) {
        if (items.isEmpty()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            runCatching {
                val existing = repo.semesters.first()
                val targets = mutableListOf<Semester>()
                // 被骤降守卫拦下的学期：课表像是没取全，这一批没有落库。
                val blockedNames = mutableListOf<String>()
                // 最近一次算出异动的学期（多学期一起导时只留最后一份，提示本来就是一次性的）。
                var changeReport: CourseChangeReport? = null
                items.forEach { item ->
                    val semester = item.semester
                    val list = item.courses
                    val found = existing.firstOrNull { sameTerm(it, semester) }
                    // 周数：拿到校历就以校历为准（它就是学校公布的学期周数），只按「课程实际排到
                    // 第几周」往上兜底，免得把超出部分的课裁掉；没校历才沿用旧的「只增不减」。
                    val needWeeks = if (item.weekOne != null) {
                        maxOf(weeksCovering(list), semester.totalWeeks)
                    } else {
                        maxOf(found?.totalWeeks ?: semester.totalWeeks, weeksCovering(list), semester.totalWeeks)
                    }.coerceIn(1, MAX_SEMESTER_WEEKS)
                    val target = (found ?: semester).copy(
                        totalWeeks = needWeeks,
                        // 校历拿不到就留 null（未知），不要退回占位日期；
                        // 已有学期记着真日期时也保留它，别被这次失败覆盖成空。
                        startDate = item.weekOne ?: found?.startDate ?: semester.startDate,
                        jwTermKey = semester.jwTermKey ?: found?.jwTermKey,
                    )
                    repo.ensureSemester(target)
                    // 异动必须在落库**之前**比：mergeCourses 一写，库里就是新样子了。
                    val before = if (found == null) {
                        emptyList()
                    } else {
                        runCatching { repo.courses(target.id).first() }.getOrElse { emptyList() }
                    }
                    val plan = repo.mergeCourses(
                        target.id,
                        list.map { it.copy(semesterId = target.id) },
                        guardShrink = guardShrink,
                    )
                    if (plan.blockedByShrinkGuard) {
                        blockedNames += target.name
                    } else {
                        val changes = diffCourses(before, list)
                        if (changes.isNotEmpty()) {
                            changeReport = CourseChangeReport(
                                semesterId = target.id,
                                semesterName = target.displayName,
                                atMillis = System.currentTimeMillis(),
                                changes = changes,
                            )
                        }
                    }
                    targets += target
                }
                // 批量导入落完，切到其中「今天正在上」的那张；都不在今天范围内就切到最后导入的一张。
                // 立刻刷新固定落在用户当前那张课表上，不该把选中态挪去别的学期。
                if (!refreshed) {
                    targets.let { list ->
                        (list.semesterCoveringToday() ?: list.lastOrNull())?.let {
                            selectSemester(it.id)
                        }
                    }
                }
                val warningCount = items.sumOf { it.warnings.size }
                // 这一轮没算出异动就把旧报告清掉：否则用户看到的还是上一次的提示。
                repo.setCourseChangeReport(changeReport)
                // 常规成功播报（已刷新 / 新增 N / 已是最新）已删：课表当场变了就是反馈。
                // 但这两个是真警告——数据没落库 / 有记录被跳过，界面上看不出来，必须留。
                buildString {
                    if (blockedNames.isNotEmpty()) {
                        // 说清「没落库」而不是「没变化」：用户需要知道这次是一次也没更新，
                        // 而且要自己去重试（教务那侧的问题，重试通常就好）。
                        append("取到的课表不完整（${blockedNames.joinToString("、")}），已保留原课表，请稍后重试")
                    }
                    if (warningCount > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("跳过 $warningCount 条无法解析的记录")
                    }
                }.takeIf { it.isNotEmpty() }
            }.onSuccess { warning ->
                warning?.let { MessageCenter.post(it) }
                onDone(true)
            }.onFailure { error ->
                MessageCenter.post("导入失败：${error.message ?: "未知错误"}")
                onDone(false)
            }
        }
    }

    /**
     * 只算不写：导入前把这次会改动多少先算出来，交给确认卡展示。
     *
     * 和 [importFromJw] / [importFromJwBatch] 共用 [planCourseMerge] 与 [sameTerm]，
     * 预览的数字和落库的结果一定一致。没有对应学期时按「全新学期、库里没有课」算。
     */
    suspend fun previewJwImport(items: List<Pair<Semester, List<Course>>>): CourseMergePreview {
        val existing = repo.semesters.first()
        return CourseMergePreview(
            items.map { (semester, courses) ->
                val found = existing.firstOrNull { sameTerm(it, semester) }
                val target = found ?: semester
                val current = if (found == null) emptyList() else repo.courses(target.id).first()
                CourseMergePreview.Term(
                    semesterName = target.displayName,
                    plan = planCourseMerge(current, courses.map { it.copy(semesterId = target.id) }),
                )
            },
        )
    }

    /** 导入数据里排到的最晚教学周；周次为空（= 全周）的课不参与，免得把学期顶到上限。 */
    private fun weeksCovering(courses: List<Course>): Int =
        courses
            .filter { !it.weeksExpr.isNullOrBlank() }
            // 严格解析：坏表达式不能当成「全周」把学期撑到 25 周；
            // 它本来也不该出现在这里（导课解析已跳过并给警告）。
            .mapNotNull { WeekExpression.parseExplicit(it.weeksExpr, MAX_SEMESTER_WEEKS)?.maxOrNull() }
            .maxOrNull() ?: 0

    /** 页面自产的提示（如导出成功/失败）也走同一个 Snackbar 通道。 */
    fun postMessage(text: String) {
        MessageCenter.post(text)
    }

    /** 用户看过异动提示后清掉：这条提示只该出现一次，不该每次打开课表都拦一下。 */
    fun dismissCourseChanges() {
        viewModelScope.launch { repo.setCourseChangeReport(null) }
    }

    // ── 完整备份 / 恢复 ────────────────────────────────────────────────────────

    /**
     * 已解析、**还没写库**的备份：确认弹窗读它显示「将替换成什么」。
     *
     * 解析放在确认之前，是为了让用户先看清「这份文件里到底有什么」再按下破坏性按钮；
     * 解析失败也在这一步拦下，本机数据一个字节都不会动。
     */
    private val _pendingRestore = MutableStateFlow<BackupData?>(null)
    val pendingRestore: StateFlow<BackupData?> = _pendingRestore.asStateFlow()

    /** 正在写库：防止确认按钮连点两次（第二次会拿同一份备份再覆盖一遍）。 */
    private val _restoring = MutableStateFlow(false)
    val restoring: StateFlow<Boolean> = _restoring.asStateFlow()

    /**
     * 恢复前留下的本机快照；非 null 时「备份与恢复」页出现「撤销上次恢复」入口。
     *
     * 不设过期：快照只有三种去向——再次恢复时被新快照覆盖、撤销成功后删除、
     * 恢复失败时还原回恢复前的旧快照。读盘在 IO，页面进入时调 [refreshRestoreRollback]。
     */
    private val _restoreRollback = MutableStateFlow<RestoreRollback?>(null)
    val restoreRollback: StateFlow<RestoreRollback?> = _restoreRollback.asStateFlow()

    /** 进「备份与恢复」页时读一次快照文件，决定是否显示撤销入口。 */
    fun refreshRestoreRollback(context: Context) {
        val app = context.applicationContext
        viewModelScope.launch {
            _restoreRollback.value = withContext(Dispatchers.IO) { RollbackStore.read(app) }
        }
    }

    /** 最近一次导出备份的日期（`2026-12-14`），「数据」卡右侧那行灰字。 */
    val lastBackupAt: StateFlow<String?> = repo.lastBackupAt
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 导出整库备份。返回 (建议文件名, JSON)。不在这里写盘：走系统「另存为」由用户挑位置。 */
    suspend fun exportBackup(): Pair<String, String> = repo.exportBackup()

    /** 导出成功后才记日期：用户取消另存为时不该显示「已备份」。 */
    fun markBackupExported() {
        viewModelScope.launch { repo.markBackupExported() }
    }

    /**
     * 读入一份备份文件，解析成功后挂起等确认。
     *
     * 这一步不写库。所有失败都在这里给一句人话——[BackupJsonException] 的 message
     * 已经是照着用户写的（「这是单张课表文件…」「请先更新 App…」），直接透出；
     * 其它异常（内存不足等）不透技术细节。
     */
    fun prepareRestore(text: String) {
        viewModelScope.launch {
            runCatching { parseBackup(text) }
                .onSuccess { _pendingRestore.value = it }
                .onFailure { error ->
                    val reason = (error as? BackupJsonException)?.message ?: "文件没能读取，请再试一次"
                    MessageCenter.post("恢复失败：$reason")
                }
        }
    }

    fun cancelRestore() {
        _pendingRestore.value = null
    }

    /**
     * 确认恢复：整库覆盖 + 重排挂件。
     *
     * 写库前先把本机现状留一份快照到私有目录，恢复成功后「备份与恢复」页可以撤销；
     * 留档失败不阻塞恢复（用户已经确认过），只是这次撤销入口为空。
     * 恢复后挂件要按新库重画并重排边界闹钟，否则桌面还是恢复前那张课表的内容。
     */
    fun confirmRestore(context: Context) {
        val data = _pendingRestore.value ?: return
        if (_restoring.value) return
        _restoring.value = true
        val app = context.applicationContext
        viewModelScope.launch {
            val currentJson = withContext(Dispatchers.IO) {
                runCatching { repo.exportBackup().second }.getOrNull()
            }
            val previousSnapshot = withContext(Dispatchers.IO) { RollbackStore.readText(app) }
            val snapshotSaved = currentJson != null &&
                withContext(Dispatchers.IO) { RollbackStore.save(app, currentJson) }
            runCatching { repo.restoreBackup(data) }
                .onSuccess {
                    _pendingRestore.value = null
                    applyRestoredData(context, data)
                    if (!snapshotSaved) {
                        // 这次没留住快照：旧快照也不对应当前恢复前的状态，留着会撤错。
                        withContext(Dispatchers.IO) { RollbackStore.clear(app) }
                    }
                }
                .onFailure { error ->
                    // 事务回滚过，本机数据保持恢复前的样子——提示要明确说出这一点，
                    // 否则用户会以为「恢复失败 = 数据被清空了」。
                    // 刚才覆盖掉的旧快照一并放回去，上一次恢复的撤销入口不丢。
                    if (snapshotSaved) {
                        withContext(Dispatchers.IO) { RollbackStore.restoreText(app, previousSnapshot) }
                    }
                    Log.w("HiSchedule", "restore backup failed", error)
                    MessageCenter.post("恢复失败，本机数据没有被改动")
                }
            _restoreRollback.value = withContext(Dispatchers.IO) { RollbackStore.read(app) }
            _restoring.value = false
        }
    }

    /**
     * 撤销上次恢复：把恢复前留下的快照写回，成功后删掉快照（只能撤一步）。
     *
     * 与 [confirmRestore] 共用同一套写库与收尾；失败时事务回滚，本机数据不变、
     * 快照保留，用户还能再试。
     */
    fun undoLastRestore(context: Context) {
        val rollback = _restoreRollback.value ?: return
        if (_restoring.value) return
        _restoring.value = true
        val app = context.applicationContext
        viewModelScope.launch {
            runCatching { repo.restoreBackup(rollback.data) }
                .onSuccess {
                    applyRestoredData(context, rollback.data)
                    withContext(Dispatchers.IO) { RollbackStore.clear(app) }
                    _restoreRollback.value = null
                }
                .onFailure { error ->
                    Log.w("HiSchedule", "undo restore failed", error)
                    MessageCenter.post("撤销失败，本机数据没有被改动")
                }
            _restoring.value = false
        }
    }

    /** 恢复 / 撤销恢复共用的收尾：对齐内存里的当前课表，并让桌面挂件按新库重画。 */
    private suspend fun applyRestoredData(context: Context, data: BackupData) {
        // 内存里的「当前课表」也要跟着换：设置虽然已经写盘，但这一份是 StateFlow，
        // 不主动对齐就会停在恢复前那张（恢复出来的那张 id 可能完全不同）。
        val restored = data.settings.selectedSemesterId
            ?.takeIf { id -> data.semesters.any { it.id == id } }
        selectedSemesterId.value = restored
        // 挂件按新库重画+重排边界，否则桌面还是恢复前的课。
        // 成功不弹提示：整页数据当场换成恢复后的样子（2026-12-19 删轻提示）。
        runCatching { com.hischedule.app.ui.widget.WidgetRefresh.refresh(context.applicationContext) }
    }

    private val termKeyRe = Regex("""(20\d{2})\s*[-–—]\s*(20\d{2}).*?([一二两12])\s*学期""")

    /**
     * 「是不是同一个学期」的判定，全 App 共用这一份。
     *
     * 优先比教务侧的 [Semester.jwTermKey]（`"2025-12"` 这种），这是唯一可靠的依据：
     * 教务可能把「第1学期」写成「第一学期」，按名字比就会重复建学期、或者把新课写到另一条上。
     *
     * 只有两边都缺这个键（v10 之前导入的老学期、手建的学期、老版本导出的 JSON）才退回
     * 按名字里的「学年 + 第几学期」比对：学期名由 App 统一拼装，格式是稳定的。
     */
    private fun sameTerm(a: Semester, b: Semester): Boolean {
        val left = a.jwTermKey
        val right = b.jwTermKey
        if (left != null && right != null) return left == right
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
            // 没有课表时保存什么都不该发生（入口在课表页已经藏掉了，这里只是兜底，不发提示）。
            val semester = resolveTargetSemester() ?: return@launch
            repo.addCourse(course.copy(semesterId = semester.id))
        }
    }

    // ── 写库闸门 ────────────────────────────────────────────────────────────

    /**
     * 写库任务互斥：同一时刻只允许一条保存 / 删除落库。
     *
     * 连点「保存」、在撞课确认卡里连点「仍然保存」、刚保存完又点删除，都会再来一次调用。
     * 直接放行的话两次都读到同一份旧快照再各写一遍，课表里就多出重复行。这里用一次
     * 非阻塞的 `compareAndSet` 挡掉后来的那几次——被挡的点击不排队、不重试：
     * 界面那边按钮此时已经是禁用态，再排一次队只会让状态更绕。
     */
    private val saveInFlight = AtomicBoolean(false)

    private val _saving = MutableStateFlow(false)

    /** 有落库任务在跑：页面据此禁用「保存」，避免用户在写库中途再点一次。 */
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    /**
     * 跑一次落库任务。
     *
     * [block] 返回 false 表示业务上没成功（比如学期还没建），此时只弹一句提示、不关页面。
     * 抛异常一律按失败处理——以前写库是 `launch { … }` 一把梭，抛了没人接，用户看到的是
     * 「点了保存、页面关了、课没了」。`onDone(true)` 才是「真的写进去了」。
     */
    private fun launchSave(
        failureMessage: String = "保存失败，请重试",
        onDone: (Boolean) -> Unit = {},
        block: suspend () -> Boolean,
    ) {
        if (!saveInFlight.compareAndSet(false, true)) return
        _saving.value = true
        viewModelScope.launch {
            val ok = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e("ScheduleViewModel", "落库失败", t)
                false
            } finally {
                saveInFlight.set(false)
                _saving.value = false
            }
            if (!ok) MessageCenter.post(failureMessage)
            onDone(ok)
        }
    }

    /**
     * 手动添课：一次加多段上课时间。
     *
     * 同名就是**同一门课**（数据层一门课是「同名多行」，一行一段时间）。所以这里不是
     * 一股脑插进去：同名课已经在课表里时，新时段并进那门课——颜色、课程性质沿用已有的
     * 那套，免得同一门课在课表里出现两种色；完全相同的一段（同一天、同节次、同周次）
     * 直接跳过，不然课表里会多出一条和原来一模一样的记录。
     *
     * 去重与落库都在 `ScheduleDao.insertCoursesDeduped` 的同一个事务里完成（先读后写），
     * 连点保存或与教务同步撞车时不会写两遍。
     *
     * [onDone] 在落库结束回调：`true` 才可以关页面——以前是先关页面再异步写库，
     * 写到一半进程被回收就等于「保存成功但课没了」。
     */
    fun addCourses(courses: List<Course>, onDone: (Boolean) -> Unit = {}) {
        if (courses.isEmpty()) return
        launchSave(onDone = onDone) {
            // 课程表有外键约束：semesterId 必须指向真实存在的学期。
            val semester = resolveTargetSemester()
            if (semester == null) {
                MessageCenter.post("还没有课表，先建一张再添加课程")
                return@launchSave false
            }
            // 重复时段会被 DAO 去重跳过；不是失败，页面正常关掉即可，不再弹提示。
            repo.addCourseSlots(semester.id, courses)
            true
        }
    }

    /**
     * 找到课程该落进哪个学期：就是**用户选中的那张**，别的都不算。
     *
     * （用户看着哪张课表就在哪张里加课；没选课表时页面也不会走到这里。）
     *
     * 一个学期都没有时**不在这里自动建**：只提示用户先建一张课表。自动建只发生在
     * 首次打开那一次（VM init 的默认课表），其余时候建学期只走用户建课表、导课两个口子。
     */
    private suspend fun resolveTargetSemester(): Semester? {
        val id = selectedSemesterId.value ?: return null
        return repo.semesters.first().firstOrNull { it.id == id }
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
     *
     * 三步在同一个事务里（见 `ScheduleDao.rewriteCourseGroup`），
     * [onDone] 回调 `true` 才关页面。
     */
    fun saveCourseSlots(
        originalName: String,
        originalIds: List<Long?>,
        courses: List<Course>,
        onDone: (Boolean) -> Unit = {},
    ) {
        if (courses.isEmpty()) return
        launchSave(onDone = onDone) {
            repo.saveCourseSlots(originalName, originalIds, courses)
            true
        }
    }

    /** 删除整门课（含全部时段），同一事务；[onDone] 回调 `true` 才关页面。 */
    fun deleteCourseEntirely(course: Course, onDone: (Boolean) -> Unit = {}) {
        launchSave(failureMessage = "删除失败，请重试", onDone = onDone) {
            repo.deleteCourseGroup(course.semesterId, course.name)
            true
        }
    }

    /** 保存「修改课程」的结果；成功后回调页面，让编辑页自己关掉。 */
    fun updateCourse(course: Course, onDone: (Boolean) -> Unit = {}) {
        launchSave(onDone = onDone) {
            repo.updateCourse(course)
            true
        }
    }

    fun setLastViewedWeek(week: Int) {
        viewModelScope.launch { repo.setLastViewedWeek(week) }
    }

    fun setShowOtherWeekCourses(enabled: Boolean) {
        viewModelScope.launch { repo.setShowOtherWeekCourses(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { repo.setHapticsEnabled(enabled) }
    }

    fun setAutoCheckUpdate(enabled: Boolean) {
        viewModelScope.launch { repo.setAutoCheckUpdate(enabled) }
    }

    fun setReleaseChannel(channel: com.hischedule.app.domain.UpdateChannel) {
        viewModelScope.launch { repo.setReleaseChannel(channel) }
    }

    fun setDownloadSource(source: com.hischedule.app.domain.DownloadSource) {
        viewModelScope.launch { repo.setDownloadSource(source) }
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
            // 改的是「眼前这张」课表的开学日：我的页显示哪张，这里就落在哪张。
            // 没有课表时「我的」页不显示这一行，这里只是兜底；成功也不打扰，
            // 页面点确认即返回，周数在课表页一眼可见。
            resolveTargetSemester()?.let { repo.setStartDate(it.id, date) }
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
            // 同 setStartDate：周数也改正在查看的那张。
            resolveTargetSemester()?.let { repo.setSemesterWeeks(it.id, weeks) }
        }
    }

    /**
     * 考试安排：本地缓存，进页面先画它，点刷新才去教务要新数据。
     *
     * 取**全部学期**（不再按当前课表过滤）：一次刷新会把历年的考试一起抓回来，
     * 页面自己按「学年 / 学期」切换，和成绩页同一套入口。
     *
     * 不做「进页面自动抓」：这两个接口都要求一份有效的教务会话，没登录过的人会被
     * 弹一句「请先去导入课表登录」——刚打开页面就顶一条提示很吵，所以只让刷新按钮触发。
     */
    val exams: StateFlow<List<Exam>> = repo.exams
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * 成绩缓存：**进程一启动就读**（`Eagerly`），不再等第一次进成绩页。
     *
     * 原来用 `WhileSubscribed`：首次进页面才开始订阅，首值固定是 `emptyList()`，
     * 于是页面先进「空」态、Room 在读完成后一帧内换成「有内容」，中间那次
     * `StateTransition` 的高度补间会在滑入动画里再组合/测量一整页（2026-12-19 用户反馈
     * 「第一次进成绩页会卡一下」）。改成常驻订阅后，进页面第一帧拿到的就是已就绪的列表，
     * 既没有空→有内容的转场，也没有「进页面才发一次 Room 查询」。
     * 代价只是一条 Room Flow 常驻（失效通知很轻），65 行数据也在内存里。
     */
    val grades = repo.grades.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 分项明细：点开课程行才抓，正在抓的课 id 集合，页面据此显示转圈。
    private val _subScoreLoading = MutableStateFlow<Set<String>>(emptySet())
    val subScoreLoading: StateFlow<Set<String>> = _subScoreLoading.asStateFlow()
    // 抓过但教务没给明细的课记一次：展开再收起不该反复打接口。
    private val subScoreAttempted = mutableSetOf<String>()
    // 最近一次拉取失败（断网 / 超时 / 服务端错误）的课：页面据此显示失败 + 重试，
    // 不能落到「教务没有给出分项明细」——那会把「没拿到」说成「教务没给」。
    private val _subScoreFailed = MutableStateFlow<Set<String>>(emptySet())
    val subScoreFailed: StateFlow<Set<String>> = _subScoreFailed.asStateFlow()
    // 成绩成功刷新一次就 +1：正在展开的课程行据此重新判断要不要补拉分项
    // （已有缓存直接命中；之前确认没明细 / 刷新前没拉到的不必让用户手动收起再展开）。
    private val _gradesRefreshVersion = MutableStateFlow(0)
    val gradesRefreshVersion: StateFlow<Int> = _gradesRefreshVersion.asStateFlow()

    /**
     * 点开课程行才抓平时 / 期末分项，抓到就落库缓存。
     *
     * 已有缓存、没有教学班 id（老缓存 / 教务没给）、正在抓、抓过且确认没有明细的，
     * 都直接跳过。失败不记 attempted：收起再展开就是一次重试。
     */
    fun loadGradeSubScores(context: Context, grade: Grade) {
        if (grade.subScores.isNotEmpty() || grade.jxbId.isBlank()) return
        if (grade.id in subScoreAttempted || grade.id in _subScoreLoading.value) return
        _subScoreLoading.value += grade.id
        _subScoreFailed.value -= grade.id
        val epoch = sessionEpoch
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    JwExamGradeSync.withSession(context) { session ->
                        JwExamGradeSync.fetchGradeSubScores(session, grade)
                    }
                }
            }
            if (epoch == sessionEpoch) _subScoreLoading.value -= grade.id
            result.onSuccess { list ->
                if (epoch != sessionEpoch) return@onSuccess
                applyOnlineIfCurrent(epoch)
                subScoreAttempted += grade.id
                if (list.isNotEmpty()) repo.saveGradeSubScores(grade.id, list)
            }.onFailure { error ->
                if (epoch != sessionEpoch) return@onFailure
                // 会话失效 / 未登录由成绩页顶部的行内横条承载，不发 Snackbar；
                // 展开某条成绩时才会触发这里，页面本来就有缓存，横条正好挂在那儿。
                val sessionError = applySessionFailure(epoch, error)
                // 失败（含会话失效）记下来，展开区显示「获取分项失败」+ 重试，
                // 不再共用「教务没有给出分项明细」那档空态。
                _subScoreFailed.value += grade.id
                if (!sessionError) {
                    MessageCenter.post("获取分项成绩失败：${error.message ?: "未知错误"}")
                }
            }
        }
    }

    private val _examsSyncing = MutableStateFlow(false)
    val examsSyncing: StateFlow<Boolean> = _examsSyncing.asStateFlow()

    private val _gradesSyncing = MutableStateFlow(false)
    val gradesSyncing: StateFlow<Boolean> = _gradesSyncing.asStateFlow()

    // 在途的成绩 / 考试任务：退出登录 / 换会话时取消，别让旧响应在退出后继续写库。
    private var gradesSyncJob: Job? = null
    private var examsSyncJob: Job? = null
    private var quietSyncJob: Job? = null

    private fun cancelSessionSyncJobs() {
        gradesSyncJob?.cancel()
        examsSyncJob?.cancel()
        quietSyncJob?.cancel()
        gradesSyncJob = null
        examsSyncJob = null
        quietSyncJob = null
        _gradesSyncing.value = false
        _examsSyncing.value = false
    }

    private fun resetGradeDetailState() {
        subScoreAttempted.clear()
        _subScoreFailed.value = emptySet()
        _subScoreLoading.value = emptySet()
    }

    /**
     * 账号真实状态（考试 / 成绩 / 空教室 / 我的 / 学生账号共享的唯一一份）。
     *
     * - [AccountStatus.Offline]：**实际请求教务**确认会话不可用（请求被打回登录页 / 票据被拒，
     *   或存过账号但本机已无任何票据可续）；
     * - [AccountStatus.Online]：实际请求教务成功，或刚登录 / 续期成功；
     * - [AccountStatus.NotSignedIn]：本机没存过账号；
     * - [AccountStatus.Unknown]：本次进程还没检查过，或网络不通 / 教务不可达暂时判断不了
     *   （此时 `accountCheckUnreachable` 为 true，页面不能再显示成「在线」）。
     *
     * 任一处确认失效，其它页同步显示「登录已过期，去登录」；任一处请求成功，其它页同步回到在线。
     * 考试 / 成绩页刷新失败时本地缓存照常显示，页面在列表顶部挂一条过期横条；
     * 空教室没有缓存，直接停在登录引导空态，不再挂着转圈或旧结果。
     */
    private val _accountStatus = MutableStateFlow(AccountStatus.Unknown)
    val accountStatus: StateFlow<AccountStatus> = _accountStatus.asStateFlow()

    /**
     * 最近一次核验因网络不可达没能得出结论。
     *
     * 只在 [AccountStatus.Unknown] 时被页面用来区分「正在确认登录状态」和「无法确认登录状态」：
     * 冷启动断网时核验返回 Unreachable，状态仍是 Unknown，不能一直显示成还在转圈。
     */
    private val _accountCheckUnreachable = MutableStateFlow(false)
    val accountCheckUnreachable: StateFlow<Boolean> = _accountCheckUnreachable.asStateFlow()

    /** 距上次明确核验不足这么久就复用结果：启动核验过，紧接着进页不再重复打一次教务。 */
    private val AccountCheckFreshMs = 20_000L
    private val accountCheckMutex = Mutex()
    @Volatile
    private var lastAccountCheckAt = 0L

    /**
     * 会话代次：登录 / 退出时递增。
     *
     * 发出请求时记下当时的代次，回来时若代次已经变了（中途退出或换了账号），
     * 这次结果不能再改写共享账号状态，否则会把「未登录」翻回「在线 / 离线」。
     */
    @Volatile
    private var sessionEpoch = 0

    // 进程内首次进空页自动补抓一次：反复进出空页不重复打教务；
    // 登录成功（[markAccountOnline]）会重新解除，刚登录的用户仍能自动拿到数据。
    private var gradesAutoFetchTried = false
    private var examsAutoFetchTried = false

    /** 成绩页首次进入且没有缓存时自动补抓一次（只在本进程试一次，且只在已确认在线时）。 */
    fun autoFetchGradesIfNeeded(context: Context) {
        if (gradesAutoFetchTried) return
        if (_accountStatus.value != AccountStatus.Online) return
        gradesAutoFetchTried = true
        refreshGrades(context)
    }

    /** 考试页首次进入且没有缓存时自动补抓一次（只在本进程试一次，且只在已确认在线时）。 */
    fun autoFetchExamsIfNeeded(context: Context) {
        if (examsAutoFetchTried) return
        if (_accountStatus.value != AccountStatus.Online) return
        examsAutoFetchTried = true
        refreshExams(context)
    }

    /** 实际请求成功：会话可用，记在线并刷新核验时间戳。 */
    private fun markAccountOnlineInternal() {
        _accountStatus.value = AccountStatus.Online
        _accountCheckUnreachable.value = false
        lastAccountCheckAt = System.currentTimeMillis()
    }

    /**
     * 请求成功时回写在线态，但只接受当前会话代次的结果：
     * 退出登录 / 换账号后飘回来的旧响应不能把状态改回在线。
     */
    private fun applyOnlineIfCurrent(epoch: Int) {
        if (epoch == sessionEpoch) markAccountOnlineInternal()
    }

    /**
     * 请求失败的会话类错误：落共享状态并返回 true；普通网络 / 解析失败返回 false。
     * 同样只接受当前会话代次的回写。
     */
    private fun applySessionFailure(epoch: Int, error: Throwable): Boolean {
        val status = when (error) {
            is JwNotSignedInException -> AccountStatus.NotSignedIn
            is JwSessionExpiredException -> AccountStatus.Offline
            else -> return false
        }
        if (epoch == sessionEpoch) {
            _accountStatus.value = status
            _accountCheckUnreachable.value = false
        }
        return true
    }

    /**
     * 登录 / 续期刚刚成功：会话确定可用，直接落成在线态。
     *
     * 不能等下一次 [syncAccountSession]：20 秒内的复用窗口可能还存着登录前的判定
     * （首启冷启动那次是「未登录」，登录页续期前那次可能是「已过期」），
     * 刚登录完进成绩 / 考试页就会挂上假的「登录已过期」。
     * 时间戳一起刷新，下一次真实核验从这次登录起算 20 秒。
     */
    fun markAccountOnline() {
        sessionEpoch += 1
        cancelSessionSyncJobs()
        resetGradeDetailState()
        markAccountOnlineInternal()
        // 换了新会话：允许两个数据页在进页面时再自动补抓一次。
        gradesAutoFetchTried = false
        examsAutoFetchTried = false
    }

    /**
     * 退出登录：立刻落成未登录，清掉上一份会话的核验时间、一次性补抓标记与空教室旧结果。
     * 所有需要账号状态的页面都读 [accountStatus]，会自动一起翻成未登录。
     */
    fun markAccountSignedOut() {
        sessionEpoch += 1
        cancelSessionSyncJobs()
        resetGradeDetailState()
        _accountStatus.value = AccountStatus.NotSignedIn
        _accountCheckUnreachable.value = false
        lastAccountCheckAt = 0L
        gradesAutoFetchTried = false
        examsAutoFetchTried = false
        emptyRoomJob?.cancel()
        emptyRoomOptionsJob?.cancel()
        emptyRoomBuildingsJob?.cancel()
        _emptyRoomState.value = EmptyRoomState()
    }

    /**
     * 实际请求一次教务核验账号是否在线，并刷新共享状态。
     *
     * 启动（[AppRoot]）与进考试 / 成绩 / 空教室页时调用；20 秒内不重复发请求。
     * 只有 [JwExamGradeSync.AccountCheck.Offline] 才置离线并收掉空教室旧结果；
     * [JwExamGradeSync.AccountCheck.Unreachable]（断网 / 超时 / 5xx）不判离线（登录修不了网络），
     * 但会把 Online 收回 Unknown 并标不可达——断网后不能继续显示「在线」；也不记时间戳，
     * 下次进页 / 刷新会再试。
     */
    fun syncAccountSession(context: Context) {
        viewModelScope.launch {
            val epoch = sessionEpoch
            val check = accountCheckMutex.withLock {
                // 等锁期间登录 / 退出过：这次核验已经属于旧会话，直接作废。
                if (epoch != sessionEpoch) return@withLock null
                val now = System.currentTimeMillis()
                // 时间戳在锁内记录，后到的调用直接复用结果，不会在状态回写前再打一次。
                if (lastAccountCheckAt != 0L && now - lastAccountCheckAt < AccountCheckFreshMs) {
                    // 刚核验过就断网：不能继续复用「在线」，收回 Unknown 并让页面显示网络不可用；
                    // 时间戳清零，恢复网络后下一次进页 / 回前台可以立刻重新核验。
                    if (_accountStatus.value == AccountStatus.Online && !JwExamGradeSync.hasNetwork(context)) {
                        _accountStatus.value = AccountStatus.Unknown
                        _accountCheckUnreachable.value = true
                        lastAccountCheckAt = 0L
                    }
                    return@withLock null
                }
                _accountCheckUnreachable.value = false
                val result = withContext(Dispatchers.IO) {
                    runCatching { JwExamGradeSync.verifyAccount(context) }
                        .getOrDefault(JwExamGradeSync.AccountCheck.Unreachable)
                }
                // 核验途中登录 / 退出过：结论属于旧会话，丢弃且不记时间戳，
                // 否则会把「未登录」翻回在线 / 离线并卡住 20 秒复用窗口。
                if (epoch != sessionEpoch) return@withLock null
                // 只有明确结论才记时间戳；无法判断（断网 / 超时 / 5xx）不缓存，下次再核。
                if (result != JwExamGradeSync.AccountCheck.Unreachable) {
                    lastAccountCheckAt = System.currentTimeMillis()
                }
                result
            } ?: return@launch
            if (epoch != sessionEpoch) return@launch
            when (check) {
                JwExamGradeSync.AccountCheck.Offline -> {
                    _accountStatus.value = AccountStatus.Offline
                    _accountCheckUnreachable.value = false
                    // 空教室离线时把旧查询结果与加载态一起收掉：页面直接画登录引导，不露旧数据。
                    _emptyRoomState.value = _emptyRoomState.value.copy(
                        loading = false,
                        queried = false,
                        rooms = emptyList(),
                        optionsLoading = false,
                        buildingsLoading = false,
                        sessionExpired = true,
                        error = null,
                    )
                }

                JwExamGradeSync.AccountCheck.Online -> markAccountOnlineInternal()

                JwExamGradeSync.AccountCheck.NotSignedIn -> {
                    _accountStatus.value = AccountStatus.NotSignedIn
                    _accountCheckUnreachable.value = false
                }

                JwExamGradeSync.AccountCheck.Unreachable -> {
                    // 连不上教务 / 没有网络：不能继续宣称「在线」，也不能武断成会话过期（离线），
                    // 收回 Unknown 并标记不可达，让页面说「无法确认 / 请检查网络」。
                    // 已经是 Offline / NotSignedIn 的结论保持不动。
                    if (_accountStatus.value == AccountStatus.Online ||
                        _accountStatus.value == AccountStatus.Unknown
                    ) {
                        _accountStatus.value = AccountStatus.Unknown
                        _accountCheckUnreachable.value = true
                    }
                }
            }
        }
    }

    /**
     * 这次刷新要抓哪些学期。
     *
     * 顺序：**成绩里出现过的学期**（去重、从新到旧）——成绩接口一次返回全部学期，
     * 那份清单正好是这个学生的完整学籍跨度，照它抓考试比猜「入学是哪一年」准；
     * 一个成绩都没有时退回 [JwTerm.recent] 的默认扫描（最近两年 + 下一学年，与导课面板同一口径）。
     * 当前课表的学期也补进去：刚导完课、成绩还没落库的那一轮，至少把这一学期抓上。
     */
    private fun currentExamTerm(): JwTerm? =
        selectedSemester.value?.jwTermKey
            ?.split('-')
            ?.takeIf { it.size == 2 }
            ?.let { JwTerm(it[0], it[1]) }

    private fun examTermsFrom(grades: List<Grade>, current: JwTerm?): List<JwTerm> {
        val fromGrades = grades.mapNotNull { JwTerm.fromKey(it.termKey) }
        val fallback = if (fromGrades.isEmpty()) JwTerm.recent() else emptyList()
        return (fromGrades + fallback + listOfNotNull(current))
            .distinctBy { it.key }
            .sortedByDescending { it.sortKey }
    }

    /**
     * 刷新考试安排：把该学生的**所有学期**各抓一次，整表覆盖，结果用一条轻提示回报。
     *
     * 一学期一个请求、串行发：并发打教务容易触发频控，而且这条链路本来就带着转圈提示。
     * 任一学期失败就整批放弃（**不覆盖本地缓存**）——整表覆盖一旦缺学期，旧考试会被误删。
     * 某学期确实没排考时接口会返回合法空列表，那是成功，不算失败。
     * 会话失效照旧立刻中断，给一条带「去登录」动作的提示。
     */
    fun refreshExams(context: Context) {
        if (_examsSyncing.value) return
        _examsSyncing.value = true
        val epoch = sessionEpoch
        examsSyncJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val cachedGrades = repo.grades.first()
                    val current = currentExamTerm()
                    var fetchedGrades: List<Grade>? = null
                    val all = JwExamGradeSync.withSession(context) { session ->
                        // 成绩缓存为空时先抓一次成绩（一次就是全部学期），用它的清单定要扫哪些学期；
                        // 否则只能退回最近几年的默认扫描，更早的考试会漏掉。
                        if (cachedGrades.isEmpty()) {
                            fetchedGrades = runCatching { JwExamGradeSync.fetchGrades(session) }.getOrNull()
                        }
                        val terms = examTermsFrom(cachedGrades.ifEmpty { fetchedGrades.orEmpty() }, current)
                        // 任一学期失败就整批失败，不能跳过后继续 replaceExams：
                        // 整表覆盖会把没抓到的那个学期的旧考试一起清掉。
                        val list = mutableListOf<Exam>()
                        terms.forEach { term ->
                            list += JwExamGradeSync.fetchExams(session, term)
                        }
                        list
                    }
                    all to fetchedGrades
                }
            }
            _examsSyncing.value = false
            result.onSuccess { (list, fetchedGrades) ->
                if (epoch != sessionEpoch) return@onSuccess
                // 本次为定学期顺带抓到的成绩也落库（仅成绩缓存为空时发生），成绩页共用同一份缓存。
                fetchedGrades?.let { grades -> runCatching { repo.replaceGrades(grades) } }
                repo.replaceExams(list)
                applyOnlineIfCurrent(epoch)
                // 成功/空结果都不弹提示：列表本身当场更新（2026-12-19 删轻提示）。
            }.onFailure { error ->
                if (epoch != sessionEpoch) return@onFailure
                // 会话失效 / 未登录写共享状态，页面挂「登录已过期，去登录」或登录引导，不发 Snackbar。
                // 其它失败（网络、解析）保持纯文字，别让用户为一次抖动重新登录。
                if (!applySessionFailure(epoch, error)) {
                    MessageCenter.post("获取考试失败：${error.message ?: "未知错误"}")
                }
            }
        }
    }

    /**
     * 导入课表之后顺手把考试、成绩也取回来（参考实现在同一次会话里全抓，best-effort）。
     *
     * 只在「用户刚点过导入」之后调用：失败不弹任何提示——这不是他主动要的动作，
     * 页面照样能手动刷新；成功也不弹，考试页 / 成绩页下次进来直接有数据。
     *
     * 两个请求共用一份会话（导入刚用完，本来就在内存里，不会再走一遍登录），
     * 并且各管各的：考试接口挂了不该把成绩一起丢掉。
     *
     * 顺序上**先成绩、后考试**：成绩一次就是全部学期，紧接着的考试按这份清单逐学期抓，
     * 范围自然和成绩页对齐（刚导完课、库里还没有成绩时，才退回默认扫描）。
     */
    fun syncExamGradesQuietly(context: Context) {
        if (_examsSyncing.value || _gradesSyncing.value) return
        _examsSyncing.value = true
        _gradesSyncing.value = true
        val epoch = sessionEpoch
        quietSyncJob = viewModelScope.launch {
            var sessionError: Throwable? = null
            val synced = withContext(Dispatchers.IO) {
                val current = selectedSemester.value?.jwTermKey
                    ?.split('-')
                    ?.takeIf { it.size == 2 }
                    ?.let { JwTerm(it[0], it[1]) }
                // 写库是挂起的，不能在 withSession 的非挂起块里做：先把两份结果取出来，
                // 出了那个块再各自落库。
                val fetched = runCatching {
                    JwExamGradeSync.withSession(context) { session ->
                        val grades = runCatching { JwExamGradeSync.fetchGrades(session) }.getOrNull()
                        val terms = examTermsFrom(grades.orEmpty(), current)
                        val exams = runCatching {
                            // 同上：自动补抓也按整批成败算；某一学期失败就保留旧缓存，
                            // 不拿一份缺学期的列表去整表覆盖。
                            terms.map { term -> JwExamGradeSync.fetchExams(session, term) }.flatten()
                        }.getOrNull()
                        exams to grades
                    }
                }.onFailure { sessionError = it }.getOrNull() ?: return@withContext false
                // 抓取途中退出登录 / 换会话了：结果不能再写进库。
                if (epoch != sessionEpoch) return@withContext false
                val exams = fetched.first
                val grades = fetched.second
                exams?.let { repo.replaceExams(it) }
                if (grades != null) {
                    // 已抓到的分项缓存在 replaceGrades 里保留；旧的「抓过但没明细」标记失效，
                    // 刷新后仍展开着的课程行会再试一次补拉。
                    subScoreAttempted.clear()
                    _subScoreFailed.value = emptySet()
                    repo.replaceGrades(grades)
                    _gradesRefreshVersion.value += 1
                }
                exams != null || grades != null
            }
            _examsSyncing.value = false
            _gradesSyncing.value = false
            if (epoch != sessionEpoch) return@launch
            if (synced) {
                applyOnlineIfCurrent(epoch)
            } else {
                // 会话失效 / 未登录同样要同步到共享状态，否则只能等下次进页 / 刷新生效。
                sessionError?.let { applySessionFailure(epoch, it) }
                Log.i("HiSchedule", "导入后补抓考试 / 成绩没成功，已忽略")
            }
        }
    }

    /** 刷新成绩：一次拿全部学期，整表覆盖。 */
    fun refreshGrades(context: Context) {
        if (_gradesSyncing.value) return
        _gradesSyncing.value = true
        val epoch = sessionEpoch
        gradesSyncJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    JwExamGradeSync.withSession(context) { session ->
                        JwExamGradeSync.fetchGrades(session)
                    }
                }
            }
            _gradesSyncing.value = false
            result.onSuccess { list ->
                if (epoch != sessionEpoch) return@onSuccess
                // 已抓到的分项缓存在 replaceGrades 里保留（分项不随刷新变）；
                // 旧的「抓过但没明细」标记失效，正在展开的行会按刷新版本自动补拉一次。
                subScoreAttempted.clear()
                _subScoreFailed.value = emptySet()
                repo.replaceGrades(list)
                _gradesRefreshVersion.value += 1
                applyOnlineIfCurrent(epoch)
                // 同考试页：成功/空结果不弹提示，列表本身更新即可。
            }.onFailure { error ->
                if (epoch != sessionEpoch) return@onFailure
                // 同考试页：会话失效 / 未登录写共享状态，其它失败保持纯文字 Snackbar。
                if (!applySessionFailure(epoch, error)) {
                    MessageCenter.post("获取成绩失败：${error.message ?: "未知错误"}")
                }
            }
        }
    }

    init {
        // 跨天时刷新「今天」：今日页要跟着换到下一张正在上的课表，表头的日期、
        // 今天高亮也都按它重算。定时器只做一次日期比较，不触发重组。
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                val now = LocalDate.now()
                if (now != today.value) today.value = now
            }
        }
    }

    // ---------------------------------------------------------------- 空教室

    /**
     * 空教室的一次查询结果。
     *
     * 这份数据**不落库**：它描述的是「这一秒哪里空」，存下来下一节就是错的。
     * 所以状态只活在进程里，离开页面就作废；页面每次进来按默认条件重新查一次。
     */
    data class EmptyRoomState(
        val loading: Boolean = false,
        /** 这次条件已经查过一轮（用来区分「还没查」和「查了但一间都没有」）。 */
        val queried: Boolean = false,
        val rooms: List<EmptyRoom> = emptyList(),
        /** [rooms] 属于哪个校区；页面据此避免换校区时短暂显示上一校区结果。 */
        val resultsCampusId: String? = null,
        /** [rooms] 属于哪栋楼（`JXLDM`）；换楼栋时避免短暂挂着上一栋的结果。 */
        val resultsBuildingId: String? = null,
        /** 这一轮结果的查询时刻；页面用它写「21:47 更新」。 */
        val queriedAt: LocalDateTime? = null,
        /** 校区清单：从查询页的 `<select>` 读，整个进程共用。 */
        val campuses: List<EmptyRoomOption> = emptyList(),
        /** 当前校区可选的楼栋：按校区调楼栋接口取，换校区就换一份。 */
        val buildings: List<EmptyRoomOption> = emptyList(),
        /** [buildings] 属于哪个校区；null 表示还没读。 */
        val buildingsCampusId: String? = null,
        /** 正在读取当前校区的楼栋清单。 */
        val buildingsLoading: Boolean = false,
        /** 正在读取校区清单。 */
        val optionsLoading: Boolean = false,
        /** 可显示的错误（会话失效也是这一条，提示里另挂了「去登录」）。 */
        val error: String? = null,
        /**
         * 最近一次失败是不是会话失效（没登录 / 过期）。
         *
         * 空教室不走全局 Snackbar：会话问题由页面内的登录引导空态承载，避免和引导重复打扰。
         * 网络 / 解析失败保持 false，页面照旧显示「点刷新重试」，不把人赶去登录页。
         */
        val sessionExpired: Boolean = false,
    )

    private val _emptyRoomState = MutableStateFlow(EmptyRoomState())
    val emptyRoomState: StateFlow<EmptyRoomState> = _emptyRoomState.asStateFlow()

    /** 两台并发查询会互相覆盖结果：上次还没回来就别再发第二次。 */
    private var emptyRoomJob: Job? = null
    private var emptyRoomOptionsJob: Job? = null
    private var emptyRoomBuildingsJob: Job? = null

    /**
     * 空教室这组请求（查楼栋 / 查空教室）的串行闸。
     *
     * 会话里的 Cookie 罐是普通 `LinkedHashMap`，同一份 session 上同时跑两条请求
     * 可能一边改一边读。后台补楼栋和查询各走各的协程，用这把锁保证一次只有一条在跑。
     */
    private val emptyRoomLock = Mutex()

    /** 每个校区读一次楼栋就记住，切回该校区不再走网络。 */
    private val emptyRoomBuildingsCache = mutableMapOf<String, List<EmptyRoomOption>>()

    /** 每个校区上次选过的楼栋（`JXLDM`）：再进空教室页时自动选回上次那栋。 */
    private val lastEmptyRoomBuildings = mutableMapOf<String, String>()

    /** 记下用户在某校区选的楼栋；下次进页面自动选它。 */
    fun rememberEmptyRoomBuilding(campusId: String, buildingId: String) {
        if (campusId.isNotBlank() && buildingId.isNotBlank()) {
            lastEmptyRoomBuildings[campusId] = buildingId
        }
    }

    /** 上次在该校区选的楼栋；没选过返回 null。 */
    fun rememberedEmptyRoomBuilding(campusId: String): String? =
        lastEmptyRoomBuildings[campusId]

    /**
     * 先把校区清单读回来。
     *
     * 不读楼栋：桌面查询页的楼栋下拉是全校写死的一份、不随校区变；楼栋按校区
     * 单独走 [loadEmptyRoomBuildings]。
     */
    fun loadEmptyRoomOptions(context: Context) {
        val state = _emptyRoomState.value
        if (emptyRoomOptionsJob?.isActive == true) return
        if (state.campuses.isNotEmpty()) return
        val epoch = sessionEpoch
        emptyRoomOptionsJob = viewModelScope.launch {
            _emptyRoomState.value = _emptyRoomState.value.copy(optionsLoading = true)
            val options = try {
                withContext(Dispatchers.IO) {
                    JwExamGradeSync.withSession(context) { session ->
                        JwEmptyRoomSync.fetchOptions(session)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 会话失效 / 未登录由页面内的登录引导空态承载（共享账号状态同步过去），
                // 不再发全局 Snackbar——空态里已经有「去登录」入口，进页面再弹一条是重复打扰。
                val expired = e is JwSessionExpiredException
                applySessionFailure(epoch, e)
                _emptyRoomState.value = _emptyRoomState.value.copy(
                    sessionExpired = expired,
                )
                null
            }
            if (options != null) {
                applyOnlineIfCurrent(epoch)
                _emptyRoomState.value = _emptyRoomState.value.copy(
                    campuses = options.campuses,
                    optionsLoading = false,
                    sessionExpired = false,
                )
            } else {
                _emptyRoomState.value = _emptyRoomState.value.copy(optionsLoading = false)
            }
        }
    }

    /**
     * 按校区读楼栋清单（真实网页切校区后调 `/cdjy/cdjyMobile_cxXqlhList.html`）。
     *
     * 换校区先查缓存：命中就**同步**写状态，页面这一帧画出来的就是新校区的楼栋清单——
     * 之前要等下一帧的 `LaunchedEffect` 才发请求，中间会空出一帧「正在读取楼栋…」，
     * 列表塌下去又长回来，切校区看着就是闪。没命中才挂 loading 走网络。
     *
     * 每个校区读一次就缓存；读当前校区的同时，其余还没读过的校区顺带在后台补齐，
     * 下次切过去直接命中，不再等网络。
     */
    fun loadEmptyRoomBuildings(context: Context, campusId: String) {
        val state = _emptyRoomState.value
        // 已经在这个校区上（读完了，或正在读）：别重复请求，也别取消在飞的那次。
        if (state.buildingsCampusId == campusId &&
            (state.buildingsLoading || state.buildings.isNotEmpty())
        ) {
            return
        }
        val cached = emptyRoomBuildingsCache[campusId]
        if (cached != null) {
            _emptyRoomState.value = state.copy(
                buildings = cached,
                buildingsCampusId = campusId,
                buildingsLoading = false,
            )
        } else {
            _emptyRoomState.value = state.copy(
                buildings = emptyList(),
                buildingsCampusId = campusId,
                buildingsLoading = true,
            )
        }
        startBuildingsFetch(context, campusId)
    }

    /**
     * 打开地点面板时顺手把其余还没读过的校区楼栋补齐（当前校区已命中缓存时调用）。
     *
     * 面板里切校区是高频动作，提前读好就不用在切换瞬间等网络、也不会闪。
     */
    fun prefetchEmptyRoomBuildings(context: Context) {
        if (emptyRoomBuildingsJob?.isActive == true) return
        val current = _emptyRoomState.value.buildingsCampusId ?: return
        startBuildingsFetch(context, current)
    }

    /**
     * 顺序读楼栋：先读 [first]（用户当前选中的校区），其余校区跟在后面补齐。
     *
     * 同一时刻只跑一轮，切校区时先取消上一轮。读不出来时：正在等的那个校区要结束
     * loading（页面据此给提示）、会话过期还要挂「去登录」；后台顺带补的校区失败就先
     * 跳过，等用户真切过去再单独试。
     */
    private fun startBuildingsFetch(context: Context, first: String) {
        emptyRoomBuildingsJob?.cancel()
        val queue = buildList {
            add(first)
            _emptyRoomState.value.campuses.forEach { campus ->
                if (campus.id != first) add(campus.id)
            }
        }.filter { !emptyRoomBuildingsCache.containsKey(it) }
        if (queue.isEmpty()) return
        val epoch = sessionEpoch
        emptyRoomBuildingsJob = viewModelScope.launch {
            for (campusId in queue) {
                currentCoroutineContext().ensureActive()
                val isCurrent = _emptyRoomState.value.buildingsCampusId == campusId
                val fetched = try {
                    withContext(Dispatchers.IO) {
                        emptyRoomLock.withLock {
                            JwExamGradeSync.withSession(context) { session ->
                                JwEmptyRoomSync.fetchBuildings(session, campusId)
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (isCurrent) {
                        // 会话失效 / 未登录同步到共享状态与页面状态，让页面给登录引导，不发 Snackbar。
                        applySessionFailure(epoch, e)
                        _emptyRoomState.value = _emptyRoomState.value.copy(
                            buildingsLoading = false,
                            sessionExpired = e is JwSessionExpiredException,
                        )
                        // 正在等的校区都读不出来，多半是会话或网络整体有问题，别再挨个试。
                        break
                    }
                    continue
                }
                applyOnlineIfCurrent(epoch)
                if (fetched.isEmpty()) {
                    if (isCurrent) {
                        _emptyRoomState.value = _emptyRoomState.value.copy(buildingsLoading = false)
                    }
                    continue
                }
                emptyRoomBuildingsCache[campusId] = fetched
                if (_emptyRoomState.value.buildingsCampusId == campusId) {
                    _emptyRoomState.value = _emptyRoomState.value.copy(
                        buildings = fetched,
                        buildingsLoading = false,
                    )
                }
            }
        }
    }

    /**
     * 按条件查一次空教室。
     *
     * 条件变了就再查一次，上一次未完成的直接取消——这里没有「先来后到」的语义，
     * 用户看的是最后一组条件的结果。发新查询时先把上一组 rooms 收掉：
     * 否则改完条件到结果回来之间，页面会挂着上一组条件的房间。
     *
     * 楼栋是查询条件（`lh`），由服务端只返回这一栋的空教室，不再查整校区再本地筛。
     */
    fun queryEmptyRooms(
        context: Context,
        semester: Semester?,
        week: Int,
        dayOfWeek: Int,
        sections: List<Int>,
        campusId: String?,
        campusName: String,
        buildingId: String?,
    ) {
        val campus = campusId?.trim().orEmpty()
        val building = buildingId?.trim().orEmpty()
        // 学期由页面传入：页面按「真实此刻 / 本周」算出周次和日期（activeSemester 优先），
        // 这里必须查同一个学期；在这里再读 selectedSemester 会在翻看旧课表时配错学期。
        val activeSemester = semester ?: return
        // 手建的课表没有教务学期码，教务也不知道该查哪个学期，直接给一句能懂的话。
        val term = activeSemester.jwTermKey
            ?.split('-')
            ?.takeIf { it.size == 2 }
            ?.let { JwTerm(it[0], it[1]) }
        if (term == null) {
            _emptyRoomState.value = _emptyRoomState.value.copy(
                loading = false,
                queried = false,
                rooms = emptyList(),
                resultsCampusId = campus.takeIf { it.isNotEmpty() },
                resultsBuildingId = building.takeIf { it.isNotEmpty() },
                queriedAt = null,
                error = "这张课表不是从教务导入的，查不了空教室",
            )
            return
        }
        if (sections.isEmpty() || campus.isEmpty() || building.isEmpty()) {
            _emptyRoomState.value = _emptyRoomState.value.copy(
                loading = false,
                queried = false,
                rooms = emptyList(),
                resultsCampusId = campus.takeIf { it.isNotEmpty() },
                resultsBuildingId = building.takeIf { it.isNotEmpty() },
                queriedAt = null,
                error = null,
            )
            return
        }
        emptyRoomJob?.cancel()
        _emptyRoomState.value = _emptyRoomState.value.copy(
            loading = true,
            queried = false,
            rooms = emptyList(),
            resultsCampusId = campus,
            resultsBuildingId = building,
            queriedAt = null,
            error = null,
        )
        val epoch = sessionEpoch
        emptyRoomJob = viewModelScope.launch {
            // 后台补楼栋让路：查询优先，剩下没读的校区等下次再补。
            emptyRoomBuildingsJob?.cancel()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    emptyRoomLock.withLock {
                        JwExamGradeSync.withSession(context) { session ->
                            JwEmptyRoomSync.query(
                                session = session,
                                context = context,
                                xnm = term.xnm,
                                xqm = term.xqm,
                                week = week,
                                dayOfWeek = dayOfWeek,
                                sections = sections,
                                campusId = campus,
                                buildingId = building,
                            )
                        }
                    }
                }
            }
            result.onSuccess { fetched ->
                applyOnlineIfCurrent(epoch)
                val rooms = filterEmptyRoomsByCampus(fetched, campusName)
                _emptyRoomState.value = _emptyRoomState.value.copy(
                    loading = false,
                    queried = true,
                    rooms = rooms,
                    resultsCampusId = campus,
                    resultsBuildingId = building,
                    queriedAt = LocalDateTime.now(),
                    error = null,
                    sessionExpired = false,
                )
            }.onFailure { error ->
                // 取消不算失败：用户只是又改了一次条件，新的一轮已经在路上。
                if (error is CancellationException) return@onFailure
                val expired = error is JwSessionExpiredException
                applySessionFailure(epoch, error)
                // 会话失效不弹 Snackbar：页面读共享状态 / sessionExpired 显示带「去登录」的引导空态，
                // 比一条一闪而过的提示更稳，也不会和空态重复。
                _emptyRoomState.value = _emptyRoomState.value.copy(
                    loading = false,
                    queried = true,
                    rooms = emptyList(),
                    resultsCampusId = campus,
                    resultsBuildingId = building,
                    queriedAt = null,
                    sessionExpired = expired,
                    error = if (expired) {
                        "登录状态已失效，请重新登录教务"
                    } else {
                        error.message ?: "查询空教室失败"
                    },
                )
            }
        }
    }
}
