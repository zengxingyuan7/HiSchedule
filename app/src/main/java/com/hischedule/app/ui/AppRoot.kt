package com.hischedule.app.ui

import android.os.SystemClock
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.kyant.backdrop.catalog.components.LocalLiquidBottomTabDropLayer
import com.hischedule.app.data.NavStateStore
import com.hischedule.app.scraper.ImportScreen
import com.hischedule.app.scraper.JwSchool
import com.hischedule.app.scraper.JwSchools
import com.hischedule.app.scraper.NativeImportScreen
import com.hischedule.app.ui.components.CreateSemesterSheet
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.components.GlassSheetHost
import com.hischedule.app.ui.components.AppConfirmDialog
import com.hischedule.app.ui.components.AppDialogOverlay
import com.hischedule.app.ui.components.GlassSheetOverlay
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.LocalGlassRecordingSuppressed
import com.hischedule.app.ui.components.GlassRecordingOverride
import com.hischedule.app.ui.components.noRippleClick
import com.hischedule.app.ui.course.AddCourseScreen
import com.hischedule.app.ui.course.CourseManageScreen
import com.hischedule.app.ui.emptyroom.EmptyRoomScreen
import com.hischedule.app.ui.exam.ExamScreen
import com.hischedule.app.ui.grade.GradeScreen
import com.hischedule.app.ui.semester.SemesterScreen
import com.hischedule.app.ui.settings.AboutScreen
import com.hischedule.app.ui.settings.ChangelogScreen
import com.hischedule.app.ui.settings.LicenseDoc
import com.hischedule.app.ui.settings.LicenseScreen
import com.hischedule.app.ui.settings.LicenseTextScreen
import com.hischedule.app.ui.settings.NotificationSettingsScreen
import com.hischedule.app.ui.settings.TimetableSettingsScreen
import com.hischedule.app.ui.settings.MineScreen
import com.hischedule.app.ui.settings.SemesterWeeksSheet
import com.hischedule.app.ui.settings.StartDateSheet
import com.hischedule.app.ui.theme.Accent
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.AppSurface
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.hischedule.app.ui.theme.WarningInk
import com.hischedule.app.ui.design.DialogNote
import com.hischedule.app.domain.BACKUP_MAX_BYTES
import com.hischedule.app.ui.today.TodayScreen
import com.hischedule.app.ui.week.WeekScreen
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** 二级页导航栈的根：本身不画任何东西，tab 页面由常驻容器负责。 */
private const val ROUTE_TABS = "tabs"
private const val ROUTE_IMPORT = "import"
/** 旧网页登录页：已适配学校走原生登录，这里只当「协议变天」时的兼容入口。 */
private const val ROUTE_IMPORT_WEB = "importWeb"
private const val ROUTE_SEMESTERS = "semesters"
private const val ROUTE_NOTIFICATIONS = "notifications"
private const val ROUTE_TIMETABLE = "timetableSettings"
private const val ROUTE_ADD_COURSE = "addCourse"
private const val ROUTE_COURSE_MANAGE = "courseManage"
/** 课程管理进来的编辑页：整门课的全部时段都铺开（课程卡片只读，不再有「只看一段」的入口）。 */
private const val ROUTE_COURSE_EDITOR_ALL = "courseEditorAll/{courseId}"
private const val ROUTE_ABOUT = "about"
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
 * 只留「回到这一页还有意义」的只读页。导入 / 加课 / 课程编辑这些半路表单
 * 不恢复：隔了几小时再打开，落在半填的表单上比落在 tab 上更没有道理；其中导入页还
 * 依赖 `importSchool` 那份 remember 状态，冷启动时它一定是空的，恢复回来只会闪退回去。
 */
private val RESTORABLE_ROUTES = setOf(
    ROUTE_ABOUT,
    ROUTE_CHANGELOG,
    ROUTE_LICENSES,
    ROUTE_NOTIFICATIONS,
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

/**
 * JSON 导入允许读进内存的最大字节数：4 MB。
 *
 * 课表备份是几十 KB 的文本。文件选择器的筛选条件是 `application/octet-stream`（有些
 * 文件管理器会把 .json 标成它），用户完全可能选到一个视频或安装包；`readBytes()`
 * 会把它整个吞进堆里，几十 MB 足够让低端机上直接 OOM。先看大小，超了就不读。
 */
private const val MAX_SCHEDULE_JSON_BYTES = 4L * 1024 * 1024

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
fun AppRoot(vm: ScheduleViewModel, coldStart: Boolean = true) {
    // 上次离开时停在哪一页（见 NavStateStore）。
    //
    // 只在这两种情况之外用：Activity 因配置变更重建、或进程被系统回收后由系统带着
    // savedInstanceState 拉起来——那两种情况下 rememberSaveable 和 NavController
    // 自己就能还原，这里读到的值会和栈里的一致，不会多压一页。
    //
    // 同步读 SharedPreferences 是有意的：恢复得赶在第一帧之前，走 DataStore 要等异步
    // 首值，会先画一帧今日页再跳到目标页，用户看到的就是「闪一下」。
    val context = LocalContext.current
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
    // 初值取冷启动读到的那一页；由系统还原时 rememberSaveable 会用撤回的旧值盖掉它。
    var tabIndex by rememberSaveable { mutableIntStateOf(restored?.tab ?: TAB_TODAY) }

    // 记住落点：tab 序号 + 可恢复的二级页（半路表单不记，见 persistedRouteOf）。
    // 写入走 apply()，不阻塞切页；读取只在冷启动那一次。
    // 传的是 Compose 手里的 context 而不是 applicationContext：要顺着它找到 Activity
    // 才能取到当前任务 id（任务被划掉重开时 id 会变，见 NavStateStore）。
    val persistedRoute = remember(subRoute) { subRoute?.let(::persistedRouteOf) }
    LaunchedEffect(tabIndex, persistedRoute) {
        NavStateStore.save(context, tabIndex, persistedRoute)
    }
    // 选择面板的宿主：面板必须从录制层外面画出来（否则玻璃会采到自己，见 GlassSheet.kt），
    // 各页面只负责 show 一段内容进来。
    val glassSheet = remember { GlassSheetHost() }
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
    // 预热页同理：初值跟着 tabIndex（= 首帧可见页，不为 -1，避免可见页反被当成预热层压底），
    // 但首帧不真预热——真正要预热的 TAB_WEEK 由下面的 effect 在空闲帧补进来。
    var warmingTab by remember { mutableIntStateOf(tabIndex) }

    // 首帧画完之后再预热本周页。本周页是整张课表网格，组合 + 首次布局 + 首次画文字是最重的
    // 一笔冷启动开销；挪到这里付，首屏 TodayScreen 不被它拖住。
    // 用 withFrameNanos 空两帧：第一帧让首屏（今日页 + dock）真正画出来，第二帧才开始预热，
    // 免得预热和首屏挤在同一帧、卡感只是从「第一帧」挪到「第二帧」而不是消失。
    // dataReady 门控：库还没读完时 semester 不确定，此时建 Pager 会先落在第 1 周、
    // 数据到了再滚到本周（闪一下第一周）。等它就绪，第一帧落点就是本周。
    val dataReady by vm.dataReady.collectAsState()
    LaunchedEffect(dataReady) {
        if (!dataReady) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        // 用户可能在这两帧里就点了 tab（selectTab 会把 warmingTab 置 -1 并纳入该页）：
        // 那时别再抢占、也别把已经可见的页压成 alpha=0，直接放弃本次预热。
        if (warmingTab == -1) return@LaunchedEffect
        if (TAB_WEEK in composedTabs) return@LaunchedEffect
        // 恢复进来时当前页可能不是今日页：只预热「当前页旁边那一页」，别把用户正在看的
        // 页当预热层。当前是今日页就预热本周；否则不预热（那页本就在 composedTabs 里可见）。
        if (tabIndex == TAB_TODAY) {
            warmingTab = TAB_WEEK
            composedTabs = composedTabs + TAB_WEEK
        }
    }

    // 导课用的学校：入口进去时定死为唯一那所已适配学校；「⋯ → 手动网页导入」会换成
    // 原始 school（网页页自己切校园网 / WEBVPN）。null 只会在进程回收恢复时出现。
    var importSchool by remember { mutableStateOf<JwSchool?>(null) }
    // 从考试 / 成绩页的「去登录」提示跳来导课时，记下来源路由：导完（或仅登录就返回）
    // 要回这一页并补刷一次。null 表示常规导课入口，照旧回周课表、不动来源页。
    var importReturnRoute by remember { mutableStateOf<String?>(null) }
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
        warmingTab = -1
        if (index !in composedTabs) composedTabs = composedTabs + index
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
            //
            // 带动作的消息多挂一个文字按钮，点击后 showSnackbar 返回 ActionPerformed：
            // 在这里执行动作，而不是在胶囊渲染处直接导航——那边拿不到协程作用域，
            // 也让「提示归提示、动作归动作」两件事分开。
            showing = message to launch {
                val label = when (message.action) {
                    UiMessageAction.ReLogin -> "去登录"
                    else -> null
                }
                val result = snackbarState.showSnackbar(
                    message = message.text,
                    actionLabel = label,
                    // 带按钮的要多留几秒给人看和点；纯文字照旧短时长。
                    duration = if (label != null) SnackbarDuration.Long else SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    when (message.action) {
                        UiMessageAction.ReLogin -> {
                            // 记下当前二级页作为来源，导完回这里补刷。
                            importReturnRoute = navController.currentBackStackEntry
                                ?.destination?.route
                                ?.takeIf { it == ROUTE_EXAMS || it == ROUTE_GRADES }
                            importSchool = JwSchools.all.firstOrNull { it.native != null }
                                ?: JwSchools.all.first()
                            navigateSub(ROUTE_IMPORT)
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    // dock 的出现时机单独用一份状态控制，不能再直接跟 hasSubPage 走。
    // 玻璃是半透明的，只要它和二级页同框，就会把二级页的文字折射进胶囊里：
    // 打开二级页时 dock 若是淡出，那 100 多毫秒里新页面的文字全透出来；
    // 返回时同理，二级页还没退干净 dock 就开始淡入，透出来的还是它的字。
    // 所以：进二级页立刻收起（不放退场动画），返回则等二级页收完再淡入。
    // JSON 导入：入口是课表顶栏右侧「+」的菜单，但导航栈与「导入前课表是否为空」
    // 都记在 AppRoot，所以 launcher 和下面的动作都注册在这一层，回调交给课表页的按钮。
    val uiScope = rememberCoroutineScope()
    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uiScope.launch {
            // 先看大小再读：选到视频 / 安装包时没必要把它整个吞进内存（见 MAX_SCHEDULE_JSON_BYTES）。
            // 拿不到长度（部分 provider 返回 UNKNOWN_LENGTH 或直接抛）就跳过这一步，照常读。
            val size = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            }.getOrNull()
            if (size != null && size > MAX_SCHEDULE_JSON_BYTES) {
                vm.postMessage("导入失败：文件太大，不像课表备份")
                return@launch
            }
            runCatching {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: error("读不到文件内容")
                // 边读边数：`length()` 只对付得了会报长度、且报得准的 provider
                // （文件管理器、网盘常常给 UNKNOWN_LENGTH，甚至给个假的），
                // 真正拦住 OOM 的必须是「读到上限就停」这一层。
                stream.use { readCappedUtf8(it, MAX_SCHEDULE_JSON_BYTES) }
            }.onSuccess { text ->
                if (text == null) {
                    vm.postMessage("导入失败：文件太大，不像课表备份")
                } else {
                    vm.importScheduleJson(text)
                }
            }.onFailure {
                vm.postMessage("导入失败：读不到文件内容")
            }
        }
    }
    // ── 完整备份 / 恢复 ──────────────────────────────────────────────────────
    // 和上面「单张课表 JSON」是两条通路：那条导一张课表，这条导整库（含学期、作息、
    // 考试、成绩、设置）。导出同样走系统「另存为」，恢复用 OpenDocument 读回来。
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
                vm.markBackupExported()
                vm.postMessage("已导出备份")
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
            // 先看大小再读，和 JSON 导入同一套理由（见 MAX_SCHEDULE_JSON_BYTES）：
            // 用户完全可能选到一个视频，几十 MB 全进堆里就直接 OOM。备份的门槛放宽到 8 MB。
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

    // 「教务导课」入口：已适配学校只有广东海洋大学一所，选学校是多余的一步，
    // 直接落进教务系统页（ROUTE_IMPORT）。导入完再直接回到周课表——开学日不用再问：
    // 课表是从校历取的（第 1 周周一就是真实开学日），已经有真数据了。
    val openSchoolImport: () -> Unit = {
        // 常规入口不设来源页：导完照旧回周课表。
        importReturnRoute = null
        importSchool = JwSchools.all.firstOrNull { it.native != null } ?: JwSchools.all.first()
        navigateSub(ROUTE_IMPORT)
    }

    // 离开导课页（导完、或只登录就返回）时统一走这里。
    // 有来源页（考试 / 成绩的「去登录」提示）就回那页并显式补刷一次——用户可能只是重登，
    // 没走导入，静默补抓不一定跑过；没有来源页就照旧回周课表。原生页和网页页共用。
    val finishImportReturn: () -> Unit = {
        val back = importReturnRoute
        importReturnRoute = null
        if (back != null) {
            navController.popBackStack(back, inclusive = false)
            when (back) {
                ROUTE_EXAMS -> vm.refreshExams(context)
                ROUTE_GRADES -> vm.refreshGrades(context)
            }
        } else {
            navController.popBackStack(ROUTE_TABS, inclusive = false)
            selectTab(TAB_WEEK)
        }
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
    // 录制层只留那层底色：dock 这时是收起的、那一页的玻璃控件都走空采样（emptyBackdrop），
    // 看不出差别，但 WebView 不再被重录进 GraphicsLayer —— 部分机型上那正是「进网页就不停闪屏」的来源。
    val glassRecordingSuppressed = remember { mutableStateOf(false) }
    val glassBackdrop = rememberLayerBackdrop {
        drawRect(glassBackdropColor)
        // 网页导课页平时不录 WebView（会撕裂闪屏）；只有它的学期面板打开时才临时恢复，
        // 让两页的面板共用同一套真采样玻璃（见 HostedTermSyncSheet）。
        if (!glassSkipContent.value &&
            (!glassRecordingSuppressed.value || GlassRecordingOverride.active)
        ) drawContent()
    }

    // 「点击空白退出输入」的两个执行者：焦点系统知道是谁在输入，键盘控制器负责收面板。
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    // 整个 App 自己在最底下铺一层 AppBackground。
    // 以前只有二级页（SubPage）铺这层色，tab 页面（课表/我的）是透明的，
    // 露出来的是窗口默认底色 #FAFAFA —— 中性白、不带蓝调，
    // 于是「我的页」和「从我的进子页」两张页面的灰看起来不一样。
    // 现在统一由这里铺底，两边取的是同一个色值。
    Box(
        Modifier
            .fillMaxSize()
            .background(AppBackground)
            // 全 App 一条规矩：**输入状态下点任何空白处就退出输入**（收键盘 + 放焦点）。
            //
            // 放在这一层而不是各页自己写：输入框散在导课页（学号 / 密码 / 验证码）、
            // 加课页（课程名 / 教室 / 教师）、网页登录卡里，页面各写一遍必漏；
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        // 纯文字沿用原来的 20dp 左右留白；带按钮时右侧收一点，
                                        // 让按钮和文字之间的空隙不比两端留白更宽。
                                        modifier = Modifier.padding(
                                            start = 20.dp,
                                            end = if (data.visuals.actionLabel != null) 14.dp else 20.dp,
                                            top = 10.dp,
                                            bottom = 10.dp,
                                        ),
                                    ) {
                                        Text(
                                            text = data.visuals.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            // 带按钮时正文左对齐，按钮贴在右边；纯文字仍居中。
                                            textAlign = if (data.visuals.actionLabel != null) {
                                                TextAlign.Start
                                            } else {
                                                TextAlign.Center
                                            },
                                            // 一句话的事，最多两行；再长就省略，别让胶囊长成一块板。
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (data.visuals.actionLabel != null) {
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                text = data.visuals.actionLabel!!,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Accent,
                                                maxLines = 1,
                                                // performAction 让上面的 showSnackbar 收到
                                                // ActionPerformed，动作在那里统一执行。
                                                modifier = Modifier.noRippleClick { data.performAction() },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                ) { _ ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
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
                            composedTabs = composedTabs,
                            warmingTab = warmingTab,
                            today = {
                                TodayScreen(
                                    vm = vm,
                                    // 课程上方那一行入口：考试 / 成绩 / 空教室。三者都从这一页进，
                                    // 是一次性的「去查教务的另一件事」，不占 dock 的位置。
                                    onOpenExams = { navigateSub(ROUTE_EXAMS) },
                                    onOpenGrades = { navigateSub(ROUTE_GRADES) },
                                    onOpenEmptyRooms = { navigateSub(ROUTE_EMPTY_ROOMS) },
                                )
                            },
                            week = {
                                WeekScreen(
                                    vm = vm,
                                    // 顶栏右侧「+」的三个入口：导航和导入起点状态留在 AppRoot，
                                    // 课表页只负责把菜单摆出来、把点击转回来。
                                    onOpenSchoolImport = openSchoolImport,
                                    // 还没有选中课表时先解决「加进哪张」：有课表就带用户去
                                    // 课表管理挑一张，一张都没有才新建——手动添课必须有学期可落（外键），
                                    // 但不能替他猜一个学期。
                                    onOpenAddCourse = {
                                        when {
                                            selectedSemester != null ->
                                                navigateSub(ROUTE_ADD_COURSE)
                                            vm.semesters.value.orEmpty().isNotEmpty() ->
                                                navigateSub(ROUTE_SEMESTERS)
                                            else -> glassSheet.show { close ->
                                                CreateSemesterSheet(
                                                    onCreate = { name, startDate ->
                                                        close()
                                                        vm.addSemester(name, startDate)
                                                        navigateSub(ROUTE_ADD_COURSE)
                                                    },
                                                    onDismiss = close,
                                                )
                                            }
                                        }
                                    },
                                    onImportJson = {
                                        importJsonLauncher.launch(
                                            arrayOf("application/json", "text/plain", "application/octet-stream"),
                                        )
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
                                    onOpenNotifications = { navigateSub(ROUTE_NOTIFICATIONS) },
                                    onOpenTimetable = { navigateSub(ROUTE_TIMETABLE) },
                                    onOpenAbout = { navigateSub(ROUTE_ABOUT) },
                                    // 备份：导出走「另存为」，恢复走系统选文件。
                                    onExportBackup = exportBackup,
                                    onRestoreBackup = {
                                        restoreBackupLauncher.launch(
                                            arrayOf("application/json", "text/plain", "application/octet-stream"),
                                        )
                                    },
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
                        subPage(ROUTE_IMPORT) {
                            // 导入完成直接落到周课表：清空二级页栈。tab 内容本来就常驻，
                            // 不用再导航一次，也就不会出现导入页「复活」的问题。
                            // 不再追问开学日期：校历已经给出第 1 周周一，落库的就是真值。
                            val picked = importSchool
                            when {
                                // 兜底：importSchool 只是 remember 状态，进程被回收后可能为空。
                                // 别拿空 school 去开网页——那一页没有「自定义网址」入口，
                                // 打开只会是一片空白。直接退回；正常入口进来一定已设好学校。
                                picked == null -> LaunchedEffect(Unit) {
                                    importReturnRoute = null
                                    navController.popBackStack()
                                }
                                picked.native != null -> {
                                    // 已适配学校：原生登录（账密 + 企业微信动态码），页面上没有 WebView。
                                    NativeImportScreen(
                                        vm = vm,
                                        school = picked,
                                        // 重登进来后即便没点导入就返回，也回来源页补刷一次——
                                        // 只重新登录、数据没换过的情况最常见。
                                        onBack = finishImportReturn,
                                        onImported = finishImportReturn,
                                        // 手动网页导入：协议被学校改掉时的后路。
                                        // 传原始 school，不在这里按原生通道换地址——网页页自己
                                        // 有两个入口（校园网 / WEBVPN），默认 WEBVPN，顶栏可切。
                                        onOpenWeb = { web ->
                                            importSchool = web
                                            navigateSub(ROUTE_IMPORT_WEB)
                                        },
                                    )
                                }
                                // 没登记原生通道的学校（现在没有这种学校，留着兜底）：
                                // 只能走手动网页导入。
                                else -> ImportScreen(
                                    vm = vm,
                                    school = picked,
                                    onBack = finishImportReturn,
                                    onImported = finishImportReturn,
                                )
                            }
                        }
                        subPage(ROUTE_IMPORT_WEB) {
                            // 这条路由只有一个来源：「⋯ → 手动网页导入」。
                            // 用户点了「网页」，就该看见真网页并在上面自己登录、自己翻到课表页；
                            // 顶栏「导入」只认当前页（旧版那套），不按学期去调接口。
                            val picked = importSchool
                            if (picked == null) {
                                LaunchedEffect(Unit) {
                                    importReturnRoute = null
                                    navController.popBackStack()
                                }
                            } else {
                                ImportScreen(
                                    vm = vm,
                                    school = picked,
                                    // 常规来源（⋯ → 网页导入）只退一层回原生导课页，保住那条后路；
                                    // 从考试 / 成绩的「去登录」转进来则直接回来源页并补刷。
                                    onBack = {
                                        if (importReturnRoute != null) finishImportReturn()
                                        else popBack()
                                    },
                                    onImported = finishImportReturn,
                                )
                            }
                        }
                        subPage(ROUTE_SEMESTERS) {
                            // 新建课表只建空课表（学年 + 学期），课程稍后手动添加或从课表页导入。
                            SemesterScreen(vm = vm, onBack = popBack)
                        }
                        subPage(ROUTE_NOTIFICATIONS) {
                            NotificationSettingsScreen(vm, onBack = popBack)
                        }
                        subPage(ROUTE_TIMETABLE) {
                            // 全 App 只有一套作息，入口直接落在编辑页，没有再套一层列表。
                            TimetableSettingsScreen(vm = vm, onBack = popBack)
                        }
                        subPage(ROUTE_ADD_COURSE) {
                            AddCourseScreen(vm, onBack = popBack)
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
                            ExamScreen(vm = vm, onBack = popBack)
                        }
                        subPage(ROUTE_GRADES) {
                            GradeScreen(vm = vm, onBack = popBack)
                        }
                        subPage(ROUTE_EMPTY_ROOMS) {
                            EmptyRoomScreen(vm = vm, onBack = popBack)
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
        }

        // dock 宽度按「单格宽度固定」的口径算：每格宽度保持不变，tab 数量变化时只让整条
        // 变宽 / 变窄，而不是把图标拉开、水滴撑大。现在三个 tab（今日 / 本周 / 我的），
        // TAB_COUNT 就是 3，下面的 /3f 与它对齐；以后增删 tab 时改 TAB_COUNT 即可。
        //
        // 160dp 是两侧共留的边距（原来是 144dp）。dock 高度缩到 56 之后，
        // 如果宽度不动，格子会显得又宽又扁、图标像是被摊开贴在一条长条上。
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
                            icon = when (index) {
                                TAB_TODAY -> AppIcons.CalendarEvent
                                TAB_WEEK -> AppIcons.CalendarWeek
                                else -> AppIcons.User
                            },
                            filledIcon = when (index) {
                                TAB_TODAY -> AppIcons.CalendarEventFilled
                                TAB_WEEK -> AppIcons.CalendarWeekFilled
                                else -> AppIcons.UserFilled
                            },
                            label = when (index) {
                                TAB_TODAY -> "今日"
                                TAB_WEEK -> "本周"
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
                // 破坏性动作：标题下面这句是用户唯一会读的一行，必须说清后果。
                subtitle = "本机现有的课表、考试、成绩与设置都会被替换。",
                destructive = true,
                // 写库期间不允许再按：连点两次会拿同一份备份覆盖两遍。
                primaryLabel = if (restoring) "正在恢复…" else "替换本机数据",
                primaryEnabled = !restoring,
                onPrimary = { vm.confirmRestore(context) },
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

        // 选择面板画在最上层：dock 之后、对话框之前。没有面板时它什么都不组合，
        // 也不会挡住任何触摸。
        GlassSheetOverlay(host = glassSheet, backdrop = glassBackdrop)

        // 确认弹窗和选择面板共用同一份 backdrop，所以必须画在录制层**外面**的同一层。
        // 它不再是独立 Dialog 窗口——那样拿不到真实 backdrop，玻璃会比面板透得多。
        AppDialogOverlay(backdrop = glassBackdrop)

        // 这里原来还有一张「开学日期对一下」的提醒卡（教务导完、课表本来是空的就问一句）。
        // 已删除：现在导课的开学日取自校历第 1 周，落库的就是真值，再问一遍只是打扰。
        // 需要改日期的人在「课表管理」里自己改。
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
    today: @Composable () -> Unit,
    week: @Composable () -> Unit,
    mine: @Composable () -> Unit,
) {
    val selected = tabIndex()
    Box(Modifier.fillMaxSize()) {
        TabSlot(
            composed = composedTabs.contains(TAB_TODAY),
            visible = selected == TAB_TODAY,
            warming = warmingTab == TAB_TODAY,
            content = today,
        )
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

/**
 * dock tab 里「图标 + 文字」两行的尺码。**只属于这颗 tab**，别和 DockMetrics 的
 * `DOCK_PILL_*`（贴底胶囊的 24dp / 10sp）合并：tab 在 48dp 内高里既定的一档就是这套，
 * 用户 2026-12-10 明确要求「tab 不要改，还原」。
 */
private val TAB_ITEM_ICON_SIZE = 21.dp
private val TAB_ITEM_LABEL_SIZE = 9.sp

/** 图标与文字的间距。 */
private val TAB_ITEM_GAP = 2.dp

@Composable
private fun NavIcon(
    icon: ImageVector,
    filledIcon: ImageVector,
    label: String,
) {
    // 未选中的 icon 与文字都是次级灰（TextSecondary），退到glass后面不抢视线；
    // 「选中」不靠给整个 tab 换色：dock 的水滴采样层（LiquidBottomTabs）里那份
    // alpha=0 的副本整层 tint 成 DockInk（黑），所以只有被水滴盖住的那一段变黑，
    // 水滴滑走之后同一位置又回到灰。
    // 这一层同时也是「水滴内显示实心图标」的开关：LiquidBottomTabs 在水滴层把
    // LocalLiquidBottomTabDropLayer 置 true，这里据此换成 filled 几何——被水滴盖住的
    // 图标同时变黑、变实心，滑走后回到描边。两层共用同一份 content，只有图标几何不同。
    // dock tab 的尺码与贴底胶囊的 DOCK_PILL_* **有意分开**：2026-12-10 用户要求
    // 「tab 不要改、还原」，改回 21dp + 9sp 之后不要再把这组并进 DockMetrics。
    val inDropLayer = LocalLiquidBottomTabDropLayer.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TAB_ITEM_GAP),
    ) {
        Icon(
            imageVector = if (inDropLayer) filledIcon else icon,
            contentDescription = label,
            modifier = Modifier.size(TAB_ITEM_ICON_SIZE),
            tint = TextSecondary,
        )
        Text(
            text = label,
            style = TextStyle(
                fontSize = TAB_ITEM_LABEL_SIZE,
                lineHeight = (TAB_ITEM_LABEL_SIZE.value + 1).sp,
                fontWeight = FontWeight.Medium,
            ),
            color = TextSecondary,
            maxLines = 1,
        )
    }
}
