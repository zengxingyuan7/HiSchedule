package com.hischedule.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hischedule.app.glass.LiquidBottomTab
import com.hischedule.app.glass.LiquidBottomTabs
import com.hischedule.app.glass.LocalLiquidBottomTabCoverage
import com.hischedule.app.glass.LocalLiquidBottomTabPressProgress
import com.hischedule.app.glass.WaterDropTint
import com.hischedule.app.scraper.ImportScreen
import com.hischedule.app.ui.components.PromptCard
import com.hischedule.app.ui.course.AddCourseScreen
import com.hischedule.app.ui.home.HomeScreen
import com.hischedule.app.ui.semester.SemesterScreen
import com.hischedule.app.ui.settings.AboutScreen
import com.hischedule.app.ui.settings.NotificationSettingsScreen
import com.hischedule.app.ui.settings.ScheduleTemplateEditorScreen
import com.hischedule.app.ui.settings.ScheduleTemplateScreen
import com.hischedule.app.ui.settings.SettingsScreen
import com.hischedule.app.ui.settings.SemesterWeeksScreen
import com.hischedule.app.ui.settings.StartDateScreen
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.DockIdleIcon
import com.hischedule.app.ui.theme.DockInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.week.WeekScreen
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** 二级页导航栈的根：本身不画任何东西，tab 页面由常驻容器负责。 */
private const val ROUTE_TABS = "tabs"
private const val ROUTE_IMPORT = "import"
private const val ROUTE_SEMESTERS = "semesters"
private const val ROUTE_NOTIFICATIONS = "notifications"
private const val ROUTE_TEMPLATES = "scheduleTemplates"
private const val ROUTE_TEMPLATE_EDITOR = "scheduleTemplate/{templateId}"
private const val ROUTE_START_DATE = "startDate"
private const val ROUTE_SEMESTER_WEEKS = "semesterWeeks"
private const val ROUTE_ADD_COURSE = "addCourse"
private const val ROUTE_COURSE_EDITOR = "courseEditor/{courseId}"
private const val ROUTE_ABOUT = "about"

private const val TAB_HOME = 0
private const val TAB_WEEK = 1
private const val TAB_SETTINGS = 2
private const val TAB_COUNT = 3

private fun templateEditorRoute(id: String?) = "scheduleTemplate/${id ?: "new"}"

/** 修改课程：只带 id 过去，编辑页自己从课程流里取当前值。 */
private fun courseEditorRoute(id: Long) = "courseEditor/$id"

@Composable
fun AppRoot(vm: ScheduleViewModel) {
    val navController = rememberNavController()
    // 路由以 NavController 的真实回退栈为准；停在 ROUTE_TABS 就是普通的 tab 页。
    val backStackEntry by navController.currentBackStackEntryAsState()
    val subRoute = backStackEntry?.destination?.route?.takeIf { it != ROUTE_TABS }
    val hasSubPage = subRoute != null

    // 当前 tab 只存在一个 Int 里，不再走导航栈：切 tab 只是换显示对象，
    // 页面不会被销毁重建，所以没有整页重新组合的开销。
    var tabIndex by rememberSaveable { mutableIntStateOf(TAB_HOME) }
    // 已经进入过组合的 tab。放进快照状态：切 tab 时和 tabIndex 一起写，同一帧生效。
    // 周课表从第一帧起就参与组合与绘制（alpha=0，看不见），因为它是冷启动后最可能被
    // 点开的一页：让它在启动那一帧里把「首次布局 + 首次绘制文字」的成本一起付掉，
    // 用户点进来时就只剩一次很轻的显示切换。付在启动里比付在点击里便宜得多。
    var composedTabs by remember { mutableStateOf(setOf(TAB_HOME, TAB_WEEK)) }
    var warmingTab by remember { mutableIntStateOf(TAB_WEEK) }

    // 空课表导入完要提醒一次开学日期：
    // 教务页面只有「第几周」，没有具体日期，落库的开学日是解析时按「第一学期 9 月 1 日 /
    // 第二学期 2 月 1 日」推出来的。只要和真实开学日差一天，课表里每一周的日期都会跟着偏。
    // 只在「导入前课表是空的」这一种情况下问，老用户重新导一次课不再被打扰。
    var importStartedEmpty by remember { mutableStateOf(false) }
    var askStartDate by remember { mutableStateOf(false) }
    val semester by vm.currentSemester.collectAsState(initial = null)
    // 切 tab 只写两个状态：选中的 Int + 需要组合的 tab 集合。两者在一次事件里改完，
    // 同一帧就生效，点下去不会出现「先空白一帧再出现内容」。
    // 启动时预热的那一页不要收回 parked：alpha=0 的层在静止时不重绘，没有持续成本，
    // 却保住了「绘制结果」——用户第一次点 tab 时从 alpha=0 变 alpha=1，只是改个图层属性，
    // 不用重新画整页课表（收回 parked 再恢复就得重画一次，真机实测多出 ~300ms 的单帧）。
    // 第一次 selectTab 时统一收回。
    val selectTab: (Int) -> Unit = { index ->
        tabIndex = index
        warmingTab = -1
        if (index !in composedTabs) composedTabs = composedTabs + index
    }

    val snackbarState = remember { SnackbarHostState() }
    val message by vm.messages.collectAsState(initial = null)

    LaunchedEffect(message) {
        message?.let { snackbarState.showSnackbar(it) }
    }

    // dock 的出现时机单独用一份状态控制，不能再直接跟 hasSubPage 走。
    // 玻璃是半透明的，只要它和二级页同框，就会把二级页的文字折射进胶囊里：
    // 打开二级页时 dock 若是淡出，那 100 多毫秒里新页面的文字全透出来；
    // 返回时同理，二级页还没退干净 dock 就开始淡入，透出来的还是它的字。
    // 所以：进二级页立刻收起（不放退场动画），返回则等二级页收完再淡入。
    val context = LocalContext.current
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
            // popExit 是「160ms 淡出 + 220ms 下滑」，等二级页淡到看不见了再让 dock 出现。
            kotlinx.coroutines.delay((200f * animationScale).toLong().coerceAtLeast(1L))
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
    // 切 tab 的瞬间置位，等水滴动画（spring stiffness=300 ≈ 400ms 收敛）落定再恢复。
    // 启动的第一帧不算：那会儿还没有切换可言，别把开屏的玻璃白白变哑 400ms。
    val firstComposition = remember { mutableStateOf(true) }
    LaunchedEffect(tabIndex) {
        if (firstComposition.value) {
            firstComposition.value = false
            return@LaunchedEffect
        }
        glassSkipContent.value = true
        kotlinx.coroutines.delay(400)
        glassSkipContent.value = false
    }
    val glassBackdrop = rememberLayerBackdrop {
        drawRect(AppBackground)
        if (!glassSkipContent.value) drawContent()
    }

    Box(Modifier.fillMaxSize()) {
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
                    modifier = Modifier
                        .then(
                            if (hasSubPage) Modifier
                                .navigationBarsPadding()
                                .padding(bottom = 76.dp)
                            else Modifier.padding(bottom = 104.dp)
                        ),
                ) { data ->
                    // 提示条和 PromptCard（开学日提醒、空课表提示）是同一套浮层语言：
                    // 纯白底、22dp 圆角、3dp 轻阴影。Material 默认 Snackbar 的灰蓝色 tonal
                    // 底和这套全白卡片系统完全对不上，所以不直接用 Snackbar 组件，
                    // 自己用 Surface 拼一张同款小卡片。消息都没有动作按钮，只画正文即可。
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.White,
                            shadowElevation = 3.dp,
                        ) {
                            Text(
                                text = data.visuals.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            )
                        }
                    }
                }
            },
        ) { _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // 二级页打开时整块 tab 内容只测量不放置：不绘制、不接收触摸，
                    // 但组合一直保留，返回时状态还在、也不需要重新组合。
                    .then(if (hasSubPage) Modifier.parked() else Modifier)
                    // 移动中先摘掉 backdrop：这块 layer 每帧都要把整屏内容重录一次，
                    // 翻周时等于每帧多画一整屏（低分辨率实测 34ms → 18ms）。
                    // dock 这时退化成「白玻璃」，几乎看不出来；手一停就挂回去。
                    .layerBackdrop(glassBackdrop),
            ) {
                TabHost(
                    tabIndex = { tabIndex },
                    composedTabs = composedTabs,
                    warmingTab = warmingTab,
                    home = {
                        // 首页的课程行只是摘要：点它不弹详情卡，改课去周课表里点。
                        HomeScreen(vm = vm)
                    },
                    week = {
                        WeekScreen(
                            vm = vm,
                            onImport = {
                                // 记下「这次导入之前有没有课」：导入完成后据此决定要不要问开学日期。
                                importStartedEmpty = vm.courses.value.isEmpty()
                                navController.navigate(ROUTE_IMPORT)
                            },
                            onOpenSemester = { navController.navigate(ROUTE_SEMESTERS) },
                            onOpenAddCourse = { navController.navigate(ROUTE_ADD_COURSE) },
                            onEditCourse = { course ->
                                navController.navigate(courseEditorRoute(course.id))
                            },
                        )
                    },
                    settings = {
                        SettingsScreen(
                            vm = vm,
                            onOpenSemester = { navController.navigate(ROUTE_SEMESTERS) },
                            onOpenStartDate = { navController.navigate(ROUTE_START_DATE) },
                            onOpenWeeks = { navController.navigate(ROUTE_SEMESTER_WEEKS) },
                            onOpenNotifications = { navController.navigate(ROUTE_NOTIFICATIONS) },
                            onOpenTemplates = { navController.navigate(ROUTE_TEMPLATES) },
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
                // 二级页统一走水平 push/pop（iOS 设置页那种）：
                // 新页从右滑入、旧页向左退一段视差，返回时反向。
                // 原来旧页是「原地淡出」，新页滑入的 140–280ms 里两页叠在同一位置，
                // 这就是之前看到的「两个页面短暂重叠」。
                enterTransition = {
                    slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it } +
                        fadeIn(tween(200))
                },
                exitTransition = {
                    slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 5 } +
                        fadeOut(tween(160))
                },
                popEnterTransition = {
                    // 返回时导航库会把「返回到的页」画在「正在退出的页」上层，
                    // 如果还用 -it/5 视差，设置页动画一开始就直接盖在二级页上
                    // （表现为「二级页还没消失，设置页已经显示出来」）。
                    // 改成从完整屏幕左侧外滑入，两页像推挤一样交换，不会凭空压上来。
                    slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it }
                },
                popExitTransition = {
                    // 全程不透明滑出：一旦带 fadeOut，二级页半透明时下面的设置页会透出来。
                    slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { it }
                },
            ) {
                composable(ROUTE_TABS) { /* 空根：tab 内容在 NavHost 外面常驻 */ }
                composable(ROUTE_IMPORT) {
                    ImportScreen(
                        vm = vm,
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
                composable(ROUTE_SEMESTERS) {
                    // 创建新学期只建空课表（学年 + 学期），课程稍后手动添加或从课表页导入。
                    SemesterScreen(vm = vm, onBack = { navController.popBackStack() })
                }
                composable(ROUTE_NOTIFICATIONS) {
                    NotificationSettingsScreen(vm) { navController.popBackStack() }
                }
                composable(ROUTE_TEMPLATES) {
                    ScheduleTemplateScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() },
                        onCreate = { navController.navigate(templateEditorRoute(null)) },
                        onEdit = { id -> navController.navigate(templateEditorRoute(id)) },
                    )
                }
                composable(ROUTE_TEMPLATE_EDITOR) { entry ->
                    val raw = entry.arguments?.getString("templateId")
                    ScheduleTemplateEditorScreen(
                        vm = vm,
                        templateId = raw?.takeIf { it != "new" },
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(ROUTE_START_DATE) {
                    StartDateScreen(vm) { navController.popBackStack() }
                }
                composable(ROUTE_SEMESTER_WEEKS) {
                    SemesterWeeksScreen(vm) { navController.popBackStack() }
                }
                composable(ROUTE_ADD_COURSE) {
                    AddCourseScreen(vm) { navController.popBackStack() }
                }
                composable(ROUTE_COURSE_EDITOR) { entry ->
                    // 编辑页只认 id；课被别处删掉时 id 找不到，页面按空表单兜底，返回即可。
                    val id = entry.arguments?.getString("courseId")?.toLongOrNull()
                    AddCourseScreen(vm, editingId = id) { navController.popBackStack() }
                }
                composable(ROUTE_ABOUT) {
                    AboutScreen(
                        vm = vm,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }

        // 直接使用 Kyant0/AndroidLiquidGlass 官方示例的 LiquidBottomTabs 组件源码，
        // 不是自己用 Modifier 拼的毛玻璃。
        AnimatedVisibility(
            // 只跟 dockVisible 走：dock 与二级页永不同框，玻璃下面永远是 tab 页内容。
            visible = dockVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
            // 退场不做动画：淡出期间玻璃仍在绘制，会把正在入场的二级页文字折射出来。
            exit = ExitTransition.None,
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 72.dp)
                    .navigationBarsPadding()
                    // 和 DOCK_HEIGHT 一起定义在 DockMetrics：周课表要靠这两个数把内容停在 dock 上沿。
                    .padding(bottom = DOCK_BOTTOM_MARGIN)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                LiquidBottomTabs(
                    selectedTabIndex = { tabIndex },
                    onTabSelected = selectTab,
                    backdrop = glassBackdrop,
                    tabsCount = TAB_COUNT,
                    accentColor = DockInk,
                ) {
                    repeat(TAB_COUNT) { index ->
                        LiquidBottomTab(onClick = { selectTab(index) }) {
                            NavIcon(
                                icon = when (index) {
                                    TAB_HOME -> Icons.Filled.Home
                                    TAB_WEEK -> Icons.Filled.CalendarMonth
                                    else -> Icons.Filled.Settings
                                },
                                label = when (index) {
                                    TAB_HOME -> "主页"
                                    TAB_WEEK -> "课表"
                                    else -> "设置"
                                },
                            )
                        }
                    }
                }
            }
        }

        // 空课表导入后的开学日期提醒。放在 dock 外面的一层，盖住整个页面；
        // 两个按钮都只是关掉它，不写任何数据——日期对不对由用户自己决定。
        // 样式与空课表的提示卡共用 PromptCard，不另起一套对话框。
        val promptedStartDate = semester?.startDate
        if (askStartDate && promptedStartDate != null) {
            Dialog(
                onDismissRequest = { askStartDate = false },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    PromptCard(
                        modifier = Modifier
                            .padding(horizontal = 32.dp)
                            .widthIn(max = 360.dp)
                            .fillMaxWidth(),
                        icon = Icons.Outlined.DateRange,
                        title = "开学日期对一下",
                        primaryLabel = "去修改",
                        onPrimary = {
                            askStartDate = false
                            navController.navigate(ROUTE_START_DATE)
                        },
                        secondaryLabel = "不用了",
                        onSecondary = { askStartDate = false },
                    ) {
                        Text(
                            text = "教务页面只有周次、没有具体日期，导入时按第 1 周的周一 = " +
                                "${promptedStartDate.monthValue}月${promptedStartDate.dayOfMonth}日 推算。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "如果和实际开学日差几天，课表里每一周的日期都会跟着偏，趁现在改最省事。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 三个 tab 的容器。选中项通过 lambda 延迟读取，让「换 tab」引起的失效只发生在这个
 * 小容器里 —— 否则 AppRoot 整个函数体（Scaffold、NavHost、dock）都要跟着重组一遍。
 *
 * 三个页面从启动起就一直放在这里，谁被选中只是 alpha / 层级不同，没有组合与销毁。
 */
@Composable
private fun TabHost(
    tabIndex: () -> Int,
    composedTabs: Set<Int>,
    warmingTab: Int,
    home: @Composable () -> Unit,
    week: @Composable () -> Unit,
    settings: @Composable () -> Unit,
) {
    val selected = tabIndex()
    Box(Modifier.fillMaxSize()) {
        TabSlot(
            composed = composedTabs.contains(TAB_HOME),
            visible = selected == TAB_HOME,
            warming = warmingTab == TAB_HOME,
            content = home,
        )
        TabSlot(
            composed = composedTabs.contains(TAB_WEEK),
            visible = selected == TAB_WEEK,
            warming = warmingTab == TAB_WEEK,
            content = week,
        )
        TabSlot(
            composed = composedTabs.contains(TAB_SETTINGS),
            visible = selected == TAB_SETTINGS,
            warming = warmingTab == TAB_SETTINGS,
            content = settings,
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
                        // 看不见的预热页必须拦掉所有触摸：它在最底层，首页空白处
                        // 没有可命中节点时事件会穿过来，用户等于隔空点了课表。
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
        content()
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
    icon: ImageVector,
    label: String,
) {
    val press = LocalLiquidBottomTabPressProgress.current
    val coverage = LocalLiquidBottomTabCoverage.current
    // 常态色固定是中性灰，不再看「是否选中」。
    // 选中感完全交给「被水滴盖住多少」：水滴一离开图标就立刻变灰，
    // 而不是等页面切换、tab 索引更新之后才变。
    // 按压压暗也只作用在被水滴压住的格子：乘上本格覆盖率，
    // 否则按住任意位置三个图标一起变深（用户反馈）。
    val idleTint = lerp(DockIdleIcon, Color(0xFF4A5058), press() * coverage() * 0.6f)
    // 图标和文字都画两遍：一遍常态灰，一遍纯黑，后者只保留「落在水滴里」的部分。
    // 这样水滴滑过来时，被盖住的一半变黑、露在外面的一半仍是灰的，
    // 而不是整块跟着选中状态一起变色。
    val textStyle = TextStyle(
        fontSize = 10.sp,
        lineHeight = 11.sp,
        fontWeight = FontWeight.Medium,
    )
    WaterDropTint(
        outside = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(24.dp),
                    tint = idleTint,
                )
                Text(
                    text = label,
                    style = textStyle,
                    color = idleTint,
                    maxLines = 1,
                )
            }
        },
        inDrop = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = DockInk,
                )
                Text(
                    text = label,
                    style = textStyle,
                    color = DockInk,
                    maxLines = 1,
                )
            }
        },
    )
}
