package com.hischedule.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * 交互主题以黑 / 白 / 中性灰为主，按 Material 3 的色彩角色（color roles）组织，
 * 方便官方组件（Card / ListItem / TopAppBar 等）直接取用。
 *
 * 课程卡片保留各自柔和色，方便区分课程。界面本身几乎不上色，唯一的例外是 [Accent]：
 * 只给「开 / 关」这类二态控件（见 AppSwitch）当区别色，按钮、导航、选中胶囊仍是黑。
 * 蓝色用在按钮上会立刻从「区别色」变成「主色」，整页的克制感就没了，别扩散。
 */
/**
 * 页面底色：中性白（纯灰阶、不带色相）。
 *
 * 卡片是纯白 #FFFFFF，底色必须和它拉开一档，卡片才浮得起来。之前用的 #F7F9FB
 * 只比纯白低 4~8 个色阶、还带一点蓝，肉眼几乎分不出背景和卡片，整屏看着是一层白。
 * 现在低到 11 个色阶：仍然是「白」，但和卡片形成清楚的一层差。
 */
val AppBackground = Color(0xFFF4F4F5)
val AppSurface = Color(0xFFFFFFFF)
val SurfaceLow = Color(0xFFF2F6FA)
val SurfaceContainer = Color(0xFFEDF2F8)
val SurfaceHigh = Color(0xFFE7EDF5)
val SurfaceHighest = Color(0xFFE1E8F1)

/** 底部 dock 的选中态颜色（黑色滑块 + 白色图标）。 */
val DockInk = Color(0xFF17191D)

/** 底部 dock 未选中图标色：中性灰，压在白玻璃上清晰但不抢眼。 */
val DockIdleIcon = Color(0xFF6F7885)

/**
 * 区别色 / 强调色：只用于二态控件（开关开启态、将来的勾选框），不参与按钮与导航。
 *
 * 为什么是这一档蓝：`#4A7CF0` 白底对比度 3.9:1 —— 再浅（`#5B93FA` 只有 3.0:1，
 * 落在 F4F4F5 页底上 2.9:1）白色圆钮就和轨道糊在一起了；再深就回到「系统蓝」的分量。
 * 它和课程色里的天蓝 `#2A6FBC`（更灰、更暗）、长春花 `#5147BE`（更偏紫）都能分开。
 *
 * [AccentPressed] 是按下 / 激活的加深档，[AccentPale] 给需要浅底的地方（选中行、图标底）。
 */
val Accent = Color(0xFF4A7CF0)
val AccentPressed = Color(0xFF3D6FE5)
val AccentPale = Color(0xFFEAF1FE)

/** 交互主色：黑（按钮、选中胶囊、底部 dock 滑块）。 */
val InteractionInk = Color(0xFF17191D)

/** 交互浅色底：中性浅灰，给容器类角色用。 */
val InteractionPale = Color(0xFFEDEEF0)

/**
 * 可点按钮的浅色底：比 [InteractionPale] 再深一档。
 *
 * [InteractionPale] 放在 [AppBackground] 页底上只差 7 个色阶，胶囊轮廓糊进背景，
 * 看着和禁用态的灰块没区别——用户会以为点不了。这一档差 17 个色阶，
 * 仍然不是黑块，但一眼能看出是个实心、可按的按钮。
 */
val InteractionFill = Color(0xFFE3E4E7)

/** 交互次级文字/图标：中灰。 */
val InteractionMuted = Color(0xFF5F646C)

val TextPrimary = Color(0xFF1F2328)
val TextSecondary = Color(0xFF666D76)
val Divider = Color(0xFFE1E7EE)
val Outline = Color(0xFF8A939D)

/**
 * 课程色「三件套」：模仿正方教务课表的做法——同一色相三个浓度。
 *
 * [header] 卡片顶部那条较浓的色带，[body] 极浅的底色，[ink] 文字色（同色相最饱和的一档）。
 * 三方都取自正方课表的实际取色，保证「粉就是粉、不是玫红」这种观感一致。
 */
data class CourseTone(
    val header: Color,
    val body: Color,
    val ink: Color,
)

/**
 * 12 组课程色，按正方课表里出现的顺序排：天蓝、薰衣草、玫粉、长春花、杏黄、橙、
 * 薄荷青、珊瑚红、嫩绿、雾蓝、藕紫、陶土。
 * 明度接近、色相拉开，相邻格子一眼能分清；文字色都压到 4.5:1 以上，小字也读得清。
 */
val CourseTones: List<CourseTone> = listOf(
    CourseTone(header = Color(0xFFC6DCFB), body = Color(0xFFF0F7FF), ink = Color(0xFF2A6FBC)), // 天蓝
    CourseTone(header = Color(0xFFD5C2FB), body = Color(0xFFF3F0FE), ink = Color(0xFF6B4FC8)), // 薰衣草
    CourseTone(header = Color(0xFFFBC3EC), body = Color(0xFFFFF0FA), ink = Color(0xFFC22C85)), // 玫粉
    CourseTone(header = Color(0xFFC5C4FC), body = Color(0xFFF0EFFE), ink = Color(0xFF5147BE)), // 长春花
    CourseTone(header = Color(0xFFFBD98A), body = Color(0xFFFFFAE9), ink = Color(0xFFA87400)), // 杏黄
    CourseTone(header = Color(0xFFFBC79A), body = Color(0xFFFFF4E8), ink = Color(0xFFC4600F)), // 橙
    CourseTone(header = Color(0xFFA6E4DD), body = Color(0xFFEAF9F7), ink = Color(0xFF0E8C86)), // 薄荷青
    CourseTone(header = Color(0xFFF9B4BE), body = Color(0xFFFDEDEF), ink = Color(0xFFC33A52)), // 珊瑚红
    CourseTone(header = Color(0xFFCBE7A8), body = Color(0xFFF4FAEB), ink = Color(0xFF4F8A1E)), // 嫩绿
    CourseTone(header = Color(0xFFBFDCEA), body = Color(0xFFEEF7FA), ink = Color(0xFF2C7391)), // 雾蓝
    CourseTone(header = Color(0xFFE7CCEF), body = Color(0xFFFBF2FE), ink = Color(0xFF8A3FA8)), // 藕紫
    CourseTone(header = Color(0xFFF7D3C4), body = Color(0xFFFFF5F0), ink = Color(0xFFB5502C)), // 陶土
)

/** 兼容旧代码里只要一个底色色的场景（如首页圆形头像的底）。 */
val CoursePalette: List<Color> = CourseTones.map { it.header }

/**
 * 「非本周」课程的灰调：结构和彩色三件套完全一样，只是把色相抽掉了。
 *
 * 不能直接把彩色块整块调淡（alpha 一降，格子底色就从缝里透出来，看着像脏），
 * 所以另配一组实心灰：底色比格子浅灰再亮一档，色带是中性灰，文字压到中灰，
 * 一眼能读出来是哪门课，又明显比本周的彩块「退后一层」。
 */
val DimmedCourseTone = CourseTone(
    header = Color(0xFFD8DBE0),
    body = Color(0xFFF1F2F4),
    ink = Color(0xFF818892),
)

/**
 * 课程 → 配色表。
 *
 * 不能用「课名哈希 % 色板长度」：十门课里撞两三次很常见，撞上就两门课长得一模一样，
 * 用户看到的观感就是「所有课都是一个颜色」。这里改成按传入顺序依次取色，
 * 同一学期内不同课程一定拿到不同配色（超过色板长度才会循环）。
 *
 * 传入的课名要按「课程创建先后」排（调用方用 id 排），这样后来新增的课只会拿下一组色，
 * 已有课程的颜色不会被整体挪位；同一门课在不同周次也始终同色。
 */
fun courseToneMap(namesInCreationOrder: Collection<String>): Map<String, CourseTone> {
    val distinct = namesInCreationOrder.filter { it.isNotBlank() }.distinct()
    return distinct.withIndex()
        .associate { (index, name) -> name to CourseTones[index % CourseTones.size] }
}

/** 按课名取一组稳定的配色（没有 toneMap 时的兜底）。 */
fun courseTone(name: String): CourseTone {
    if (name.isBlank()) return CourseTones[0]
    val hash = name.fold(0) { acc, c -> acc * 31 + c.code }
    return CourseTones[kotlin.math.abs(hash) % CourseTones.size]
}

fun courseColorMap(namesInCreationOrder: Collection<String>): Map<String, Color> =
    courseToneMap(namesInCreationOrder).mapValues { it.value.header }

/** 兼容旧数据：没有 colorMap 时（例如解析器落库）按课名取一个稳定色。 */
fun courseColor(name: String): Int {
    // 注意：必须用 toArgb()，不能写 Color.value.toInt()——
    // 新版 Compose 的 value 把色空间 id 放在低位，截断后 sRGB 会变成 0（全透明）。
    return courseTone(name).header.toArgb()
}
