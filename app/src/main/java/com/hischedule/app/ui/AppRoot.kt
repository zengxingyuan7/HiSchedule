package com.hischedule.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kyant.backdrop.catalog.components.LiquidBottomTab
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import com.kyant.backdrop.catalog.components.LocalLiquidBottomTabDropLayer
import com.hischedule.app.scraper.ImportScreen
import com.hischedule.app.scraper.JwSchool
import com.hischedule.app.scraper.SchoolPickerScreen
import com.hischedule.app.scraper.SchoolSearchScreen
import com.hischedule.app.ui.components.GlassSheetHost
import com.hischedule.app.ui.components.AppDialogOverlay
import com.hischedule.app.ui.components.GlassSheetOverlay
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.LocalGlassRecordingSuppressed
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.course.AddCourseScreen
import com.hischedule.app.ui.semester.SemesterScreen
import com.hischedule.app.ui.settings.AboutScreen
import com.hischedule.app.ui.settings.ChangelogScreen
import com.hischedule.app.ui.settings.NotificationSettingsScreen
import com.hischedule.app.ui.settings.TimetableSettingsScreen
import com.hischedule.app.ui.settings.MineScreen
import com.hischedule.app.ui.settings.SemesterWeeksSheet
import com.hischedule.app.ui.settings.StartDateSheet
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.DockInk
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.week.WeekScreen
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** 二级页导航栈的根：本身不画任何东西，tab 页面由常驻容器负责。 */
private const val ROUTE_TABS = "tabs"
private const val ROUTE_IMPORT = "import"
private const val ROUTE_SCHOOL_PICKER = "schoolPicker"
private const val ROUTE_SCHOOL_SEARCH = "schoolSearch"
private const val ROUTE_SEMESTERS = "semesters"
private const val ROUTE_NOTIFICATIONS = "notifications"
private const val ROUTE_TIMETABLE = "timetableSettings"
private const val ROUTE_ADD_COURSE = "addCourse"
private const val ROUTE_COURSE_EDITOR = "courseEditor/{courseId}"
private const val ROUTE_ABOUT = "about"
private const val ROUTE_CHANGELOG = "changelog"

/** tab 序号。 */
private const val TAB_WEEK = 0
private const val TAB_MINE = 1
private const val TAB_COUNT = 2

/**
 * 当前 tab 是否在前台。两个 tab 常驻组合树，后台页照样会收到 settings 等流的变化；
 * 课表页用它把这类变化冻到「切回来」那一刻，避免用户在我的页点开关时，
 * 后台那张常驻课表当场把三页网格全量重算一遍（卡顿就出在这）。
 * 默认值 true：脱离 TabHost 单独显示时（预览等）按正常可见处理。
 */
val LocalTabVisible = compositionLocalOf { true }

/** 二级页进出的统一时长：子页滑入/滑出、tab 层让位/归位共用，两段动画才咬得准。 */
private const val SUB_PAGE_DURATION = 320

/**
 * 子页盖上来时 tab 内容让出的屏宽比例。
 *
 * 只让 22%：子页 320ms 走完一整屏，我的页同一时长只走两成，速度差就是「被挤压」的手感；
 * 让得太多会变成两页并排，反而像翻页器。
 */
private const val TAB_PARALLAX = 0.22f


/** 修改课程：只带 id 过去，编辑页自己从课程流里取当前值。 */
private fun courseEditorRoute(id: Long) = "courseEditor/$id"

/**
 * 注册一个二级页。
 *
 * 除了挂路由，还在外面套一层不透明底色：[SubPage]。二级页滑入/滑出时，
 * 如果页面本身是透明的，正在移动的我的页会从它身上透出来（像两页叠在一起）；
 * 有了这层底色，子页就是一整块实心画面，滑到哪盖到哪。
 */
private fun NavGraphBuilder.subPage(route: String, content: @Composable () -> Unit) {
    composable(route) {
        SubPage(content)
    }
}

/** 二级页的不透明底：颜色和窗口底色一致，滑入时不会先闪一帧白。 */
@Composable
private fun SubPage(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground),
    ) {
        content()
    }
}

/**
 * 注意：`tabIndex` 必须留在这个函数里（保持 `rememberSaveable` + 局部 var），
 * 不能改成从参数传进来。`LiquidBottomTabs` 用 lambda 的**实例**当记忆 key
 * （`remember(selectedTabIndex)` / `snapshotFlow { selectedTabIndex() }`），
 * 捕获局部 state 时实例恒等、只初始化一次；换成捕获参数值的 lambda 后，
 * 每次切 tab 都是新实例，组件内部的 currentIndex 会被反复重置，切页就卡住。
 */
@Composable
fun AppRoot(vm: ScheduleViewModel) {
    val navController = rememberNavController()
    // 路由以 NavController 的真实回退栈为准；停在 ROUTE_TABS 就是普通的 tab 页。
    val backStackEntry by navController.currentBackStackEntryAsState()
    val subRoute = backStackEntry?.destination?.route?.takeIf { it != ROUTE_TABS }
    val hasSubPage = subRoute != null

    // 二级页 push 时，整块 tab 内容往左让出 22% 屏宽：
    // 子页用 320ms 从右边滑进来盖满屏幕，我的页同一时长里只走 22%，
    // 速度慢于子页，视觉上就是「子页推着我的页往左挤」，而不是我的页自己淡掉。
    // 返回时同一段动画倒放：子页滑出去、我的页从左边缘回到原位。
    // 初值直接取「创建那一刻的落点」：Activity 因配置变更重建（切深浅、改字体大小）时，
    // 导航栈能从 savedInstanceState 恢复到二级页，若位移从 0 起跑，子页会在原地补一段滑入动画。
    val tabShift = remember { Animatable(if (hasSubPage) -TAB_PARALLAX else 0f) }
    // 子页完全盖住之后才把 tab 层 park（只测量、不放置），省掉整屏的重复绘制。
    // 动画期间必须保持绘制，否则「被挤到左边」的那部分露出来是空白。
    var tabParked by remember { mutableStateOf(hasSubPage) }

    // 当前 tab 只存在一个 Int 里，不再走导航栈：切 tab 只是换显示对象，
    // 页面不会被销毁重建，所以没有整页重新组合的开销。
    var tabIndex by rememberSaveable { mutableIntStateOf(TAB_WEEK) }
    // 选择面板的宿主：面板必须从录制层外面画出来（否则玻璃会采到自己，见 GlassSheet.kt），
    // 各页面只负责 show 一段内容进来。
    val glassSheet = remember { GlassSheetHost() }
    // 已经进入过组合的 tab。放进快照状态：切 tab 时和 tabIndex 一起写，同一帧生效。
    // 周课表从第一帧起就参与组合与绘制（alpha=0，看不见），因为它是冷启动后最可能被
    // 点开的一页：让它在启动那一帧里把「首次布局 + 首次绘制文字」的成本一起付掉，
    // 用户点进来时就只剩一次很轻的显示切换。付在启动里比付在点击里便宜得多。
    //
    // 初值跟着 tabIndex 走，不写死 TAB_WEEK：这个集合是普通 remember，而 tabIndex 是
    // rememberSaveable——Activity 因配置变更重建、或从后台被回收后恢复，tabIndex 可以
    // 恢复成「我的」而集合只剩「本周」。两者错开一步就是：选中的那页压根没进组合
    // （TabSlot 第一行 `if (!composed) return`）→ 整屏空白，只剩 dock 还亮着「我的」。
    var composedTabs by remember { mutableStateOf(setOf(tabIndex)) }
    // 预热页同理：初值跟着 tabIndex，否则重建后「正在显示的那页」会被当成 alpha=0 的预热层
    // 压在底下——tab 高亮正常，内容却看不见。
    var warmingTab by remember { mutableIntStateOf(tabIndex) }

    // 空课表导入完要提醒一次开学日期：
    // 教务页面只有「第几周」，没有具体日期，落库的开学日是解析时按「第一学期 9 月 1 日 /
    // 第二学期 2 月 1 日」推出来的。只要和真实开学日差一天，课表里每一周的日期都会跟着偏。
    // 只在「导入前课表是空的」这一种情况下问，老用户重新导一次课不再被打扰。
    var importStartedEmpty by remember { mutableStateOf(false) }
    var askStartDate by remember { mutableStateOf(false) }
    // 学校选择页选中的学校：选学校传该校（导入页不显示地址栏），自定义传 null（保留地址栏）。
    var importSchool by remember { mutableStateOf<JwSchool?>(null) }
    val semester by vm.currentSemester.collectAsState(initial = null)
    // 切 tab 只写两个状态：选中的 Int + 需要组合的 tab 集合。两者在一次事件里改完，
    // 同一帧就生效，点下去不会出现「先空白一帧再出现内容」。
    // 启动时预热的那一页不要收回 parked：alpha=0 的层在静止时不重绘，没有持续成本，
    // 却保住了「绘制结果」——用户第一次点 tab 时从 alpha=0 变 alpha=1，只是改个图层属性，
    // 不用重新画整页课表（收回 parked 再恢复就得重画一次，真机实测多出 ~300ms 的单帧）。
    // 第一次 selectTab 时统一收回。
    val selectTab: (Int) -> Unit = { index ->
        // 面板挂在 AppRoot 这一层，不属于任何一页：切页时它不会自己关，
        // 会浮在另一页上面、内容还对不上，所以切页时顺手收掉。
        glassSheet.dismiss()
        tabIndex = index
        warmingTab = -1
        if (index !in composedTabs) composedTabs = composedTabs + index
    }

    val snackbarState = remember { SnackbarHostState() }
    // 按事件逐条收集，不再用 collectAsState：后者按值比较，同样文案连发两次时
    // 第二次不会重组，提示就被吞了。每条消息各自 launch，后一条自然替换前一条。
    LaunchedEffect(Unit) {
        vm.messages.collect { text ->
            launch { snackbarState.showSnackbar(text) }
        }
    }

    // dock 的出现时机单独用一份状态控制，不能再直接跟 hasSubPage 走。
    // 玻璃是半透明的，只要它和二级页同框，就会把二级页的文字折射进胶囊里：
    // 打开二级页时 dock 若是淡出，那 100 多毫秒里新页面的文字全透出来；
    // 返回时同理，二级页还没退干净 dock 就开始淡入，透出来的还是它的字。
    // 所以：进二级页立刻收起（不放退场动画），返回则等二级页收完再淡入。
    val context = LocalContext.current
    // JSON 导入：入口是课表顶栏右侧「+」的菜单，但导航栈与「导入前课表是否为空」
    // 都记在 AppRoot，所以 launcher 和下面的动作都注册在这一层，回调交给课表页的按钮。
    val uiScope = rememberCoroutineScope()
    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uiScope.launch {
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
    // 「教务导课」：和空课表提示卡同一个入口，先记下这次导入之前有没有课，
    // 导入完成后据此决定要不要问开学日期。
    val openSchoolImport: () -> Unit = {
        importStartedEmpty = vm.courses.value.isEmpty()
        navController.navigate(ROUTE_SCHOOL_PICKER)
    }

    // 二级页的退场时长要等多久，跟着系统「动画时长缩放」一起伸缩：
    // 关闭动画时立刻回来，调慢（无障碍里常见）时也不会抢在二级页前面出现。
    val animationScale = remember(context) {
        runCatching {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f).coerceIn(0f, 10f)
    }
    var dockVisible by remember { mutableStateOf(!hasSubPage) }
    LaunchedEffect(hasSubPage) {
        if (hasSubPage) {
            dockVisible = false
        } else {
            // 二级页 popExit 现在是整屏右滑、SUB_PAGE_DURATION 才走完；
            // 等它彻底滑出屏幕再让 dock 出现，否则玻璃会把退场中的页面文字折射出来。
            kotlinx.coroutines.delay((SUB_PAGE_DURATION.toFloat() * animationScale).toLong().coerceAtLeast(1L))
            dockVisible = true
        }
    }

    // Backdrop 采样源：中性白铺底 + 页面内容。只有底部 dock 需要它。
    //
    // 这份 backdrop 每帧都要把整屏内容重录进 GraphicsLayer，等于内容动一次就多画一整屏。
    // 仅在切 tab 的水滴动画期间跳过 drawContent：dock 底下露出来的就是这层白底，
    // 动画收尾后立刻恢复。翻周/滑列表不再跳过——滑动全程保持折射（用户明确要求），
    // 帧率靠别的优化兜住。用状态对象而不是 var：切 tab 的 LaunchedEffect 写它。
    val glassSkipContent = remember { mutableStateOf(false) }
    // 切 tab 的瞬间置位，只覆盖「页面替换那一两帧」，不再按水滴动画时长（≈400ms）去等。
    // 原因：切 tab 是瞬间替换（alpha / parked 切换，没有过渡动画），页面内容只变一两帧，
    // 之后完全静止；而 layerBackdrop 只在自己重绘时才重录，静止时不录。所以除了切换那两帧，
    // 剩下约 390ms 的白录什么也没省，却把 dock 的水滴变成一块「实心」——采样源是纯色背景，
    // 没有内容可透，用户看到的是「移动过程中不透，落定那一刻突然变透」（用户反馈）。
    // 120ms ≈ 7 帧，足够覆盖页面替换 + 首帧重组抖动；恢复点落在水滴刚起步的时候，不明显。
    // 启动的第一帧不算：那会儿还没有切换可言，别把开屏的玻璃白白变哑。
    val firstComposition = remember { mutableStateOf(true) }
    LaunchedEffect(tabIndex) {
        if (firstComposition.value) {
            firstComposition.value = false
            return@LaunchedEffect
        }
        glassSkipContent.value = true
        kotlinx.coroutines.delay(120)
        glassSkipContent.value = false
    }
    // 二级页进出：tab 内容让位/归位，和子页的滑入滑出同一时长、同一条缓动曲线。
    // 这条 effect 必须放在 glassSkipContent 之后——它要在动画期间把 backdrop 摘掉。
    LaunchedEffect(hasSubPage) {
        // 进和出都先把 tab 层放出来：返回时它本来停在 park 状态，
        // 不先恢复绘制的话，子页往右退出的过程中左边是空的（窗口底色）。
        tabParked = false
        // 这段动画里 tab 内容一直在动，backdrop 每帧重录会拖慢过渡，先摘掉。
        glassSkipContent.value = true
        tabShift.animateTo(
            targetValue = if (hasSubPage) -TAB_PARALLAX else 0f,
            animationSpec = tween(SUB_PAGE_DURATION, easing = FastOutSlowInEasing),
        )
        glassSkipContent.value = false
        tabParked = hasSubPage
    }
    val glassBackdropColor = AppBackground
    // 某一页要求「别录我」时（导课页里是 WebView，见 LocalGlassRecordingSuppressed），
    // 录制层只留那层底色：dock 这时是收起的、面板也不会从这页打开，看不出差别，
    // 但 WebView 不再被重录进 GraphicsLayer —— 部分机型上那正是「进网页就不停闪屏」的来源。
    val glassRecordingSuppressed = remember { mutableStateOf(false) }
    val glassBackdrop = rememberLayerBackdrop {
        drawRect(glassBackdropColor)
        if (!glassSkipContent.value && !glassRecordingSuppressed.value) drawContent()
    }

    // 整个 App 自己在最底下铺一层 AppBackground。
    // 以前只有二级页（SubPage）铺这层色，tab 页面（课表/我的）是透明的，
    // 露出来的是窗口默认底色 #FAFAFA —— 中性白、不带蓝调，
    // 于是「我的页」和「从我的进子页」两张页面的灰看起来不一样。
    // 现在统一由这里铺底，两边取的是同一个色值。
    Box(
        Modifier
            .fillMaxSize()
            .background(AppBackground),
    ) {
        // 面板宿主下发给所有页面：任何页面想弹选择面板，都从这一处取（见 GlassSheet.kt）。
        // 同时下发「别录我」的开关：页面里有 WebView 时（导课页）自己打开它。
        CompositionLocalProvider(
            LocalGlassSheetHost provides glassSheet,
            LocalGlassRecordingSuppressed provides glassRecordingSuppressed,
        ) {
            // 玻璃面板的录制层必须包住「整棵 Scaffold」：选择面板会从二级页（上课时间、
            // 课程提醒）里打开，玻璃背后要透出的就是那张页面，而不是被 park 掉的 tab 内容。
            // dock 和面板自己留在这一层外面——它们都要采这份 backdrop，画在层里会采到自己。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(glassBackdrop),
            ) {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarState,
                            // Tab 页要躲开底部 dock；二级页要躲开悬浮操作按钮——课表管理页底部
                            // 是「创建新学期」黑胶囊，删除学期后的「已删除…」提示原来贴着底边，
                            // 正好把它盖住。二级页用 navigationBarsPadding 对齐按钮的基准线，
                            // 再留 76dp（按钮高约 50dp + 下边距 14dp）把提示抬到按钮上方。
                            modifier = Modifier.then(
                                if (hasSubPage) Modifier
                                    .navigationBarsPadding()
                                    .padding(bottom = 76.dp)
                                else Modifier.padding(bottom = 104.dp),
                            ),
                        ) { data ->
                            // 纯文字轻提示：不画卡片、不加底色和阴影，只留一行居中的灰字。
                            // 保留 SnackbarHost 只是复用它的显示时长和队列，视觉上尽量不打扰页面。
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 32.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = data.visuals.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    },
                ) { _ ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            // 子页盖上来时整块 tab 内容往左让 22%：位移在 graphicsLayer 上做，
                            // 不触发布局，每帧只改一个图层属性。
                            .graphicsLayer { translationX = tabShift.value * size.width }
                            // 二级页完全盖住之后才只测量不放置：不绘制、不接收触摸，
                            // 但组合一直保留，返回时状态还在、也不需要重新组合。
                            .then(if (tabParked) Modifier.parked() else Modifier)
                            // 移动中先摘掉 backdrop：这块 layer 每帧都要把整屏内容重录一次，
                            // 翻周时等于每帧多画一整屏（低分辨率实测 34ms → 18ms）。
                            // dock 这时退化成「白玻璃」，几乎看不出来；手一停就挂回去。
                            .layerBackdrop(glassBackdrop),
                    ) {
                        TabHost(
                            tabIndex = { tabIndex },
                            composedTabs = composedTabs,
                            warmingTab = warmingTab,
                            week = {
                                WeekScreen(
                                    vm = vm,
                                    onOpenSemester = { navController.navigate(ROUTE_SEMESTERS) },
                                    onEditCourse = { course ->
                                        navController.navigate(courseEditorRoute(course.id))
                                    },
                                    // 顶栏右侧「+」的三个入口：导航和导入起点状态留在 AppRoot，
                                    // 课表页只负责把菜单摆出来、把点击转回来。
                                    onOpenSchoolImport = openSchoolImport,
                                    onOpenAddCourse = { navController.navigate(ROUTE_ADD_COURSE) },
                                    onImportJson = {
                                        importJsonLauncher.launch(
                                            arrayOf("application/json", "text/plain", "application/octet-stream"),
                                        )
                                    },
                                )
                            },
                            mine = {
                                MineScreen(
                                    vm = vm,
                                    onOpenSemester = { navController.navigate(ROUTE_SEMESTERS) },
                                    // 这两个值以前各占一张二级页，现在是底部玻璃面板：
                                    // 改一个值不该让用户走「进页 → 保存 → 返回」三步。
                                    onOpenStartDate = {
                                        glassSheet.show { close ->
                                            StartDateSheet(
                                                semester = semester,
                                                onClose = close,
                                                onConfirm = {
                                                    vm.setStartDate(it)
                                                    close()
                                                },
                                            )
                                        }
                                    },
                                    onOpenWeeks = {
                                        glassSheet.show { close ->
                                            SemesterWeeksSheet(
                                                semester = semester,
                                                onClose = close,
                                                onConfirm = {
                                                    vm.setTotalWeeks(it)
                                                    close()
                                                },
                                            )
                                        }
                                    },
                                    onOpenNotifications = { navController.navigate(ROUTE_NOTIFICATIONS) },
                                    onOpenTimetable = { navController.navigate(ROUTE_TIMETABLE) },
                                    onOpenAbout = { navController.navigate(ROUTE_ABOUT) },
                                )
                            },
                        )
                    }

                    // 二级页仍然走导航栈，只是它的根是一张空页面，返回就回到常驻的 tab。
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_TABS,
                        modifier = Modifier.fillMaxSize(),
                        // 二级页统一走水平 push/pop：
                        // 子页从右边整屏滑入、盖住我的页；我的页同时被挤到左边（tab 页用 tabShift，
                        // 二级页叠二级页时用 exitTransition 让同样一段 22%），返回时两者一起倒放。
                        // 这里不淡入：子页一旦半透明，底下的我的页会透出来，看起来像两页叠在一起。
                        enterTransition = {
                            slideInHorizontally(
                                tween(SUB_PAGE_DURATION, easing = FastOutSlowInEasing),
                            ) { it }
                        },
                        exitTransition = {
                            if (initialState.destination.route == ROUTE_TABS) {
                                // 上一页是空根（tab 内容在 NavHost 外面），让位由 tab 层的 tabShift 负责。
                                ExitTransition.None
                            } else {
                                // 二级页叠二级页（学校选择页 → 搜索页 / 导课页）：上一页也要往左让 22%。
                                // 和新页同一时长、同一条曲线，视觉才是「被新页推着挤出屏幕」，
                                // 而不是老老实实站在原处被整屏盖住——那样只有新页在动，像换了个页面。
                                slideOutHorizontally(
                                    tween(SUB_PAGE_DURATION, easing = FastOutSlowInEasing),
                                ) { -(it * TAB_PARALLAX).toInt() }
                            }
                        },
                        popEnterTransition = {
                            if (targetState.destination.route == ROUTE_TABS) {
                                // 返回的是空根，同理交给 tab 层自己归位。
                                EnterTransition.None
                            } else {
                                // 返回时被压到左边的那一页再滑回来，和上层页滑出同时倒放。
                                slideInHorizontally(
                                    tween(SUB_PAGE_DURATION, easing = FastOutSlowInEasing),
                                ) { -(it * TAB_PARALLAX).toInt() }
                            }
                        },
                        popExitTransition = {
                            // 全程不透明滑出：一旦带 fadeOut，二级页半透明时下面的我的页会透出来。
                            slideOutHorizontally(
                                tween(SUB_PAGE_DURATION, easing = FastOutSlowInEasing),
                            ) { it }
                        },
                    ) {
                        composable(ROUTE_TABS) { /* 空根：tab 内容在 NavHost 外面常驻 */ }
                        subPage(ROUTE_SCHOOL_PICKER) {
                            SchoolPickerScreen(
                                onBack = { navController.popBackStack() },
                                // 搜索独立成子页：返回时回到学校列表，搜索框不挤占入口页。
                                onSearch = { navController.navigate(ROUTE_SCHOOL_SEARCH) },
                                // 选学校：导入页收起地址栏，直接进入该校教务页。
                                onPickSchool = { picked ->
                                    importSchool = picked
                                    navController.navigate(ROUTE_IMPORT)
                                },
                                // 自定义入口传 null：导入页保留地址栏、WebView 停在空白页，由用户自己输。
                                onCustom = {
                                    importSchool = null
                                    navController.navigate(ROUTE_IMPORT)
                                },
                            )
                        }
                        subPage(ROUTE_SCHOOL_SEARCH) {
                            SchoolSearchScreen(
                                onBack = { navController.popBackStack() },
                                onPickSchool = { picked ->
                                    importSchool = picked
                                    navController.navigate(ROUTE_IMPORT)
                                },
                            )
                        }
                        subPage(ROUTE_IMPORT) {
                            ImportScreen(
                                vm = vm,
                                school = importSchool,
                                onBack = { navController.popBackStack() },
                                // 导入完成直接落到周课表：清空二级页栈。tab 内容本来就常驻，
                                // 不用再导航一次，也就不会出现导入页「复活」的问题。
                                onImported = {
                                    navController.popBackStack(ROUTE_TABS, inclusive = false)
                                    selectTab(TAB_WEEK)
                                    // 空课表刚接上课：周历日期还是一次推算值，落地就问一句。
                                    if (importStartedEmpty) askStartDate = true
                                    importStartedEmpty = false
                                },
                            )
                        }
                        subPage(ROUTE_SEMESTERS) {
                            // 新建课表只建空课表（学年 + 学期），课程稍后手动添加或从课表页导入。
                            SemesterScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                        subPage(ROUTE_NOTIFICATIONS) {
                            NotificationSettingsScreen(vm) { navController.popBackStack() }
                        }
                        subPage(ROUTE_TIMETABLE) {
                            // 全 App 只有一套作息，入口直接落在编辑页，没有再套一层列表。
                            TimetableSettingsScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                        subPage(ROUTE_ADD_COURSE) {
                            AddCourseScreen(vm) { navController.popBackStack() }
                        }
                        composable(ROUTE_COURSE_EDITOR) { entry ->
                            // 编辑页只认 id；课被别处删掉时 id 找不到，页面按空表单兜底，返回即可。
                            val id = entry.arguments?.getString("courseId")?.toLongOrNull()
                            SubPage {
                                AddCourseScreen(vm, editingId = id) { navController.popBackStack() }
                            }
                        }
                        subPage(ROUTE_ABOUT) {
                            AboutScreen(
                                vm = vm,
                                onBack = { navController.popBackStack() },
                                onOpenChangelog = { navController.navigate(ROUTE_CHANGELOG) },
                            )
                        }
                        subPage(ROUTE_CHANGELOG) {
                            ChangelogScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }

        // dock 宽度按「三 tab 时代单个格子的宽度」反推：每格宽度保持不变，
        // 少一个 tab 就只让整条变窄，而不是把剩下两个图标拉开、水滴撑大。
        // 以后把今日页加回来时，TAB_COUNT 变回 3，宽度会自动恢复成原来的整条。
        //
        // 160dp 是两侧共留的边距（原来是 144dp）。dock 高度缩到 56 之后，
        // 如果宽度不动，两个格子会显得又宽又扁、图标像是被摊开贴在一条长条上。
        // 加大这 16dp 让整条收窄约 11dp（390dp 屏上 166dp → 156dp），
        // 单格 74dp 仍宽于 48dp 的按钮，胶囊的圆头也还站得住。
        val dockWidth = with(LocalConfiguration.current) {
            ((screenWidthDp.dp - 160.dp - 8.dp) / 3f) * TAB_COUNT.toFloat() + 8.dp
        }

        // dock 常驻组合、显隐只用 offset 平移（布局阶段，不建绘制层）。
        // 之前用 AnimatedVisibility + fadeIn/slideInVertically，二者都走 graphicsLayer，
        // 会建离屏合成层 —— 玻璃阴影首帧按矩形画、呈方角，随后弹回圆角，就是「闪一下」的根因
        // （和回到本周胶囊同源）。这里保留组合、把整条推到屏幕下沿外来隐藏。
        val dockSlide by animateFloatAsState(
            // 只跟 dockVisible 走：dock 与二级页永不同框，玻璃下面永远是 tab 页内容。
            targetValue = if (dockVisible) 0f else 1f,
            animationSpec = tween(
                // 进二级页瞬间收起（原来的 exit 也是 None：淡出期间玻璃仍会折射入场的二级页文字）；
                // 返回时等二级页退干净后由 dockVisible 触发滑入，220ms 对齐原 slideInVertically。
                durationMillis = if (dockVisible) 220 else 0,
                easing = FastOutSlowInEasing,
            ),
            label = "dockSlide",
        )
        // 直接使用 Kyant0/AndroidLiquidGlass 官方示例的 LiquidBottomTabs 组件源码，
        // 不是自己用 Modifier 拼的毛玻璃。
        //
        // dock 本体：两侧不再挂任何按钮——切周回到课表左上角标题，
        // 导入移到课表右上角「更多」右边。外层不再为侧边按钮预留空间，
        // dock 宽度就是它自己，位置仍是屏幕正中。
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .width(dockWidth)
                .navigationBarsPadding()
                // 和 DOCK_HEIGHT 一起定义在 DockMetrics：周课表要靠这两个数把内容停在 dock 上沿。
                .padding(bottom = DOCK_BOTTOM_MARGIN)
                // slide=1 时整条滑到屏幕下沿外；slide=0 就位。平移全程不建绘制层，
                // 玻璃阴影的圆角不会因合成而闪一下。
                .offset(y = DOCK_HIDDEN_SHIFT * dockSlide),
        ) {
            LiquidBottomTabs(
                selectedTabIndex = { tabIndex },
                onTabSelected = selectTab,
                backdrop = glassBackdrop,
                tabsCount = TAB_COUNT,
            ) {
                repeat(TAB_COUNT) { index ->
                    LiquidBottomTab(onClick = { selectTab(index) }) {
                        NavIcon(
                            outlinedIcon = if (index == TAB_WEEK) Icons.Outlined.ViewWeek else Icons.Outlined.Person,
                            filledIcon = if (index == TAB_WEEK) Icons.Filled.ViewWeek else Icons.Filled.Person,
                            label = if (index == TAB_WEEK) "本周" else "我的",
                        )
                    }
                }
            }
        }

        // 选择面板画在最上层：dock 之后、对话框之前。没有面板时它什么都不组合，
        // 也不会挡住任何触摸。
        GlassSheetOverlay(host = glassSheet, backdrop = glassBackdrop)

        // 确认弹窗和选择面板共用同一份 backdrop，所以必须画在录制层**外面**的同一层。
        // 它不再是独立 Dialog 窗口——那样拿不到真实 backdrop，玻璃会比面板透得多。
        AppDialogOverlay(backdrop = glassBackdrop)

        // 空课表导入后的开学日期提醒。放在 dock 外面的一层，盖住整个页面；
        // 两个按钮都只是关掉它，不写任何数据——日期对不对由用户自己决定。
        // 全 App 的提示都用同一张卡（AppConfirmDialog），不再单独维护一种对话框样式。
        val promptedStartDate = semester?.startDate
        if (askStartDate && promptedStartDate != null) {
            AppConfirmDialog(
                title = "开学日期对一下",
                icon = Icons.Outlined.DateRange,
                onDismiss = { askStartDate = false },
                primaryLabel = "去修改",
                onPrimary = {
                    askStartDate = false
                    glassSheet.show { close ->
                        StartDateSheet(
                            semester = semester,
                            onClose = close,
                            onConfirm = {
                                vm.setStartDate(it)
                                close()
                            },
                        )
                    }
                },
                secondaryLabel = "不用了",
                onSecondary = { askStartDate = false },
            ) {
                Text(
                    text = "教务页面只有周次、没有具体日期，导入时按第 1 周的周一 = " +
                        "${promptedStartDate.monthValue}月${promptedStartDate.dayOfMonth}日 推算。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "如果和实际开学日差几天，课表里每一周的日期都会跟着偏，趁现在改最省事。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * 两个 tab 的容器。选中项通过 lambda 延迟读取，让「换 tab」引起的失效只发生在这个
 * 小容器里 —— 否则 AppRoot 整个函数体（Scaffold、NavHost、dock）都要跟着重组一遍。
 *
 * 两个页面从启动起就一直放在这里，谁被选中只是 alpha / 层级不同，没有组合与销毁。
 */
@Composable
private fun TabHost(
    tabIndex: () -> Int,
    composedTabs: Set<Int>,
    warmingTab: Int,
    week: @Composable () -> Unit,
    mine: @Composable () -> Unit,
) {
    val selected = tabIndex()
    Box(Modifier.fillMaxSize()) {
        TabSlot(
            composed = composedTabs.contains(TAB_WEEK),
            visible = selected == TAB_WEEK,
            warming = warmingTab == TAB_WEEK,
            content = week,
        )
        TabSlot(
            composed = composedTabs.contains(TAB_MINE),
            visible = selected == TAB_MINE,
            warming = warmingTab == TAB_MINE,
            content = mine,
        )
    }
}

/**
 * 一个 tab 的槽位。没选中的页继续留在组合里，但只测量不放置：
 * 不绘制、不接收触摸，滚动位置与翻到第几周这些状态全都留着，切回来不用重建。
 *
 * `warming` 只用于启动那一两帧：正常放置、正常绘制，但整层 alpha=0 并且压在最底下，
 * 屏幕上什么都看不到，却把这一页「第一次布局 + 第一次画文字」的钱先付掉了。
 */
@Composable
private fun TabSlot(
    composed: Boolean,
    visible: Boolean,
    warming: Boolean,
    content: @Composable () -> Unit,
) {
    if (!composed) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                when {
                    visible -> Modifier
                    warming -> Modifier
                        .zIndex(-1f)
                        .graphicsLayer { alpha = 0f }
                        // 看不见的预热页必须拦掉所有触摸：它在最底层，当前页空白处
                        // 没有可命中节点时事件会穿过来，用户等于隔空点了预热页。
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        }
                    else -> Modifier.parked()
                },
            ),
    ) {
        // 把「是否在前台」传给页面内容：后台页可据此冻结重量级刷新，
        // 等用户切回来那一帧再一次性应用，避免我的页点开关时后台课表全量重算。
        CompositionLocalProvider(LocalTabVisible provides (visible || warming)) {
            content()
        }
    }
}

/**
 * 只测量、不放置：内容继续参与组合与测量（状态不丢），但父布局里尺寸为 0 ——
 * 既不绘制也不参与命中测试，等于「隐形但活着」。
 */
private fun Modifier.parked(): Modifier = layout { measurable, constraints ->
    measurable.measure(constraints)
    layout(0, 0) { }
}

@Composable
private fun NavIcon(
    outlinedIcon: ImageVector,
    filledIcon: ImageVector,
    label: String,
) {
    // 两份 content 会被画两遍：外层是常态描边黑，内层是只在水滴里可见的采样层。
    // 采样层整层被 tint 成纯黑，所以填充图标只需换形态，颜色交给组件处理。
    val icon = if (LocalLiquidBottomTabDropLayer.current) filledIcon else outlinedIcon
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(21.dp),
            tint = DockInk,
        )
        Text(
            text = label,
            style = TextStyle(
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = DockInk,
            maxLines = 1,
        )
    }
}
