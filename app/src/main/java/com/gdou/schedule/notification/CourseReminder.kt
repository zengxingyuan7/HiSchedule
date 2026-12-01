package com.gdou.schedule.notification

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gdou.schedule.domain.Course
import com.gdou.schedule.domain.Semester
import com.gdou.schedule.domain.UserSettings
import com.gdou.schedule.domain.WeekExpression
import com.gdou.schedule.domain.semesterWeekOneMonday
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object CourseReminder {
    private const val CHANNEL_ID = "course_reminder"
    private const val ACTION_REMIND = "com.gdou.schedule.REMIND"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"

    // 两类提醒用不同 requestCode 段：重排时按段精确取消，避免关掉某一种后旧闹钟继续响。
    private const val CLASS_CODE_FROM = 1000
    private const val CLASS_CODE_TO = 1400
    private const val DAILY_CODE_FROM = 3000
    private const val DAILY_CODE_TO = 3060

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "课程提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "课前提醒与每日课程汇总"
            }
            (context.getSystemService(NotificationManager::class.java)).createNotificationChannel(channel)
        }
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /**
     * 按当前设置重排未来 7 天的闹钟：
     * - 课前提醒：每节课开始前 N 分钟；
     * - 每日提醒：每天固定时刻汇总「提前 N 天」那天的课程。
     * 每次都先取消旧闹钟，保证关掉开关或改时间后立即生效。
     */
    fun schedule(context: Context, semester: Semester?, settings: UserSettings, courses: List<Course>) {
        createChannel(context)
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        cancelAll(context, manager)
        if (semester == null || !canNotify(context)) return

        val now = LocalDateTime.now()
        val today = LocalDate.now()

        if (settings.notificationsEnabled) {
            var code = CLASS_CODE_FROM
            repeat(7) { offset ->
                val date = today.plusDays(offset.toLong())
                val week = weekOf(semester, date) ?: return@repeat
                courses.filter {
                    it.dayOfWeek == date.dayOfWeek.value && week in WeekExpression.parse(it.weeksExpr, semester.totalWeeks)
                }.forEach { course ->
                    val start = settings.periodTimes.find { it.period == course.startPeriod }?.start ?: return@forEach
                    val minutes = settings.classReminderMinutes.coerceIn(1, 60)
                    val remindAt = LocalDateTime.of(date, start).minusMinutes(minutes.toLong())
                    if (!remindAt.isAfter(now)) return@forEach
                    val intent = Intent(context, ReminderReceiver::class.java).apply {
                        action = ACTION_REMIND
                        putExtra(EXTRA_TITLE, course.name)
                        putExtra(EXTRA_BODY, "$minutes 分钟后上课 · ${course.location}")
                    }
                    if (code < CLASS_CODE_TO) scheduleOne(context, manager, code++, remindAt, intent)
                }
            }
        }

        if (settings.dailyReminderEnabled) {
            var code = DAILY_CODE_FROM
            repeat(7) { offset ->
                val remindDate = today.plusDays(offset.toLong())
                val remindAt = LocalDateTime.of(remindDate, settings.dailyReminderTime)
                if (!remindAt.isAfter(now)) return@repeat
                val targetDate = remindDate.plusDays(settings.dailyReminderDaysBefore.toLong())
                val names = courseNamesOn(semester, courses, targetDate)
                val title = when (settings.dailyReminderDaysBefore) {
                    0 -> "今日课程提醒"
                    1 -> "明日课程提醒"
                    2 -> "后日课程提醒"
                    else -> "${settings.dailyReminderDaysBefore} 天后课程提醒"
                }
                val body = if (names.isEmpty()) {
                    "当天没有课，好好休息～"
                } else {
                    val shown = names.take(4).joinToString("、")
                    "共 ${names.size} 门：$shown${if (names.size > 4) " 等" else ""}"
                }
                val intent = Intent(context, ReminderReceiver::class.java).apply {
                    action = ACTION_REMIND
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_BODY, body)
                }
                if (code < DAILY_CODE_TO) scheduleOne(context, manager, code++, remindAt, intent)
            }
        }
    }

    /** 与课表同一套周次口径：以「第 1 周周一」为锚点，开学日不是周一也不会差一天。 */
    private fun weekOf(semester: Semester, date: LocalDate): Int? {
        val week = ChronoUnit.DAYS.between(semesterWeekOneMonday(semester.startDate), date).toInt() / 7 + 1
        return week.takeIf { it in 1..semester.totalWeeks }
    }

    private fun courseNamesOn(semester: Semester, courses: List<Course>, date: LocalDate): List<String> {
        val week = weekOf(semester, date) ?: return emptyList()
        return courses.filter {
            it.dayOfWeek == date.dayOfWeek.value && week in WeekExpression.parse(it.weeksExpr, semester.totalWeeks)
        }.map { it.name }.distinct()
    }

    private fun scheduleOne(
        context: Context,
        manager: AlarmManager,
        requestCode: Int,
        at: LocalDateTime,
        intent: Intent,
    ) {
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerAt = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Android 12+ 精确闹钟需要 SCHEDULE_EXACT_ALARM 授权，未授权时降级为非精确闹钟，避免崩溃。
        runCatching {
            val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
            if (exactAllowed) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    /** 取消两类提醒的全部旧闹钟（PendingIntent 只按 requestCode/action/component 匹配，extra 不参与）。 */
    private fun cancelAll(context: Context, manager: AlarmManager) {
        val base = Intent(context, ReminderReceiver::class.java).apply { action = ACTION_REMIND }
        val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        for (code in CLASS_CODE_FROM until CLASS_CODE_TO) {
            PendingIntent.getBroadcast(context, code, base, flags)?.let { manager.cancel(it) }
        }
        for (code in DAILY_CODE_FROM until DAILY_CODE_TO) {
            PendingIntent.getBroadcast(context, code, base, flags)?.let { manager.cancel(it) }
        }
    }

    fun show(context: Context, title: String, body: String) {
        if (!canNotify(context)) return
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        val pi = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(title.hashCode(), notification) }
    }
}
