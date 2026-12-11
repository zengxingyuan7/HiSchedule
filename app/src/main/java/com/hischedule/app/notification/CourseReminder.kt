package com.hischedule.app.notification

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hischedule.app.R
import com.hischedule.app.domain.Course
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.UserSettings
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.domain.reminderSemesterFor
import com.hischedule.app.domain.semesterWeekOneMonday
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.first

object CourseReminder {
    private const val TAG = "CourseReminder"
    // v4：提醒改成纯静默（只在通知栏留一条），但 v3 建渠道时配了声音和振动，
    // 渠道一旦创建 App 就改不回来了，只能换 ID 重建；旧渠道全删，免得设置里留一串同名入口。
    private const val CHANNEL_ID = "course_reminder_v4"
    private val LEGACY_CHANNEL_IDS = listOf("course_reminder", "course_reminder_v2", "course_reminder_v3")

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
            LEGACY_CHANNEL_IDS.forEach { manager.deleteNotificationChannel(it) }
            // 静默通知：课程提醒只在通知栏留一条，不响铃、不震动、不弹横幅。
            // 声音/振动不写任何值（渠道一旦建好就不能再改，写了想静音都改不回来），
            // IMPORTANCE_LOW 就是系统定义的「静默」，通知栏照常显示。
            val channel = NotificationChannel(CHANNEL_ID, "课程提醒", NotificationManager.IMPORTANCE_LOW).apply {
                description = "课前提醒与每日课程汇总（静默）"
                setSound(null, null)
                enableVibration(false)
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
        // 和前台同一条口径：选中的那张今天还在范围内就用它，否则用今天正在上的那张。
        // 不写死在 settings 里存的那个 id 上——那个 id 可能指向一张早就结束的学期。
        val semester = semesters.reminderSemesterFor(settings.selectedSemesterId)
        val courses = semester?.let { repo.courses(it.id).first() }.orEmpty()
        schedule(context, semester, settings, courses)
    }

    fun show(context: Context, title: String, body: String) {
        if (!canNotify(context)) return
        // 换渠道 ID 后，闹钟可能在「一次补排都还没跑过」的时候先到：
        // 先把新渠道补上，否则系统会因为找不到渠道把这条通知直接丢掉。
        createChannel(context)
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        val pi = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            // 自有日历小图标：系统默认的 ic_dialog_info 是「i」气泡，和课表没关系。
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            // 静默完全由渠道决定（渠道已关声音和振动），这里只要声明低优先级，
            // 让 8.0 以下的老机型同样不响铃、不震动。
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setSound(null)
                .setVibrate(null)
                .setDefaults(0)
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(title.hashCode(), builder.build())
        }
    }
}
