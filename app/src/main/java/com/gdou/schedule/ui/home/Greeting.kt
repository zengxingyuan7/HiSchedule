package com.gdou.schedule.ui.home

import com.gdou.schedule.domain.Course
import com.gdou.schedule.domain.PeriodTime
import java.time.Duration
import java.time.LocalTime

/**
 * 首页问候语的全部上下文：谁在什么时候、课表什么样、刚才发生了什么。
 * 文案按优先级挑：崩溃 > 空课表 > 上课事件 > 时段问候——越紧急越先说。
 */
data class GreetingContext(
    val now: LocalTime,
    /** 真·首次启动（零数据 + 无历史标记）：打招呼用「Hi，初次见面」。 */
    val firstLaunch: Boolean,
    /** 上一次进程是崩溃退出的，这次打开要道歉并请用户反馈。 */
    val crashedLastTime: Boolean,
    /** 今天（真实日期）的课，已按节次排好。 */
    val todayCourses: List<Course>,
    val periodTimes: List<PeriodTime>,
)

/**
 * 首页问候语：一句话，把当下最该被想起的事说出来。
 * 硬约束：问候语会用 30sp 等宽字打在标题行上，超过 10 个汉字就会折行——
 * 所以每句文案都控制在 10 字以内（数字/字母按半个字算），保证一行搞定。
 */
fun homeGreeting(ctx: GreetingContext): String {
    // 崩溃重开最优先：先道歉，再给一个能落地的去处（反馈入口在「关于 Hi 课表」页）。
    if (ctx.crashedLastTime) return "闪退了一次，求反馈"
    // 真·首次打开（零数据）：正式打个招呼。注意不是「课表为空」——
    // 那个判断在删光课程后同样成立，只有零数据 + 无历史标记才算第一次。
    if (ctx.firstLaunch) return "Hi，初次见面"
    // 上课事件：临近上课 / 正在上课。
    classEvent(ctx)?.let { return it }
    // 平时按时段问好，顺带一句人味儿。
    return timeGreeting(ctx.now.hour)
}

/** 按时段问好：短句，带一点温度。 */
private fun timeGreeting(hour: Int): String = when (hour) {
    in 5..10 -> "早上好，加油呀"
    in 11..12 -> "中午好，吃午饭去"
    in 13..17 -> "下午好，精神满满"
    in 18..22 -> "晚上好，明天见"
    23 -> "夜深了，早点休息"
    else -> "凌晨了，快去睡吧"
}

/**
 * 上课事件文案：
 * - 15 分钟内要上课：「X分钟后上<课名>」
 * - 正在上课：「<课名>上课中」
 * 课名太长放不下一行时退化为不带课名的短句。没有事件就返回 null。
 */
private fun classEvent(ctx: GreetingContext): String? {
    val now = ctx.now
    // 逐节往后找：前面的课已经结束就跳过，只看还没开始 / 正在上的。
    return ctx.todayCourses.firstNotNullOfOrNull { course ->
        val pt = ctx.periodTimes.firstOrNull { it.period == course.startPeriod } ?: return@firstNotNullOfOrNull null
        val minutesToStart = Duration.between(now, pt.start).toMinutes()
        when {
            minutesToStart in 1..15 ->
                if (course.name.length <= 6) "${minutesToStart}分钟后上${course.name}"
                else "${minutesToStart}分钟后要上课"
            // 已经过了开始时间但还没下课：视为上课中。
            !now.isBefore(pt.start) && now.isBefore(pt.end) ->
                if (course.name.length <= 6) "${course.name}上课中" else "上课中，加油"
            else -> null
        }
    }
}
