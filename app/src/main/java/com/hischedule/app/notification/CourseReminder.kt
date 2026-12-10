package com.hischedule.app.notification

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hischedule.app.R
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.semesterWeekOneMonday
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.first

object CourseReminder {
    private const val TAG = "CourseReminder"
    // v2：旧渠道建的时候没开震动，而 Android 不允许事后修改渠道的震动行为，只能换 ID 重建。
    private const val CHANNEL_ID = "course_reminder_v2"
    private const val LEGACY_CHANNEL_ID = "course_reminder"
    private val VIBRATION_PATTERN = longArrayOf(0, 400)

    /**
     * 课程提醒的实际震感（0916 线性马达调校）：两下短促的「哒—哒」，
     * 55ms + 110ms 停顿 + 55ms，末尾 8ms 用 0 振幅主动刹车。
     * 原来的 400ms 单一长振在 LRA 上又闷又拖尾，改成节奏感更接近系统通知。
     *
     * VIBRATION_PATTERN 保持 400ms 不动：ColorOS 要看渠道/通知里的 vibrate 字段
     * 才把这条通知当成「会震动的通知」，那一层不能碰；实际震感由这里接管。
     */
    private val REMINDER_EFFECT = VibrationEffect.createWaveform(
        longArrayOf(0L, 55L, 110L, 55L, 8L),
        intArrayOf(0, 200, 0, 255, 0),
        -1,
    )
    private const val ACTION_REMIND = "com.hischedule.app.REMIND"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"

    // 两类提醒用不同 requestCode 段：重排时按段精确取消，避免关掉某一种后旧闹钟继续响。
    private const val CLASS_CODE_FROM = 1000
    private const val CLASS_CODE_TO = 1400
    private const val DAILY_CODE_FROM = 3000
    private const val DAILY_CODE_TO = 3060

    /** 每天凌晨补排一次的维护闹钟：只排 7 天，靠它续上，用户不打开 App 也不会断。 */
    private const val REFRESH_CODE = 9000
    const val ACTION_REFRESH = "com.hischedule.app.REFRESH"

    /** 闹钟时钟「点一下闹钟图标」要打开的界面，所有提醒共用一个 PendingIntent。 */
    private const val SHOW_CODE = 9100

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            // 旧渠道没开震动、且渠道行为无法原地修改，删掉换成 v2（不删会在设置里留两个同名渠道）。
            manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            val channel = NotificationChannel(CHANNEL_ID, "课程提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "课前提醒与每日课程汇总"
                enableVibration(true)
                vibrationPattern = VIBRATION_PATTERN
            }
            manager.createNotificationChannel(channel)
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
        if (semester == null || !canNotify(context)) {
            Log.i(
                TAG,
                "skip: semester=${semester != null} canNotify=${canNotify(context)} " +
                    "class=${settings.notificationsEnabled} daily=${settings.dailyReminderEnabled}",
            )
            return
        }

        val now = LocalDateTime.now()
        val today = LocalDate.now()
        var classScheduled = 0
        var dailyScheduled = 0

        if (settings.notificationsEnabled) {
            var code = CLASS_CODE_FROM
            repeat(7) { offset ->
                val date = today.plusDays(offset.toLong())
                val week = weekOf(semester, date) ?: return@repeat
                courses.filter {
                    it.dayOfWeek == date.dayOfWeek.value && week in WeekExpression.parse(it.weeksExpr, semester.totalWeeks)
                }.forEach { course ->
                    val start = settings.periodTimes.find { it.period == course.startPeriod }?.start
                        ?: return@forEach
                    val minutes = settings.classReminderMinutes.coerceIn(1, 60)
                    val remindAt = LocalDateTime.of(date, start).minusMinutes(minutes.toLong())
                    if (!remindAt.isAfter(now)) return@forEach
                    val intent = Intent(context, ReminderReceiver::class.java).apply {
                        action = ACTION_REMIND
                        putExtra(EXTRA_TITLE, course.name)
                        putExtra(EXTRA_BODY, "$minutes 分钟后上课 · ${course.location}")
                    }
                    if (code < CLASS_CODE_TO) {
                        scheduleOne(context, manager, code++, remindAt, intent)
                        classScheduled++
                    }
                }
            }
        }

        if (settings.dailyReminderEnabled) {
            var code = DAILY_CODE_FROM
            repeat(7) { offset ->
                val remindDate = today.plusDays(offset.toLong())
                val remindAt = LocalDateTime.of(remindDate, settings.dailyReminderTime)
                if (!remindAt.isAfter(now)) return@repeat
                // 汇总的永远是第二天：提前天数固定 1 天，不做可调项。
                val targetDate = remindDate.plusDays(1)
                val names = courseNamesOn(semester, courses, targetDate)
                val body = if (names.isEmpty()) {
                    "明天没有课，好好休息～"
                } else {
                    val shown = names.take(4).joinToString("、")
                    "共 ${names.size} 门：$shown${if (names.size > 4) " 等" else ""}"
                }
                val intent = Intent(context, ReminderReceiver::class.java).apply {
                    action = ACTION_REMIND
                    putExtra(EXTRA_TITLE, "明日课程提醒")
                    putExtra(EXTRA_BODY, body)
                }
                if (code < DAILY_CODE_TO) {
                    scheduleOne(context, manager, code++, remindAt, intent)
                    dailyScheduled++
                }
            }
        }

        Log.i(
            TAG,
            "scheduled: class=${settings.notificationsEnabled} daily=${settings.dailyReminderEnabled} " +
                "courses=${courses.size} -> classAlarms=$classScheduled dailyAlarms=$dailyScheduled",
        )

        // 只排了未来 7 天，补一个「明天凌晨 3 点」的维护闹钟来续排：
        // 否则用户一周不开 App，课前提醒就会在他毫不知情的情况下停掉。
        if (settings.notificationsEnabled || settings.dailyReminderEnabled) {
            val next = LocalDate.now().plusDays(1).atTime(3, 0)
            val intent = Intent(context, ReminderReceiver::class.java).apply { action = ACTION_REFRESH }
            scheduleOne(context, manager, REFRESH_CODE, next, intent)
        }
    }

    /** 与课表同一套周次口径：以「第 1 周周一」为锚点，开学日不是周一也不会差一天。 */
    private fun weekOf(semester: Semester, date: LocalDate): Int? {
        // 开学日未知（导课没取到校历）：算不出第几周，这学期就不排提醒；
        // 用户在「课表设置」里补上开学日之后，重排机制会把它接回来。
        val start = semester.startDate ?: return null
        val week = ChronoUnit.DAYS.between(semesterWeekOneMonday(start), date).toInt() / 7 + 1
        return week.takeIf { it in 1..semester.totalWeeks }
    }

    private fun courseNamesOn(semester: Semester, courses: List<Course>, date: LocalDate): List<String> {
        val week = weekOf(semester, date) ?: return emptyList()
        return courses.filter {
            it.dayOfWeek == date.dayOfWeek.value && week in WeekExpression.parse(it.weeksExpr, semester.totalWeeks)
        }.map { it.name }.distinct()
    }

    /** 闹钟时钟被点开时进入的界面（桌面图标同样的入口）。 */
    private fun launchIntent(context: Context): Intent =
        context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, com.hischedule.app.MainActivity::class.java)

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
        // 用「闹钟时钟」闹钟而不是普通精确闹钟：
        // ColorOS 等国行 ROM 会把 setExact* 的闹钟重排成 1 小时窗口，
        // 甚至对受限应用做 adjustment（实测被推迟到 3 天后）；而闹钟时钟（系统时钟 App 用的 API）
        // 属于用户可见的闹钟，不会被省电策略改写，能准点唤醒。
        runCatching {
            val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
            if (exactAllowed) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    SHOW_CODE,
                    launchIntent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), pi)
            } else {
                Log.w(TAG, "exact alarm NOT allowed, falling back to inexact: $at")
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
        val refresh = Intent(context, ReminderReceiver::class.java).apply { action = ACTION_REFRESH }
        PendingIntent.getBroadcast(context, REFRESH_CODE, refresh, flags)?.let { manager.cancel(it) }
    }

    /**
     * 从数据库读当前学期与课程，重排一次闹钟。
     *
     * 供「凌晨补排」和开机两个入口复用：闹钟只排未来 7 天，没有这一步的话，
     * 用户一周不开 App 课提醒就静默停了——开关还亮着，却再也不会响。
     */
    suspend fun rescheduleFromStore(context: Context) {
        val repo = com.hischedule.app.data.ScheduleRepository.get(context)
        val settings = repo.userSettings.first()
        val semesters = repo.semesters.first()
        val semester = settings.currentSemesterId?.let { id -> semesters.find { it.id == id } }
        val courses = semester?.let { repo.courses(it.id).first() }.orEmpty()
        schedule(context, semester, settings, courses)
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
            // 自有日历小图标：系统默认的 ic_dialog_info 是「i」气泡，和课表没关系。
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // 渠道里已经开了震动，但 ColorOS 只看通知自带的 vibrate 字段来决定震不震，
            // 不填就一直是「静默通知」，所以这里再显式写一遍。
            .setVibrate(VIBRATION_PATTERN)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(title.hashCode(), notification) }
        vibrate(context)
    }

    /**
     * 自己震一下。
     *
     * 渠道的震动在国内 ROM 上不可靠：ColorOS 实测通知能弹、声音有，但系统就是不给震动
     * （渠道 mVibrationEnabled=true、通知 isNoisy=true 依然如此）。所以这里直接调 Vibrator，
     * 用 [REMINDER_EFFECT] 给出两段清晰的震感；静音模式不震，跟着用户铃声设置走。
     */
    private fun vibrate(context: Context) {
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        runCatching {
            val effect = REMINDER_EFFECT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)?.vibrate(effect, attrs)
            }
        }.onFailure { Log.w(TAG, "vibrate failed: ${it.message}") }
    }
}
