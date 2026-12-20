package com.hischedule.app.ui.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.hischedule.app.data.ScheduleRepository
import com.hischedule.app.domain.DEFAULT_SEMESTER_WEEKS
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.currentTeachingWeek
import com.hischedule.app.domain.activeSemesterFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 桌面挂件的刷新调度：在「内容会变」的每个时刻把挂件重画一次。
 *
 * 为什么必须有这一层：Glance 跑在桌面进程里，只能交出一张 RemoteViews 快照，
 * 系统不会替它在课上完时重画。只靠 App 冷启动刷一次的话，用户不打开 App，
 * 桌面就一直停着早上那张——「进行中」标在早已下课的课上，比没有挂件更糟。
 *
 * 边界怎么取：今天 + 明天每节课的**开始与结束**时刻，再加一次次日零点。
 * 每次闹钟响都重新算一遍、重排下一批（不是一次性排完整个学期）——
 * 这样用户中途改课表、改作息，下一次响时自然就跟上新数据了。
 * 只排未来两天、最多 [CODE_LAST]-[CODE_FIRST] 个，避免攒出几十个僵尸闹钟。
 */
object WidgetRefresh {
    private const val TAG = "WidgetRefresh"

    /** 自定义刷新动作；系统时间/时区变化也走同一个接收器。 */
    const val ACTION_REFRESH = "com.hischedule.app.WIDGET_REFRESH"

    private const val CODE_FIRST = 9200
    private const val CODE_LAST = 9250

    /**
     * 立刻重画并排下一批闹钟。数据变更、冷启动、系统时间变化都调这一个入口。
     * 必须挂 IO/Default：要读库，还要做几十次 binder 往返。
     */
    suspend fun refresh(context: Context) {
        val app = context.applicationContext
        rescheduleAlarms(app)
        runCatching { TodayWidget.updateAll(app) }
    }

    private suspend fun rescheduleAlarms(context: Context) = withContext(Dispatchers.IO) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return@withContext
        cancelAll(context, manager)

        val repo = ScheduleRepository.get(context)
        val settings = repo.userSettings.first()
        val semesters = repo.semesters.first()
        // 和挂件内容同一口径：先取今天正在上的那张，取不到再退回用户选中的那张。
        // `activeSemesterFor` 在 startDate == null 时恒 null（covers 要求开学日），
        // 只认它会让没拿到校历的课表完全排不上边界闹钟。
        val selected = semesters.firstOrNull { it.id == settings.selectedSemesterId }
        val semester = semesters.activeSemesterFor(settings.selectedSemesterId) ?: selected
        val courses = semester?.let { repo.courses(it.id).first() }.orEmpty()

        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val totalWeeks = semester?.totalWeeks ?: DEFAULT_SEMESTER_WEEKS
        val moments = mutableSetOf<LocalDateTime>()

        // 跨零点：表头日期、第几周、「今天还剩」全都要换——即使那天一节课都没有。
        moments += today.plusDays(1).atStartOfDay()

        // 只看今天与明天：更远的边界由明天的闹钟响应时再往后排，避免一次挂上百个。
        repeat(2) { offset ->
            val date: LocalDate = today.plusDays(offset.toLong())
            val term = semester?.termStateOn(date)
            // 学期前 / 学期后不排课程边界；`week == null` 只表示「算不出周次」，
            // 不能当成「没有开学日」去绕过周过滤（否则假期里也会按星期几排闹钟）。
            if (term != WidgetTermState.BEFORE && term != WidgetTermState.AFTER) {
                val week = currentTeachingWeek(semester, date)
                courses.filter { course ->
                    course.dayOfWeek == date.dayOfWeek.value &&
                        (week == null || week in WeekExpression.parse(course.weeksExpr, totalWeeks))
                }.forEach { course ->
                    settings.periodTimes.firstOrNull { it.period == course.startPeriod }?.start?.let {
                        moments += LocalDateTime.of(date, it)
                    }
                    settings.periodTimes.firstOrNull { it.period == course.endPeriod }?.end?.let {
                        moments += LocalDateTime.of(date, it)
                    }
                }
            }
        }

        val upcoming = moments.filter { it.isAfter(now) }.sorted().take(CODE_LAST - CODE_FIRST)
        upcoming.forEachIndexed { index, at ->
            scheduleOne(context, manager, CODE_FIRST + index, at)
        }
        Log.i(TAG, "scheduled ${upcoming.size} boundaries, next=${upcoming.firstOrNull()}")
    }

    private fun scheduleOne(context: Context, manager: AlarmManager, code: Int, at: LocalDateTime) {
        val intent = Intent(context, WidgetRefreshReceiver::class.java).apply { action = ACTION_REFRESH }
        val pending = PendingIntent.getBroadcast(
            context,
            code,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerAt = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runCatching {
            // 不建 AlarmClockInfo：那是用户可见的「闹钟」图标，挂件刷新不该在时钟 App 里留条目。
            val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
            if (exactAllowed) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }
    }

    private fun cancelAll(context: Context, manager: AlarmManager) {
        val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        val base = Intent(context, WidgetRefreshReceiver::class.java).apply { action = ACTION_REFRESH }
        for (code in CODE_FIRST until CODE_LAST) {
            PendingIntent.getBroadcast(context, code, base, flags)?.let { manager.cancel(it) }
        }
    }
}

/**
 * 刷新闹钟的接收器：也接系统时间/时区变化（用户手动改时间后，旧的边界全失效）。
 * 开机由 [WidgetBootReceiver] 一并调 [WidgetRefresh.refresh]。
 */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetRefresh.refresh(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
