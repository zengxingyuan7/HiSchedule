package com.hischedule.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hischedule.app.data.ScheduleRepository
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.CourseMergePreview
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.ScheduleJsonException
import com.hischedule.app.domain.parseScheduleJson
import com.hischedule.app.domain.planCourseMerge
import com.hischedule.app.domain.scheduleToJson
import com.hischedule.app.scraper.JwTermSync
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/**
 * 课表页此刻该画哪一张课表，以及它是不是「当前课表」。
 *
 * [isCurrent] 为 false 表示用户只是回看/预看别的学期：这时候提醒、「我的」页里
 * 的开学日与周数都仍然跟着真正的当前课表走，不该被这次浏览带偏。
 */
data class BrowsingState(
    val semester: Semester?,
    val isCurrent: Boolean,
)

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
        // 首次打开什么都不建：没有学期就停在空态，由用户自己导课或新建课表。
        //
        // 以前这里会按当前日期推断学年、用 9/1 或 3/1 占位建一个学期并切过去。
        // 后果是首屏有一张「像真的」的空课表：周次是猜的、和教务差几周，而用户
        // 完全看不出来哪来的，也分不清「还没导入」和「导入失败」。
        viewModelScope.launch {
            try {
                val list = repo.semesters.first()
                // 先恢复上次「正在看」的那张（存的是 id，退出软件也不会掉），
                // 再把它第一帧要用的课程读一次——课表页第一帧就停在用户上次看的那张上，
                // 不会先画当前课表再跳过去。
                val prefs = repo.userSettings.first()
                val savedBrowsing = prefs.browsingSemesterId
                if (savedBrowsing != null && list.none { it.id == savedBrowsing }) {
                    // 那张已经被删了：清掉记录，回到跟随当前课表。
                    repo.setBrowsingSemester(null)
                } else {
                    browsingSemesterId.value = savedBrowsing
                }
                val semester = list.find { it.id == savedBrowsing } ?: pickCurrent(list, LocalDate.now())
                if (semester != null) repo.courses(semester.id).first()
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
     * 当前课表的「今天」：跨天后当前课表要跟着翻页（下学期开学那天自动接管），
     * 所以日期本身得是个会变的源，而不是某个回调里读一次的 LocalDate.now()。
     *
     * 前台每分钟对一次表，日期没变就不发新值（不会引起任何重组）；
     * App 在后台被冻结时定时器停下，回到前台后的第一次检查就会补齐。
     */
    private val today = MutableStateFlow(LocalDate.now())

    /**
     * 当前课表：**全自动判定**，不依赖用户在哪儿点过什么。
     *
     * 口径见 [pickCurrent]：今天正好落在它「开学日 ~ 开学日 + 教学周数」这段范围里的那张。
     * 学期一过就自然轮到下一张，不用用户手动切换，也不需要在建课表/导入时写一个「当前」值。
     */
    val currentSemester: Flow<Semester?> = combine(semesters, today) { list, day ->
        list?.let { pickCurrent(it, day) }
    }

    /**
     * 正在浏览的课表 id：只存在内存里，默认 null（= 跟随当前课表）。
     *
     * 以前「当前课表」和「正在看的课表」是同一个状态：想回看上学期，就得把它切成当前，
     * 而课前提醒跟着当前课表重排——回看一次，本学期的闹钟就被整套清掉了，还没有任何提示。
     * 拆开之后：
     * - 课表管理里点一行只改这里，不动当前课表、不触发闹钟重排；
     * - 当前课表全自动判定（见 [currentSemester]），跨天/开学时自己翻页，不经过这里；
     * - 存在 DataStore 里（`browsingSemesterId`）：用户点过哪张就记住哪张，
     *   退出软件、被系统杀掉再打开，课表页仍停在他看的那张，而不是跳回当前课表。
     */
    private val browsingSemesterId = MutableStateFlow<String?>(null)

    /** 切到某张课表「只是查看」：内存里立刻生效，同时落盘，退出软件也不掉。 */
    private fun setBrowsing(id: String?) {
        browsingSemesterId.value = id
        viewModelScope.launch { repo.setBrowsingSemester(id) }
    }

    /**
     * 导入之后课表页切到哪张：优先当前课表（今天正在上的那张）；
     * 今天没有课表在上的话，切到刚导入的这张——用户刚导完，想看的就是它，
     * 它只是「查看中」，不会被标成当前、也不给它排提醒。
     */
    private suspend fun browseAfterImport(fallbackId: String) {
        val list = repo.semesters.first()
        setBrowsing(pickCurrent(list)?.id ?: fallbackId)
    }

    /**
     * 课表页要画的那张课表 + 它是不是当前课表。
     *
     * 浏览 id 指向的学期被删掉时自动落回当前课表，不会停在已经不存在的学期上。
     * 用户点过某张之后，当前课表随时间自动翻页也不会把课表页拽走——除非他又回到「跟随当前」
     * （浏览 id 为 null 的初始状态）。
     *
     * 今天没有任何课表在上的时候 `current` 是 null（见 [pickCurrent]），这时页面不能跟着空：
     * 退到「最近的一张」给人看，它只算**查看中**，不会被标成当前、也不给它排提醒。
     */
    val browsing: Flow<BrowsingState> = combine(semesters, today, browsingSemesterId) { list, day, browseId ->
        val current = list?.let { pickCurrent(it, day) }
        val shown = list?.find { it.id == browseId }
            ?: current
            ?: list?.maxByOrNull { it.startDate ?: LocalDate.MIN }
        BrowsingState(shown, shown != null && shown.id == current?.id)
    }

    /**
     * 问候语的「数据就绪」信号：设置与学期的首条真实数据到齐（有学期时还会等
     * 第一份课程列表）。刚启动的头几百毫秒里这些还在从库里读，算出来的问候语
     * 是时段问候（早上好），数据到位后变成「上课中」就得删掉重打，看起来像
     * 两句话在打架。问候语等它变 true 再开口，第一句就是最终答案。
     */
    val greetingReady: Flow<Boolean> = combine(repo.semesters, today) { list, day ->
        val semester = pickCurrent(list, day)
        if (semester != null) repo.courses(semester.id).first()
        true
    }

    /** 当前课表的课程：课前提醒、「我的」页里跟课表相关的统计都按它算。 */
    val currentCourses = currentSemester.flatMapLatest { semester ->
        if (semester == null) flowOf(emptyList()) else repo.courses(semester.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 正在浏览的那张课表的课程：课表页、添加/修改课程都按它画。 */
    val browsingCourses = browsing.flatMapLatest { state ->
        val semester = state.semester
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
            // 课表页切到刚建的这张：用户刚建完，想看的就是它。
            // 新建成功本身不用再提示：列表里立刻多出一行、标着「查看中」，
            // 当前课表有没有换过去也写在那两行角标上，用户看得见。
            setBrowsing(id)
        }
    }

    /**
     * 切换「正在看的课表」：只改浏览，不动当前课表，也不触发提醒重排。
     *
     * 课表管理里点一行走这里——回看旧学期是纯查看，不该把本学期的闹钟一起换掉。
     * 记录会落盘：退出软件再打开，课表页仍停在这张。
     */
    fun browseSemester(id: String) {
        setBrowsing(id)
    }

    /**
     * 删学期（课表管理里多选之后一次删掉若干张）。
     *
     * 删除前已经弹过确认框、删完列表立刻重排，「当前」角标也会自己挪——不再另发提示。
     */
    fun deleteSemesters(ids: List<String>) {
        if (ids.isEmpty()) return
        val targets = ids.toSet()
        viewModelScope.launch {
            targets.forEach { repo.deleteSemester(it) }
            // 正在看的那张被删掉了：落回（可能刚换过的）当前课表，
            // 别让浏览 id 悬在一个已经不存在的学期上。
            if (browsingSemesterId.value in targets) setBrowsing(null)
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
                val plan = repo.mergeCourses(target.id, list.map { it.copy(semesterId = target.id) })
                // 当前课表由自动判定负责（见 pickCurrent）；这里只决定课表页切到哪张。
                browseAfterImport(target.id)
                mergeSummary(
                    added = plan.added,
                    updated = plan.updated,
                    removed = plan.removed,
                    widenedTo = needWeeks.takeIf { it > wasWeeks },
                )?.let { "同步完成 · $it" } ?: "已是最新"
            }.onSuccess { message ->
                MessageCenter.post(message)
                onDone(true)
            }.onFailure { error ->
                MessageCenter.post("导入失败：${error.message ?: "未知错误"}")
                onDone(false)
            }
        }
    }

    /**
     * 导课结果的一句话总结：只报变化量，不报总数。
     *
     * 原来报「已导入 N 门课程」，可 N 是这次抓到的条数，跟库里的实际变化无关——
     * 重复导入同一份课表也会说「已导入 25 门」，用户会以为多出了一份。
     */
    private fun mergeSummary(
        added: Int,
        updated: Int,
        removed: Int,
        widenedTo: Int? = null,
    ): String? {
        val parts = buildList {
            if (added > 0) add("新增$added")
            if (updated > 0) add("更新$updated")
            if (removed > 0) add("移除$removed")
            if (widenedTo != null) add("扩至${widenedTo}周")
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /**
     * 一键同步的批量导入：一次落多个学期的课表。
     *
     * 和单学期 [importFromJw] 的区别只有两处：
     * 1. 每个学期各写各的，互不覆盖（同名学期仍然只覆盖它自己）；
     * 2. 开学日以**校历**为准（[JwTermSync.Bundle.weekOne]），拿不到就留空（未知），
     *    不再拿「9 月 1 日 / 次年 2 月 1 日」的占位值顶上。
     *
     * 导入后切到哪张课表由 [pickCurrent] 统一决定，三个导入口同一条规则。
     *
     * 开学日为什么要覆盖：旧代码按「9 月 1 日 / 次年 2 月 1 日」占位，而广海实测
     * 2025-2026 第 2 学期第 1 周是 2026-03-02，占位值整整差一个月，历史学期的
     * 「第 X 周」会全部错位。校历给的是第 1 周周一，直接采信。
     */
    fun importFromJwBatch(items: List<JwTermSync.Bundle>, onDone: (Boolean) -> Unit) {
        if (items.isEmpty()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            runCatching {
                val existing = repo.semesters.first()
                var added = 0
                var updated = 0
                var removed = 0
                val targets = mutableListOf<Semester>()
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
                    val plan = repo.mergeCourses(target.id, list.map { it.copy(semesterId = target.id) })
                    added += plan.added
                    updated += plan.updated
                    removed += plan.removed
                    targets += target
                }
                // 当前课表由自动判定负责（见 pickCurrent）；这里只决定课表页切到哪张。
                targets.lastOrNull()?.let { browseAfterImport(it.id) }
                mergeSummary(added = added, updated = updated, removed = removed)
                    ?.let { "${items.size} 个学期 · $it" }
                    ?: "已是最新"
            }.onSuccess { message ->
                MessageCenter.post(message)
                onDone(true)
            }.onFailure { error ->
                MessageCenter.post("导入失败：${error.message ?: "未知错误"}")
                onDone(false)
            }
        }
    }

    /**
     * 「当前课表」落到哪一张——全 App 唯一一条规则。
     *
     * 引入课表的三条路（单学期导入、批量导入、JSON 导入）、新建课表、以及删掉当前课表
     * 之后的兜底，全部调用这里；课表页点一行只改「正在看」，不经过这里。
     *
     * 口径：**今天必须落在某张课表的日期范围内**，那张才是当前课表。
     * 范围 = 开学日 ~ 开学日 +（教学周数 × 7 天）的前一天，也就是这张课表**正在上**的那几周。
     * 只比「开学日离今天近不近」是不够的：上完的旧学期只要日期离得近就会一直压着不放；
     * 反过来，新建一张往年的课表也不该自动变成「当前」——它只是在被查看。
     *
     * 没有一张覆盖今天（假期、或者库里只有别的学年）时返回 **null：此时没有当前课表**。
     * 不拿「下一张要开学的」「最后结束的」来顶替：那种学期并不在今天上课，
     * 挂上去等于让提醒替一个没在上的学期响，界面上也会把一张往年课表标成「当前」。
     * 课表页仍然显示用户正在看的那张（标「查看中」），只是提醒不排。
     *
     * 唯一的兜底：全库一张带开学日的都没有（导课没取到校历）时，没日期可判，
     * 退回第一张——否则「有学期却一张都画不出来」比选错更糟。
     *
     * 为什么看全库而不是只看这次导入的：导入 2023 年的旧课表不该把当前课表从本学期
     * 拽走——提醒会跟着跑到一张早就结束的课表上，用户看到的就是「提醒全没了」。
     * 反过来，导的就是本学期时，今天本来就落在它的范围内，照样会切过去。
     */
    private fun pickCurrent(list: List<Semester>, today: LocalDate = LocalDate.now()): Semester? {
        // 开学日 -> 这张课表覆盖的最后一天（第 totalWeeks 周的周日那一侧）。
        val dated = list.mapNotNull { s ->
            s.startDate?.let { start ->
                Triple(s, start, start.plusWeeks(s.totalWeeks.toLong()).minusDays(1))
            }
        }
        dated
            .filter { (_, start, end) -> !today.isBefore(start) && !today.isAfter(end) }
            .maxByOrNull { it.second }
            ?.let { return it.first }
        // 今天不在任何一张的范围里：没有当前课表。
        return if (dated.isEmpty()) list.firstOrNull() else null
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
                    semesterName = target.name,
                    plan = planCourseMerge(current, courses.map { it.copy(semesterId = target.id) }),
                )
            },
        )
    }

    /** 导入数据里排到的最晚教学周；周次为空（= 全周）的课不参与，免得把学期顶到上限。 */
    private fun weeksCovering(courses: List<Course>): Int =
        courses
            .filter { !it.weeksExpr.isNullOrBlank() }
            .mapNotNull { WeekExpression.parse(it.weeksExpr, MAX_SEMESTER_WEEKS).maxOrNull() }
            .maxOrNull() ?: 0

    /**
     * 把**正在浏览的**课表连同全部课程序列化成 JSON（分享/导出用）。
     * 返回 (学期名, JSON 文本)；还没有学期时返回 null，由调用方提示。
     *
     * 导的是屏幕上那一张：回看旧学期时点「导出」，导出的就该是旧学期，
     * 而不是另一张看不见的当前课表。
     */
    suspend fun exportBrowsingJson(): Pair<String, String>? {
        val semester = browsing.first().semester ?: return null
        val courses = repo.courses(semester.id).first()
        return semester.name to scheduleToJson(semester, courses)
    }

    /**
     * 导入课表 JSON：按学期身份找已有学期（找到就覆盖它的课程），找不到就新建。
     * 开学日以文件为准（文件里没有就留未知），教学周数取「现有与文件中较大者」，
     * 再按课程排到的最晚周撑开，避免导入漏课。
     *
     * 导入后切到哪张课表由 [pickCurrent] 统一决定，和两个教务导入口
     * 同一条规则：导一份几年前的文件不该把当前课表（以及提醒）一起拽走。
     *
     * 身份判定和教务导入共用 [sameTerm]：教务侧有 `jwTermKey` 时按它认，没有才退回
     * 规范化的学期名。两条导入通路各写一套规则，同一个学期迟早会在库里变成两条。
     */
    fun importScheduleJson(text: String) {
        viewModelScope.launch {
            runCatching { parseScheduleJson(text) }
                .mapCatching { imported ->
                    val fileSemester = imported.semester
                    val existing = repo.semesters.first().firstOrNull { sameTerm(it, fileSemester) }
                    // 新学期的 id 不再拼开学日：文件里可能根本没有这个日期。
                    val id = existing?.id ?: "${fileSemester.startDate ?: "unknown"}-${fileSemester.name}"
                    val weeks = maxOf(
                        existing?.totalWeeks ?: fileSemester.totalWeeks,
                        fileSemester.totalWeeks,
                        weeksCovering(imported.courses),
                    ).coerceIn(1, MAX_SEMESTER_WEEKS)
                    val target = (existing ?: fileSemester).copy(
                        id = id,
                        // 文件里没写开学日时保留库里已有的真日期，别把它清成未知。
                        startDate = fileSemester.startDate ?: existing?.startDate,
                        totalWeeks = weeks,
                    )
                    repo.ensureSemester(target)
                    repo.replaceCourses(id, imported.courses.map { it.copy(semesterId = id) })
                    // 当前课表由自动判定负责（见 pickCurrent）；这里只决定课表页切到哪张。
                    browseAfterImport(target.id)
                    target.name to imported.courses.size
                }
                .onSuccess { (_, count) ->
                    MessageCenter.post("已导入 $count 门")
                }
                .onFailure { error ->
                    // 解析层抛的 [ScheduleJsonException] 已经带了一句给用户看的话；
                    // 其它异常（写库失败等）不把技术消息透出去 —— 用户既看不懂，
                    // 也不是他能修的，给一句可重试的话就够了。
                    val reason = if (error is ScheduleJsonException) {
                        error.message ?: "这不是课表文件"
                    } else {
                        "文件没能导入，请再试一次"
                    }
                    MessageCenter.post("导入失败：$reason")
                }
        }
    }

    /** 页面自产的提示（如导出成功/失败）也走同一个 Snackbar 通道。 */
    fun postMessage(text: String) {
        MessageCenter.post(text)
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

    /** 一次加多段上课时间的同一门课。 */
    fun addCourses(courses: List<Course>) {
        if (courses.isEmpty()) return
        viewModelScope.launch {
            // 课程表有外键约束：semesterId 必须指向真实存在的学期。
            val semester = resolveTargetSemester() ?: return@launch
            courses.forEach { repo.addCourse(it.copy(semesterId = semester.id)) }
        }
    }

    /**
     * 找到课程该落进哪个学期：优先**正在浏览**的那张，其次当前学期，最后第一个学期。
     *
     * 浏览优先：用户看着哪张课表就在哪张里加课（回看旧学期时补一条旧课，落进当前学期
     * 会让人在眼前这张课表里找不到刚加的课）。
     *
     * 一个学期都没有时**不再自动建**：宁可提示用户先建一张课表，也不要替他猜
     * 一个学年、猜一个开学日——那种学期看着像真的，周次却是错的，而且用户
     * 无从判断它从哪来。建学期只发生在用户建课表、导课（有校历）这两个口子。
     */
    private suspend fun resolveTargetSemester(): Semester? {
        val list = repo.semesters.first()
        browsingSemesterId.value?.let { browse ->
            list.firstOrNull { it.id == browse }?.let { return it }
        }
        // 没有显式浏览目标时，落回全自动判定的当前课表（不再读设置里可能过期的 id）。
        return pickCurrent(list)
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

    init {
        // 跨天时刷新「今天」：当前课表跟着翻页（下学期开学那天自动接管），
        // 表头的日期、今天高亮也都按它重算。定时器只做一次日期比较，不触发重组。
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                val now = LocalDate.now()
                if (now != today.value) today.value = now
            }
        }
        // 自动判定的结果写回设置：课前提醒、通知这些模块读的是 settings.currentSemesterId。
        // 只在真的变了才写，避免 DataStore 无谓地发新值。
        viewModelScope.launch {
            currentSemester.collect { semester ->
                val id = semester?.id
                if (repo.userSettings.first().currentSemesterId != id) repo.setCurrentSemester(id)
            }
        }
    }
}
