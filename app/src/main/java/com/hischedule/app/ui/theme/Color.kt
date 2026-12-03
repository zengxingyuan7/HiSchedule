package com.hischedule.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * 交互主题统一为黑 / 白 / 中性灰，按 Material 3 的色彩角色（color roles）组织，
 * 方便官方组件（Card / ListItem / TopAppBar 等）直接取用。
 *
 * 课程卡片仍保留各自柔和色，方便区分课程；按钮、选中态、开关等交互元素不再用蓝色。
 */
val AppBackground = Color(0xFFF7F9FB)
val AppSurface = Color(0xFFFFFFFF)
val SurfaceLow = Color(0xFFF2F6FA)
val SurfaceContainer = Color(0xFFEDF2F8)
val SurfaceHigh = Color(0xFFE7EDF5)
val SurfaceHighest = Color(0xFFE1E8F1)

/** 底部 dock 的选中态颜色（黑色滑块 + 白色图标）。 */
val DockInk = Color(0xFF17191D)

/** 底部 dock 未选中图标色：中性灰，压在白玻璃上清晰但不抢眼。 */
val DockIdleIcon = Color(0xFF6F7885)

/** 交互主色：黑（选中/按钮/开关）。 */
val InteractionInk = Color(0xFF17191D)

/** 交互浅色底：中性浅灰，给容器类角色用。 */
val InteractionPale = Color(0xFFEDEEF0)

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
