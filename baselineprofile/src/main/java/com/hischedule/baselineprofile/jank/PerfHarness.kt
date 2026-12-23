package com.hischedule.baselineprofile.jank

import android.graphics.PointF
import android.os.SystemClock
import android.view.MotionEvent
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingGfxInfoMetric
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.Metric
import androidx.benchmark.macro.StartupTimingMetric
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.time.LocalDate
import java.util.regex.Pattern
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Jank 基线套件的公共工具（见 docs/PERF_BASELINE_PLAN.md）。
 *
 * 设计约束：
 * - 所有跳转都断言到位：等不到目标就带着「当前界面文案」直接失败，不用 `?.click()` 静默跳过；
 * - 数据由 `SeedDataActivity` 从 `assets/perf-fixture.json` 整库覆盖，每次 `seedData()` 后
 *   `lastViewedWeek=4`、当前学期 2026-2027 第 1 学期、未登录、浅色、1.0 字号，保证可重复；
 * - 手势用 `MotionEvent` 逐帧注入（`injectInputEvent`），拖动时长固定，不用 `device.swipe`
 *   的默认速度，避免每轮速度不一致；
 * - 会改系统状态的用例（旋转 / 深浅色 / 2.0 字号）在 `finally` 里统一走 [restoreDeviceState]。
 */

const val APP = "com.hischedule.app"
const val SEED_ACTIVITY = "com.hischedule.app/.benchmark.SeedDataActivity"
const val SEED_TAG = "HiSeed"
const val ACTION_SHORTCUT_GRADES = "com.hischedule.app.action.SHORTCUT.GRADES"

// 种子数据口径（见 tools/perf/gen_fixture.py）——断言用，改 fixture 要同步改这里
const val SEED_WEEK = 4
const val SEED_GRADE_TOTAL = "共 55 门"
const val SEED_DIST_TOTAL = "累计 55 门课程"
const val SEED_EXAM_UPCOMING = "即将进行 · 12 场"
const val SEED_EXAM_PAST_PREV_YEAR = "已结束 · 9 场"
const val WEEKS_SHEET_NOTE = "调小后超出范围的课暂不显示，数据保留"

private val WEEK_HEADER_PATTERN = Pattern.compile("^第\\d+周，\\d+月\\d+日至.*")

fun failNow(message: String): Nothing = throw AssertionError(message)

fun device(): UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

/** 交互类场景：帧耗时 + gfxinfo 掉帧率。 */
@OptIn(ExperimentalMetricApi::class)
fun frameMetrics(): List<Metric> = listOf(FrameTimingMetric(), FrameTimingGfxInfoMetric())

/** 启动类场景：启动耗时 + 帧耗时 + gfxinfo。 */
@OptIn(ExperimentalMetricApi::class)
fun startupMetrics(): List<Metric> =
    listOf(StartupTimingMetric(), FrameTimingMetric(), FrameTimingGfxInfoMetric())

// ---------------------------------------------------------------- 基础等待 / 断言

fun waitUntil(timeoutMs: Long, what: String, block: () -> Boolean) {
    val deadline = SystemClock.uptimeMillis() + timeoutMs
    while (SystemClock.uptimeMillis() < deadline) {
        if (block()) return
        Thread.sleep(60)
    }
    failNow("等待超时（${timeoutMs}ms）：$what")
}

/** 当前屏幕上能读到的文案 / 描述，失败信息里带上，方便一眼看出停在哪一页。 */
fun UiDevice.visibleLabels(): String =
    findObjects(By.pkg(APP))
        .mapNotNull { node ->
            val text = node.text?.takeIf { it.isNotBlank() }
            val desc = node.contentDescription?.takeIf { it.isNotBlank() }
            when {
                text != null -> text
                desc != null -> "[$desc]"
                else -> null
            }
        }
        .distinct()
        .take(80)
        .joinToString(" | ")

fun UiDevice.await(
    selector: BySelector,
    timeoutMs: Long = 6_000,
    what: String = selector.toString(),
): UiObject2 = wait(Until.findObject(selector), timeoutMs)
    ?: failNow("等不到 $what；当前界面：${visibleLabels()}")

fun UiDevice.awaitText(text: String, timeoutMs: Long = 6_000): UiObject2 =
    await(By.text(text), timeoutMs, "文案「$text」")

fun UiDevice.awaitDesc(desc: String, timeoutMs: Long = 6_000): UiObject2 =
    await(By.desc(desc), timeoutMs, "描述「$desc」")

fun UiDevice.tap(selector: BySelector, timeoutMs: Long = 6_000, what: String = selector.toString()): UiObject2 {
    val node = await(selector, timeoutMs, what)
    node.click()
    return node
}

fun UiDevice.tapText(text: String, timeoutMs: Long = 6_000): UiObject2 = tap(By.text(text), timeoutMs, "文案「$text」")

fun UiDevice.tapDesc(desc: String, timeoutMs: Long = 6_000): UiObject2 = tap(By.desc(desc), timeoutMs, "描述「$desc」")

fun UiObject2.center(): PointF {
    val b = visibleBounds ?: failNow("节点没有 bounds")
    return PointF(b.exactCenterX(), b.exactCenterY())
}

fun UiDevice.pressBackAndWaitGone(text: String, timeoutMs: Long = 3_000) {
    pressBack()
    val gone = wait(Until.gone(By.text(text)), timeoutMs)
    if (gone != true) {
        failNow("按返回后「$text」仍在界面上；当前界面：${visibleLabels()}")
    }
}

// ---------------------------------------------------------------- 系统状态

fun UiDevice.shell(cmd: String): String = executeShellCommand(cmd)

fun UiDevice.isLandscape(): Boolean = displayWidth > displayHeight

/** 竖屏 → 横屏（user_rotation=1），等 Display 宽高互换 + 首帧重排落定。 */
fun UiDevice.rotateToLandscape(timeoutMs: Long = 8_000) {
    if (!isLandscape()) {
        shell("settings put system accelerometer_rotation 0")
        shell("settings put system user_rotation 1")
        waitUntil(timeoutMs, "旋转到横屏") { isLandscape() }
    }
    waitForIdle()
    Thread.sleep(350)
}

/** 恢复自动旋转 + 竖屏；若机身姿态让传感器不回来，退回锁定 0°。 */
fun UiDevice.rotateToPortrait(timeoutMs: Long = 8_000) {
    if (isLandscape()) {
        shell("settings put system accelerometer_rotation 1")
        shell("settings put system user_rotation 0")
        var back = false
        val deadline = SystemClock.uptimeMillis() + 2_500
        while (SystemClock.uptimeMillis() < deadline) {
            if (!isLandscape()) {
                back = true
                break
            }
            Thread.sleep(80)
        }
        if (!back) {
            shell("settings put system accelerometer_rotation 0")
            shell("settings put system user_rotation 0")
            waitUntil(timeoutMs, "恢复竖屏（锁定 0°）") { !isLandscape() }
        }
    }
    waitForIdle()
    Thread.sleep(350)
}

/** 切换系统深浅色（App 不重建 Activity），等系统值生效 + 主题与玻璃 backdrop 重录落定。 */
fun UiDevice.setNight(on: Boolean, settleMs: Long = 800) {
    val want = if (on) "yes" else "no"
    shell("cmd uimode night $want")
    waitUntil(3_000, "系统深色模式=$want") { shell("cmd uimode night").contains(want) }
    waitForIdle()
    Thread.sleep(settleMs)
}

fun UiDevice.ensureNight(on: Boolean, settleMs: Long = 200) {
    val isOn = shell("cmd uimode night").contains("yes")
    if (isOn != on) setNight(on, settleMs)
}

fun UiDevice.setFontScale(scale: Float) {
    shell("settings put system font_scale $scale")
    waitUntil(5_000, "font_scale=$scale") {
        shell("settings get system font_scale").trim().toFloatOrNull() == scale
    }
    // 字号变更会重建 Activity（fontScale 不在 configChanges 里），等重建落定
    Thread.sleep(600)
    waitForIdle()
}

fun UiDevice.ensureFontScale(scale: Float) {
    val current = shell("settings get system font_scale").trim().toFloatOrNull()
    if (current != scale) setFontScale(scale)
}

/** 用例 finally 兜底：竖屏 / 浅色 / 1.0 字号 / 杀掉被测进程。 */
fun restoreDeviceState() {
    val d = device()
    runCatching { d.shell("am force-stop $APP") }
    runCatching { d.shell("cmd uimode night no") }
    runCatching { d.shell("settings put system font_scale 1.0") }
    runCatching {
        d.shell("settings put system accelerometer_rotation 1")
        d.shell("settings put system user_rotation 0")
        val deadline = SystemClock.uptimeMillis() + 3_000
        while (d.isLandscape() && SystemClock.uptimeMillis() < deadline) Thread.sleep(80)
        if (d.isLandscape()) {
            d.shell("settings put system accelerometer_rotation 0")
            d.shell("settings put system user_rotation 0")
        }
    }
    Thread.sleep(300)
}

// ---------------------------------------------------------------- 种子数据 / 启动

/**
 * 用 benchmark 变体里的 `SeedDataActivity` 整库覆盖种子数据。
 * 内部先 force-stop、清 logcat、拉起 SeedDataActivity，轮询 `HiSeed` 标记直到 SEED_DONE；
 * 失败直接让用例失败。结束时再次 force-stop，保证下一次启动是冷启动。
 */
fun UiDevice.seedData() {
    val d = this
    d.shell("am force-stop $APP")
    d.shell("logcat -c")
    d.shell("am start -W -n $SEED_ACTIVITY")
    var out = ""
    waitUntil(20_000, "SeedDataActivity 注入种子数据（logcat $SEED_TAG）") {
        out = d.shell("logcat -d -s $SEED_TAG:I")
        out.contains("SEED_DONE") || out.contains("SEED_FAILED")
    }
    if (!out.contains("SEED_DONE")) {
        failNow("种子数据注入失败：\n$out")
    }
    d.shell("am force-stop $APP")
    Thread.sleep(120)
}

fun UiDevice.skipWelcomeIfNeeded() {
    val skip = findObject(By.text("暂不登录，先看看"))
    if (skip != null) {
        skip.click()
        awaitText("空教室", 6_000)
    }
}

/**
 * 今日页「有课表数据」的几种落地形态（任一出现即算数据到了）：
 * - 议程卡：进行中 / 下一节 / 即将开始（焦点格状态字），竖屏还有小注「今天 N 节 · HH:mm 结束」；
 * - 当天课全部上完或今天没课：空态文案「今天的课都上完啦」「今天没有课」「接下来两周没有课」。
 *
 * 不按「节 · 」单一文案等：横屏首屏放不下小注、它不进语义树；晚上课全部结束后页面也换成空态。
 * 数据没读出来时 contentReady 为 false，这一组文案一个都不会出现，所以仍能区分「还没加载」。
 */
private val TODAY_DATA_MARKERS = listOf(
    "节 · ",
    "进行中",
    "下一节",
    "即将开始",
    "今天的课都上完啦",
    "今天没有课",
    "接下来两周没有课",
)

/** 今日页就绪：快捷入口 + dock 三项 + 课表数据已落地（且不是「还没有课表」空态）。 */
fun UiDevice.waitTodayReady(timeoutMs: Long = 8_000) {
    awaitText("空教室", timeoutMs)
    awaitText("考试", timeoutMs)
    awaitText("成绩", timeoutMs)
    waitUntil(6_000, "今日页课表数据（议程卡状态字或当日空态文案）") {
        TODAY_DATA_MARKERS.any { findObject(By.textContains(it)) != null }
    }
    for (noData in listOf("还没有课表", "这张课表还没有课程", "去登录教务")) {
        if (findObject(By.textContains(noData)) != null) {
            failNow("今日页显示「$noData」，种子未注入或日期不在学期内？当前界面：${visibleLabels()}")
        }
    }
    dockTab("今日", timeoutMs)
    dockTab("课表", timeoutMs)
    dockTab("我的", timeoutMs)
}

fun UiDevice.weekHeader(timeoutMs: Long = 8_000): UiObject2 =
    await(By.desc(WEEK_HEADER_PATTERN), timeoutMs, "课表页表头（第N周，M月D日至M月D日）")

fun UiDevice.waitWeekReady(timeoutMs: Long = 8_000): UiObject2 {
    awaitDesc("选择周次", timeoutMs)
    awaitDesc("添加与管理课程", timeoutMs)
    return weekHeader(timeoutMs)
}

/** 我的页就绪：未登录态 + 课表管理 / 教学周数两项。横屏高度只有 ~361dp，「备份与恢复」在首屏之外，不要求它。 */
fun UiDevice.waitMineReady(timeoutMs: Long = 8_000) {
    awaitText("课表管理", timeoutMs)
    awaitText("教学周数", timeoutMs)
    if (!isLandscape()) awaitText("备份与恢复", timeoutMs)
}

/** 翻周后等表头完整落进屏幕（相邻页预组合时它的表头也在树里，必须看 bounds 才算停稳）。 */
fun UiDevice.awaitWeekSettled(week: Int, timeoutMs: Long = 5_000) {
    val selector = By.desc(Pattern.compile("^第${week}周，\\d+月\\d+日至.*"))
    waitUntil(timeoutMs, "翻到第${week}周并停稳（表头完整落在屏幕内）") {
        val node = findObject(selector) ?: return@waitUntil false
        val b = node.visibleBounds ?: return@waitUntil false
        val w = displayWidth
        b.width() > 0 && b.left >= 0 && b.right <= w && b.width() >= (w * 0.6f).roundToInt()
    }
    awaitText("第${week}周", 2_000)
}

/** 非启动类用例的 setup：系统状态归位（竖屏 / 浅色 / 指定字号）→ 注入种子 → 冷启动到今日页。 */
fun MacrobenchmarkScope.freshLaunch(seed: Boolean = true, fontScale: Float? = 1f) {
    val d = device
    d.rotateToPortrait()
    d.ensureNight(false)
    if (fontScale != null) d.ensureFontScale(fontScale)
    if (seed) d.seedData()
    killProcess()
    startActivityAndWait()
    d.skipWelcomeIfNeeded()
    d.waitTodayReady()
}

// ---------------------------------------------------------------- dock 与手势

/**
 * 找 dock 上的 tab：竖屏取最靠底的那个匹配，横屏取最靠左的那个匹配，
 * 避免和页内同名文案（如「课表」标题）撞车。
 */
fun UiDevice.dockTab(label: String, timeoutMs: Long = 6_000): UiObject2 {
    val deadline = SystemClock.uptimeMillis() + timeoutMs
    while (SystemClock.uptimeMillis() < deadline) {
        val matches = findObjects(By.text(label)).filter {
            val b = it.visibleBounds
            b != null && b.width() > 0 && b.height() > 0
        }
        if (matches.isNotEmpty()) {
            return if (isLandscape()) {
                matches.minByOrNull { it.visibleBounds.left }!!
            } else {
                matches.maxByOrNull { it.visibleBounds.bottom }!!
            }
        }
        Thread.sleep(60)
    }
    failNow("找不到 dock 上的「$label」；当前界面：${visibleLabels()}")
}

fun UiDevice.tapDock(label: String, timeoutMs: Long = 6_000) {
    dockTab(label, timeoutMs).click()
}

/**
 * 逐帧注入一次按下 → 匀速移动 → 抬起。每 ~8ms 一个 MOVE 事件（对齐 120Hz），
 * durationMs 固定，保证慢拖 / 快甩每轮速度一致。
 */
fun UiDevice.dragSlow(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    durationMs: Long = 700,
    holdMs: Long = 60,
) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    // 统一 downTime：用按下那一帧的事件时间做基准
    val downTime = SystemClock.uptimeMillis()
    fun inject(action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
        automation.injectInputEvent(event, false)
        event.recycle()
    }
    inject(MotionEvent.ACTION_DOWN, x1, y1)
    if (holdMs > 0) Thread.sleep(holdMs)
    val steps = max(1, (durationMs / 8).toInt())
    val start = SystemClock.uptimeMillis()
    for (i in 1..steps) {
        val t = i.toFloat() / steps
        val target = start + durationMs * i / steps
        val now = SystemClock.uptimeMillis()
        if (target > now) Thread.sleep(target - now)
        inject(MotionEvent.ACTION_MOVE, x1 + (x2 - x1) * t, y1 + (y2 - y1) * t)
    }
    if (holdMs > 0) Thread.sleep(holdMs)
    inject(MotionEvent.ACTION_UP, x2, y2)
}

fun UiDevice.fling(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 260) {
    dragSlow(x1, y1, x2, y2, durationMs = durationMs, holdMs = 0)
}

fun UiDevice.swipeUp(x: Float, y1: Float, y2: Float, durationMs: Long = 300) {
    dragSlow(x, y1, x, y2, durationMs = durationMs, holdMs = 0)
}

/**
 * 在可滚动页面上滑到某个文案出现且**完整落在屏幕中部**（找不到或还在屏幕外就按比例上滑，
 * 最多 maxSwipes 次）。ScrollPage 是 Column + verticalScroll，屏幕外的行也在语义树里，
 * 只看 findObject 会把屏外节点当成可见、点出屏幕外。
 */
fun UiDevice.scrollToText(text: String, maxSwipes: Int = 5): UiObject2 {
    fun onScreen(): UiObject2? {
        val node = findObject(By.text(text)) ?: return null
        val b = node.visibleBounds ?: return null
        val w = displayWidth
        val h = displayHeight
        val cy = b.exactCenterY()
        return if (b.width() > 0 && b.height() > 0 && b.left >= 0 && b.right <= w &&
            b.top >= 0 && b.bottom <= h && cy >= h * 0.10f && cy <= h * 0.84f
        ) node else null
    }
    onScreen()?.let { return it }
    val x = displayWidth / 2f
    val from = displayHeight * 0.68f
    val to = displayHeight * 0.34f
    repeat(maxSwipes) {
        dragSlow(x, from, x, to, durationMs = 300, holdMs = 0)
        Thread.sleep(250)
        onScreen()?.let { return it }
    }
    failNow("上滑 ${maxSwipes} 次仍找不到屏幕内的「$text」；当前界面：${visibleLabels()}")
}

/**
 * 点课表网格上的一块课。网格是 Canvas 自绘（读屏语义层只在读屏开启时才组合），
 * 所以按 WeekScreen 的几何常量算坐标：列宽 = (宽 - 左右留白 - 节次列) / 7，
 * 行高 = 62dp × fontScale，网格顶 = 表头语义节点的 bottom。
 */
fun UiDevice.tapWeekBlock(day: Int, startPeriod: Int, endPeriod: Int, header: UiObject2) {
    val res = InstrumentationRegistry.getInstrumentation().targetContext.resources
    val density = res.displayMetrics.density
    val fontScale = res.configuration.fontScale
    val padStart = 8f * density
    val padEnd = 10f * density
    val timeCol = 44f * density
    val cellH = 62f * density * fontScale
    val gridTop = (header.visibleBounds ?: failNow("表头没有 bounds")).bottom.toFloat()
    val colW = (displayWidth - padStart - padEnd - timeCol) / 7f
    val x = padStart + timeCol + (day - 0.5f) * colW
    val y = gridTop + (startPeriod - 1 + endPeriod) / 2f * cellH
    click(x.roundToInt(), y.roundToInt())
}

// ---------------------------------------------------------------- MacrobenchmarkScope 转发
// setupBlock / measureBlock 的 receiver 是 MacrobenchmarkScope，这里把 UiDevice 上的 helper
// 原样转发，用例里可以直接写 tapText(...) / dragSlow(...)，也可以显式 device.xxx(...)。

val MacrobenchmarkScope.displayWidth: Int get() = device.displayWidth
val MacrobenchmarkScope.displayHeight: Int get() = device.displayHeight

fun MacrobenchmarkScope.await(
    selector: BySelector,
    timeoutMs: Long = 6_000,
    what: String = selector.toString(),
): UiObject2 = device.await(selector, timeoutMs, what)

fun MacrobenchmarkScope.awaitText(text: String, timeoutMs: Long = 6_000): UiObject2 =
    device.awaitText(text, timeoutMs)

fun MacrobenchmarkScope.awaitDesc(desc: String, timeoutMs: Long = 6_000): UiObject2 =
    device.awaitDesc(desc, timeoutMs)

fun MacrobenchmarkScope.tap(selector: BySelector, timeoutMs: Long = 6_000, what: String = selector.toString()): UiObject2 =
    device.tap(selector, timeoutMs, what)

fun MacrobenchmarkScope.tapText(text: String, timeoutMs: Long = 6_000): UiObject2 = device.tapText(text, timeoutMs)

fun MacrobenchmarkScope.tapDesc(desc: String, timeoutMs: Long = 6_000): UiObject2 = device.tapDesc(desc, timeoutMs)

fun MacrobenchmarkScope.findObject(selector: BySelector): UiObject2? = device.findObject(selector)

fun MacrobenchmarkScope.pressBack(): Boolean = device.pressBack()

fun MacrobenchmarkScope.pressBackAndWaitGone(text: String, timeoutMs: Long = 3_000) =
    device.pressBackAndWaitGone(text, timeoutMs)

fun MacrobenchmarkScope.shell(cmd: String): String = device.shell(cmd)

fun MacrobenchmarkScope.isLandscape(): Boolean = device.isLandscape()

fun MacrobenchmarkScope.rotateToLandscape(timeoutMs: Long = 8_000) = device.rotateToLandscape(timeoutMs)

fun MacrobenchmarkScope.rotateToPortrait(timeoutMs: Long = 8_000) = device.rotateToPortrait(timeoutMs)

fun MacrobenchmarkScope.setNight(on: Boolean, settleMs: Long = 800) = device.setNight(on, settleMs)

fun MacrobenchmarkScope.ensureNight(on: Boolean, settleMs: Long = 200) = device.ensureNight(on, settleMs)

fun MacrobenchmarkScope.setFontScale(scale: Float) = device.setFontScale(scale)

fun MacrobenchmarkScope.ensureFontScale(scale: Float) = device.ensureFontScale(scale)

fun MacrobenchmarkScope.skipWelcomeIfNeeded() = device.skipWelcomeIfNeeded()

fun MacrobenchmarkScope.waitTodayReady(timeoutMs: Long = 8_000) = device.waitTodayReady(timeoutMs)

fun MacrobenchmarkScope.weekHeader(timeoutMs: Long = 8_000): UiObject2 = device.weekHeader(timeoutMs)

fun MacrobenchmarkScope.waitWeekReady(timeoutMs: Long = 8_000): UiObject2 = device.waitWeekReady(timeoutMs)

fun MacrobenchmarkScope.waitMineReady(timeoutMs: Long = 8_000) = device.waitMineReady(timeoutMs)

fun MacrobenchmarkScope.awaitWeekSettled(week: Int, timeoutMs: Long = 5_000) =
    device.awaitWeekSettled(week, timeoutMs)

fun MacrobenchmarkScope.dockTab(label: String, timeoutMs: Long = 6_000): UiObject2 = device.dockTab(label, timeoutMs)

fun MacrobenchmarkScope.tapDock(label: String, timeoutMs: Long = 6_000) = device.tapDock(label, timeoutMs)

fun MacrobenchmarkScope.dragSlow(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    durationMs: Long = 700,
    holdMs: Long = 60,
) = device.dragSlow(x1, y1, x2, y2, durationMs, holdMs)

fun MacrobenchmarkScope.fling(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 260) =
    device.fling(x1, y1, x2, y2, durationMs)

fun MacrobenchmarkScope.swipeUp(x: Float, y1: Float, y2: Float, durationMs: Long = 300) =
    device.swipeUp(x, y1, y2, durationMs)

fun MacrobenchmarkScope.scrollToText(text: String, maxSwipes: Int = 5): UiObject2 =
    device.scrollToText(text, maxSwipes)

fun MacrobenchmarkScope.tapWeekBlock(day: Int, startPeriod: Int, endPeriod: Int, header: UiObject2) =
    device.tapWeekBlock(day, startPeriod, endPeriod, header)

fun MacrobenchmarkScope.seedData() = device.seedData()

/** 空教室页「星期」行第 day 天对应的日期（第 day 天以周一为一周起点）。 */
fun dateOfWeekdayInCurrentWeek(day: Int): String {
    val today = LocalDate.now()
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val target = monday.plusDays((day - 1).toLong())
    return "${target.year}年${target.monthValue}月${target.dayOfMonth}日"
}
