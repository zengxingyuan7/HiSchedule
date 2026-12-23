package com.hischedule.app.ui

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kyant.backdrop.catalog.components.LiquidBottomTab
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import com.hischedule.app.data.NavStateStore
import com.hischedule.app.data.SettingsDataStore
import com.hischedule.app.scraper.JwAccountLogout
import com.hischedule.app.scraper.JwAutoImportFlow
import com.hischedule.app.scraper.JwImportFlow
import com.hischedule.app.scraper.JwLoginScreen
import com.hischedule.app.scraper.JwRefreshFlow
import com.hischedule.app.scraper.JwSchool
import com.hischedule.app.scraper.JwSchools
import com.hischedule.app.ui.components.CreateSemesterSheet
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.AppLayout
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.LocalAppWindowHeight
import com.hischedule.app.ui.design.LocalAppWindowWidth
import com.hischedule.app.ui.design.LocalIsLandscape
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.components.GlassSheetHost
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.AppDialogOverlay
import com.hischedule.app.ui.components.GlassSheetOverlay
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.LocalPopupMenuHost
import com.hischedule.app.ui.components.PopupMenuHost
import com.hischedule.app.ui.components.PopupMenuOverlay
import com.hischedule.app.ui.course.AddCourseScreen
import com.hischedule.app.ui.course.CourseManageScreen
import com.hischedule.app.ui.emptyroom.EmptyRoomScreen
import com.hischedule.app.ui.exam.ExamScreen
import com.hischedule.app.ui.grade.GradeScreen
import com.hischedule.app.ui.semester.SemesterScreen
import com.hischedule.app.ui.settings.AboutScreen
import com.hischedule.app.ui.settings.BackupScreen
import com.hischedule.app.ui.settings.ChangelogScreen
import com.hischedule.app.ui.settings.JwAccountStateCache
import com.hischedule.app.ui.settings.LicenseDoc
import com.hischedule.app.ui.settings.LicenseScreen
import com.hischedule.app.ui.settings.LicenseTextScreen
import com.hischedule.app.ui.settings.TimetableSettingsScreen
import com.hischedule.app.ui.settings.MineScreen
import com.hischedule.app.ui.settings.StudentAccountScreen
import com.hischedule.app.ui.settings.SemesterWeeksSheet
import com.hischedule.app.ui.settings.StartDateSheet
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.WarningInk
import com.hischedule.app.ui.design.DialogNote
import com.hischedule.app.MainActivity
import com.hischedule.app.ShortcutTarget
import com.hischedule.app.domain.BACKUP_MAX_BYTES
import com.hischedule.app.ui.today.TodayScreen
import com.hischedule.app.ui.week.WeekScreen
import com.hischedule.app.ui.welcome.WelcomeScreen
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** 二级页导航栈的根：本身不画任何东西，tab 页面由常驻容器负责。 */
private const val ROUTE_TABS = "tabs"
/** 教务登录页：App 级独立页面，认证成功后按来源回跳；不导课。 */
private const val ROUTE_LOGIN = "login"
/** 学生账号页：已登录（在线 / 离线）时点「我的」第一张卡进入。 */
private const val ROUTE_ACCOUNT = "account"
private const val ROUTE_SEMESTERS = "semesters"
private const val ROUTE_TIMETABLE = "timetableSettings"
private const val ROUTE_ADD_COURSE = "addCourse"
/** 画布排课：长按课表空白格拖出的那一段，直接带着时段进新建课程。 */
private const val ROUTE_ADD_COURSE_AT = "addCourseAt/{day}/{start}/{end}/{week}"
private const val ROUTE_COURSE_MANAGE = "courseManage"
/** 课程管理进来的编辑页：整门课的全部时段都铺开（课程卡片只读，不再有「只看一段」的入口）。 */
private const val ROUTE_COURSE_EDITOR_ALL = "courseEditorAll/{courseId}"
private const val ROUTE_ABOUT = "about"
private const val ROUTE_BACKUP = "backup"
/** 今日页右上角的两颗按钮：考试 / 成绩，都是只读的教务数据页。 */
private const val ROUTE_EXAMS = "exams"
private const val ROUTE_GRADES = "grades"
/** 空教室：按周次 / 星期 / 节次问教务「哪间教室这几节没人用」。 */
private const val ROUTE_EMPTY_ROOMS = "emptyRooms"
private const val ROUTE_CHANGELOG = "changelog"
private const val ROUTE_LICENSES = "licenses"

/** 许可证正文页：只带一个许可标识（gpl-3.0 / apache-2.0 / mit），正文从 assets 读。 */
private const val ROUTE_LICENSE_TEXT = "license/{doc}"

/**
 * 冷启动可以照原样恢复的二级页。
 *
 * 只留「回到这一页还有意义」的只读页。加课 / 课程编辑这些半路表单不恢复：
 * 隔了几小时再打开，落在半填的表单上比落在 tab 上更没有道理。
 */
private val RESTORABLE_ROUTES = setOf(
    ROUTE_ABOUT,
    ROUTE_CHANGELOG,
    ROUTE_LICENSES,
    ROUTE_TIMETABLE,
    ROUTE_SEMESTERS,
    ROUTE_COURSE_MANAGE,
    ROUTE_EXAMS,
    ROUTE_GRADES,
    ROUTE_EMPTY_ROOMS,
)

/** 落点按哪个路由记：许可正文归到许可列表（正文页本身带参数，记下来没法原样回去）。 */
private fun persistedRouteOf(route: String): String? = when (route) {
    in RESTORABLE_ROUTES -> route
    ROUTE_LICENSE_TEXT -> ROUTE_LICENSES
    else -> null
}

/** tab 序号。今日在最左，是打开软件的第一屏。 */
private const val TAB_TODAY = 0
private const val TAB_WEEK = 1
private const val TAB_MINE = 2
private const val TAB_COUNT = 3

/**
 * 某个 tab 槽位当前是否在前台（含启动预热）。
 *
 * 下发的是**稳定对象**而不是 Boolean：compositionLocal 值一变，读它的整页组合作用域
 * 当场标脏——从今日页切走的那一帧，今日页就得把 buildSlots 这一套重算一遍再往下传，
 * 点 tab 的响应就这么被拖慢。改成对象后，切 tab 只改对象里的 [visible]：
 * 需要停表的副作用用 snapshotFlow 监听它即可，页面组合本身不失效。
 */
@Stable
class TabVisibleState(initialVisible: Boolean) {
    var visible: Boolean by mutableStateOf(initialVisible)
}
/**
 * 页面读 [LocalTabVisible] 拿到自己的 [TabVisibleState]。默认 true：脱离 TabHost
 * 单独显示时（预览等）按正常可见处理。
 */
val LocalTabVisible = compositionLocalOf { TabVisibleState(true) }

/** 二级页进出的统一时长：子页滑入/滑出、tab 层让位/归位共用，两段动画才咬得准。 */
private const val SUB_PAGE_DURATION = 320

/** 首启欢迎页退场衔接：欢迎页淡出后，底层 App 淡入上浮接上的时长。 */
private const val OPEN_REVEAL_DURATION = 300

/** 从登录页返回欢迎页：登录页整层淡出下沉、欢迎页整页淡入的时长（对称于进入衔接）。 */
private const val BACK_TO_WELCOME_DURATION = 240

/** 页面入场时的上浮距离（dp）：一小段就够，只做「轻轻落位」而不是整屏位移。 */
private const val OPEN_REVEAL_RISE_DP = 14f

/**
 * 子页盖上来时 tab 内容让出的屏宽比例。
 *
 * 只让 22%：子页 320ms 走完一整屏，我的页同一时长只走两成，速度差就是「被挤压」的手感；
 * 让得太多会变成两页并排，反而像翻页器。
 */
private const val TAB_PARALLAX = 0.22f

/**
 * 读到上限就停：返回 `null` 表示超限（调用方按「不是课表备份」提示）。
 *
 * 不用 `readBytes()`——它是「有多少读多少」，十几 MB 的视频照样会全进堆里；
 * 也不信 `InputStream.available()` / provider 报的 `length()`，那些在网盘、
 * 剪贴板、部分云服务里常年是 -1 或假值。唯一可靠的办法是自己数。
 */
private fun readCappedUtf8(stream: java.io.InputStream, maxBytes: Long): String? {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0L
    while (true) {
        val n = stream.read(buffer)
        if (n < 0) break
        total += n
        if (total > maxBytes) return null
        out.write(buffer, 0, n)
    }
    return out.toString(Charsets.UTF_8.name())
}


/**
 * 导航时间闸门：push 与 pop 共用同一套「多久之内只放行一次」。
 *
 * 快速连点同一入口由 `launchSingleTop` 拦（栈顶已是该页就不压栈）。但两根手指几乎同时
 * 点「考试」和「成绩」时，两次 navigate 的 route 不同，singleTop 管不着；而 tab 层的
 * 输入锁要等 `dockVisible` 重组才生效，同帧的第二下赶在重组前就进来了。
 * 这道闸门按时间挡：一次成功导航后的极短窗口内不再放行第二次，专治同帧双击。
 *
 * 返回侧同样要用它（见 [NAV_BACK_GUARD_MS]）：子页滑出要 320ms，这期间返回键还在原位，
 * 连点两下会一次退两级——第二下落在刚露出来的上一页返回键上。
 *
 * 窗口取值有讲究：够拦同帧/紧邻帧的第二下，又不误伤「进关于页 → 看清后再点更新日志」
 * 这种正常连续导航（那要几百毫秒）。
 */
private class NavigateThrottle(private val windowMs: Long) {
    private var lastAt = 0L

    fun tryAcquire(now: Long = SystemClock.uptimeMillis()): Boolean {
        if (now - lastAt < windowMs) return false
        lastAt = now
        return true
    }
}

/** 两次二级页 push 之间的最小间隔。见 [NavigateThrottle]。 */
private const val NAV_PUSH_GUARD_MS = 150L

/**
 * 两次「返回」之间的最小间隔：略大于二级页滑出的 320ms。
 *
 * 短于它时第二下按在正在移动的画面上——用户本来就看不清自己退到了哪；
 * 长于它则会误吞「返回上一页、看清后马上又点进去」这种正常操作。
 */
private const val NAV_BACK_GUARD_MS = 360L

/**
 * 转场期给底层 tab 层用的触摸锁：在 Initial pass（父先子后）把 down 吃掉。
 *
 * 子按钮的 `clickable` 在 Main pass 用 `awaitFirstDown(requireUnconsumed = true)` 取 down，
 * 父层在 Initial pass 先 consume 掉，它就拿不到未消费的 down，点击不触发。用默认 Main
 * pass 不行——那里子先父后，子按钮早就抢先把 down 消费并触发了。
 *
 * 只挂在被盖住的 tab 层：它和 NavHost 是兄弟节点，子页的触摸走不到这把锁，不会被误伤。
 */
private fun Modifier.swallowTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/** 课程管理里点一门课：只带 id，编辑页会把整门课的全部时段都铺开。 */
private fun courseEditorAllRoute(id: Long) = "courseEditorAll/$id"

/**
 * 画布排课：带「第几天 / 第几节到第几节 / 第几周」，其余字段交给表单。
 *
 * 周次也要带上：用户是在第 8 周那张表上画的这一段，加完就该落在第 8 周，
 * 而不是让表单从「全学期」重新选一遍。
 */
private fun addCourseAtRoute(day: Int, start: Int, end: Int, week: Int) =
    "addCourseAt/$day/$start/$end/$week"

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

/** 二级页的不透明底：页面底色（中性系统灰），滑入时不会先闪一帧白。 */
@Composable
private fun SubPage(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(AppBackground)) {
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
// 外层 Scaffold 只用来挂 dock 与面板层，内容自己处理系统栏留白，不套用 contentPadding。
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun AppRoot(
    vm: ScheduleViewModel,
    coldStart: Boolean = true,
    /**
     * 桌面快捷方式的冷启动落点（MainActivity 解析 Intent 传入）：
     * 非 null 时覆盖「上次停在哪」，第一帧直接落在快捷方式的目标页。
     * 热启动的落点不走这里，走 [hotShortcut]（见下方 effect）。
     */
    initialShortcut: ShortcutTarget? = null,
    /**
     * 热启动的快捷方式事件：MainActivity 的 onNewIntent 写入（带自增 seq），
     * 这里以整个对象为 key 消费——同一落点连点两次也能各自触发一次。
     */
    hotShortcut: ShortcutTarget? = null,
    /**
     * 首屏已完整就绪（数据读完、当前页内容已组合并完成布局）：系统 splash 保持到这一下
     * 才撤（见 MainActivity 的 holdSplashUntilFirstScreen）。回调只会在主线程触发一次。
     */
    onFirstScreenReady: () -> Unit = {},
) {
    // 上次离开时停在哪一页（见 NavStateStore）。
    //
    // 只在这两种情况之外用：Activity 因配置变更重建、或进程被系统回收后由系统带着
    // savedInstanceState 拉起来——那两种情况下 rememberSaveable 和 NavController
    // 自己就能还原，这里读到的值会和栈里的一致，不会多压一页。
    //
    // 同步读 SharedPreferences 是有意的：恢复得赶在第一帧之前，走 DataStore 要等异步
    // 首值，会先画一帧今日页再跳到目标页，用户看到的就是「闪一下」。
    val context = LocalContext.current
    // 系统动画缩放只读一次（HIG §3 Reduce Motion，2026-12-21）；各长动画时长走 MotionScale.of。
    MotionScale.read(context)
    // 完成性动作（登录成功 / 备份导出恢复）的确认触感（HIG §1 触感补点，2026-12-21）。
    // 轻档（切 tab / 开关 / 菜单）在各自组件里就地取，这里只服务于 lambda 回调。
    val haptic = LocalHapticFeedback.current
    val restored = remember(coldStart) {
        if (!coldStart) {
            null
        } else {
            NavStateStore.read(context.applicationContext)
                ?.takeIf { it.tab in 0 until TAB_COUNT }
                // 任务身份对不上，说明上次那条任务已经被划掉了（用户主动关了 App）：
                // 那不是「被系统回收」，不该回到上次那页，从今日页重开。
                ?.takeIf { it.taskId >= 0 && it.taskId == NavStateStore.currentTaskId(context) }
        }
    }
    val navController = rememberNavController()
    // 路由以 NavController 的真实回退栈为准；停在 ROUTE_TABS 就是普通的 tab 页。
    val backStackEntry by navController.currentBackStackEntryAsState()
    val subRoute = backStackEntry?.destination?.route?.takeIf { it != ROUTE_TABS }
    val hasSubPage = subRoute != null

    // 二级页入口统一走这里，**禁止裸调 navController.navigate**。
    // 两道闸：时间闸门挡「两指同帧点两个不同入口」（route 不同，singleTop 管不着）；
    // launchSingleTop 挡「同一入口连点」（栈顶已是该页就不压栈）。
    // throttle 必须 remember：它是跨重组保存上次 push 时刻的，重建一次窗口就失效了。
    val navThrottle = remember { NavigateThrottle(NAV_PUSH_GUARD_MS) }
    val navigateSub: (String) -> Unit = { route ->
        if (navThrottle.tryAcquire()) {
            navController.navigate(route) { launchSingleTop = true }
        }
    }

    // 返回统一走这里，**禁止裸调 navController.popBackStack**（详见上面的闸门说明）。
    // 单独一颗闸门、不用 navThrottle：push 之后紧接着退回是正常操作（误吞会像卡住），
    // 而连点两下返回一定是误触。两件事的时间窗口本来就不该共用一个值。
    val backThrottle = remember { NavigateThrottle(NAV_BACK_GUARD_MS) }
    val popBack: () -> Unit = { if (backThrottle.tryAcquire()) navController.popBackStack() }

    // 冷启动把上次打开的那一页补压回来。
    //
    // 等 NavHost 把图装好（装图之前 currentDestination 是 null），再确认栈真的停在 tab 根上：
    // 由系统带着 savedInstanceState 还原的那种情况，这里读到的就是目标页，跳过即可，
    // 不会出现「恢复一次又压一次」的两层同名页面。
    LaunchedEffect(Unit) {
        val route = restored?.route?.takeIf { it in RESTORABLE_ROUTES } ?: return@LaunchedEffect
        val landing = snapshotFlow { navController.currentDestination?.route }
            .filterNotNull()
            .first()
        if (landing != ROUTE_TABS) return@LaunchedEffect
        // 让 NavHost 的首次组装先落定，别和它抢这一帧。
        withFrameNanos { }
        if (navController.currentDestination?.route == ROUTE_TABS) navigateSub(route)
    }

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
    //
    // 初值取「快捷方式落点 → 冷启动读到的那一页」；由系统还原时 rememberSaveable
    // 会用撤回的旧值盖掉它。
    // 快捷方式落点只在真冷启动生效：Activity 因字号缩放等配置变更重建时，savedInstanceState
    // 会还原用户真实位置，不该被「启动 Intent 里残留的快捷方式」拽回去。
    val shortcutInitial = if (coldStart) initialShortcut else null
    var tabIndex by rememberSaveable {
        mutableIntStateOf(shortcutInitial?.tab ?: restored?.tab ?: TAB_TODAY)
    }

    // 快捷方式带二级页（成绩 / 空教室）时，冷启动把那一页补压到 tab 之上。
    // 复用 NavStateStore 恢复的那套「等首帧落定再 navigate」的节奏（见上方 effect）。
    LaunchedEffect(Unit) {
        val route = shortcutInitial?.route?.takeIf { it in RESTORABLE_ROUTES }
            ?: return@LaunchedEffect
        val landing = snapshotFlow { navController.currentDestination?.route }
            .filterNotNull()
            .first()
        if (landing != ROUTE_TABS) return@LaunchedEffect
        withFrameNanos { }
        if (navController.currentDestination?.route == ROUTE_TABS) navigateSub(route)
    }

    // 记住落点：tab 序号 + 可恢复的二级页（半路表单不记，见 persistedRouteOf）。
    // 写入走 apply()，不阻塞切页；读取只在冷启动那一次。
    // 传的是 Compose 手里的 context 而不是 applicationContext：要顺着它找到 Activity
    // 才能取到当前任务 id（任务被划掉重开时 id 会变，见 NavStateStore）。
    val persistedRoute = remember(subRoute) { subRoute?.let(::persistedRouteOf) }
    // 用 snapshotFlow 收 tabIndex，而不是把它放成 effect key：key 在组合期求值，
    // 会让整个 AppRoot（Scaffold、NavHost、dock、全部浮层）跟着每次切 tab 重组一遍。
    // 路由变化时这个 effect 重启一次，把当时的 tab 和新路由一起落盘。
    LaunchedEffect(persistedRoute) {
        snapshotFlow { tabIndex }.collect { tab ->
            NavStateStore.save(context, tab, persistedRoute)
        }
    }
    // 选择面板的宿主：面板必须从录制层外面画出来（否则玻璃会采到自己，见 GlassSheet.kt），
    // 各页面只负责 show 一段内容进来。
    val glassSheet = remember { GlassSheetHost() }
    // 弹出菜单的宿主：同面板一样画在录制层外，页面只登记锚点（见 AnimatedPopupMenu.kt）。
    val popupMenu = remember { PopupMenuHost() }
    // 已经进入过组合的 tab。放进快照状态：切 tab 时和 tabIndex 一起写，同一帧生效。
    //
    // 首帧只组合当前页，**不在数据就绪那一帧预热本周页**。原先这里初值写死
    // `setOf(tabIndex, TAB_WEEK)`，本周页从第一帧就进组合（数据没到时只铺白底），
    // 等库读完 dataReady 翻转，它和今日页在同一帧里一起从空态填成全套内容：
    // 今日页排课程时间轴 + 本周页建 Pager + 整张网格首次布局 / 首次画文字，两件重活挤一帧。
    // 预热改到数据就绪之后再错开一两帧做（见下面的 effect）：今日页先把首屏画出来，
    // 再用空闲帧付本周页的网格成本。用户点进本周页时它早已预热好，仍是轻切换。
    // 把钱从「首屏那一帧」挪到「之后的空闲帧」，总量没变，但首屏不再等它。
    //
    // 初值仍带上 tabIndex，不能写死别的：这个集合是普通 remember，而 tabIndex 是
    // rememberSaveable——Activity 因配置变更重建、或从后台被回收后恢复，tabIndex 可以
    // 恢复成「我的」而集合只剩默认。两者错开一步就是：选中的那页压根没进组合
    // （TabSlot 第一行 `if (!composed) return`）→ 整屏空白，只剩 dock 还亮着「我的」。
    var composedTabs by remember { mutableStateOf(setOf(tabIndex)) }
    // 预热页集合：空集起步（不把当前可见页当预热层），由下面的 effect 在空闲帧把
    // 本周页、我的页先后补进来。
    var warmingTabs by remember { mutableStateOf(emptySet<Int>()) }

    // 首帧画完之后再预热其它 tab 页。本周页是整张课表网格，组合 + 首次布局 + 首次画文字
    // 是最重的一笔冷启动开销；「我的」页没预热时第一次切过去要在点下去那一帧现组合
    // 整页（滚动骨架 + 四张设置卡 + 九行 + 图标首次建 ImageVector），比预热好的本周页
    // 明显慢一截——用户点「我的」就是「延迟很大」。都挪到这里提前付，首屏 TodayScreen
    // 不被拖着，点到哪页都是轻切换。
    // 用 withFrameNanos 空两帧：第一帧让首屏（今日页 + dock）真正画出来，第二帧才开始预热，
    // 免得预热和首屏挤在同一帧、卡感只是从「第一帧」挪到「第二帧」而不是消失。
    // dataReady 门控：库还没读完时 semester 不确定，此时建 Pager 会先落在第 1 周、
    // 数据到了再滚到本周（闪一下第一周）。等它就绪，第一帧落点就是本周。
    val dataReady by vm.dataReady.collectAsState()
    // 首屏已放行（系统 splash 已撤）标志 + 放行动作（只执行一次）。
    // 预热其它 tab 页要等它之后再做：预热是组合整张课表网格 + 「我的」页，很重；
    // 以前 dataReady 后两帧就开始预热，正好和首屏卡片组合、绘制以及撤 splash 挤在一起，
    // 实测把「打开到看见完整首页」多拖了三四百毫秒。现在挪到首屏真正画完之后的空闲帧。
    var splashReleased by remember { mutableStateOf(false) }
    val releaseFirstScreen: () -> Unit = {
        if (!splashReleased) {
            splashReleased = true
            onFirstScreenReady()
        }
    }
    LaunchedEffect(dataReady, splashReleased) {
        if (!dataReady || !splashReleased) return@LaunchedEffect
        // 放行发生在首屏布局完成、绘制之前：再空三帧，等完整首屏真正画到屏幕上，
        // 再开始预热其它页，别和首屏绘制抢主线程。
        repeat(3) { withFrameNanos { } }
        // 恢复进来时当前页可能不是今日页：只预热「当前页旁边那一页」，别把用户正在看的
        // 页当预热层。当前是今日页就预热本周；否则不预热（那页本就在 composedTabs 里可见）。
        // 用户可能在这几帧里就点了 tab（selectTab 会清空预热集合并把目标页纳入组合）：
        // 那时 tabIndex 已经变了，别再抢占。
        if (tabIndex != TAB_TODAY) return@LaunchedEffect
        if (TAB_WEEK !in composedTabs) {
            warmingTabs = warmingTabs + TAB_WEEK
            composedTabs = composedTabs + TAB_WEEK
            // 本周页先画一帧再预热「我的」：两页别挤进同一帧。
            withFrameNanos { }
            withFrameNanos { }
            if (tabIndex != TAB_TODAY) return@LaunchedEffect
        }
        if (TAB_MINE !in composedTabs) {
            warmingTabs = warmingTabs + TAB_MINE
            composedTabs = composedTabs + TAB_MINE
        }
    }

    // 登录页用的学校：入口进去时定死为唯一那所已适配学校。null 只会在进程回收恢复时出现。
    var importSchool by remember { mutableStateOf<JwSchool?>(null) }
    // 「教务导课」弹窗流程：非 null 时在 tab 页之上挂一份流程，每次触发用 key 重新起一份。
    var importSheetSchool by remember { mutableStateOf<JwSchool?>(null) }
    var importSheetKey by remember { mutableIntStateOf(0) }

    // 登录后的静默全量导入（无面板、无确认卡），与上面的手动导课面板互不干扰。
    var autoImportSchool by remember { mutableStateOf<JwSchool?>(null) }
    var autoImportKey by remember { mutableIntStateOf(0) }
    // 「立刻刷新」流程：非 null 时在周课表上跑一轮直接刷新当前学期（不弹面板），每次用 key 重起。
    var refreshFlowSchool by remember { mutableStateOf<JwSchool?>(null) }
    var refreshFlowKey by remember { mutableIntStateOf(0) }
    // 登录页认证成功后的去向。取值：
    //  - ROUTE_EXAMS / ROUTE_GRADES / ROUTE_EMPTY_ROOMS：对应功能页「去登录」，回来源并补刷；
    //  - LOGIN_ORIGIN_IMPORT：导课弹窗要求先登录，登录成功后直接弹学期面板；
    //  - LOGIN_ORIGIN_REFRESH：立刻刷新要求先登录，登录成功后回周课表并再刷一次；
    //  - LOGIN_ORIGIN_ONBOARDING：首启引导里「连接教务」，登录后落周课表并直接弹学期面板；
    //  - LOGIN_ORIGIN_MINE：我的页未登录点账号卡，登录成功后落到学生账号页；
    //  - ROUTE_ACCOUNT：学生账号页离线「重新登录」，成功后回学生账号页刷新；
    //  - 其它（null）：回「我的」页。
    var loginOrigin by remember { mutableStateOf<String?>(null) }
    // 首启登录成功后的去向标记（不是导航路由）。
    val LOGIN_ORIGIN_ONBOARDING = "onboarding"
    // 我的页未登录点账号卡：登录成功后先压学生账号页。
    val LOGIN_ORIGIN_MINE = "mine"
    // 教务导课弹窗没会话时先去登录：成功后回周课表并自动重弹导课面板。
    val LOGIN_ORIGIN_IMPORT = "import"
    // 立刻刷新没会话时先去登录：成功后回周课表并自动再刷一轮。
    val LOGIN_ORIGIN_REFRESH = "refresh"
    // 账号 / 资料变化信号：登录成功、退出登录、从二级页返回时递增，我的页首卡据此重读姓名与在线状态。
    var accountRefresh by remember { mutableIntStateOf(0) }

    // 首启引导：只在冷启动、且没做过引导时显示。写在 DataStore，和账号 / 数据无关，不进备份。
    val settingsStore = remember(context) { SettingsDataStore(context.applicationContext) }
    var showOnboarding by remember { mutableStateOf(false) }
    // 引导标记是否已经读过一次：null 意义上的「还没判断完」——没读完之前既不能说
    // 「要显示欢迎页」也不能说「直接进 tab 页」，首屏就绪的放行要等它落定。
    var onboardingChecked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val firstTime = !settingsStore.onboardingDone.first()
        if (firstTime) showOnboarding = true
        onboardingChecked = true
    }

    // 首屏就绪放行（撤系统 splash 的时机），按路径分三种：
    // - 首启欢迎页：引导标记一读完就放行——欢迎页本身就是完整首屏，不依赖课表数据；
    // - 今日页（绝大多数冷启动）：TodayScreen 的议程卡 / 小注真正完成布局时直接回调
    //   releaseFirstScreen（见 TodayScreen 的 onContentLaidOut），零额外帧等待；
    // - 恢复 / 快捷方式落在其它 tab 页：这些页没有议程卡，dataReady 后两帧内容已布局。
    // 放行后 splash 撤掉的第一眼就是完整页面，不会先露页头、过一会儿再补卡片。
    // 热启动 / 旋转重建不会重走系统 splash，这个回调只是把标志置位，无副作用。
    LaunchedEffect(dataReady, onboardingChecked, showOnboarding, tabIndex) {
        if (!onboardingChecked) return@LaunchedEffect
        if (showOnboarding) {
            releaseFirstScreen()
            return@LaunchedEffect
        }
        if (!dataReady) return@LaunchedEffect
        if (tabIndex != TAB_TODAY) {
            withFrameNanos { }
            withFrameNanos { }
            releaseFirstScreen()
        }
    }
    // 我的页账号卡要解密 Keystore 里的密码与票据（首次初始化可能有几十到上百毫秒）。
    // 冷启动就在后台预热并缓存，第一次切到「我的」时不再在主线程现场解密。
    // 恢复进来直接落在「我的」时由该页自己的异步读取负责，这里不重复跑。
    LaunchedEffect(Unit) {
        if (tabIndex != TAB_MINE) JwAccountStateCache.warm(context.applicationContext)
        // 冷启动实际请求一次教务核验账号是否在线（断网不算离线），结果供三个功能页共享。
        vm.syncAccountSession(context.applicationContext)
    }

    // ---------------------------------------------------------------- 欢迎页退场衔接
    // 冷启动开屏完全交给系统默认 splash（主题里的 windowSplashScreenBackground /
    // windowSplashScreenAnimatedIcon，深浅色由 values-night 自动切换），不做任何人为的
    // 图标/页面交接动画；但 splash 不跟着「第一帧」撤，而是保持到首屏完整就绪
    // （见上面的 onFirstScreenReady 与 MainActivity 的 holdSplashUntilFirstScreen）。
    // 这里只保留「首启欢迎页点按钮离开」时，底层 App 淡入上浮接上欢迎页淡出这一下。
    val welcomeReveal = remember { Animatable(0f) }
    val welcomeRevealActive = remember { mutableStateOf(false) }
    // 欢迎页点「登录教务」时置位：让 NavHost 首次挂上就直接以登录页为起点，
    // 欢迎页淡出后露出的是登录页本身，而不是先闪一下底层 tab 页再滑入登录页。
    // 这个标志在 NavHost 存活期间保持稳定（startDestination 中途变会重建图、踢掉当前页），
    // 只在欢迎页重新显示、NavHost 卸载后才复位（见下方 showOnboarding effect）。
    var welcomeStartAtLogin by remember { mutableStateOf(false) }
    // 从登录页返回欢迎页时置位：欢迎页这次不播 980ms 的完整入场（浮卡已在终态），
    // 只做一次整页淡入，接上登录页的淡出。冷启动首次显示保持 false。
    var welcomeBackFromLogin by remember { mutableStateOf(false) }
    // 欢迎页外层整页淡入：冷启动保持 1（内部自有 980ms 入场），仅从登录页返回时 0→1 播一次。
    val welcomeEnterFade = remember { Animatable(1f) }
    // 「我的」页那几项（开学日、周数）和加课入口都跟着当前课表走：
    // 用户选中哪张，这些就落在哪张上。
    val selectedSemester by vm.selectedSemester.collectAsState()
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
        // 用户已经自己切页了：清空预热集合，预热中的页立刻退回 parked（或就被选中为可见页）。
        if (warmingTabs.isNotEmpty()) warmingTabs = emptySet()
        if (index !in composedTabs) composedTabs = composedTabs + index
    }

    // 热启动的快捷方式：App 在后台时点快捷方式走 onNewIntent（MainActivity 写 hotShortcut），
    // 这里切 tab、需要时把二级页压上去。以整个 ShortcutTarget 为 key：seq 保证同一落点
    // 连点两次各自触发。放在 selectTab 定义之后：lambda val 要先声明才能被 effect 捕获。
    //
    // 与冷启动不同，热启动时用户可能停在**任意位置**（别的二级页、别的 tab）：
    // 2026-12-21 真机实测，原先「只在 tab 根才压页」的闸门会把空教室快捷方式拦死在
    // 成绩页上。现在按当前位置分派：
    //  - 目标就是当前页：不动；
    //  - 带二级页：navigate + popUpTo(tab 根) 一条指令完成「清掉旧二级页 + 压新页」；
    //  - 纯 tab 落点（今日课表）：停在二级页就退回 tab 根。
    LaunchedEffect(hotShortcut) {
        val target = hotShortcut ?: return@LaunchedEffect
        if (target.tab != tabIndex) selectTab(target.tab)
        val current = navController.currentDestination?.route
        val route = target.route?.takeIf { it in RESTORABLE_ROUTES }
        if (route == null) {
            if (current != null && current != ROUTE_TABS) {
                navController.popBackStack(ROUTE_TABS, inclusive = false)
            }
        } else if (current != route) {
            navController.navigate(route) {
                popUpTo(ROUTE_TABS) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    val snackbarState = remember { SnackbarHostState() }
    // 按事件逐条收集，不用 collectAsState：后者按值比较，同样文案连发两次时
    // 第二次不会重组，提示就被吞了。
    //
    // **新提示顶掉旧的，不排队。** `SnackbarHostState.showSnackbar` 内部是一把 mutex：
    // 上一条不结束，下一条只能等着。原来每条消息各 launch 一个协程，看着像「后一条
    // 替换前一条」，实际是排成一队——连着触发三次，最后一条要等前两条各走满 4 秒才出现，
    // 那时人早就离开这个页面了，提示等于白弹。
    // 所以这里每次新消息进来先掐掉上一条（cancel + dismiss 两个都要：cancel 让协程退出，
    // dismiss 让宿主立刻放下当前胶囊，不用等它走完时长），再显示新的，屏幕上永远只有一条。
    //
    // 唯一的例外是同一条文案还在显示：连点同一个按钮时重放没有新信息，
    // 只会让胶囊闪一下，直接忽略。`currentSnackbarData != null` 这个判断不能省——
    // 上一条自然走完后 showing 里仍留着旧文案，那时再发同一句必须照常显示。
    LaunchedEffect(Unit) {
        var showing: Pair<UiMessage, Job>? = null
        vm.messages.collect { message ->
            if (showing?.first == message && snackbarState.currentSnackbarData != null) {
                return@collect
            }
            showing?.second?.cancel()
            snackbarState.currentSnackbarData?.dismiss()
            // 存 Job 而不是裸 launch：下一次进来要取消的是「这一条的计时」，
            // 不是整个收集循环（这个循环要跟着 App 活到底）。
            // 提示只有正文：会话失效改由各页内横条承载，不再往胶囊上挂「去登录」按钮
            // （2026-12-19 清理无调用点的 UiMessageAction 链路）。
            showing = message to launch {
                snackbarState.showSnackbar(
                    message = message.text,
                    duration = SnackbarDuration.Short,
                )
            }
        }
    }

    // dock 的出现时机单独用一份状态控制，不能再直接跟 hasSubPage 走。
    // 玻璃是半透明的，只要它和二级页同框，就会把二级页的文字折射进胶囊里：
    // 打开二级页时 dock 若是淡出，那 100 多毫秒里新页面的文字全透出来；
    // 返回时同理，二级页还没退干净 dock 就开始淡入，透出来的还是它的字。
    // 所以：进二级页立刻收起（不放退场动画），返回则等二级页收完再淡入。
    val uiScope = rememberCoroutineScope()
    // ── 完整备份 / 恢复 ──────────────────────────────────────────────────────
    // 导出整库（含学期、作息、考试、成绩、设置）：导出走系统「另存为」，恢复用 OpenDocument 读回来。
    var pendingBackup by remember { mutableStateOf<Pair<String, String>?>(null) }
    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val (_, json) = pendingBackup ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("无法写入所选位置")
            }.onSuccess {
                // 只有真写成功了才记日期：用户在「另存为」里取消，不该显示「已备份」。
                // 成功不弹提示（2026-12-19 删轻提示）：「最近备份」那行日期当场更新即反馈。
                // 导出完成是「动作完成」，补一记确认触感（HIG §1，2026-12-21）。
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                vm.markBackupExported()
            }.onFailure {
                vm.postMessage("导出失败：${it.message ?: "无法写入所选位置"}")
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            // 先看大小再读：用户完全可能选到一个视频，几十 MB 全进堆里就直接 OOM。
            // 长度不可信时下面还会「读到上限就停」；备份的门槛放宽到 8 MB。
            val size = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            }.getOrNull()
            if (size != null && size > BACKUP_MAX_BYTES) {
                vm.postMessage("恢复失败：文件太大，不像备份")
                return@launch
            }
            runCatching {
                context.contentResolver.openInputStream(uri)?.use {
                    readCappedUtf8(it, BACKUP_MAX_BYTES)
                }
            }.onSuccess { text ->
                if (text == null) {
                    vm.postMessage("恢复失败：文件太大，不像备份")
                } else {
                    // 解析成功后才弹确认框：本机数据在用户按下「替换」之前一个字节都不动。
                    vm.prepareRestore(text)
                }
            }.onFailure {
                vm.postMessage("恢复失败：读不到文件内容")
            }
        }
    }

    val exportBackup: () -> Unit = {
        uiScope.launch {
            val result = runCatching { vm.exportBackup() }.getOrNull()
            if (result == null) {
                vm.postMessage("导出失败，请再试一次")
            } else {
                pendingBackup = result
                exportBackupLauncher.launch(result.first)
            }
        }
    }

    // 「教务导课」入口：不跳页面，直接在周课表上把学期面板弹出来自动扫描。
    // 已适配学校只有广东海洋大学一所，选学校是多余的一步；开学日也不用再问——
    // 课表是从校历取的（第 1 周周一就是真实开学日），已经有真数据了。
    fun schoolForJw(): JwSchool =
        JwSchools.all.firstOrNull { it.native != null } ?: JwSchools.all.first()

    val openSchoolImport: () -> Unit = {
        importSheetSchool = schoolForJw()
        importSheetKey += 1
    }

    /**
     * 登录成功后的静默全量导入（2026-12-18 用户要求：登录即导入所有学期、不需要确认）。
     *
     * 与 [openSchoolImport]（手动导课，弹学期面板 + 确认卡）是两条独立通路：
     * 登录成功一律走这条，入口菜单仍走那条。
     */
    val startAutoImport: () -> Unit = {
        autoImportSchool = schoolForJw()
        autoImportKey += 1
    }

    // 「立刻刷新」入口：不弹学期面板、不出确认卡，直接从教务拉当前选中的这张课表并合并。
    val refreshCurrentSemester: () -> Unit = {
        refreshFlowSchool = schoolForJw()
        refreshFlowKey += 1
    }

    // 打开独立登录页。origin 决定认证成功后的去向。
    val openLogin: (String?) -> Unit = { origin ->
        loginOrigin = origin
        importSchool = schoolForJw()
        navigateSub(ROUTE_LOGIN)
    }

    // 单独盯住「欢迎页开关」这一刻：
    // - 显示（含从登录页返回）：退场进度复位，下次退场才能从头淡出；同时复位
    //   welcomeStartAtLogin——此时 NavHost 已随欢迎页显示而卸载，改它不会重建导航图。
    // - 关掉（按钮走了 leave() 才关）：用「淡入 + 上浮」接上欢迎页的淡出。去登录时
    //   NavHost 首帧已直接落在登录页（见 welcomeStartAtLogin），不再额外 navigate。
    LaunchedEffect(showOnboarding) {
        if (showOnboarding) {
            welcomeRevealActive.value = false
            welcomeReveal.snapTo(0f)
            welcomeStartAtLogin = false
            // 从登录页返回：登录页已淡出，这里把欢迎页整页淡入接上（冷启动首次不播）。
            if (welcomeBackFromLogin) {
                welcomeBackFromLogin = false
                welcomeEnterFade.snapTo(0f)
                try {
                    welcomeEnterFade.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(MotionScale.of(BACK_TO_WELCOME_DURATION), easing = FastOutSlowInEasing),
                    )
                } finally {
                    welcomeEnterFade.snapTo(1f)
                }
            }
            return@LaunchedEffect
        }
        if (!welcomeRevealActive.value) return@LaunchedEffect
        try {
            welcomeReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(MotionScale.of(OPEN_REVEAL_DURATION), easing = FastOutSlowInEasing),
            )
        } finally {
            welcomeReveal.snapTo(1f)
            welcomeRevealActive.value = false
        }
    }
    // 登录成功后的回跳：按 loginOrigin 决定去哪。
    //  - 考试 / 成绩 / 空教室：回来源页并补刷；
    //  - 导课 / 首启引导：回周课表，**直接静默导入全部学期**（2026-12-18 起不再弹学期面板）；
    //  - 我的页 / 学生账号页 / 其它：走各自目标页。
    // 除「立即刷新」外，登录成功都顺带跑一次全量导入（`startAutoImport`）：
    // 用户的要求是「登录账号就自动把所有学期导进来，不需要确认」。刷新那条已有自己明确的
    // 单学期动作，再并发一次全量会互相打架，所以唯独它不触发。
    val finishLogin: () -> Unit = {
        // 登录成功是「动作完成」的确认点，用稍重的 LongPress 档（HIG §1，2026-12-21）。
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        // 认证刚成功：会话一定可用，先把共享离线态落成在线并刷新核验时间戳。
        // 否则登录前那次核验结论会在 20 秒复用窗口内继续生效，
        // 刚登录完进成绩 / 考试页会看到假的「登录已过期」。
        vm.markAccountOnline()
        when (val origin = loginOrigin) {
            ROUTE_EXAMS, ROUTE_GRADES, ROUTE_EMPTY_ROOMS -> {
                loginOrigin = null
                navController.popBackStack(origin, inclusive = false)
                when (origin) {
                    ROUTE_EXAMS -> vm.refreshExams(context)
                    ROUTE_GRADES -> vm.refreshGrades(context)
                    ROUTE_EMPTY_ROOMS -> vm.loadEmptyRoomOptions(context)
                }
                startAutoImport()
            }

            LOGIN_ORIGIN_ONBOARDING -> {
                // 首启点登录：登录页是 NavHost 的起点、栈底没有 TABS 可回，显式压 tab 根，
                // 落到周课表后直接开静默全量导入。
                loginOrigin = null
                navController.navigate(ROUTE_TABS) { popUpTo(ROUTE_LOGIN) { inclusive = true } }
                selectTab(TAB_WEEK)
                startAutoImport()
            }

            LOGIN_ORIGIN_IMPORT -> {
                // 教务导课要求先登录：登录页压在 tab 根之上，回周课表后直接导全部学期。
                loginOrigin = null
                navController.popBackStack(ROUTE_TABS, inclusive = false)
                selectTab(TAB_WEEK)
                startAutoImport()
            }

            LOGIN_ORIGIN_REFRESH -> {
                // 立刻刷新要求先登录：回周课表并接着把这学期刷一遍。
                loginOrigin = null
                navController.popBackStack(ROUTE_TABS, inclusive = false)
                selectTab(TAB_WEEK)
                refreshCurrentSemester()
            }

            ROUTE_ACCOUNT -> {
                // 学生账号页离线点「重新登录」：成功后回资料页并刷新状态与资料。
                loginOrigin = null
                navController.popBackStack(ROUTE_ACCOUNT, inclusive = false)
                accountRefresh += 1
                startAutoImport()
            }

            LOGIN_ORIGIN_MINE -> {
                // 我的页未登录点账号卡：登录成功直接落到学生账号页（返回回「我的」）。
                loginOrigin = null
                accountRefresh += 1
                navController.popBackStack(ROUTE_TABS, inclusive = false)
                selectTab(TAB_MINE)
                navigateSub(ROUTE_ACCOUNT)
                startAutoImport()
            }

            else -> {
                loginOrigin = null
                accountRefresh += 1
                navController.popBackStack(ROUTE_TABS, inclusive = false)
                selectTab(TAB_MINE)
                startAutoImport()
            }
        }
    }

    // 二级页的退场时长要等多久，跟着系统「动画时长缩放」一起伸缩：
    // 关闭动画时立刻回来，调慢（无障碍里常见）时也不会抢在二级页前面出现。
    // scale 已在组合开头由 MotionScale.read 读一次，这里只取折算后的时长。
    // 从二级页返回 tab 时重读我的页首卡（在账号页登录 / 退出 / 拉到姓名后回来当次就更新）。
    LaunchedEffect(hasSubPage) {
        if (!hasSubPage) accountRefresh += 1
    }
    var dockVisible by remember { mutableStateOf(!hasSubPage) }
    LaunchedEffect(hasSubPage) {
        if (hasSubPage) {
            dockVisible = false
        } else {
            // 二级页 popExit 现在是整屏右滑、SUB_PAGE_DURATION 才走完；
            // 等它彻底滑出屏幕再让 dock 出现，否则玻璃会把退场中的页面文字折射出来。
            kotlinx.coroutines.delay(MotionScale.of(SUB_PAGE_DURATION).toLong().coerceAtLeast(1L))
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
    // 同理不能把 tabIndex 当 effect key（组合期读状态 = AppRoot 整棵跟着重组）。
    // 用 snapshotFlow 从「第一次变更」开始收：启动首帧那次值不算切换，drop(1) 跳过。
    LaunchedEffect(Unit) {
        snapshotFlow { tabIndex }
            .drop(1)
            .collectLatest {
                glassSkipContent.value = true
                kotlinx.coroutines.delay(120)
                glassSkipContent.value = false
            }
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
            animationSpec = tween(MotionScale.of(SUB_PAGE_DURATION), easing = FastOutSlowInEasing),
        )
        glassSkipContent.value = false
        tabParked = hasSubPage
    }
    val pageBackground = AppBackground
    val glassBackdrop = rememberLayerBackdrop {
        // 垫页面底色（与 AppRoot 根、SubPage、ScrollPage 录制层同源：都是 AppBackground 纯色）。
        drawRect(pageBackground)
        if (!glassSkipContent.value) drawContent()
    }

    // 「点击空白退出输入」的两个执行者：焦点系统知道是谁在输入，键盘控制器负责收面板。
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    // 整个 App 自己在最底下铺一层页面底色（AppBackground 纯色，2026-12-17 主题重做后
    // 不再铺环境柔光）。二级页（SubPage）、滚动页录制层（ScrollPage）与这里同源。
    //
    // BoxWithConstraints：全 App 唯一窗口尺寸来源。MainActivity 固定了简体中文的
    // ConfigurationContext，旋转 / 改窗口不重建 Activity 时 LocalConfiguration 不更新，
    // 宽高一律从根布局实测约束取（横竖屏判断、dock 位置、各页避让都读这里下发的值）。
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // 页面底：中性系统灰纯色（不再铺环境柔光）。
            .background(AppBackground)
            // 全 App 一条规矩：**输入状态下点任何空白处就退出输入**（收键盘 + 放焦点）。
            //
            // 放在这一层而不是各页自己写：输入框散在导课页（学号 / 密码 / 验证码）、
            // 加课页（课程名 / 教室 / 教师）、登录页里，页面各写一遍必漏；
            // 一处挂上，以后新加的页面和输入框天然具备。
            //
            // 用 detectTapGestures 而不是给根铺一层 clickable：后者会把整屏变成一个
            // 巨大的可点节点（无障碍会读出「按钮」），还会让所有空白点击多一层按下反馈。
            // 子元素（按钮 / 可点行 / 另一个输入框自己）消费掉 down 时这里压根不会启动，
            // 所以点它们照常走各自的处理，只有真正落在空白处的点击才走到这里。
            //
            // 不指定退谁的焦点：`clearFocus` 让焦点系统自己决定，谁拿着焦点就退谁。
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                })
            },
    ) {
        // 横屏（可用宽 > 高）：底部液态玻璃 dock 竖起到左侧、避让摄像头。
        val landscape = maxWidth > maxHeight
        CompositionLocalProvider(
            LocalAppWindowWidth provides maxWidth,
            LocalAppWindowHeight provides maxHeight,
            LocalIsLandscape provides landscape,
        ) {
        // 首启欢迎页显示期间不组合底下的整棵 App：欢迎页是实心底盖住整屏的，底下这棵 App
        // 本来也看不见；等欢迎页关掉再挂上，两边的首帧不在同一帧里挤主线程。
        if (!showOnboarding) {
        // 面板宿主下发给所有页面：任何页面想弹选择面板，都从这一处取（见 GlassSheet.kt）。
        CompositionLocalProvider(
            LocalGlassSheetHost provides glassSheet,
            LocalPopupMenuHost provides popupMenu,
        ) {
            // 玻璃面板的录制层必须包住「整棵 Scaffold」：选择面板会从二级页（上课时间、
            // 课表管理等）里打开，玻璃背后要透出的就是那张页面，而不是被 park 掉的 tab 内容。
            // dock 和面板自己留在这一层外面——它们都要采这份 backdrop，画在层里会采到自己。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        // 首启欢迎页退场衔接：底层 App 淡入 + 上浮接上（欢迎页已先淡出），
                        // 播完立刻摘掉图层，玻璃组件不与整层 alpha 长期共存。
                        // dock / 面板在另一层（见下方），不受这个图层影响。
                        if (welcomeRevealActive.value) {
                            Modifier.graphicsLayer {
                                val t = welcomeReveal.value
                                alpha = t
                                translationY = (1f - t) * OPEN_REVEAL_RISE_DP.dp.toPx()
                            }
                        } else {
                            Modifier
                        },
                    )
                    .layerBackdrop(glassBackdrop),
            ) {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarState,
                            // Tab 页和二级页的底部位置必须完全一致：提示在子页触发、还没消失时
                            // 返回主界面，如果两套 padding 数值不同，胶囊会当场跳一下位置
                            // （原来 Tab 写死 104dp、子页是「导航条 + 76dp」，本机导航条 56px≈21dp，
                            // 返回时会从 97dp 跳到 104dp，看起来就是突然上升一截）。
                            //
                            // 统一按「导航条 + 76dp」：二级页躲开底部悬浮按钮（高约 50dp +
                            // 下边距 14dp），Tab 页的 dock 上沿在「导航条 + 8dp + 56dp = 导航条
                            // + 64dp」，同样留出 12dp 空隙；切成手势 / 三键导航时也自动对齐。
                            modifier = Modifier
                                .navigationBarsPadding()
                                .padding(bottom = 76.dp),
                        ) { data ->
                            // 轻提示：底部居中的白色胶囊 + 深色字。
                            // 以前是一行无底灰字，压在白色课表上又轻又飘；胶囊沿用页面卡片
                            // 同一套圆角与柔和阴影，深浅色主题各自有底色，任何页面都读得清。
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = AppSurface,
                                    shadowElevation = 10.dp,
                                ) {
                                    Box(
                                        // 纯文字胶囊：左右 20dp、上下 10dp，正文居中。
                                        modifier = Modifier.padding(
                                            start = 20.dp,
                                            end = 20.dp,
                                            top = 10.dp,
                                            bottom = 10.dp,
                                        ),
                                    ) {
                                        Text(
                                            text = data.visuals.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            textAlign = TextAlign.Center,
                                            // 一句话的事，最多两行；再长就省略，别让胶囊长成一块板。
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    },
                ) { _ ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            // 横屏：tab 页内容收进左侧 dock 右边，并避让摄像头（左）/ 导航条（右）。
                            // 竖屏不加任何额外 padding，行为与改动前逐像素一致。
                            .then(
                                if (landscape) {
                                    Modifier
                                        .windowInsetsPadding(
                                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                                        )
                                        // 8dp 间隙 + 56dp 竖排 dock + 8dp 间隙
                                        .padding(start = dockHeight() + 16.dp)
                                } else {
                                    Modifier
                                },
                            )
                            // 二级页转场期锁住底层 tab 的输入：dockVisible 进子页立刻 false、
                            // 返回等子页退干净才 true，正好覆盖「子页在动、tab 还露着」的全程。
                            // 不锁的话这段窗口里点露出来的 tab 按钮，会再开一个二级页。
                            .then(if (!dockVisible) Modifier.swallowTouches() else Modifier)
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
                            // 同样延迟读：直接在 AppRoot 组合体里读这两个状态，切 tab
                            // （warmingTabs 首次切页要清空、首次访问新页还改 composedTabs）
                            // 会连带把 AppRoot 整棵重组一遍。放进 TabHost 只重组这个小容器。
                            composedTabs = { composedTabs },
                            warmingTabs = { warmingTabs },
                            today = {
                                TodayScreen(
                                    vm = vm,
                                    // 课程上方那一行入口：考试 / 成绩 / 空教室。三者都从这一页进，
                                    // 是一次性的「去查教务的另一件事」，不占 dock 的位置。
                                    onOpenExams = { navigateSub(ROUTE_EXAMS) },
                                    onOpenGrades = { navigateSub(ROUTE_GRADES) },
                                    onOpenEmptyRooms = { navigateSub(ROUTE_EMPTY_ROOMS) },
                                    // H4 空态的下一步：按「为什么空」直达，不再把用户丢在「我的」页自己找。
                                    // 空表分支必然已有学期，所以加课可以直接进表单，不必复用 week 那套兜底。
                                    onOpenAccount = { openLogin(LOGIN_ORIGIN_IMPORT) },
                                    onOpenSemesters = { navigateSub(ROUTE_SEMESTERS) },
                                    onOpenAddCourse = { navigateSub(ROUTE_ADD_COURSE) },
                                    // 议程卡 / 小注完成布局：放行首屏（撤 splash），
                                    // 零额外帧等待，第一眼就是完整页面。
                                    onContentLaidOut = releaseFirstScreen,
                                )
                            },
                            week = {
                                // 「手动添课」（+ 菜单）和「画布排课」（长按格子拖选）共用这一段兜底：
                                // 加课必须有课表可落（外键），有课表就先选一张、一张都没有才新建。
                                // 两者差的只是路由里带不带已经选好的时段。
                                val openAddCourseRoute: (String) -> Unit = { route ->
                                    when {
                                        selectedSemester != null -> navigateSub(route)
                                        vm.semesters.value.orEmpty().isNotEmpty() ->
                                            navigateSub(ROUTE_SEMESTERS)
                                        else -> glassSheet.show { close ->
                                            CreateSemesterSheet(
                                                onCreate = { name, startDate ->
                                                    close()
                                                    vm.addSemester(name, startDate)
                                                    navigateSub(route)
                                                },
                                                onDismiss = close,
                                            )
                                        }
                                    }
                                }
                                WeekScreen(
                                    vm = vm,
                                    // 顶栏右侧「+」的入口：导航与刷新动作留在 AppRoot，
                                    // 课表页只负责把菜单摆出来、把点击转回来。
                                    onOpenSchoolImport = openSchoolImport,
                                    onRefreshSemester = refreshCurrentSemester,
                                    onOpenAddCourse = { openAddCourseRoute(ROUTE_ADD_COURSE) },
                                    // 画布排课：长按空白格拖出的一段，带着时段直接进新建课程，
                                    // 表单只需要补课名 / 周次 / 教室。
                                    onCreateCourseAt = { day, start, end, week ->
                                        openAddCourseRoute(addCourseAtRoute(day, start, end, week))
                                    },
                                    onOpenCourseManage = { navigateSub(ROUTE_COURSE_MANAGE) },
                                    // 详情卡右上角的编辑：直达整门课详情，不再先绕到课程管理列表。
                                    onOpenCourseEditor = { id ->
                                        navigateSub(courseEditorAllRoute(id))
                                    },
                                )
                            },
                            mine = {
                                MineScreen(
                                    vm = vm,
                                    // 未登录点账号卡：去登录页，成功落学生账号页；已登录点卡：直接进学生账号页。
                                    onOpenLogin = { openLogin(LOGIN_ORIGIN_MINE) },
                                    onOpenAccount = { navigateSub(ROUTE_ACCOUNT) },
                                    // 右上角「更多」→ 退出登录：直接清本机登录态（不走账号页
                                    // 那道确认面板——用户要「点一下就直接退」），递增信号让
                                    // 账号区当次翻成未登录。已经在「我的」页，不用再导航。
                                    onLogout = {
                                        JwAccountLogout.perform(context, schoolForJw())
                                        // 同步清掉账号卡缓存，刷新完成前不露旧姓名 / 旧账号。
                                        JwAccountStateCache.clear()
                                        // 共享账号状态同步落成未登录，所有读它的页面一起翻过去。
                                        vm.markAccountSignedOut()
                                        accountRefresh += 1
                                    },
                                    refreshSignal = accountRefresh,
                                    onOpenSemester = { navigateSub(ROUTE_SEMESTERS) },
                                    // 这两个值以前各占一张二级页，现在是底部玻璃面板：
                                    // 改一个值不该让用户走「进页 → 保存 → 返回」三步。
                                    onOpenStartDate = {
                                        glassSheet.show { close ->
                                            StartDateSheet(
                                                // 和「我的」页那三行同一个口径：改当前课表的开学日。
                                                semester = selectedSemester,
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
                                                // 同上：周数也改当前课表。
                                                semester = selectedSemester,
                                                onClose = close,
                                                onConfirm = {
                                                    vm.setTotalWeeks(it)
                                                    close()
                                                },
                                            )
                                        }
                                    },
                                    onOpenTimetable = { navigateSub(ROUTE_TIMETABLE) },
                                    onOpenAbout = { navigateSub(ROUTE_ABOUT) },
                                    // 备份的导出 / 恢复都在子页里（[BackupScreen]），我的页只负责进去。
                                    onOpenBackup = { navigateSub(ROUTE_BACKUP) },
                                )
                            },
                        )
                    }

                    // 二级页仍然走导航栈，只是它的根是一张空页面，返回就回到常驻的 tab。
                    NavHost(
                        navController = navController,
                        // 首启点登录：欢迎页淡出后 NavHost 首帧直接落在登录页，不再经 tab 根
                        // 闪一下再滑入。该值在 NavHost 存活期稳定；欢迎页重新显示时才复位。
                        startDestination = if (welcomeStartAtLogin) ROUTE_LOGIN else ROUTE_TABS,
                        // 横屏二级页避让左右安全区（摄像头 / 侧边导航条）；竖屏横向 inset 为 0。
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (landscape) {
                                    Modifier.windowInsetsPadding(
                                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        // 二级页统一走水平 push/pop：
                        // 子页从右边整屏滑入、盖住我的页；我的页同时被挤到左边（tab 页用 tabShift，
                        // 二级页叠二级页时用 exitTransition 让同样一段 22%），返回时两者一起倒放。
                        // 这里不淡入：子页一旦半透明，底下的我的页会透出来，看起来像两页叠在一起。
                        enterTransition = {
                            slideInHorizontally(
                                tween(MotionScale.of(SUB_PAGE_DURATION), easing = FastOutSlowInEasing),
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
                                    tween(MotionScale.of(SUB_PAGE_DURATION), easing = FastOutSlowInEasing),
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
                                    tween(MotionScale.of(SUB_PAGE_DURATION), easing = FastOutSlowInEasing),
                                ) { -(it * TAB_PARALLAX).toInt() }
                            }
                        },
                        popExitTransition = {
                            // 全程不透明滑出：一旦带 fadeOut，二级页半透明时下面的我的页会透出来。
                            slideOutHorizontally(
                                tween(MotionScale.of(SUB_PAGE_DURATION), easing = FastOutSlowInEasing),
                            ) { it }
                        },
                    ) {
                        composable(ROUTE_TABS) { /* 空根：tab 内容在 NavHost 外面常驻 */ }
                        subPage(ROUTE_LOGIN) {
                            // 独立教务登录页：只认证、不导课。认证成功后按来源回跳。
                            val picked = importSchool
                            if (picked == null) {
                                LaunchedEffect(Unit) {
                                    loginOrigin = null
                                    navController.popBackStack()
                                }
                            } else {
                                // 顶栏返回与系统手势/返回键共用这一套回退。
                                //
                                // 为什么必须拦截系统返回：首启「欢迎页 → 登录」时登录页是 NavHost 的
                                // startDestination（导航图起点、栈底），`popBackStack()` 无页可退，
                                // 系统返回会直接把 Activity 结束掉——用户只能点顶栏那个圆钮才能回欢迎页
                                // （2026-12-18 报的现象）。这里补一手，让手势返回和顶栏走同一条路。
                                // 其它入口（我的页 / 成绩页等）登录页压在栈里，popBack() 正常。
                                val backFromLogin: () -> Unit = {
                                    // 首启从欢迎页进来：登录页是栈底、没得 pop，要自己接回欢迎页。
                                    val fromOnboarding = loginOrigin == LOGIN_ORIGIN_ONBOARDING
                                    loginOrigin = null
                                    if (fromOnboarding) {
                                        // 退回欢迎页也算「看过引导」（2026-12-21 流程审查）：HIG
                                        // Onboarding 要求引导不得在后续启动重复出现，这里写掉
                                        // onboardingDone，下次冷启动不再有欢迎页；之后要登录走
                                        // 「我的」页账号卡（LOGIN_ORIGIN_MINE，落学生账号页）。
                                        uiScope.launch { settingsStore.setOnboardingDone() }
                                        // 对称于进入时的「欢迎页淡出 → 登录页淡入」：先把登录页
                                        // 整层淡出下沉（复用 welcomeReveal 反向走一遍），播完再切
                                        // 欢迎页；欢迎页这次只做整页淡入，不重播 980ms 完整入场。
                                        welcomeBackFromLogin = true
                                        welcomeRevealActive.value = true
                                        uiScope.launch {
                                            welcomeReveal.animateTo(
                                                targetValue = 0f,
                                                animationSpec = tween(
                                                    MotionScale.of(BACK_TO_WELCOME_DURATION),
                                                    easing = FastOutSlowInEasing,
                                                ),
                                            )
                                            // 先归零再组合欢迎页：首帧就是透明的，随后 effect 淡入，不闪一下终态。
                                            welcomeEnterFade.snapTo(0f)
                                            showOnboarding = true
                                            // welcomeBackFromLogin 在 onBack 顶上已置位；effect 见它后播淡入。
                                        }
                                    } else {
                                        popBack()
                                    }
                                }
                                BackHandler(onBack = backFromLogin)
                                JwLoginScreen(
                                    school = picked,
                                    onBack = backFromLogin,
                                    onSuccess = {
                                        // 首启登录成功：写标记后沿用现有分支落进导课页。
                                        // （从登录页退回也写标记，见 backFromLogin——两条路合起来
                                        // 保证欢迎页全生命周期最多出现一次。）
                                        if (loginOrigin == LOGIN_ORIGIN_ONBOARDING) {
                                            uiScope.launch { settingsStore.setOnboardingDone() }
                                        }
                                        finishLogin()
                                    },
                                )
                            }
                        }
                        subPage(ROUTE_ACCOUNT) {
                            // 学生账号页：身份头 + 学籍信息 + 退出登录。
                            StudentAccountScreen(
                                vm = vm,
                                onBack = popBack,
                                onOpenLogin = { openLogin(ROUTE_ACCOUNT) },
                                onLogout = {
                                    JwAccountLogout.perform(context, schoolForJw())
                                    // 同步清掉账号卡缓存，刷新完成前不露旧姓名 / 旧账号。
                                    JwAccountStateCache.clear()
                                    // 共享账号状态同步落成未登录，所有读它的页面一起翻过去。
                                    vm.markAccountSignedOut()
                                    accountRefresh += 1
                                    navController.popBackStack(ROUTE_TABS, inclusive = false)
                                    selectTab(TAB_MINE)
                                },
                                refreshSignal = accountRefresh,
                            )
                        }
                        subPage(ROUTE_SEMESTERS) {
                            // 新建课表只建空课表（学年 + 学期），课程稍后手动添加或从课表页导入。
                            SemesterScreen(vm = vm, onBack = popBack)
                        }
                        subPage(ROUTE_BACKUP) {
                            // 备份与恢复：两个动作各占一行，都调起系统文件选择器。
                            // 恢复选完文件后由 vm.prepareRestore 弹确认卡，确认前不动数据。
                            BackupScreen(
                                vm = vm,
                                onBack = popBack,
                                onExport = exportBackup,
                                onRestore = {
                                    restoreBackupLauncher.launch(
                                        arrayOf("application/json", "text/plain", "application/octet-stream"),
                                    )
                                },
                            )
                        }
                        subPage(ROUTE_TIMETABLE) {
                            // 全 App 只有一套作息，入口直接落在编辑页，没有再套一层列表。
                            TimetableSettingsScreen(vm = vm, onBack = popBack)
                        }
                        subPage(ROUTE_ADD_COURSE) {
                            AddCourseScreen(vm, onBack = popBack)
                        }
                        // 画布排课：时段已经在课表上拖好，这里把它填进表单第一段。
                        composable(ROUTE_ADD_COURSE_AT) { entry ->
                            val args = entry.arguments
                            val day = args?.getString("day")?.toIntOrNull()
                            val start = args?.getString("start")?.toIntOrNull()
                            val end = args?.getString("end")?.toIntOrNull()
                            val week = args?.getString("week")?.toIntOrNull()
                            SubPage {
                                AddCourseScreen(
                                    vm = vm,
                                    initialDay = day,
                                    initialStart = start,
                                    initialEnd = end,
                                    initialWeek = week,
                                    onBack = popBack,
                                )
                            }
                        }
                        subPage(ROUTE_COURSE_MANAGE) {
                            // 整页课程列表：点一门进整门课的详情（全部时段铺开）。
                            CourseManageScreen(
                                vm = vm,
                                onBack = popBack,
                                onOpenCourse = { id ->
                                    navigateSub(courseEditorAllRoute(id))
                                },
                            )
                        }
                        composable(ROUTE_COURSE_EDITOR_ALL) { entry ->
                            val id = entry.arguments?.getString("courseId")?.toLongOrNull()
                            SubPage {
                                AddCourseScreen(vm, editingId = id, allSlots = true, onBack = popBack)
                            }
                        }
                        subPage(ROUTE_EXAMS) {
                            ExamScreen(
                                vm = vm,
                                onBack = popBack,
                                onOpenLogin = { openLogin(ROUTE_EXAMS) },
                            )
                        }
                        subPage(ROUTE_GRADES) {
                            GradeScreen(
                                vm = vm,
                                onBack = popBack,
                                onOpenLogin = { openLogin(ROUTE_GRADES) },
                            )
                        }
                        subPage(ROUTE_EMPTY_ROOMS) {
                            EmptyRoomScreen(
                                vm = vm,
                                onBack = popBack,
                                onOpenLogin = { openLogin(ROUTE_EMPTY_ROOMS) },
                            )
                        }
                        subPage(ROUTE_ABOUT) {
                            AboutScreen(
                                vm = vm,
                                onBack = popBack,
                                onOpenChangelog = { navigateSub(ROUTE_CHANGELOG) },
                                onOpenLicenses = { navigateSub(ROUTE_LICENSES) },
                            )
                        }
                        subPage(ROUTE_CHANGELOG) {
                            ChangelogScreen(onBack = popBack)
                        }
                        subPage(ROUTE_LICENSES) {
                            LicenseScreen(
                                onBack = popBack,
                                onOpenText = { doc ->
                                    navigateSub("license/${doc.key}")
                                },
                            )
                        }
                        // 正文页带参数，走裸 composable 再自己套 SubPage：
                        // subPage() 只接受无参路由。
                        composable(ROUTE_LICENSE_TEXT) { entry ->
                            SubPage {
                                LicenseTextScreen(
                                    doc = LicenseDoc.fromKey(entry.arguments?.getString("doc")),
                                    onBack = popBack,
                                )
                            }
                        }
                    }
                }
            }
            refreshFlowSchool?.let { school ->
                key(refreshFlowKey) {
                    JwRefreshFlow(
                        vm = vm,
                        school = school,
                        onNeedLogin = {
                            // 先把本流程摘掉，再去登录页；登录成功后 finishLogin 会再触发一次刷新。
                            refreshFlowSchool = null
                            openLogin(LOGIN_ORIGIN_REFRESH)
                        },
                        onFinished = { refreshFlowSchool = null },
                    )
                }
            }
            // 教务导课弹窗流程：不跳页，从周课表「＋ → 教务导课」直接弹学期面板并自动扫描。
            // 必须挂在 LocalGlassSheetHost 作用域内（面板宿主从这一层下发）。
            importSheetSchool?.let { school ->
                key(importSheetKey) {
                    JwImportFlow(
                        vm = vm,
                        school = school,
                        onNeedLogin = {
                            // 先把本流程摘掉，再去登录页；登录成功后 finishLogin 会重新触发。
                            importSheetSchool = null
                            openLogin(LOGIN_ORIGIN_IMPORT)
                        },
                        onFinished = { importSheetSchool = null },
                    )
                }
            }
            // 登录成功后的静默全量导入：无面板无确认卡，进度与结果只走 Snackbar。
            // 和手动导课面板并列存在，互斥由两个独立状态保证（同一时刻只可能有一个在跑）。
            autoImportSchool?.let { school ->
                key(autoImportKey) {
                    JwAutoImportFlow(
                        vm = vm,
                        school = school,
                        onFinished = { autoImportSchool = null },
                    )
                }
            }
        }

        // dock 宽度按「单格宽度固定」的口径算：每格宽度保持不变，tab 数量变化时只让整条
        // 变宽 / 变窄，而不是把图标拉开、水滴撑大。现在三个 tab（今日 / 本周 / 我的），
        // TAB_COUNT 就是 3，下面的 /3f 与它对齐；以后增删 tab 时改 TAB_COUNT 即可。
        //
        // 160dp 是两侧共留的边距（原来是 144dp）。dock 高度缩到 56 之后，
        // 如果宽度不动，格子会显得又宽又扁、图标像是被摊开贴在一条长条上。
        // 宽度读根布局实测宽度（LocalAppWindowWidth）并封顶 252dp：竖屏与改动前一致，
        // 宽屏不拉长。横屏时 dock 竖排在左侧，用不到这个宽度。
        val dockWidth = minOf(
            ((LocalAppWindowWidth.current - 160.dp - 8.dp) / 3f) * TAB_COUNT.toFloat() + 8.dp,
            AppLayout.DockMaxWidth,
        )
        // dock 隐藏位移：竖屏从下沿滑出（按 dock 高度算）；横屏从左沿滑出（160dp 足够越过
        // 摄像头避让区 + dock 宽度）。
        val dockHiddenShift = dockHeight() + DOCK_BOTTOM_MARGIN + 24.dp
        val dockHiddenShiftX = 160.dp

        // dock 常驻组合、显隐只用 offset 平移（布局阶段，不建绘制层）。
        // 之前用 AnimatedVisibility + fadeIn/slideInVertically，二者都走 graphicsLayer，
        // 会建离屏合成层 —— 玻璃阴影首帧按矩形画、呈方角，随后弹回圆角，就是「闪一下」的根因
        // （和回到本周胶囊同源）。这里保留组合、把整条推到屏幕外隐藏。
        val dockSlide by animateFloatAsState(
            // 只跟 dockVisible 走：dock 与二级页永不同框，玻璃下面永远是 tab 页内容。
            targetValue = if (dockVisible) 0f else 1f,
            animationSpec = tween(
                // 进二级页瞬间收起（原来的 exit 也是 None：淡出期间玻璃仍会折射入场的二级页文字）；
                // 返回时等二级页退干净后由 dockVisible 触发滑入，220ms 对齐原 slideInVertically。
                durationMillis = if (dockVisible) MotionScale.of(220) else 0,
                easing = FastOutSlowInEasing,
            ),
            label = "dockSlide",
        )
        val dockReveal = maxOf(
            dockSlide,
            if (welcomeRevealActive.value) 1f - welcomeReveal.value else 0f,
        )
        // 直接使用 Kyant0/AndroidLiquidGlass 官方示例的 LiquidBottomTabs 组件源码，
        // 不是自己用 Modifier 拼的毛玻璃。
        //
        // dock 本体：两侧不再挂任何按钮——切周回到课表左上角标题，
        // 导入移到课表右上角「更多」右边。竖屏贴底居中；横屏同一套液态玻璃竖起来立在
        // 左侧，先让开左侧摄像头（挖孔）安全区再留 8dp，材质 / 折射 / 水滴动画完全不变。
        Box(
            modifier = if (landscape) {
                Modifier
                    .align(Alignment.CenterStart)
                    // 避让摄像头：横屏挖孔在左侧，safeDrawing.left 给出避让宽度；
                    // 窗口本身已避让时该值为 0，x=0 即摄像头右侧，再留 8dp 呼吸。
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Left))
                    .padding(start = 8.dp)
                    .width(dockHeight())
                    .height(dockHeight() * TAB_COUNT + 8.dp)
                    .offset(x = -dockHiddenShiftX * dockReveal)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .width(dockWidth)
                    .navigationBarsPadding()
                    // 和 DOCK_HEIGHT 一起定义在 DockMetrics：周课表要靠这两个数把内容停在 dock 上沿。
                    .padding(bottom = DOCK_BOTTOM_MARGIN)
                    // slide=1 时整条滑到屏幕下沿外；slide=0 就位。平移全程不建绘制层，
                    // 玻璃阴影的圆角不会因合成而闪一下。
                    // 欢迎页退场衔接时 dock 跟着页面淡入一起从下沿滑上来；其余时候 0。
                    .offset(y = dockHiddenShift * dockReveal)
            },
        ) {
            LiquidBottomTabs(
                selectedTabIndex = { tabIndex },
                onTabSelected = selectTab,
                backdrop = glassBackdrop,
                tabsCount = TAB_COUNT,
                vertical = landscape,
                modifier = if (landscape) Modifier.fillMaxSize() else Modifier,
            ) {
                repeat(TAB_COUNT) { index ->
                    LiquidBottomTab(
                        onClick = {
                            // 切 tab 是高频操作，用最轻的一档触感（HIG §1，2026-12-21）。
                            // 放在 onClick 而非 selectTab：快捷方式 / 登录等程序化切页不该震。
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectTab(index)
                        },
                        // 选中的 tab 要向读屏报「已选中」：Role.Tab 已有，差这一位状态。
                        isSelected = index == tabIndex,
                    ) {
                        NavIcon(
                            icon = when (index) {
                                TAB_TODAY -> AppIcons.Sun
                                TAB_WEEK -> AppIcons.CalendarDays
                                else -> AppIcons.User
                            },
                            label = when (index) {
                                // 「今日」不写 "Today"（2026-12-22 用户复核后定）：App Store 中国区
                                // 的 "Today" 是 Apple 官方定名的编辑栏目（专有名词），本页是功能页、
                                // 普通词；且另两颗 tab 是「课表 / 我的」，全 App 文案（今日考试、
                                // 今天 N 节、今日挂件）也都是中文，统一词汇读屏不切英文音。
                                TAB_TODAY -> "今日"
                                // 「课表」而不是「本周」：这一页是整学期的课表（Pager 翻周），
                                // 叫「本周」会让人以为翻不到别的周（2026-12-18 用户要求）。
                                TAB_WEEK -> "课表"
                                else -> "我的"
                            },
                        )
                    }
                }
            }
        }

        // 恢复确认：整库覆盖不可撤销，所以先把「将替换成什么」摆出来再让用户按。
        val pendingRestore by vm.pendingRestore.collectAsState()
        val restoring by vm.restoring.collectAsState()
        val restoreData = pendingRestore
        if (restoreData != null) {
            AppConfirmDialog(
                title = "恢复这份备份？",
                icon = AppIcons.Restore,
                // 破坏性动作：标题下面这句是用户唯一会读的一行，必须说清后果与退路。
                subtitle = "本机现有的课表、考试、成绩与设置都会被替换。恢复前会自动保留当前数据，可在本页撤销。",
                destructive = true,
                // 写库期间不允许再按：连点两次会拿同一份备份覆盖两遍。
                primaryLabel = if (restoring) "正在恢复…" else "替换本机数据",
                primaryEnabled = !restoring,
                onPrimary = {
                    // 恢复完成是「动作完成」，补一记确认触感（HIG §1，2026-12-21）。
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    vm.confirmRestore(context)
                },
                secondaryLabel = "取消",
                onSecondary = { if (!restoring) vm.cancelRestore() },
                // 写库中按返回 / 点空白不关：让人看着它走完，而不是以为「没恢复成」。
                onDismiss = { if (!restoring) vm.cancelRestore() },
            ) {
                val exportedAt = restoreData.exportedAt
                    ?.format(java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm"))
                DialogNote(
                    buildString {
                        append("学期 ${restoreData.semesters.size} 张")
                        append(" · 课程 ${restoreData.courseCount} 门")
                        if (restoreData.exams.isNotEmpty()) append(" · 考试 ${restoreData.exams.size} 场")
                        if (restoreData.grades.isNotEmpty()) append(" · 成绩 ${restoreData.grades.size} 条")
                    },
                )
                if (exportedAt != null) {
                    Spacer(Modifier.height(6.dp))
                    DialogNote("备份于 $exportedAt 导出")
                }
                if (restoreData.skipped > 0) {
                    Spacer(Modifier.height(6.dp))
                    DialogNote(
                        "文件里有 ${restoreData.skipped} 条数据读不懂，已跳过；其余内容照常恢复。",
                        color = WarningInk,
                    )
                }
            }
        }

        // 下拉菜单 / 选择面板 / 确认弹窗共用同一份真 backdrop，都画在录制层**外面**。
        // 下拉菜单压在最底一层：先菜单、再面板、再对话框，后开的盖住先开的。
        PopupMenuOverlay(host = popupMenu, backdrop = glassBackdrop)

        // 选择面板画在最上层：dock 之后、对话框之前。没有面板时它什么都不组合，
        // 也不会挡住任何触摸。
        GlassSheetOverlay(host = glassSheet, backdrop = glassBackdrop)

        // 确认弹窗和选择面板共用同一份 backdrop，所以必须画在录制层**外面**的同一层。
        // 它不再是独立 Dialog 窗口——那样拿不到真实 backdrop，玻璃会比面板透得多。
        AppDialogOverlay(backdrop = glassBackdrop)
        }        // 首启欢迎页画在最上层：实心底盖住 tab，只有新用户第一次进来才出现。
        // 海报式欢迎页只管「欢迎」：登录去独立登录页（onboardingDone 在登录成功 / 跳过 /
        // 从登录页退回时写，全生命周期最多出现一次），认证逻辑仍然只有 JwLoginScreen 那一份。
        if (showOnboarding) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(AppBackground)
                    // 从登录页返回时整页淡入；冷启动恒为 1（WelcomeScreen 内部自有入场）。
                    .graphicsLayer { alpha = welcomeEnterFade.value },
            ) {
                WelcomeScreen(
                    onLogin = {
                        // 直接进入登录页：loginOrigin / importSchool 要在 NavHost 首帧组合登录页前设好，
                        // welcomeStartAtLogin 让首帧就是登录页——欢迎页淡出后露出登录页，不闪 tab 页。
                        // 登录成功后由 finishLogin 的 onboarding 分支落周课表并弹导课面板。
                        loginOrigin = LOGIN_ORIGIN_ONBOARDING
                        importSchool = schoolForJw()
                        welcomeStartAtLogin = true
                        welcomeRevealActive.value = true
                        showOnboarding = false
                    },
                    onSkip = {
                        welcomeRevealActive.value = true
                        showOnboarding = false
                        uiScope.launch { settingsStore.setOnboardingDone() }
                    },
                )
            }
        }

        // 这里原来还有一张「开学日期对一下」的提醒卡（教务导完、课表本来是空的就问一句）。
        // 已删除：现在导课的开学日取自校历第 1 周，落库的就是真值，再问一遍只是打扰。
        // 需要改日期的人在「课表管理」里自己改。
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
    composedTabs: () -> Set<Int>,
    warmingTabs: () -> Set<Int>,
    today: @Composable () -> Unit,
    week: @Composable () -> Unit,
    mine: @Composable () -> Unit,
) {
    // 三个都在这里读：状态变化只让 TabHost（和对应 TabSlot）重组，AppRoot 不跟着动。
    val selected = tabIndex()
    val composed = composedTabs()
    val warming = warmingTabs()
    Box(Modifier.fillMaxSize()) {
        TabSlot(
            composed = composed.contains(TAB_TODAY),
            visible = selected == TAB_TODAY,
            warming = warming.contains(TAB_TODAY),
            content = today,
        )
        TabSlot(
            composed = composed.contains(TAB_WEEK),
            visible = selected == TAB_WEEK,
            warming = warming.contains(TAB_WEEK),
            content = week,
        )
        TabSlot(
            composed = composed.contains(TAB_MINE),
            visible = selected == TAB_MINE,
            warming = warming.contains(TAB_MINE),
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
    // 前台/后台用同一份稳定对象下发（不再在切 tab 时换 CompositionLocal 值），
    // 切 tab 不会让读它的整页组合作用域失效；监听的副作用自己 snapshotFlow 收。
    val visibility = remember { TabVisibleState(visible || warming) }
    // 在内容之前同步写：课表页在组合期读 .visible（冻结开关 / 状态栏图标），
    // 同帧就能读到新值，切回来不会先画一帧旧课表。今日页只在 snapshotFlow 里读，
    // 写它不会标脏今日页的组合作用域。
    visibility.visible = visible || warming
    Box(
        modifier = Modifier
            .fillMaxSize()
            // 预热页与可见页共用同一个图形层节点：预热帧把整页录进这一层，点亮时只把
            // 图层 alpha 从 0 改成 1，显示列表原样复用，不再在点下去那一帧重录整页。
            // 原来 warming→visible 会把 graphicsLayer 整节从修饰符链里拿掉，层连同
            // 录好的显示列表一起销毁，预热等于白做，首次切 tab 仍要重新录一遍整页。
            // graphicsLayer 放在最前：后面的 zIndex / 触摸拦截 / parked 增删只改动
            // 它们自己的节点，不会把这一节顶掉重建。
            .graphicsLayer { alpha = if (visible) 1f else 0f }
            .zIndex(if (warming) -1f else 0f)
            .then(
                if (warming) {
                    // 看不见的预热页必须拦掉所有触摸：它在最底层，当前页空白处
                    // 没有可命中节点时事件会穿过来，用户等于隔空点了预热页。
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
                } else {
                    Modifier
                },
            )
            .then(if (!visible && !warming) Modifier.parked() else Modifier),
    ) {
        // 把「是否在前台」传给页面内容：后台页可据此冻结重量级刷新，
        // 等用户切回来那一帧再一次性应用，避免我的页点开关时后台课表全量重算。
        CompositionLocalProvider(LocalTabVisible provides visibility) {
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

/**
 * dock tab 里「图标 + 文字」两行的尺码。**只属于这颗 tab**，别和 DockMetrics 的
 * `DOCK_PILL_*`（贴底胶囊的 24dp / 10sp）合并：tab 在 48dp 内高里既定的一档就是这套。
 * 2026-12-10 曾定过「tab 不要改」，2026-12-22 做 H1 时用户拍板把文案从 9sp 升到 12sp
 * （HIG Typography 最小 11pt），图标 21dp 保持原样。
 */
private val TAB_ITEM_ICON_SIZE = 21.dp

/**
 * dock tab 文案 12sp（`AppType.Footnote`）：HIG Typography 最小 11pt，原 9sp 低于下限（H1，2026-12-22）。
 * 图标仍 21dp 不动，1.0 下整行 38dp 装得进 48dp 内高。
 */
private val TAB_ITEM_LABEL_SIZE = AppType.Footnote

/**
 * tab 文案跟随系统字号的上限：12sp × 1.4 = 16.8sp（行高 21sp），加 21dp 图标仍在 48dp 内高里，
 * 3 个字宽也放得下；不封顶的话 2.0 字号下 "Today" 会被裁成 "Toda"（H1 真机实测）。
 * iOS tab bar 标题本来就不跟 Dynamic Type 放大，这里只让它随字号略增。
 */
private const val TAB_LABEL_MAX_FONT_SCALE = 1.4f

/** 图标与文字的间距。 */
private val TAB_ITEM_GAP = 2.dp

@Composable
private fun NavIcon(
    icon: ImageVector,
    label: String,
) {
    // 未选中的 icon 与文字都是次级灰（TextSecondary），退到glass后面不抢视线；
    // 「选中」不靠给整个 tab 换色：dock 的水滴采样层（LiquidBottomTabs）里那份
    // alpha=0 的副本整层 tint 成 DockInk（浅黑 / 深白），所以只有被水滴盖住的那一段变黑，
    // 水滴滑走之后同一位置又回到灰。
    // 水滴内图标**保持常规描边、不加粗**（2026-12-17 用户要求）：两层共用同一份 content，
    // 图标几何完全一致，只差水滴层的着色。
    // dock tab 的尺码与贴底胶囊的 DOCK_PILL_* **有意分开**：2026-12-10 用户要求
    // 「tab 不要改、还原」，2026-12-22 H1 用户拍板把文案升到 12sp、不跟上 2.0 的无限放大。
    val density = LocalDensity.current
    val labelDensity = remember(density) {
        Density(density.density, fontScale = density.fontScale.coerceAtMost(TAB_LABEL_MAX_FONT_SCALE))
    }
    CompositionLocalProvider(LocalDensity provides labelDensity) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TAB_ITEM_GAP),
        ) {
            Icon(
                imageVector = icon,
                // 图标不念 label：下面 Text 已经把「Today / 课表 / 我的」念了一遍，
                // 图标再带同一句会读成「Today，Today」。图标只是文字的装饰（M1，2026-12-21）。
                contentDescription = null,
                modifier = Modifier.size(TAB_ITEM_ICON_SIZE),
                tint = TextSecondary,
            )
            Text(
                text = label,
                style = TextStyle(
                    fontSize = TAB_ITEM_LABEL_SIZE,
                    // +3：12sp 的行高留到 15sp，"Today" 的 y 下伸部不被裁（H1）。
                    lineHeight = (TAB_ITEM_LABEL_SIZE.value + 3).sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = TextSecondary,
                maxLines = 1,
            )
        }
    }
}
