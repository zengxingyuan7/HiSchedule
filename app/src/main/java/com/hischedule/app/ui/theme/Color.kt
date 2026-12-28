package com.hischedule.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * 全 App 的颜色真值：浅色 / 深色两套，由系统暗色模式选择。
 *
 * 2026-12-17 主题重做（Apple 设计语言口径）后只有三层：
 * 1. 基底：中性系统灰阶（systemBackground / systemGroupedBackground / systemGray 系列），
 *    层次靠明度与留白，页面底不带色相。
 * 2. 强调色：全 App 唯一交互色 [accent]（对比度校正蓝：浅 #0066D6 / 深 #0A84FF），
 *    只给可交互、选中、主操作。浅色比 Apple systemBlue #007AFF 深一档，保证小字/白字 ≥4.5:1
 *    （2026-12-21 C2 对比度整改，见 docs/C2_CONTRAST_PLAN.md）。
 * 3. 内容与语义色：课程 12 色三件套（见 [CourseTone]）与系统语义红 / 橙 / 绿 / 灰。
 *
 * 与 M3 colorScheme 的关系：
 * - [ink] / [onInk] 分别对应 primary / onPrimary，即「高对比前景」与「实心块上的字」。
 * - 课程色独立于 M3，按十二色相区分，深浅各一套三件套（2026-12-17 用户要求课表页还原回旧画法）。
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
    /**
     * 三级文字：只给大号辅助 / 占位 / 禁用（≥18sp 或非文本），**不要用于 ≤15sp 正文**。
     * 深色 #6E6E73 压卡片 #1C1C1E 仅 3.36:1；浅色未启用（沿用占位灰，不参与现有界面）。
     */
    val textTertiary: Color,
    /**
     * 设置行右侧的读数（值）：比标题的纯黑轻一档，是中灰而不是浅灰。
     * 2026-12-29 对比度复核：浅色 #8E8E93 压白卡只有 3.26:1，16sp Regular 不达 4.5:1；
     * 加深到 #6C6C70 后白卡 5.23:1、页底 4.66:1。深色 #98989D 压 #1C1C1E 5.93:1 不变。
     * 右侧值统一用它，不跟随全局 textSecondary，避免改动其它副标题。
     */
    val settingsValue: Color,
    val divider: Color,
    /**
     * 设置卡片内部的分割线：只给 `SettingsDivider` 用，**不要拿它去替 [divider]**。
     *
     * [divider] 还要在灰色页面底、彩色课块、玻璃面板上当线用，那些场景需要更明确的对比；
     * 而卡片内这条线是「白色卡面上的一行提示」，深一档就成了切口。
     * 值对齐 WorkBuddy 实测的 #EBEBEB（2026-12-18 用户对比后指出我们的线太深）。
     * 厚度仍走 `SettingsDivider` 的 2 物理像素，这里只管颜色。
     */
    val cardDivider: Color,
    /**
     * 设置卡片内的行分隔线（只给 `SettingsDivider` 用）：对齐 iOS 分组列表分隔线的对比度
     * （浅色白卡约 1.7:1、深色 #1C1C1E 卡约 1.6:1）。
     *
     * 旧值 #EBEBEB / #2E2E30 分别是 1.19:1 / 1.26:1，在真机上几乎看不见分组节奏；
     * 2026-12-28 HIG 审查后从 [cardDivider] 拆出来单独调深，[cardDivider] 继续给进度轨道等
     * 非「分隔」用途留原值，不被这条线连累。
     */
    val settingsSeparator: Color,
    /**
     * 深色卡片 0.5dp 细边：纯黑底上勾出卡片轮廓（白 14% 合成 #3C3C3E，压卡片 #1C1C1E 1.55:1）。
     * 浅色取 [Color.Transparent]——白卡靠底色与页面灰分离，不画边。
     */
    val cardHairline: Color,
    /**
     * 课表网格的虚线色：沿用主题重做前的值（浅 #E1E7EE / 深 #353B44），比全局 divider 淡。
     * 课表网格密，线一重就抢课块；2026-12-17 用户指出课表页分割线被改后单独拆出来。
     */
    val timetableLine: Color,
    val outline: Color,

    val accent: Color,
    val accentPressed: Color,
    /**
     * 承载白字的主按钮底色（深色 #0974DF，白字 4.59:1）。[accent] 只做字 / 图标 / 选中态，
     * 白字不直接压在 [accent] 上（深色 #0091FF 只有 3.23:1）。浅色与 [accent] 同值。
     */
    val accentFill: Color,
    val accentFillPressed: Color,
    val accentPale: Color,
    val onAccent: Color,

    val dockInk: Color,
    val dockIdleIcon: Color,
    val overlayFill: Color,
    val overlayStroke: Color,
    /**
     * 下拉菜单的表面色：**半透明玻璃**（浅 #FAFAFA@0.82 / 深 #121212@0.78），配合真采样
     * 的 vibrancy + blur(16dp) + lens，让菜单看得出是浮在课表上的玻璃，而不是一块实白板。
     *
     * 沿革：
     * ① 独立 Popup 窗口时期是 0.97 实底（那时拿不到页面图层，采样是空的）；
     * ② 改真采样后降到官方 DialogContent 档 0.6 / 0.4，透视过重、底下彩色课表格发花
     *    ——2026-12-18 用户明确要求「不要让玻璃板透过底下的内容」，一度提到 0.98 / 0.96；
     * ③ 2026-12-19 用户反馈菜单「透明度太低」，从近实底收回到 0.82 / 0.78：留出可见的
     *    背景色散与明暗，但仍压得住彩色格子，正文可读。
     *    **不要调到 0.6 以下**（会回到发花挡不住字那档）。
     */
    val menuOverlayFill: Color,
    /**
     * 玻璃浮层（下拉菜单）里「当前按住的这一行」的高亮层。
     *
     * 用半透明的暗化 / 提亮，不用 [pale] 那种不透明实灰：实灰盖上去像一张灰贴纸，
     * 和菜单表面的明度关系也断层（2026-12-18 用户指出「颜色不好看」）。
     * 苹果的菜单项高亮本身也是一层很淡的暗化。
     */
    val menuHighlight: Color,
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
     * 中性白 / 中性深灰，不带色相：材质从内容取色，不自己染色。
     */
    val glassDock: Color,
    /**
     * 玻璃浮层的高光细边（1dp 内描边）：深色白 14%，浅色透明（浅色保持不变）。
     * 给面板 / 胶囊在深色纯黑底上勾出一条边，避免玻璃与背景融成一片。
     */
    val glassEdge: Color,
    val rowPressed: Color,
    val idleCell: Color,

    val warningBg: Color,
    val warningInk: Color,
    val dangerInk: Color,
    /** M3 errorContainer / onErrorContainer：原先硬编码在 Theme.kt，收进 token。 */
    val errorContainer: Color,
    val onErrorContainer: Color,
    /**
     * 「在线」状态（状态点 + 文字）：系统绿，只表示账号当前可直连。
     */
    val onlineInk: Color,
    /**
     * 「离线」状态点：系统灰（systemGray）。头像右下角有账号但无有效票据时用它占住
     * 在线点那枚位置，不表示错误（到期提示由 `WarningInk` 文字承担）。
     */
    val offlineInk: Color,
    /**
     * 成绩分布五档：系统语义色阶梯（绿 → 蓝 → 橙 → 红），
     * 是**色条用的颜色**，不再兼作数字文字色（数量一律主文字色，只有不及格用 [dangerInk]）。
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
    val avatarTones: List<AvatarTone>,
)

/** 课程色「三件套」：顶部色带、极浅底色、同色相文字色。 */
data class CourseTone(
    val header: Color,
    val body: Color,
    val ink: Color,
)

/**
 * 账号头像色「两件套」：圆底 + 压在圆上的字 / 人形图标。
 *
 * 按姓名 hash 稳定取色（同一人永远同色），深浅各一套；没有姓名时用中性灰，
 * 因为「还没身份」的时候不该凭空分到一个身份色。
 */
data class AvatarTone(
    val background: Color,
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
    CourseTone(header = Color(0xFFFBD98A), body = Color(0xFFFFFAE9), ink = Color(0xFF8F6200)),
    CourseTone(header = Color(0xFFFBC79A), body = Color(0xFFFFF4E8), ink = Color(0xFFA85009)),
    CourseTone(header = Color(0xFFA6E4DD), body = Color(0xFFEAF9F7), ink = Color(0xFF0B756F)),
    CourseTone(header = Color(0xFFF9B4BE), body = Color(0xFFFDEDEF), ink = Color(0xFFC33A52)),
    CourseTone(header = Color(0xFFCBE7A8), body = Color(0xFFF4FAEB), ink = Color(0xFF3F7114)),
    CourseTone(header = Color(0xFFBFDCEA), body = Color(0xFFEEF7FA), ink = Color(0xFF2C7391)),
    CourseTone(header = Color(0xFFE7CCEF), body = Color(0xFFFBF2FE), ink = Color(0xFF8A3FA8)),
    CourseTone(header = Color(0xFFF7D3C4), body = Color(0xFFFFF5F0), ink = Color(0xFFB5502C)),
)

/**
 * 深色十二色（2026-12-23 暗色重做，见 docs/DARK_MODE_COLOR_PLAN.md §3.5）：色相与浅色一一对应，
 * 提亮、增饱和、去浊——header 在课表纸面 #1C1C1E 上立得住（2.0–2.9:1），body 是同色相深底但比
 * 旧值略亮，ink 是同色相高明度（压 body 9.6–12.1:1、压 header 4.7–5.2:1）。
 * 改色前先跑 ContrastContractTest 的深色断言。
 */
private val DarkCourseTones: List<CourseTone> = listOf(
    CourseTone(header = Color(0xFF2B578C), body = Color(0xFF16263A), ink = Color(0xFFB0D6FF)),
    CourseTone(header = Color(0xFF514490), body = Color(0xFF1F1C3D), ink = Color(0xFFD3C6FF)),
    CourseTone(header = Color(0xFF82376B), body = Color(0xFF2E1B2A), ink = Color(0xFFFFB8E0)),
    CourseTone(header = Color(0xFF46409C), body = Color(0xFF1E1D42), ink = Color(0xFFC6C2FF)),
    CourseTone(header = Color(0xFF7E6018), body = Color(0xFF2E2513), ink = Color(0xFFFFE49A)),
    CourseTone(header = Color(0xFF82491B), body = Color(0xFF2E2014), ink = Color(0xFFFFC996)),
    CourseTone(header = Color(0xFF1C6660), body = Color(0xFF132A28), ink = Color(0xFF93ECE3)),
    CourseTone(header = Color(0xFF843644), body = Color(0xFF2E1B20), ink = Color(0xFFFFB8C2)),
    CourseTone(header = Color(0xFF3C6620), body = Color(0xFF1E2A15), ink = Color(0xFFC3EC9E)),
    CourseTone(header = Color(0xFF275C71), body = Color(0xFF15262F), ink = Color(0xFFA3D9ED)),
    CourseTone(header = Color(0xFF68407B), body = Color(0xFF261A2F), ink = Color(0xFFE6B8F8)),
    CourseTone(header = Color(0xFF82482D), body = Color(0xFF2C1D16), ink = Color(0xFFFFC5A8)),
)

private val LightDimmedCourseTone = CourseTone(
    header = Color(0xFFD8DBE0),
    body = Color(0xFFF1F2F4),
    ink = Color(0xFF596067),
)

private val DarkDimmedCourseTone = CourseTone(
    header = Color(0xFF3A404A),
    body = Color(0xFF21252C),
    // 2026-12-23：原 #9BA4AF 压 header 只有 4.14:1（<4.5），提亮到 #A7B0BC → header 4.76 / body 7.01。
    ink = Color(0xFFA7B0BC),
)

/**
 * 头像八色，取 iOS 联系人 / Apple ID 默认头像的做法：中等饱和的彩底 + 反白字。
 * 不用课程的十二色粉彩（那是课表的内容色，且太浅压不住白字），深浅各一套。
 * 顺序固定，hash 取模稳定；改色值不会改「谁是哪个色」的映射。
 */
private val LightAvatarTones: List<AvatarTone> = listOf(
    AvatarTone(Color(0xFF4A86C8), Color.White), // 蓝
    AvatarTone(Color(0xFF9B72C9), Color.White), // 紫
    AvatarTone(Color(0xFFD4709F), Color.White), // 玫粉
    AvatarTone(Color(0xFFC77B36), Color.White), // 橙
    AvatarTone(Color(0xFF3E9C8E), Color.White), // 青
    AvatarTone(Color(0xFFC05555), Color.White), // 珊瑚红
    AvatarTone(Color(0xFF6A9C42), Color.White), // 绿
    AvatarTone(Color(0xFF5D86A8), Color.White), // 雾蓝
)

/** 深色模式同色相压暗一档，字仍用纯白（彩底上白字对比度够）。 */
private val DarkAvatarTones: List<AvatarTone> = listOf(
    AvatarTone(Color(0xFF2F5E91), Color.White),
    AvatarTone(Color(0xFF6B4A95), Color.White),
    AvatarTone(Color(0xFF9C4B73), Color.White),
    AvatarTone(Color(0xFF945B28), Color.White),
    AvatarTone(Color(0xFF28766B), Color.White),
    AvatarTone(Color(0xFF8F3D3D), Color.White),
    AvatarTone(Color(0xFF4D7830), Color.White),
    AvatarTone(Color(0xFF3F617D), Color.White),
)

val LightAppColors = AppColors(
    // systemGroupedBackground：中性浅灰底。页面不带色相，白卡才显得白。
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    surfaceLowest = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFF2F2F7),
    surfaceContainer = Color(0xFFE5E5EA),
    surfaceHigh = Color(0xFFD1D1D6),
    surfaceHighest = Color(0xFFC7C7CC),

    ink = Color(0xFF000000),
    onInk = Color.White,
    pale = Color(0xFFE5E5EA),
    fill = Color(0xFFD1D1D6),
    muted = Color(0xFF636366),
    textPrimary = Color(0xFF000000),
    // 2026-12-21 C2：原系统灰 #8E8E93 在白卡仅 3.26 / 页底 2.92，小字不达 4.5:1；
    // 压深到 #636366 后白底 5.99 / 页底 5.37 / 灰标签底 #E5E5EA 4.77。
    textSecondary = Color(0xFF636366),
    // 浅色未启用：占位取 systemGray，仅深色启用三级文字。
    textTertiary = Color(0xFF8E8E93),
    // 设置行右侧值：比标题浅一档的中灰。2026-12-29 从 #8E8E93（白卡 3.26:1）加深到
    // #6C6C70（白卡 5.23:1 / 页底 4.66:1），满足 16sp Regular 的 4.5:1 下限。
    settingsValue = Color(0xFF6C6C70),
    divider = Color(0xFFDCDCE0),
    // 卡片内的线：比 divider 淡 15 阶，在白卡上是提示而不是切口。
    cardDivider = Color(0xFFEBEBEB),
    // 设置行分隔线：2026-12-28 用户反馈 #E2E2E4 仍偏深，再压浅一档到 #ECECEE，只留一点节奏。
    settingsSeparator = Color(0xFFECECEE),
    // 浅色不画卡片细边：白卡靠底色与页面灰分离。
    cardHairline = Color.Transparent,
    timetableLine = Color(0xFFE1E7EE),
    outline = Color(0xFFC7C7CC),

    // 全 App 唯一强调色：对比度校正蓝（浅色比 systemBlue 深一档）。
    // 白字压它 5.42:1；它作字压白底 5.42 / 页底 4.86 / AccentPale 4.72。
    accent = Color(0xFF0066D6),
    accentPressed = Color(0xFF0057B8),
    // 浅色与 accent 同值：白字压它已 5.42:1，主按钮底色与强调色仍是同一颗蓝。
    accentFill = Color(0xFF0066D6),
    accentFillPressed = Color(0xFF0057B8),
    accentPale = Color(0xFFE6F0FF),
    onAccent = Color.White,

    dockInk = Color(0xFF000000),
    dockIdleIcon = Color(0xFF8E8E93),
    overlayFill = Color.White.copy(alpha = 0.46f),
    overlayStroke = Color(0xFF8E8E93).copy(alpha = 0.5f),
    // 菜单是读字的浮层：2026-12-19 用户嫌太实（透明度太低），收到 0.82 留出玻璃感，仍看得清字。
    menuOverlayFill = Color(0xFFFAFAFA).copy(alpha = 0.82f),
    // 白玻璃上只压 7% 黑：白底降一档明度（#F8F8F8 → 约 #E7E7E7），下面的课表色相还在。
    menuHighlight = Color(0x12000000),
    glassContainer = Color(0xFFFAFAFA).copy(alpha = 0.4f),
    glassSheet = Color(0xFFFAFAFA).copy(alpha = 0.72f),
    glassDock = Color.White,
    // 浅色玻璃保持原样，不加高光边。
    glassEdge = Color.Transparent,
    // 2026-12-29 按压灰校准：原 #E5E5EA 偏深，提亮到 #EFEFF4 又太接近页底 #F2F2F7、
    // 按在页底 / 浅灰区上会和背景融为一体；取中间档 #E9E9EE，比背景明显深、比原值轻。
    rowPressed = Color(0xFFE9E9EE),
    idleCell = Color(0xFFF2F2F7),

    // 系统语义色：文字 / 细条用可读的深一档（纯 #FF3B30 / #FF9500 / #34C759 做小字白底对比度不够）。
    warningBg = Color(0xFFFFF4E5),
    warningInk = Color(0xFFC93400),
    dangerInk = Color(0xFFD70015),
    errorContainer = Color(0xFFFFE5E3),
    onErrorContainer = Color(0xFF7A0F0A),
    onlineInk = Color(0xFF237E3A),
    offlineInk = Color(0xFF8E8E93),
    // 成绩五档：绿（深 → 浅）→ 蓝 → 橙 → 红，都是系统语义色，不再用金色 / 翠色 / 朱砂。
    scoreExcellent = Color(0xFF248A3D),
    scoreGood = Color(0xFF34C759),
    scoreAverage = Color(0xFF007AFF),
    scorePass = Color(0xFFFF9500),
    scoreFail = Color(0xFFFF3B30),
    scrim = Color.Black,
    topScrim = Color(0xFF2E2E33),

    courseTones = LightCourseTones,
    dimmedCourseTone = LightDimmedCourseTone,
    avatarTones = LightAvatarTones,
)

/**
 * 深色色板（2026-12-23 暗色重做，见 docs/DARK_MODE_COLOR_PLAN.md）。
 * 保留官方灰阶骨架（#000 → #1C1C1E → #2C2C2E → #3A3A3C → #48484A），
 * 强调 / 语义色升到 2025-06 参考档，玻璃基色抬到 elevated #1C1C1E，课程 12 色见 [DarkCourseTones]。
 */
val DarkAppColors = AppColors(
    // 纯黑底 + 浮起的深灰卡片（#1C1C1E），越浮越亮；最低层就是 base，不造比纯黑更亮的「最低」。
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceLowest = Color(0xFF000000),
    surfaceLow = Color(0xFF2C2C2E),
    surfaceContainer = Color(0xFF2C2C2E),
    surfaceHigh = Color(0xFF3A3A3C),
    surfaceHighest = Color(0xFF48484A),

    ink = Color(0xFFFFFFFF),
    onInk = Color(0xFF000000),
    pale = Color(0xFF2C2C2E),
    fill = Color(0xFF3A3A3C),
    muted = Color(0xFF98989D),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF98989D),
    // 只给大号辅助 / 占位 / 禁用：压 #1C1C1E 3.36:1，不用于 ≤15sp 正文。
    textTertiary = Color(0xFF6E6E73),
    settingsValue = Color(0xFF98989D),
    divider = Color(0xFF38383A),
    // 深色卡 #1C1C1E 上比 divider 淡一档：仍然看得见分组，但不把卡片割成条形。
    cardDivider = Color(0xFF2E2E30),
    // 设置行分隔线：2026-12-28 用户反馈 #353538 仍偏重，再压浅一档到 #2C2C2F，保留存在感但不抢视线。
    settingsSeparator = Color(0xFF2C2C2F),
    // 0.5dp 细边：合成 #3C3C3E，压卡片 1.55:1（0.07 只有 1.22:1，等于看不见）。
    cardHairline = Color.White.copy(alpha = 0.14f),
    timetableLine = Color(0xFF353B44),
    outline = Color(0xFF636366),

    // 2025-06 参考档：作字压 #000 6.49 / #1C1C1E 5.26 / accentPale 4.54。
    accent = Color(0xFF0091FF),
    accentPressed = Color(0xFF4DABFF),
    // 白字主按钮底色：白字压它 4.59:1；按下变深一档（5.28:1），不靠「变亮」丢对比。
    accentFill = Color(0xFF0974DF),
    accentFillPressed = Color(0xFF0A6BCB),
    accentPale = Color(0xFF0A2A45),
    onAccent = Color.White,

    dockInk = Color(0xFFFFFFFF),
    // 压 glassDock #2C2C2E 6.30:1（旧值 #98989D 为 4.85:1 刚好过线）。
    dockIdleIcon = Color(0xFFAEAEB2),
    overlayFill = Color.Black.copy(alpha = 0.45f),
    overlayStroke = Color.White.copy(alpha = 0.18f),
    // 基色抬到 elevated #1C1C1E：0.82 让面板在纯黑页上能看出是浮起的玻璃，仍压得住彩色格子。
    menuOverlayFill = Color(0xFF1C1C1E).copy(alpha = 0.82f),
    // 深玻璃上提亮 12% 白：实灰 #2C2C2E 在近黑玻璃上会亮成一块补丁，提亮才是「被按到的玻璃」。
    menuHighlight = Color(0x1FFFFFFF),
    glassContainer = Color(0xFF1C1C1E).copy(alpha = 0.45f),
    // 承载文字的面板用 regular 档：0.78 够实、透出一点明暗。
    glassSheet = Color(0xFF1C1C1E).copy(alpha = 0.78f),
    // 保持 #2C2C2E：抬到 #3A3A3C 会变成比卡片亮两档的灰块，还把未选中标签压到 3.95:1。
    glassDock = Color(0xFF2C2C2E),
    glassEdge = Color.White.copy(alpha = 0.14f),
    // 深色同步减一档深度：#2C2C2E → #323234，不撞到 #3A3A3C 那一档。
    rowPressed = Color(0xFF323234),
    idleCell = Color(0xFF2C2C2E),

    warningBg = Color(0xFF3A2A0C),
    warningInk = Color(0xFFFF9230),
    dangerInk = Color(0xFFFF4245),
    errorContainer = Color(0xFF3B1512),
    onErrorContainer = Color(0xFFFFDAD6),
    onlineInk = Color(0xFF30D158),
    offlineInk = Color(0xFF98989D),
    scoreExcellent = Color(0xFF30D158),
    scoreGood = Color(0xFF6BDB8A),
    scoreAverage = Color(0xFF0091FF),
    scorePass = Color(0xFFFF9230),
    scoreFail = Color(0xFFFF4245),
    scrim = Color.Black,
    topScrim = Color(0xFF000000),

    courseTones = DarkCourseTones,
    dimmedCourseTone = DarkDimmedCourseTone,
    avatarTones = DarkAvatarTones,
)

/**
 * 深色「高对比度」档（Apple Color › Best practices：自定义色给浅 / 深 / 高对比度三档变体）。
 * 系统打开「高对比度文字」（Android 14+ `HIGH_TEXT_CONTRAST_ENABLED`）时替换 [DarkAppColors]：
 * 次级文字与 dock 标签提亮、细边加硬、玻璃面板更实（接近不透明，降低背景透出对文字的干扰）。
 */
val DarkHighContrastAppColors = DarkAppColors.copy(
    muted = Color(0xFFC7C7CC),
    textSecondary = Color(0xFFC7C7CC),
    textTertiary = Color(0xFF98989D),
    dockIdleIcon = Color(0xFFE5E5EA),
    cardHairline = Color.White.copy(alpha = 0.24f),
    glassEdge = Color.White.copy(alpha = 0.24f),
    overlayStroke = Color.White.copy(alpha = 0.30f),
    glassContainer = Color(0xFF1C1C1E).copy(alpha = 0.72f),
    glassSheet = Color(0xFF1C1C1E).copy(alpha = 0.92f),
    menuOverlayFill = Color(0xFF1C1C1E).copy(alpha = 0.94f),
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
 * 玻璃「功能按钮」的表面底色：顶栏圆钮、顶栏动作胶囊、贴底胶囊共用这一层。
 * 值即 [GlassDockFill] 的 0.72，**不要在调用处自己写 `copy(alpha = …)`**。
 */
val GlassButtonFill: Color
    @Composable get() = GlassDockFill.copy(alpha = 0.72f)
val SurfaceHigh: Color
    @Composable get() = LocalAppColors.current.surfaceHigh
val SurfaceHighest: Color
    @Composable get() = LocalAppColors.current.surfaceHighest

val DockInk: Color
    @Composable get() = LocalAppColors.current.dockInk
val DockIdleIcon: Color
    @Composable get() = LocalAppColors.current.dockIdleIcon

/** 全 App 唯一强调色（systemBlue）：交互、选中、主操作只认这一颗。 */
val Accent: Color
    @Composable get() = LocalAppColors.current.accent
val AccentPressed: Color
    @Composable get() = LocalAppColors.current.accentPressed
/** 白字主按钮的底色（深色 #0974DF / 浅色同 [Accent]）；白字只压在它上面。 */
val AccentFill: Color
    @Composable get() = LocalAppColors.current.accentFill
val AccentFillPressed: Color
    @Composable get() = LocalAppColors.current.accentFillPressed
val AccentPale: Color
    @Composable get() = LocalAppColors.current.accentPale
val OnAccent: Color
    @Composable get() = LocalAppColors.current.onAccent

/** 墨色 / 反白的高对比前景（正文与黑白标记），不再承担「交互色」语义。 */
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

/** 菜单玻璃里的行高亮（半透明暗化 / 提亮，见 [AppColors.menuHighlight]）。 */
val MenuHighlight: Color
    @Composable get() = LocalAppColors.current.menuHighlight
val GlassContainer: Color
    @Composable get() = LocalAppColors.current.glassContainer
val GlassSheetFill: Color
    @Composable get() = LocalAppColors.current.glassSheet
/** 玻璃浮层的高光细边（深色白 14% / 浅色透明，透明时调用方不画边）。 */
val GlassEdge: Color
    @Composable get() = LocalAppColors.current.glassEdge

/**
 * 玻璃面板在「空采样」档下的表面色：0.96 的 [GlassSheetFill]，只有一处定义 alpha。
 */
val GlassSheetFadeFill: Color
    @Composable get() = LocalAppColors.current.glassSheet.copy(alpha = 0.96f)

val TextPrimary: Color
    @Composable get() = LocalAppColors.current.textPrimary
val TextSecondary: Color
    @Composable get() = LocalAppColors.current.textSecondary
/** 三级文字：只给大号辅助 / 占位 / 禁用，不用于 ≤15sp 正文。 */
val TextTertiary: Color
    @Composable get() = LocalAppColors.current.textTertiary
/** 设置行右侧读数的中灰（浅 #6C6C70 / 深 #98989D）。 */
val SettingsValue: Color
    @Composable get() = LocalAppColors.current.settingsValue
val Divider: Color
    @Composable get() = LocalAppColors.current.divider

/** 设置卡片内部的分割线（只给 `SettingsDivider`）：比 [Divider] 淡，白卡上是提示不是切口。 */
val CardDivider: Color
    @Composable get() = LocalAppColors.current.cardDivider
/** 设置行分隔线（[SettingsDivider] 专用），对比度对齐 iOS 分组列表。 */
val SettingsSeparator: Color
    @Composable get() = LocalAppColors.current.settingsSeparator
/** 深色卡片 0.5dp 细边；浅色为透明（不画边）。 */
val CardHairline: Color
    @Composable get() = LocalAppColors.current.cardHairline
val TimetableLine: Color
    @Composable get() = LocalAppColors.current.timetableLine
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
val ErrorContainer: Color
    @Composable get() = LocalAppColors.current.errorContainer
val OnErrorContainer: Color
    @Composable get() = LocalAppColors.current.onErrorContainer
val OnlineInk: Color
    @Composable get() = LocalAppColors.current.onlineInk
val OfflineInk: Color
    @Composable get() = LocalAppColors.current.offlineInk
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

/** 课程色也走 CompositionLocal：UI 取当前模式，落库仍用浅色 seed（见 courseColor）。 */
val CourseTones: List<CourseTone>
    @Composable get() = LocalAppColors.current.courseTones
val DimmedCourseTone: CourseTone
    @Composable get() = LocalAppColors.current.dimmedCourseTone

/** 账号头像色板（深浅各一套），按姓名 hash 稳定取其中一个。 */
val AvatarTones: List<AvatarTone>
    @Composable get() = LocalAppColors.current.avatarTones

/**
 * 课名 → 配色，与课表页 / 桌面挂件同一口径（见 [courseToneMap] 与 [assignCourseColorIndexes]）。
 *
 * 分配规则（冲突感知，2026-12-18）已经搬到 `CourseToneAssign.kt`：按创建顺序逐门挑
 * 第一个不与「同一天 · 节次相交 · 周次相交」的已分配课程撞色的色号。
 * 原来这里是「index % 色板长度」，第 13 门课起必与第 1 门同色。
 */

/** 按课名取一组稳定的配色（没有 toneMap 时的兜底）。 */
fun courseTone(name: String, tones: List<CourseTone> = LightCourseTones): CourseTone {
    if (name.isBlank()) return tones[0]
    val hash = name.fold(0) { acc, c -> acc * 31 + c.code }
    return tones[kotlin.math.abs(hash) % tones.size]
}

/**
 * 按名字取一组稳定的头像配色：同一名字永远同一色，深浅各取自己那套。
 * 先用 [AvatarTones] 取当前模式的色板再传进来；空名返回第一色（调用方通常给默认头像占位）。
 *
 * 取模前先取余再 abs：避免 `abs(Int.MIN_VALUE)` 仍是负数的边界，索引不会越界。
 */
fun avatarTone(name: String?, tones: List<AvatarTone>): AvatarTone {
    if (name.isNullOrBlank() || tones.isEmpty()) return tones.first()
    val hash = name.fold(0) { acc, c -> acc * 31 + c.code }
    return tones[kotlin.math.abs(hash % tones.size)]
}

/**
 * 落库用的 argb 始终取浅色 header：这是数据字段，不是界面颜色。
 * 注意必须用 toArgb()，不能写 Color.value.toInt()——新版 Compose 会截断成透明。
 */
fun courseColor(name: String): Int = courseTone(name).header.toArgb()
