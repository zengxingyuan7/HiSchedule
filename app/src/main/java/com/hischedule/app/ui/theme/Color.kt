package com.hischedule.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * 全 App 的颜色真值：浅色 / 深色两套，由系统暗色模式选择。
 *
 * 这套 token 只描述语义，不描述具体控件。组件统一从 LocalAppColors 取色；
 * 老代码里那些顶层颜色名保留为 @Composable getter，逐步把散落的硬编码收进来。
 *
 * 与 M3 colorScheme 的关系：
 * - [ink] / [onInk] 分别对应 primary / onPrimary，即「高对比前景」与「实心块上的字」。
 *   原来 InteractionInk 一个名字身兼二职，暗色下必然出错，所以在这里拆开。
 * - 课程色独立于 M3，按十二色相区分，深浅各一套三件套。
 */
data class AppColors(
    val background: Color,
    val surface: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surfaceContainer: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,

    val ink: Color,
    val onInk: Color,
    val pale: Color,
    val fill: Color,
    val muted: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,
    val outline: Color,

    val accent: Color,
    val accentPressed: Color,
    val accentPale: Color,
    val onAccent: Color,

    val dockInk: Color,
    val dockIdleIcon: Color,
    val overlayFill: Color,
    val overlayStroke: Color,
    val menuOverlayFill: Color,
    val glassContainer: Color,
    /**
     * 底部玻璃面板的底色。
     *
     * 比 [glassContainer] 更实：dock 只有 56dp 高、底下永远是课表色块，0.4 的透度刚好；
     * 而选择面板要盖住整屏并承载文字滚轮，太透会跟背后的页面文字糊在一起，读不清选中的那行。
     */
    val glassSheet: Color,
    /**
     * 底部浮层玻璃胶囊（「新建课表 / 删除 / 添加上课时段」）的填充色。
     *
     * 这几个胶囊底下是列表行，必须自己填一层才看得见边界（采不到内容，见 GlassDock.kt），
     * 所以这里不能直接借用 surfaceContainer——那个色相是偏蓝的冷灰（#EDF2F8），
     * 压到 0.72 之后整颗胶囊会发蓝，和顶栏那颗不上色的中性玻璃并排放着明显两块颜色。
     * 这里取中性灰（R=G=B），只负责「比白卡暗一档、比页面灰略暗」，不带任何色相。
     */
    val glassDock: Color,
    val rowPressed: Color,
    val idleCell: Color,

    val warningBg: Color,
    val warningInk: Color,
    val dangerInk: Color,
    /**
     * 成绩分布五档：一条从「荣誉」走到「警戒」的语义阶梯，是**色条用的颜色**，
     * 不再兼作数字文字色（数量一律主文字色，只有不及格用 [dangerInk]）。
     * 90+ 鎏金（金榜 / 顶尖）→ 80+ 翡翠绿（扎实、一路绿灯）→ 70+ 霁蓝（平稳）→
     * 60+ 琥珀橙（刚过线，暖色提醒别松懈）→ <60 朱砂红（危险、挂科）。
     * 明度与饱和度拉齐到同一档宝石色，白卡上不刺眼、也不发灰发棕；
     * 深色档整体提亮，在深卡上不糊。
     */
    val scoreExcellent: Color,
    val scoreGood: Color,
    val scoreAverage: Color,
    val scorePass: Color,
    val scoreFail: Color,
    val scrim: Color,
    val topScrim: Color,

    val courseTones: List<CourseTone>,
    val dimmedCourseTone: CourseTone,
)

/** 课程色「三件套」：顶部色带、极浅底色、同色相文字色。 */
data class CourseTone(
    val header: Color,
    val body: Color,
    val ink: Color,
)

/**
 * 浅色十二色，顺序固定：
 * 天蓝、薰衣草、玫粉、长春花、杏黄、橙、薄荷青、珊瑚红、嫩绿、雾蓝、藕紫、陶土。
 */
private val LightCourseTones: List<CourseTone> = listOf(
    CourseTone(header = Color(0xFFC6DCFB), body = Color(0xFFF0F7FF), ink = Color(0xFF2A6FBC)),
    CourseTone(header = Color(0xFFD5C2FB), body = Color(0xFFF3F0FE), ink = Color(0xFF6B4FC8)),
    CourseTone(header = Color(0xFFFBC3EC), body = Color(0xFFFFF0FA), ink = Color(0xFFC22C85)),
    CourseTone(header = Color(0xFFC5C4FC), body = Color(0xFFF0EFFE), ink = Color(0xFF5147BE)),
    CourseTone(header = Color(0xFFFBD98A), body = Color(0xFFFFFAE9), ink = Color(0xFFA87400)),
    CourseTone(header = Color(0xFFFBC79A), body = Color(0xFFFFF4E8), ink = Color(0xFFC4600F)),
    CourseTone(header = Color(0xFFA6E4DD), body = Color(0xFFEAF9F7), ink = Color(0xFF0E8C86)),
    CourseTone(header = Color(0xFFF9B4BE), body = Color(0xFFFDEDEF), ink = Color(0xFFC33A52)),
    CourseTone(header = Color(0xFFCBE7A8), body = Color(0xFFF4FAEB), ink = Color(0xFF4F8A1E)),
    CourseTone(header = Color(0xFFBFDCEA), body = Color(0xFFEEF7FA), ink = Color(0xFF2C7391)),
    CourseTone(header = Color(0xFFE7CCEF), body = Color(0xFFFBF2FE), ink = Color(0xFF8A3FA8)),
    CourseTone(header = Color(0xFFF7D3C4), body = Color(0xFFFFF5F0), ink = Color(0xFFB5502C)),
)

/**
 * 深色十二色：色相与浅色一一对应，明度整体下移。
 * body 压到近黑但仍带色相，header 是同色相中间调，ink 提亮保证小字可读。
 */
private val DarkCourseTones: List<CourseTone> = listOf(
    CourseTone(header = Color(0xFF2E4A6E), body = Color(0xFF172231), ink = Color(0xFFA9C9F5)),
    CourseTone(header = Color(0xFF473B73), body = Color(0xFF211D33), ink = Color(0xFFC7B6F7)),
    CourseTone(header = Color(0xFF6B3057), body = Color(0xFF2E1C29), ink = Color(0xFFF4AED6)),
    CourseTone(header = Color(0xFF3E3A78), body = Color(0xFF1E1D36), ink = Color(0xFFB9B5FA)),
    CourseTone(header = Color(0xFF6B531F), body = Color(0xFF2B2417), ink = Color(0xFFF1D38A)),
    CourseTone(header = Color(0xFF6B4423), body = Color(0xFF2B2018), ink = Color(0xFFF3BE8F)),
    CourseTone(header = Color(0xFF235A55), body = Color(0xFF152927), ink = Color(0xFF95DCD4)),
    CourseTone(header = Color(0xFF6A3541), body = Color(0xFF2C1D22), ink = Color(0xFFF3AFBC)),
    CourseTone(header = Color(0xFF3B5527), body = Color(0xFF1F2918), ink = Color(0xFFC0E39A)),
    CourseTone(header = Color(0xFF2E5264), body = Color(0xFF17262E), ink = Color(0xFFA6D1E3)),
    CourseTone(header = Color(0xFF573A66), body = Color(0xFF271D2E), ink = Color(0xFFDAB3ED)),
    CourseTone(header = Color(0xFF67402F), body = Color(0xFF2A1F1A), ink = Color(0xFFF0BBA2)),
)

private val LightDimmedCourseTone = CourseTone(
    header = Color(0xFFD8DBE0),
    body = Color(0xFFF1F2F4),
    ink = Color(0xFF818892),
)

private val DarkDimmedCourseTone = CourseTone(
    header = Color(0xFF3A404A),
    body = Color(0xFF21252C),
    ink = Color(0xFF9BA4AF),
)

val LightAppColors = AppColors(
    background = Color(0xFFF4F4F5),
    surface = Color(0xFFFFFFFF),
    surfaceLowest = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFF2F6FA),
    surfaceContainer = Color(0xFFEDF2F8),
    surfaceHigh = Color(0xFFE7EDF5),
    surfaceHighest = Color(0xFFE1E8F1),

    ink = Color(0xFF17191D),
    onInk = Color.White,
    pale = Color(0xFFEDEEF0),
    fill = Color(0xFFE3E4E7),
    muted = Color(0xFF5F646C),
    textPrimary = Color(0xFF1F2328),
    textSecondary = Color(0xFF666D76),
    divider = Color(0xFFE1E7EE),
    outline = Color(0xFF8A939D),

    accent = Color(0xFF4A7CF0),
    accentPressed = Color(0xFF3D6FE5),
    accentPale = Color(0xFFEAF1FE),
    onAccent = Color.White,

    dockInk = Color(0xFF17191D),
    dockIdleIcon = Color(0xFF6F7885),
    overlayFill = Color.White.copy(alpha = 0.46f),
    overlayStroke = Color(0xFF8A939D).copy(alpha = 0.5f),
    // 弹出菜单的表面色。0.9 曾经看着「太透」，原因不是这个数值小，而是弹窗是独立
    // Window，背后那片拿不到真实的 layer backdrop（跨窗口 drawLayer 会崩），
    // 只剩空 backdrop，于是透出来的是清晰锐利的文字和色块，不是被糊开的色团——
    // 同样的 alpha，透得比真玻璃刺眼得多。收敛到 0.97：留下一点点「不是纯色卡」的呼吸，
    // 但内容已经不可能干扰菜单文字的对比度。
    menuOverlayFill = Color(0xFFFBFBFC).copy(alpha = 0.97f),
    glassContainer = Color(0xFFFAFAFA).copy(alpha = 0.4f),
    // 选择面板比 dock 更实：0.72 之后背后的页面只剩一团被糊开的明暗，文字读不出来，
    // 面板自己那三行滚轮数字才是干净的。太透的话两边文字会互相干扰。
    glassSheet = Color(0xFFFAFAFA).copy(alpha = 0.72f),
    // 底部胶囊的表面色：2026-12-09 用户要求「白底」，不要那层中性灰（原来 0xFFEDEDEF
    // 在白卡上看着发灰）。纯白 + 0.72 透明度，落在页面灰底上仍是白，落在白卡上靠
    // 自绘阴影和那圈高光分边界。
    glassDock = Color.White,
    // 按压色：整行铺的一块浅灰。深度取 ≈8%（原 #EFF0F2 在白卡上只差 5% 亮度，
    // 和 Material 涟漪 10% 放一起是「一边有一点、一边没有」）。
    //
    // **必须是纯中性灰（R=G=B）**：上一版是 #E8EAEE，蓝通道比红高 6、色相 217°，
    // 单看只差一点点，但整行 58dp 铺开、又落在纯白卡上，白底把这点偏色放大成「淡蓝」，
    // 用户 2026-12-15 直接问「怎么像蓝色，以前是灰色」。灰就写灰，别借色相。
    rowPressed = Color(0xFFEAEAEA),
    idleCell = Color(0xFFF3F4F6),

    warningBg = Color(0xFFFDF4E3),
    warningInk = Color(0xFF8A5B12),
    dangerInk = Color(0xFFB3402F),
    scoreExcellent = Color(0xFFD4A017),
    scoreGood = Color(0xFF2E9F73),
    scoreAverage = Color(0xFF3B8BD9),
    scorePass = Color(0xFFE58A2B),
    scoreFail = Color(0xFFDA4A3B),
    scrim = Color.Black,
    topScrim = Color(0xFF2E2E33),

    courseTones = LightCourseTones,
    dimmedCourseTone = LightDimmedCourseTone,
)

val DarkAppColors = AppColors(
    background = Color(0xFF111317),
    surface = Color(0xFF191C21),
    surfaceLowest = Color(0xFF14161A),
    surfaceLow = Color(0xFF1F232A),
    surfaceContainer = Color(0xFF252A32),
    surfaceHigh = Color(0xFF2B313A),
    surfaceHighest = Color(0xFF323944),

    ink = Color(0xFFECEEF1),
    onInk = Color(0xFF111317),
    pale = Color(0xFF272B32),
    fill = Color(0xFF2D323A),
    muted = Color(0xFFA2A9B3),
    textPrimary = Color(0xFFF2F4F7),
    textSecondary = Color(0xFFA8B0BA),
    divider = Color(0xFF353B44),
    outline = Color(0xFF6F7885),

    accent = Color(0xFF8FB2FF),
    accentPressed = Color(0xFFA7C3FF),
    accentPale = Color(0xFF1E2A3D),
    onAccent = Color(0xFF101725),

    dockInk = Color(0xFFF2F4F7),
    dockIdleIcon = Color(0xFF8A939D),
    overlayFill = Color.Black.copy(alpha = 0.45f),
    overlayStroke = Color.White.copy(alpha = 0.22f),
    // 深色同理：0.95 时底下的课程色块会透上来，白字边缘发脏。与浅色一起收到 0.97。
    menuOverlayFill = Color(0xFF1C2026).copy(alpha = 0.97f),
    glassContainer = Color(0xFF121212).copy(alpha = 0.4f),
    glassSheet = Color(0xFF121212).copy(alpha = 0.72f),
    glassDock = Color(0xFF2A2A2D),
    // 按压色同浅色档：纯中性灰，不带蓝（#2B3038 在深色卡上也是「一按发蓝」）。
    rowPressed = Color(0xFF2E2E2E),
    idleCell = Color(0xFF272C34),

    warningBg = Color(0xFF332A18),
    warningInk = Color(0xFFE6BD72),
    dangerInk = Color(0xFFF09A8B),
    scoreExcellent = Color(0xFFEBC45C),
    scoreGood = Color(0xFF58C99A),
    scoreAverage = Color(0xFF6BB1EC),
    scorePass = Color(0xFFF0A455),
    scoreFail = Color(0xFFF27A6C),
    scrim = Color.Black,
    topScrim = Color(0xFF000000),

    courseTones = DarkCourseTones,
    dimmedCourseTone = DarkDimmedCourseTone,
)

/**
 * 必须用会追踪读取的 [compositionLocalOf]，不能用 staticCompositionLocalOf：
 * 颜色会随系统深浅切换，而「我的」这类常驻组合的页面只从本 Local 取色，
 * static 版本不会把读取方标脏，切深色时页面就停在浅色不刷新。
 */
val LocalAppColors = compositionLocalOf { LightAppColors }

/* 旧名字保留为 Composable getter，让现有调用点自动跟随深浅模式。 */

val AppBackground: Color
    @Composable get() = LocalAppColors.current.background
val AppSurface: Color
    @Composable get() = LocalAppColors.current.surface
val SurfaceLow: Color
    @Composable get() = LocalAppColors.current.surfaceLow
val SurfaceContainer: Color
    @Composable get() = LocalAppColors.current.surfaceContainer
val GlassDockFill: Color
    @Composable get() = LocalAppColors.current.glassDock

/**
 * 玻璃「功能按钮」的表面底色：顶栏圆钮（返回 / 更多 / 导入）、顶栏动作胶囊
 * （保存 / 管理 / 完成）、贴底胶囊（新建 / 删除 / 获取课表）共用这一层。
 *
 * 值就是 0.72 的 [GlassDockFill]（浅色纯白、深色 0xFF2A2A2D），与 [GlassDock] 逐字相同。
 * 以前顶栏的玻璃不填色、只靠 vibrancy 和库自带高光，落在页面底色上几乎透明，
 * 与底部那颗白胶囊同屏时是两种颜色（用户 2026-12-09 就指出过）。
 *
 * **不要在调用处自己写 `GlassDockFill.copy(alpha = …)`**：顶栏 40dp 圆钮和
 * 底部 48dp 胶囊一旦差一点，两颗并排就能看出深浅。
 *
 * 与 [GlassSheetFadeFill] 同理，这个 token 存在的意义就是「只有一处定义 alpha」。
 */
val GlassButtonFill: Color
    // 2026-12-15：还原成 0.72 白。12-11 那次「撤掉白底看纯玻璃」的对照实验一直没有收回，
    // 结果按钮只靠库自带高光撑着，背景一有颜色就直接染上来（用户反馈「透过背景色发灰」）。
    // 现在配合真采样（见 GlassSampling）：背景先被糊开、去色提亮，白 0.72 压上去是干净的
    // 半透明白，而不是一块被背景染色的灰片。
    @Composable get() = GlassDockFill.copy(alpha = 0.72f)
val SurfaceHigh: Color
    @Composable get() = LocalAppColors.current.surfaceHigh
val SurfaceHighest: Color
    @Composable get() = LocalAppColors.current.surfaceHighest

val DockInk: Color
    @Composable get() = LocalAppColors.current.dockInk
val DockIdleIcon: Color
    @Composable get() = LocalAppColors.current.dockIdleIcon

val Accent: Color
    @Composable get() = LocalAppColors.current.accent
val AccentPressed: Color
    @Composable get() = LocalAppColors.current.accentPressed
val AccentPale: Color
    @Composable get() = LocalAppColors.current.accentPale
val OnAccent: Color
    @Composable get() = LocalAppColors.current.onAccent

val InteractionInk: Color
    @Composable get() = LocalAppColors.current.ink
val OnInteractionInk: Color
    @Composable get() = LocalAppColors.current.onInk
val InteractionPale: Color
    @Composable get() = LocalAppColors.current.pale
val InteractionFill: Color
    @Composable get() = LocalAppColors.current.fill
val InteractionMuted: Color
    @Composable get() = LocalAppColors.current.muted

val NavigationOverlayFill: Color
    @Composable get() = LocalAppColors.current.overlayFill
val NavigationOverlayStroke: Color
    @Composable get() = LocalAppColors.current.overlayStroke
val MenuOverlayFill: Color
    @Composable get() = LocalAppColors.current.menuOverlayFill
val GlassContainer: Color
    @Composable get() = LocalAppColors.current.glassContainer
val GlassSheetFill: Color
    @Composable get() = LocalAppColors.current.glassSheet

/**
 * 玻璃面板在「空采样」档（拿不到 backdrop，例如独立窗口或首次组合）下的表面色。
 *
 * 值就是 0.96 的 [GlassSheetFill]，但不许各处自己写 `copy(alpha = 0.96f)`：
 * 面板在这个档位下会额外盖一条顶部渐隐（学期列表），两处只要差一点，
 * 渐隐条就会比面板本身亮/暗一条，看起来像贴了张纸。
 */
val GlassSheetFadeFill: Color
    @Composable get() = LocalAppColors.current.glassSheet.copy(alpha = 0.96f)

val TextPrimary: Color
    @Composable get() = LocalAppColors.current.textPrimary
val TextSecondary: Color
    @Composable get() = LocalAppColors.current.textSecondary
val Divider: Color
    @Composable get() = LocalAppColors.current.divider
val Outline: Color
    @Composable get() = LocalAppColors.current.outline

val RowPressed: Color
    @Composable get() = LocalAppColors.current.rowPressed
val IdleCell: Color
    @Composable get() = LocalAppColors.current.idleCell
val WarningBg: Color
    @Composable get() = LocalAppColors.current.warningBg
val WarningInk: Color
    @Composable get() = LocalAppColors.current.warningInk
val DangerInk: Color
    @Composable get() = LocalAppColors.current.dangerInk
val ScoreExcellent: Color
    @Composable get() = LocalAppColors.current.scoreExcellent
val ScoreGood: Color
    @Composable get() = LocalAppColors.current.scoreGood
val ScoreAverage: Color
    @Composable get() = LocalAppColors.current.scoreAverage
val ScorePass: Color
    @Composable get() = LocalAppColors.current.scorePass
val ScoreFail: Color
    @Composable get() = LocalAppColors.current.scoreFail
val TopScrim: Color
    @Composable get() = LocalAppColors.current.topScrim

/** 课程色也走 CompositionLocal：UI 取当前模式，落库仍用浅色 header（见 courseColor）。 */
val CourseTones: List<CourseTone>
    @Composable get() = LocalAppColors.current.courseTones
val DimmedCourseTone: CourseTone
    @Composable get() = LocalAppColors.current.dimmedCourseTone

/**
 * 课名 → 配色表。不能用「课名哈希 % 色板长度」：十门课里撞两三次很常见。
 * 传入的课名按「课程创建先后」排，已有课程的颜色不会被整体挪位。
 */
fun courseToneMap(
    namesInCreationOrder: Collection<String>,
    tones: List<CourseTone> = LightCourseTones,
): Map<String, CourseTone> {
    val distinct = namesInCreationOrder.filter { it.isNotBlank() }.distinct()
    return distinct.withIndex()
        .associate { (index, name) -> name to tones[index % tones.size] }
}

/** 按课名取一组稳定的配色（没有 toneMap 时的兜底）。 */
fun courseTone(name: String, tones: List<CourseTone> = LightCourseTones): CourseTone {
    if (name.isBlank()) return tones[0]
    val hash = name.fold(0) { acc, c -> acc * 31 + c.code }
    return tones[kotlin.math.abs(hash) % tones.size]
}

/**
 * 落库用的 argb 始终取浅色 header：这是数据字段，不是界面颜色。
 * 注意必须用 toArgb()，不能写 Color.value.toInt()——新版 Compose 会截断成透明。
 */
fun courseColor(name: String): Int = courseTone(name).header.toArgb()
