package com.hischedule.app.ui.week

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.semesterWeekOneMonday
import com.hischedule.app.domain.compactCourseName
import com.hischedule.app.domain.shortLocation
import com.hischedule.app.ui.ScheduleViewModel
import com.hischedule.app.ui.components.CourseDetailSheet
import com.hischedule.app.ui.components.PromptCard
import com.hischedule.app.ui.components.RubberBandScrollBox
import com.hischedule.app.ui.components.sortCoursesForDetail
import com.hischedule.app.ui.DOCK_BOTTOM_MARGIN
import com.hischedule.app.ui.DOCK_HEIGHT
import com.hischedule.app.ui.theme.CourseTone
import com.hischedule.app.ui.theme.DimmedCourseTone
import com.hischedule.app.ui.theme.CourseTones
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.courseToneMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val PERIODS = 10
private const val PICKER_COLUMNS = 5
private val CELL_HEIGHT = 62.dp
private val TIME_COLUMN_WIDTH = 44.dp

/** 周次格子未选中的底色：和添加课程页的周次面板同一个浅灰。 */
private val PickerCellIdle = Color(0xFFF3F4F6)

private val WEEKDAYS = listOf("一", "二", "三", "四", "五", "六", "日")

/**
 * 每天一列的浅色竖条。压得比原来更淡（近似白），否则彩色课程块压上去会整片发灰，
 * 也不像正方课表那种「白底 + 彩块」的对比。
 */
private val DayColumnTint = Color(0xFFFAFAFA)
private val DividerLine = Color(0xFFEBEBEE)
/** 分隔虚线的画笔复用一份：原来每帧每列都新建一个，切周重绘时白白分配几十个对象。 */
private val DividerDash = PathEffect.dashPathEffect(floatArrayOf(5f, 7f))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScreen(
    vm: ScheduleViewModel,
    onImport: () -> Unit = {},
    onOpenSemester: () -> Unit = {},
    onOpenAddCourse: () -> Unit = {},
    onEditCourse: (Course) -> Unit = {},
) {
    val courses by vm.courses.collectAsState()
    val semester by vm.currentSemester.collectAsState(initial = null)
    // 本页只关心作息时间。原来整份 settings 都订阅，翻一周就写一次「上次浏览的周次」，
    // 写回 DataStore 又让 settings 重新发射，于是每翻一周整页都要多重组一次。
    // distinctUntilChanged 必须加：settings 每次发射都会重新 decodePeriods 出新的 List，
    // 引用不同但内容相同；不去重的话，写一次周次 = 每一页的 WeekGrid 都拿到新引用
    // 而整页重录（真机实测每次翻页后都多出一帧 50–100ms 的尖峰）。
    val periodTimes by remember { vm.settings.map { it.periodTimes }.distinctUntilChanged() }
        .collectAsState(DEFAULT_PERIOD_TIMES)
    val settings = remember(periodTimes) { UserSettings(periodTimes = periodTimes) }
    // 「显示非本周课程」也从 settings 里单独挑出来订阅：collectAsState 只在值真正变化时才推新值，
    // 翻周写回「上次浏览的周次」不会连带整页重组。（同理需要去重，Boolean 虽然 val 相等
    // Compose 会按 equals 跳过，但 Flow 层先过滤更省一次重组。）
    val showOtherWeeks by remember { vm.settings.map { it.showOtherWeekCourses }.distinctUntilChanged() }
        .collectAsState(true)

    val todayWeek = currentTeachingWeek(semester)
    val totalWeeks = semester?.totalWeeks ?: DEFAULT_SEMESTER_WEEKS
    // 有没有课，决定这一页是「周课表」还是「一张导入引导」。没有课的时候不建 pager：
    // 既翻不到别的周，也不会每周各冒出一张一模一样的「还没有课表」。
    val hasCourses = courses.isNotEmpty()
    // Pager 页索引即周次-1。初始落在当前教学周；还没开学时由下面的 LaunchedEffect
    // 读一次上次浏览的周次再滚过去。
    val pagerState = rememberPagerState(
        initialPage = (todayWeek ?: 1).coerceIn(1, totalWeeks) - 1,
        pageCount = { totalWeeks },
    )
    val scope = rememberCoroutineScope()
    // 当前周不要在顶层直接读 currentPage：它每跨过半页就变一次，顶层读会让整个
    // WeekScreen（含 pager 与所有已组合的页）重新组合一遍，手指刚滑到一半就掉帧。
    // 改成派生值，谁需要谁在很小的范围里读。
    val selectedWeekState = remember { derivedStateOf { pagerState.currentPage + 1 } }

    // 点中的那一叠课：通常只有一节，课时撞在一起时会有两门（点到的 + 被它压住的）。
    var selectedCourses by remember { mutableStateOf<List<Course>>(emptyList()) }
    // 点到的这叠课是否来自非本周灰块：整叠要么全本周要么全非本周（灰块只在同层内叠），
    // 用来在详情卡课名前挂「非本周」小标。
    var selectedOtherWeek by remember { mutableStateOf(false) }
    // 点中的这一页里「这一周真上」的行 id：详情卡的教室 / 老师只认这些行，
    // 同一门课按周次换教室、换老师时，不会把别的周次的地点也列进本周的卡片。
    var selectedWeekIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var weekSheetVisible by remember { mutableStateOf(false) }

    // 从下拉/浮标跳周统一走这里：带动画滚到目标页，currentPage 变化自然带动表头与网格。
    val goToWeek: (Int) -> Unit = { week ->
        val target = week.coerceIn(1, totalWeeks) - 1
        if (target != pagerState.currentPage) scope.launch { pagerState.animateScrollToPage(target) }
    }

    // ── 课表 JSON 分享 / 导入 ──────────────────────────────────────────────
    // 导出走系统「另存为」面板（CreateDocument），用户自己挑存到哪——
    // 既能存本机也能存到网盘，比 FileProvider + ACTION_SEND 少一套 paths.xml 配置。
    // JSON 文本先存在状态里，回调触发时再写盘：launcher 回调拿不到别的捕获变量以外的
    // 上下文，靠状态传递最直接。导入用 OpenDocument 挑文件，mime 放宽到 text/plain：
    // 有些文件管理器会把 .json 标成普通文本，只认 application/json 会灰掉选不了。
    val context = LocalContext.current
    var pendingExportJson by remember { mutableStateOf<Pair<String, String>?>(null) }
    var shareMenuExpanded by remember { mutableStateOf(false) }
    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val (semesterName, json) = pendingExportJson ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("无法写入所选位置")
            }.onSuccess {
                vm.postMessage("课表已导出为 JSON（${semesterName}）")
            }.onFailure {
                vm.postMessage("导出失败：${it.message ?: "无法写入所选位置"}")
            }
        }
    }
    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes().toString(Charsets.UTF_8)
                } ?: error("读不到文件内容")
            }.onSuccess { text ->
                vm.importScheduleJson(text)
            }.onFailure {
                vm.postMessage("导入失败：读不到文件内容")
            }
        }
    }
    val exportScheduleJson: () -> Unit = {
        scope.launch {
            val result = vm.exportCurrentJson()
            if (result == null) {
                vm.postMessage("还没有学期，先导入或创建课表再分享")
            } else {
                pendingExportJson = result
                // 文件名沿用学期名，但把文件系统不允许的字符换成下划线。
                val safeName = result.first.replace(Regex("""[\\/:*?"<>|]"""), "_")
                exportJsonLauncher.launch("Hi课表_${safeName}.json")
            }
        }
    }

    LaunchedEffect(semester?.id, todayWeek) {
        // 一次性读回上次浏览的周次，不要把它变成订阅状态：它一变整页就重组。
        val saved = vm.settings.first().lastViewedWeek
        val target = (todayWeek ?: saved).coerceIn(1, totalWeeks) - 1
        if (target != pagerState.currentPage) pagerState.scrollToPage(target)
    }
    // 只在翻页停稳后记一次，连续切换只写最后一次：滑动过程中不写盘，避免拖慢动画。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .drop(1)
            .collectLatest { page ->
                delay(400)
                vm.setLastViewedWeek(page + 1)
            }
    }

    // 每周的课程只算一次，且顺手按天分好：pager 页在滑动中随时会被组合，
    // 组合里不能再跑周次解析、过滤这些活。
    // 用「全部课程」而不是「本周课程」来建配色表：这样同一门课在第 3 周和第 9 周颜色不变，
    // 也不会因为某周少一门课就把别的课颜色整体挪位。
    val weekCoursesMap: Map<Int, WeekCourses> = remember(courses, totalWeeks) {
        val parsed = courses.associate { it.id to WeekExpression.parse(it.weeksExpr, totalWeeks) }
        (1..totalWeeks).associateWith { week ->
            val all = courses.filter { week in parsed[it.id].orEmpty() }
            // 「非本周」= 本学期有、但这一周不上。开关关掉时不用它，所以这里与设置无关地算好，
            // 切换开关不会让整张课表重算一遍。
            val others = courses.filter { week !in parsed[it.id].orEmpty() }
            WeekCourses(
                byDay = (1..7).associateWith { day -> all.filter { it.dayOfWeek == day } },
                all = all,
                otherByDay = (1..7).associateWith { day -> others.filter { it.dayOfWeek == day } },
                otherAll = others,
            )
        }
    }
    val toneMap = remember(courses) { courseToneMap(courses.sortedBy { it.id }.map { it.name }) }

    // 底部留白 = 手势条 + dock 下方的缝 + dock 本身，正好是 dock 压在内容上的那一截。
    // 这个数不是拍出来的：滚动内容再往上，最后一节就停在 dock 的上沿 ——
    // 既不会被 dock 挡住，也不会被多留的空白顶得高高悬在 dock 上面。
    val bottomSpacer = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
        DOCK_BOTTOM_MARGIN + DOCK_HEIGHT

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // app 自绘顶栏：标题在左、「更多」在右，透明底，不再用 Material TopAppBar。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    // 标题单独拎成一个 composable：只有它读当前周次，
                    // 切周时不会牵连课表整页重组。
                    WeekTitle(
                        week = { selectedWeekState.value },
                        semesterName = semester?.name,
                        // 没有课程时周次没有可切的内容，标题也就不做点击（不给无用的周次面板）。
                        onClick = if (hasCourses) {
                            { weekSheetVisible = true }
                        } else {
                            null
                        },
                        showWeek = hasCourses,
                    )
                }
                // 分享：转发式的弯箭头图标，点开弹出「导出为 JSON」选项菜单。
                Box {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { shareMenuExpanded = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        // Material 的 Forward 其实是直箭头；弯钩的 Reply 水平镜像后
                        // 正是「转发」那种右弯箭头（用户参考图同款）。
                        Icon(
                            Icons.AutoMirrored.Outlined.Reply,
                            contentDescription = "分享课表",
                            modifier = Modifier.graphicsLayer { scaleX = -1f },
                        )
                    }
                    if (shareMenuExpanded) {
                        ShareMenuPopup(
                            onDismiss = { shareMenuExpanded = false },
                            onExportJson = exportScheduleJson,
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                Box {
                    // 更多操作按钮：圆底可点 Box，不再用 Material IconButton。
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { menuExpanded = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")
                    }
                    // 自绘下拉菜单：白底圆角浮层 + 图标行，不再用 Material DropdownMenu。
                    if (menuExpanded) {
                        WeekMenuPopup(
                            onDismiss = { menuExpanded = false },
                            onOpenSemester = onOpenSemester,
                            onImport = onImport,
                            onOpenAddCourse = onOpenAddCourse,
                            onImportJson = { importJsonLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val startDate = semester?.startDate ?: LocalDate.now()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            // 左右切周用 Pager：页内容提前组合好，滑动时只做整层位移（RenderThread 驱动），
            // 不再像 AnimatedContent 那样在切周瞬间同时组合新旧两份重课表而卡住 UI 线程。
            // 表头放在页内，跟着一起滑，不会出现「课程在动、日期突然跳」的割裂感。
            Box(modifier = Modifier.weight(1f)) {
                if (!hasCourses) {
                    // 还没有任何课程：整块内容区只放一张导入引导，不建 pager。
                    // 这样左右滑不动、周次也没法切，自然不会出现「每周一张提示」。
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        // 别沉在整块内容区的正中：上面留一屏空白、卡片吊在下面像块浮岛，
                        // 一进来视线还得往下找。改成站在表头下方一段距离——按内容区高度取 12%，
                        // 并夹在 56..140dp：矮屏不挤着表头，平板/大屏也不会飘回半空。
                        val topGap = (maxHeight * 0.12f).coerceIn(56.dp, 140.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topGap),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            EmptyScheduleCard(
                                onImport = onImport,
                                onAddCourse = onOpenAddCourse,
                            )
                        }
                    }
                } else {
                    // 所有周共享同一个纵向滚动位置：每周网格高度一致（固定节次 + 同一段底部
                    // 留白），翻周时新页天然落在上一周停住的地方——拉到下面再翻周不会跳回顶部。
                    // 相邻页在滑动中同时挂着这一个状态，位置也是连续的，不会出现切换瞬间跳动。
                    val gridScrollState = rememberScrollState()
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        // 相邻两周提前组合好：滑动时只剩整层位移，不会在手指刚动的那一帧
                        // 才开始组合新的一周（那正是掉帧最明显的位置）。
                        beyondViewportPageCount = 1,
                        // 一次快速滑动只翻一周，且回弹用短 tween 而不是长弹簧：
                        // 原来一甩能连翻好几周，翻过的每一页都要现场组合 + 整屏重画，
                        // 慢设备上就是「尾巴拖得很长」的卡顿感；现在动作短、收得干脆。
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            pagerSnapDistance = PagerSnapDistance.atMost(1),
                            snapAnimationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                        ),
                    ) { page ->
                        val week = page + 1
                        val weekData = weekCoursesMap[week]
                        val weekCourses = weekData?.all.orEmpty()
                        // 开关关掉时当这些课不存在：既不画灰块，也算「本周没课」。
                        val otherWeekCourses =
                            if (showOtherWeeks) weekData?.otherAll.orEmpty() else emptyList()
                        // 显式建一层 GraphicsLayer：拖动翻周时页内容本身是静止的（只是整层平移），
                        // 没有这层的话每帧都要把表头 + 网格 + 课程块重新录一遍绘制指令，
                        // 两页同动就是两遍整页重录，UI 线程必然超帧预算；有这层就只改 layer 位移。
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(),
                        ) {
                            WeekHeader(
                                startDate = startDate,
                                selectedWeek = week,
                            )
                            // 滚到尽头继续拖是一段橡皮筋位移，松手弹回；不用系统拉伸，
                            // 那玩意儿每帧都要把自绘的课表网格重新栅格化一遍。
                            RubberBandScrollBox(
                                modifier = Modifier.weight(1f),
                                scrollState = gridScrollState,
                            ) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    WeekGrid(
                                        coursesByDay = weekData?.byDay.orEmpty(),
                                        otherWeekByDay = if (showOtherWeeks) {
                                            weekData?.otherByDay.orEmpty()
                                        } else {
                                            emptyMap()
                                        },
                                        toneMap = toneMap,
                                        periodTimes = periodTimes,
                                        onCourseClick = { stack ->
                                            // 点哪一节就只看哪一节：只把「同一门课、同一个时段」的
                                            // 其它行（单周 / 双周两条，或导入时同一格重复的两条）
                                            // 并进来，周次取并集；这门课在别的星期 / 别的节次的段
                                            // 不带进来——点周一 1-2 节，卡片就只讲周一 1-2 节。
                                            selectedCourses = expandSameSlotRows(stack, courses, totalWeeks)
                                            selectedOtherWeek = stack.firstOrNull()?.id
                                                ?.let { id -> weekData?.otherAll.orEmpty().any { it.id == id } }
                                                ?: false
                                            selectedWeekIds = weekData?.all.orEmpty().map { it.id }.toSet()
                                        },
                                    )

                                    if (weekCourses.isEmpty() && otherWeekCourses.isEmpty()) {
                                        // 落在网格正中，像课表本身的一句留白说明，不抢视线。
                                        // 开着「显示非本周课程」且这周围满了灰块时就不写这句话了：
                                        // 灰块本身就说明了状态，文字压在灰块上反而看不清。
                                        NoCourseThisWeekHint(
                                            modifier = Modifier.align(Alignment.Center),
                                        )
                                    }
                                }

                                // 拉到底时第十节正好停在 tab 栏上沿。留白写成 dock 占掉的高度，
                                // 所以「还能再往上滑多少」= 最后一节课到 dock 上沿的距离，一分不多。
                                Spacer(Modifier.height(bottomSpacer))
                            }
                        }
                    }
                }

                // 翻到别的周时，右下浮动「回到本周」，一键跳回。
                // 同样把「当前周次」的读取关在这个小组件里，避免拖累整页。
                if (hasCourses) {
                    BackToThisWeekSlot(
                        week = { selectedWeekState.value },
                        todayWeek = todayWeek,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset(y = 110.dp)
                            .padding(end = 6.dp),
                        onClick = { todayWeek?.let(goToWeek) },
                    )
                }
            }
        }
    }

    if (weekSheetVisible) {
        WeekPickerSheet(
            totalWeeks = totalWeeks,
            // 弹窗打开时才读当前周次，此时并没有在滑动，不影响切周帧率。
            selectedWeek = selectedWeekState.value,
            currentWeek = todayWeek,
            onPick = {
                goToWeek(it)
                weekSheetVisible = false
            },
            onDismiss = { weekSheetVisible = false },
        )
    }

    CourseDetailSheet(
        courses = selectedCourses,
        semester = semester,
        periodTimes = periodTimes,
        isOtherWeek = selectedOtherWeek,
        // 教室 / 老师只讲「这一周真上」的那几行：一周一换地点、换老师的课，
        // 别的周次的教室不该出现在本周的卡片上（关了「显示非本周课程」更是如此）。
        currentWeekIds = selectedWeekIds,
        // 先关掉卡片再跳课程详情页：卡片是独立窗口，不关会盖在详情页上。
        // 删除在详情页里做：整门课删、单个时段删都在那里，卡片只看不删。
        onEdit = { course ->
            selectedCourses = emptyList()
            selectedOtherWeek = false
            selectedWeekIds = emptySet()
            onEditCourse(course)
        },
    ) {
        selectedCourses = emptyList()
        selectedOtherWeek = false
        selectedWeekIds = emptySet()
    }
}

/** 「更多操作」下拉菜单：白底圆角浮层 + 图标行，自绘 Popup，不再用 Material DropdownMenu。 */
@Composable
private fun WeekMenuPopup(
    onDismiss: () -> Unit,
    onOpenSemester: () -> Unit,
    onImport: () -> Unit,
    onOpenAddCourse: () -> Unit,
    onImportJson: () -> Unit,
) {
    Popup(
        // 对齐三点按钮的右上角，再向下偏移「按钮 40dp + 4dp 间隙」——
        // 弹层顶端正好落在按钮底下展开，不会盖住三个点。
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, with(LocalDensity.current) { 44.dp.roundToPx() }),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 10.dp,
        ) {
            // 条目之间不画任何分隔线，靠图标与文字对齐形成一整块列表；
            // 行高压到 38dp、宽度收窄到 172dp，行与行更紧凑；容器上下留出 6dp，
            // 首尾条目不再贴着 22dp 圆角的边框。
            Column(modifier = Modifier.width(172.dp).padding(vertical = 6.dp)) {
                // 每个条目都先关菜单再执行动作：切换界面后各 tab 页仍留在组合树里，
                // 不主动 dismiss 的话，这个 Popup 窗口会残留在新界面上。
                WeekMenuItem(Icons.Outlined.SwapHoriz, "切换学期") {
                    onDismiss(); onOpenSemester()
                }
                WeekMenuItem(Icons.Outlined.CloudDownload, "教务导课") {
                    onDismiss(); onImport()
                }
                WeekMenuItem(Icons.Outlined.EditCalendar, "手动添课") {
                    onDismiss(); onOpenAddCourse()
                }
                WeekMenuItem(Icons.Outlined.UploadFile, "JSON 导入") {
                    onDismiss(); onImportJson()
                }
            }
        }
    }
}

/** 「分享」弹出的选项菜单：与「更多操作」菜单同一套白底圆角浮层视觉。 */
@Composable
private fun ShareMenuPopup(
    onDismiss: () -> Unit,
    onExportJson: () -> Unit,
) {
    Popup(
        // 对齐分享按钮的右上角，向下偏移「按钮 40dp + 4dp 间隙」，与更多操作菜单同款展开位置。
        alignment = Alignment.TopEnd,
        offset = IntOffset(0, with(LocalDensity.current) { 44.dp.roundToPx() }),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 10.dp,
        ) {
            Column(modifier = Modifier.width(172.dp).padding(vertical = 6.dp)) {
                // 条目先关菜单再执行动作，理由同 WeekMenuPopup。
                WeekMenuItem(Icons.Outlined.SaveAlt, "导出为 JSON") {
                    onDismiss(); onExportJson()
                }
            }
        }
    }
}

@Composable
private fun WeekMenuItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(38.dp)
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = TextSecondary)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}

/**
 * 顶栏标题：第几周 + 学期名。
 *
 * 单独成组件是为了把「当前周次」这个状态读取关在标题里 —— 读在 WeekScreen 顶层的话，
 * 每翻过半页都会让整个课表重新组合一轮。
 *
 * 没有学期时整个标题不渲染：空态引导已经写在页面中间，
 * 左上角再挂「第1周 / 还没有学期」都是噪音。
 */
@Composable
private fun WeekTitle(
    week: () -> Int,
    semesterName: String?,
    // 为 null 表示当前没有可切的周次（还没导入课表）：不响应点击，也不显示下拉箭头。
    onClick: (() -> Unit)?,
    // 空课表时没有周次可言（pager 都没建），标题改显学期名，不再挂「第X周」。
    showWeek: Boolean = true,
) {
    if (semesterName == null) return
    Box {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            if (showWeek) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "第${week()}周",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (onClick != null) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDropDown,
                            contentDescription = "选择周次",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = semesterName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                // 空课表时只显学期名：字号颜色与导入后副行完全一致（labelSmall 灰），
                // 别用 titleLarge 把「学年」顶成一个大标题。
                Text(
                    text = semesterName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 「回到本周」浮标：可见性依赖当前周次，所以状态读取也放在这里。 */
@Composable
private fun BackToThisWeekSlot(
    week: () -> Int,
    todayWeek: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    BackToThisWeekButton(
        visible = todayWeek != null && week() != todayWeek,
        modifier = modifier,
        onClick = onClick,
    )
}

/** 周次选择：底部弹出的卡片，按 6 列网格排周次，点一下直接跳过去。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeekPickerSheet(
    totalWeeks: Int,
    selectedWeek: Int,
    currentWeek: Int?,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // 先播完收起动画再改周次，避免卡片瞬间消失、显得很突兀。
    val pick: (Int) -> Unit = { week ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            if (!sheetState.isVisible) onPick(week)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        // 和添加课程页的周次面板一致：面板自带标题，不要顶部那根拖拽横条。
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 24.dp),
        ) {
            // 标题独占一行居中。
            Text(
                text = "选择周次",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(16.dp))

            // 和添加课程页的周次面板同一套格子：等宽圆角长方形、高 44dp，
            // 选中黑底白字；翻到别周时本周改用黑色描边标识，字不加粗。
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..totalWeeks).chunked(PICKER_COLUMNS).forEach { rowWeeks ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowWeeks.forEach { week ->
                            val selected = week == selectedWeek
                            val isCurrent = week == currentWeek
                            val shape = RoundedCornerShape(10.dp)
                            Surface(
                                onClick = { pick(week) },
                                shape = shape,
                                color = if (selected) InteractionInk else PickerCellIdle,
                                contentColor = if (selected) Color.White else TextPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .then(
                                        if (isCurrent && !selected) {
                                            Modifier.border(1.5.dp, InteractionInk, shape)
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$week",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Normal
                                        },
                                    )
                                }
                            }
                        }
                        // 最后一行不满 5 个时补空位，格子宽度和上面几行对齐。
                        repeat(PICKER_COLUMNS - rowWeeks.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

        }
    }
}

/**
 * 星期/日期表头：左上是月份，今天是深色实心日期。
 *
 * 日期必须以「第 1 周周一」为锚点，而不是开学日：开学日不是周一时（如 9 月 1 日周二），
 * 直接加 7 天会让「星期一」这一列显示成周二，今天就会错位到「日」列。
 */
@Composable
private fun WeekHeader(startDate: LocalDate, selectedWeek: Int, modifier: Modifier = Modifier) {
    val today = LocalDate.now()
    val monday = semesterWeekOneMonday(startDate).plusWeeks((selectedWeek - 1).toLong())
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 10.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(
            modifier = Modifier
                .width(TIME_COLUMN_WIDTH)
                .padding(bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            // 月份竖排：「11」在上、「月」在下，正好塞进节次列那一条窄栏，
            // 也不用为了两个字去挤星期几的距离。字号比星期几大一档，当作这一周的抬头。
            Text(
                text = "${monday.monthValue}\n月",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center,
                // 和日期数字同一档深色：它是这一周的抬头，不该比日期还淡。
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        repeat(7) { index ->
            val date = monday.plusDays(index.toLong())
            val isToday = date == today
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // 星期字用黑色且比日期大一号：视觉重心在「星期几」而不是「几号」。
                    Text(
                        text = WEEKDAYS[index],
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                if (isToday) MaterialTheme.colorScheme.onSurface else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        // 个位数日期补 0（如 07），两列对齐；平时灰色，今天仍是黑底白字。
                        Text(
                            text = date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isToday) MaterialTheme.colorScheme.surface else TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

/** 某一周排好的课程：按天分好给网格用，all 用来判断这周到底有没有课。 */
private class WeekCourses(
    val byDay: Map<Int, List<Course>>,
    val all: List<Course>,
    /** 同一周里「有这门课、但这周不上」的那些，按天分好，画成灰色块。 */
    val otherByDay: Map<Int, List<Course>>,
    val otherAll: List<Course>,
)

private class PeriodRow(
    val number: TextLayoutResult,
    val start: TextLayoutResult?,
    val end: TextLayoutResult?,
)

/**
 * 一页课表的绘制模型：按天分列，每列灰块在下、彩块在上。
 *
 * 同一天里「同名且节次相交」的课先并成一块（单周一条、双周一条本来就是同一门课），
 * 并完之后仍有不同名的课抢同一格时，只画一块、右下角标出这格共几门；
 * 点开后整叠都在详情卡里，点中的那门排第一。
 * 叠课关系、截断后的课名、地点都在构建时算好，绘制与点击命中共用同一份模型。
 */
private class WeekGridBlock(
    val course: Course,
    val tone: CourseTone,
    /** 非本周的灰块：画在彩块下面。 */
    val dimmed: Boolean,
    /** 这一格还压着别的课：右下角标数字，提示点开会有多张卡。 */
    val stacked: Boolean,
    /** 这一格一共几门课（同名课算一门）：角标上的数字。 */
    val stackCount: Int,
    /** 点击这一块时整叠给详情卡的课程列表，点击的这门排第一。 */
    val stack: List<Course>,
    val compactName: String,
    val place: String,
)

/** 一天的课：灰块在前、彩块在后，绘制与命中共用同一顺序。 */
private class WeekGridColumn(
    val blocks: List<WeekGridBlock>,
)

private class WeekGridModel(val columns: List<WeekGridColumn>) {

    /** 命中测试：返回点击处应打开的一叠课；没点中任何块返回 null。坐标为 px。 */
    fun hitTest(x: Float, y: Float, gridWidth: Float, density: Density): List<Course>? {
        val cell = with(density) { CELL_HEIGHT.toPx() }
        val timeW = with(density) { TIME_COLUMN_WIDTH.toPx() }
        if (x < timeW) return null
        val colW = (gridWidth - timeW) / 7f
        val day = ((x - timeW) / colW).toInt().coerceIn(0, 6)
        val column = columns[day]
        // 同一格里后画的压在上面，倒着找：先命中的就是眼睛看到的那一块，
        // 它自己的 stack 又以它为第一门，视觉与点击必然一致。
        val padCol = with(density) { 1.5.dp.toPx() }
        val left = timeW + day * colW + padCol
        val right = left + colW - padCol * 2
        for (block in column.blocks.asReversed()) {
            val span = block.course.endPeriod - block.course.startPeriod + 1
            val top = cell * (block.course.startPeriod - 1)
            val bottom = top + cell * span
            if (x in left..right && y in top..bottom) return block.stack
        }
        return null
    }

    /** 无障碍朗读：整页课表的一句话摘要。 */
    fun describe(): String {
        val parts = columns.mapIndexedNotNull { index, column ->
            val courses = column.blocks.map { it.course }
            if (courses.isEmpty()) {
                null
            } else {
                WEEKDAYS[index] + "：" + courses.joinToString("，") { it.name }
            }
        }
        return if (parts.isEmpty()) "本周没有课" else parts.joinToString("；")
    }
}

private fun buildWeekGridModel(
    coursesByDay: Map<Int, List<Course>>,
    otherWeekByDay: Map<Int, List<Course>>,
    toneMap: Map<String, CourseTone>,
): WeekGridModel {
    return WeekGridModel(
        (1..7).map { day ->
            val dimmedCourses = otherWeekByDay[day].orEmpty()
            val currentCourses = coursesByDay[day].orEmpty()
            // 灰块先排、彩块后排：同一格里本周的课永远压在本周不上的灰块之上。
            val all = dimmedCourses + currentCourses
            // 先同名合并：同一门课的单周 / 双周两条记录本来就该是一块。
            // 不然两块钱同一格互相盖住，点开还是两张一模一样的卡。
            val groups = mergeSameNameBlocks(all)
            val blocks = groups.map { members ->
                val dimmed = members.all { m -> dimmedCourses.any { it.id == m.id } }
                // 这一块按「这一周真上」的那一行取名字 / 地点；整块都不上就是灰块。
                val anchor = if (dimmed) {
                    members.first()
                } else {
                    members.firstOrNull { m -> dimmedCourses.none { it.id == m.id } } ?: members.first()
                }
                // 节次取并集：单周 1-2 节、双周 1-4 节也能画成正确的高度。
                val start = members.minOf { it.startPeriod }
                val end = members.maxOf { it.endPeriod }
                val drawn = if (start == anchor.startPeriod && end == anchor.endPeriod) {
                    anchor
                } else {
                    anchor.copy(startPeriod = start, endPeriod = end)
                }
                val others = groups.filter { g -> g !== members && g.any { drawn.overlaps(it) } }
                WeekGridBlock(
                    course = drawn,
                    tone = if (dimmed) DimmedCourseTone else toneMap[drawn.name] ?: CourseTones[0],
                    dimmed = dimmed,
                    // 时间上有别的课压着：右下角标数字，点开能看到整叠。
                    stacked = others.isNotEmpty(),
                    // 同名课算一门，所以数字是「几门不同的课」。
                    stackCount = others.size + 1,
                    // 点中的这门排第一：详情卡按这个顺序显示，不能让它被周次排序顶下去。
                    stack = (listOf(anchor) + members.filter { it.id != anchor.id } + others.flatten())
                        .distinctBy { it.id },
                    // 一节的格子太矮，名字少占一行才能把地点露出来（原 CourseBlock 的规则）。
                    compactName = compactCourseName(
                        drawn.name,
                        if (start == end) 6 else 13,
                    ),
                    place = shortLocation(anchor.location),
                )
            }
            // 灰块排前面（画在下面），彩块压上去。
            WeekGridColumn(blocks = blocks.sortedByDescending { it.dimmed })
        },
    )
}

/**
 * 同一天里同名且节次相交的课并成一组。
 *
 * 教务导出来的课常常一课多行：单周一条、双周一条，节次完全一样。
 * 它们本来就是同一门课，画成两块只会互相盖住、点开又是一堆同名卡片。
 */
private fun mergeSameNameBlocks(courses: List<Course>): List<MutableList<Course>> {
    val groups = mutableListOf<MutableList<Course>>()
    courses.forEach { course ->
        val target = groups.firstOrNull { group ->
            group.first().name == course.name &&
                group.any { it.startPeriod <= course.endPeriod && it.endPeriod >= course.startPeriod }
        }
        if (target != null) target.add(course) else groups.add(mutableListOf(course))
    }
    return groups
}

/**
 * 点中的这一叠课 → 详情卡要显示的课程列表。
 *
 * 「同名 + 同一天 + 节次相交」的行算同一门课的同一段：把它们都带上，详情卡把周次并起来，
 * 单周 / 双周两条并完正好是「第1-16周」，而不是只显示这周真正上的那一条。
 * 只并这一段：这门课在别的星期、别的节次的段不拉进来——点周一 1-2 节，卡片就只讲周一 1-2 节，
 * 不再把整周三门课的时段全摊开。课名不同的各成一门，点中的那门排第一。
 */
private fun expandSameSlotRows(
    stack: List<Course>,
    semesterCourses: List<Course>,
    totalWeeks: Int,
): List<Course> {
    val handled = mutableSetOf<String>()
    val result = mutableListOf<Course>()
    stack.forEach { anchor ->
        if (!handled.add(anchor.name)) return@forEach
        val sameSlot = semesterCourses.filter { course ->
            course.name == anchor.name &&
                course.semesterId == anchor.semesterId &&
                course.dayOfWeek == anchor.dayOfWeek &&
                course.startPeriod <= anchor.endPeriod &&
                course.endPeriod >= anchor.startPeriod
        }
        result += anchor
        result += sortCoursesForDetail(sameSlot.filter { it.id != anchor.id }, totalWeeks)
    }
    return result.distinctBy { it.id }
}

/** cache 阶段算好的单块绘制数据：矩形、路径与预排版的文字。 */
private class WeekGridBlockDraw(
    val path: Path,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val bandH: Float,
    /** 右下角的叠课角标：这一格一共几门课的数字，null 表示只有这一门、不画。 */
    val badge: TextLayoutResult?,
    val badgeR: Float,
    val tone: CourseTone,
    val name: TextLayoutResult?,
    val place: TextLayoutResult?,
    val textLeft: Float,
    val textW: Float,
    val nameTop: Float,
    val placeTop: Float,
)

/**
 * 周课表网格：一页只有 1 个绘制节点。
 *
 * 节次列、列底色、虚线、所有课程块（含文字）都在一次 drawWithCache 里画完——
 * 文字用 TextMeasurer 预排版，排版结果缓存在 cache 块里，只有数据或尺寸变化才重排。
 * 翻周时 Pager 平移的是一整页图层，不再有每页三百多个节点的组合与逐节点录制，
 * 这是和「每块一个 Surface」版拉开帧差距的根本。
 */
@Composable
private fun WeekGrid(
    coursesByDay: Map<Int, List<Course>>,
    // 本学期有、但这一周不上的课：画成灰色块占位。开关关掉时调用方传空 Map。
    otherWeekByDay: Map<Int, List<Course>>,
    toneMap: Map<String, CourseTone>,
    periodTimes: List<PeriodTime>,
    // 点一格拿到的可能是一叠课：同一时间撞了两门，上面那块会盖住下面那块。
    onCourseClick: (List<Course>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val model = remember(coursesByDay, otherWeekByDay, toneMap) {
        buildWeekGridModel(coursesByDay, otherWeekByDay, toneMap)
    }
    val description = remember(model) { model.describe() }

    // 节次列的预排版：一周之内完全不变，periodTimes 变了才重排。
    val numberStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    val timeStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)
    val numberColor = MaterialTheme.colorScheme.onSurface
    val timeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val periodRows = remember(periodTimes, numberStyle, timeStyle) {
        (1..PERIODS).map { period ->
            val slot = periodTimes.firstOrNull { it.period == period }
            PeriodRow(
                number = measurer.measure(AnnotatedString("$period"), numberStyle),
                start = slot?.let {
                    measurer.measure(AnnotatedString(it.start.toString().take(5)), timeStyle)
                },
                end = slot?.let {
                    measurer.measure(AnnotatedString(it.end.toString().take(5)), timeStyle)
                },
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(CELL_HEIGHT * PERIODS)
            .padding(start = 8.dp, end = 10.dp)
            // 整页是画出来的，读屏软件读不到，补一句摘要说明这一周有哪些课。
            .semantics { contentDescription = description }
            .drawWithCache {
                val cell = CELL_HEIGHT.toPx()
                val timeW = TIME_COLUMN_WIDTH.toPx()
                val colW = (size.width - timeW) / 7f
                val padCol = 1.5.dp.toPx()
                val tintW = colW - padCol * 2
                val tintRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                val dashStroke = Stroke(width = 1.dp.toPx(), pathEffect = DividerDash)
                val blockRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

                // 7 条列底合成一条 Path，63 段分隔虚线合成另一条：绘制阶段各一次调用。
                val tintPath = Path()
                val dashPath = Path()
                for (day in 0 until 7) {
                    val left = timeW + day * colW + padCol
                    tintPath.addRoundRect(
                        RoundRect(left, 0f, left + tintW, cell * PERIODS, tintRadius),
                    )
                    for (i in 1 until PERIODS) {
                        val y = cell * i
                        dashPath.moveTo(left, y)
                        dashPath.lineTo(left + tintW, y)
                    }
                }

                // 每个课程块的矩形、圆角路径与文字排版，只在这里算一次。
                val textPad = 2.dp.toPx()
                val blocks = model.columns.flatMapIndexed { day, column ->
                    column.blocks.map { block ->
                        val course = block.course
                        val span = course.endPeriod - course.startPeriod + 1
                        val single = course.endPeriod == course.startPeriod
                        val left = timeW + day * colW + padCol + 1.dp.toPx()
                        val top = cell * (course.startPeriod - 1) + 2.5.dp.toPx()
                        val width = (tintW - 2.dp.toPx()).coerceAtLeast(2.dp.toPx())
                        val height = cell * span - 5.dp.toPx()
                        val bandH = (if (single) 6.dp else 9.dp).toPx()
                        val textW = width - textPad * 2
                        val nameLayout = if (block.compactName.isBlank()) {
                            null
                        } else {
                            measurer.measure(
                                AnnotatedString(block.compactName),
                                TextStyle(
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    letterSpacing = 0.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = block.tone.ink,
                                    textAlign = TextAlign.Center,
                                ),
                                overflow = TextOverflow.Ellipsis,
                                maxLines = if (single) 2 else 5,
                                constraints = Constraints(maxWidth = textW.toInt()),
                            )
                        }
                        val placeLayout = if (block.place.isBlank()) {
                            null
                        } else {
                            measurer.measure(
                                AnnotatedString("@${block.place}"),
                                TextStyle(
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    letterSpacing = 0.sp,
                                    color = block.tone.ink.copy(alpha = 0.70f),
                                    textAlign = TextAlign.Center,
                                ),
                                overflow = TextOverflow.Ellipsis,
                                maxLines = if (single) 3 else 5,
                                constraints = Constraints(maxWidth = textW.toInt()),
                            )
                        }
                        // 叠课角标：写这一格一共有几门课。纯色小点看不出「这里还有课」，
                        // 数字一眼就懂；块矮时缩到和块同高，不至于顶出圆角。
                        val badgeR = minOf(6.5.dp.toPx(), width * 0.16f, height * 0.16f)
                        val badge = if (!block.stacked) {
                            null
                        } else {
                            measurer.measure(
                                AnnotatedString(block.stackCount.toString()),
                                TextStyle(
                                    fontSize = (badgeR * 1.15f).toSp(),
                                    lineHeight = (badgeR * 2f).toSp(),
                                    letterSpacing = 0.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = block.tone.body,
                                ),
                            )
                        }
                        WeekGridBlockDraw(
                            path = Path().apply {
                                addRoundRect(
                                    RoundRect(left, top, left + width, top + height, blockRadius),
                                )
                            },
                            left = left,
                            top = top,
                            width = width,
                            height = height,
                            bandH = bandH,
                            badge = badge,
                            badgeR = badgeR,
                            tone = block.tone,
                            name = nameLayout,
                            place = placeLayout,
                            textLeft = left + textPad,
                            textW = textW,
                            nameTop = top + bandH + 2.dp.toPx(),
                            placeTop = top + bandH + 2.dp.toPx() +
                                (nameLayout?.size?.height?.toFloat() ?: 0f) + 1.dp.toPx(),
                        )
                    }
                }

                onDrawBehind {
                    drawPath(tintPath, DayColumnTint)
                    drawPath(dashPath, DividerLine, style = dashStroke)

                    // 节次列：第几节 + 起止时间，逐格垂直居中。
                    val gap = 1.dp.toPx()
                    periodRows.forEachIndexed { index, row ->
                        val numberH = row.number.size.height.toFloat()
                        val startH = row.start?.size?.height?.toFloat() ?: 0f
                        val endH = row.end?.size?.height?.toFloat() ?: 0f
                        val contentH = numberH + startH + endH +
                            gap * (if (row.start != null) 1 else 0) +
                            (if (row.end != null) 1 else 0)
                        var y = index * cell + (cell - contentH) / 2f
                        drawText(
                            row.number,
                            color = numberColor,
                            topLeft = Offset((timeW - row.number.size.width) / 2f, y),
                        )
                        y += numberH
                        row.start?.let {
                            y += gap
                            drawText(
                                it,
                                color = timeColor,
                                topLeft = Offset((timeW - it.size.width) / 2f, y),
                            )
                            y += startH
                        }
                        row.end?.let {
                            y += gap
                            drawText(
                                it,
                                color = timeColor,
                                topLeft = Offset((timeW - it.size.width) / 2f, y),
                            )
                        }
                    }

                    // 课程块：圆角底 + 顶部色带 + 叠课数字角标 + 居中文字。
                    // 文字也放在 clip 里：块太矮放不下时被圆角边界裁掉，和原 Surface 一致。
                    blocks.forEach { block ->
                        clipPath(block.path) {
                            drawRect(
                                block.tone.body,
                                topLeft = Offset(block.left, block.top),
                                size = Size(block.width, block.height),
                            )
                            drawRect(
                                block.tone.header,
                                topLeft = Offset(block.left, block.top),
                                size = Size(block.width, block.bandH),
                            )
                            block.badge?.let { badge ->
                                // 圆心从右下角往里收：压在顶点上会被圆角裁掉一块，
                                // 数字挤在缺口里更难认。
                                val cx = block.left + block.width - block.badgeR * 1.5f
                                val cy = block.top + block.height - block.badgeR * 1.5f
                                drawCircle(
                                    color = block.tone.ink,
                                    radius = block.badgeR,
                                    center = Offset(cx, cy),
                                )
                                drawText(
                                    badge,
                                    topLeft = Offset(
                                        cx - badge.size.width / 2f,
                                        cy - badge.size.height / 2f,
                                    ),
                                )
                            }
                            block.name?.let {
                                drawText(
                                    it,
                                    topLeft = Offset(
                                        block.textLeft + (block.textW - it.size.width) / 2f,
                                        block.nameTop,
                                    ),
                                )
                            }
                            block.place?.let {
                                drawText(
                                    it,
                                    topLeft = Offset(
                                        block.textLeft + (block.textW - it.size.width) / 2f,
                                        block.placeTop,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            // 课程块不再是真实节点，点击改为按坐标命中：位置本来就是公式算的。
            .pointerInput(model) {
                detectTapGestures { offset ->
                    model.hitTest(offset.x, offset.y, size.width.toFloat(), this)
                        ?.let(onCourseClick)
                }
            },
    )
}

/** 两门课在节次上是否重叠（自己和自己不算，调用处先排除 id 相同）。 */
private fun Course.overlaps(other: Course): Boolean =
    startPeriod <= other.endPeriod && endPeriod >= other.startPeriod

/** 不在本周时出现的浮动按钮：横向胶囊，一键回到当前教学周。 */
@Composable
private fun BackToThisWeekButton(
    visible: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + slideInHorizontally(tween(220)) { it / 2 },
        exit = fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { it / 2 },
        modifier = modifier,
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(percent = 50),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Today,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "回到本周",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/** 空课表提示：主按钮「教务导课」跳教务导入页，次按钮「手动添课」跳添加课程页。 */
@Composable
private fun EmptyScheduleCard(
    onImport: () -> Unit,
    onAddCourse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PromptCard(
        modifier = modifier.padding(horizontal = 20.dp),
        icon = Icons.Outlined.Add,
        title = "导入课表",
        primaryLabel = "教务导课",
        onPrimary = onImport,
        secondaryLabel = "手动添课",
        onSecondary = onAddCourse,
    ) {
        Text(
            text = "从教务系统一键导入，或先手动添加几门课",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 本周没有课：课表里有课，只是这一周不上。直接写在网格中间，不做浮层卡片。 */
@Composable
private fun NoCourseThisWeekHint(modifier: Modifier = Modifier) {
    Text(
        text = "本周没有课",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = modifier,
    )
}

