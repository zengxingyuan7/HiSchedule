package com.hischedule.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hischedule.app.domain.DEFAULT_PERIOD_TIMES
import com.hischedule.app.domain.PeriodTime
import com.hischedule.app.domain.UpdateChannel
import com.hischedule.app.domain.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
private val TIME_KEY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

class SettingsDataStore(private val context: Context) {
    private object Keys {
        /** 用户选中的「当前课表」id。旧版这里存的是自动判定的结果，见 [migrateSelection]。 */
        val SEMESTER = stringPreferencesKey("current_semester_id")
        /** 旧版「正在看」的课表：只用于迁移，迁完即删。 */
        val LEGACY_BROWSING = stringPreferencesKey("browsing_semester_id")
        val NOTIFY = booleanPreferencesKey("notifications_enabled")
        val CLASS_REMINDER_MINUTES = intPreferencesKey("class_reminder_minutes")
        val DAILY_REMINDER = booleanPreferencesKey("daily_reminder_enabled")
        val DAILY_TIME = stringPreferencesKey("daily_reminder_time")
        val ACTIVE_TEMPLATE = stringPreferencesKey("active_template_id")
        val PERIODS = stringPreferencesKey("period_times")
        val LAST_WEEK = intPreferencesKey("last_viewed_week")
        val SHOW_OTHER_WEEK_COURSES = booleanPreferencesKey("show_other_week_courses")
        val AUTO_CHECK_UPDATE = booleanPreferencesKey("auto_check_update")
        val RELEASE_CHANNEL = stringPreferencesKey("release_channel")
        val DEFAULT_SEMESTER_CREATED = booleanPreferencesKey("default_semester_created")
        /** 最近一次导出完整备份的日期（`2026-12-14`），只用于「数据」卡右侧那行灰字。 */
        val LAST_BACKUP_AT = stringPreferencesKey("last_backup_at")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            selectedSemesterId = prefs[Keys.SEMESTER],
            // 没写过这个 key 时是「关闭」：提醒默认不开，用户自己打开后才会申请通知权限。
            notificationsEnabled = prefs[Keys.NOTIFY] == true,
            classReminderMinutes = prefs[Keys.CLASS_REMINDER_MINUTES]?.takeIf { it in 1..60 } ?: 10,
            dailyReminderEnabled = prefs[Keys.DAILY_REMINDER] == true,
            dailyReminderTime = prefs[Keys.DAILY_TIME]?.let(::parseTime) ?: LocalTime.of(20, 30),
            activeTemplateId = prefs[Keys.ACTIVE_TEMPLATE],
            periodTimes = prefs[Keys.PERIODS]?.let(::decodePeriods) ?: DEFAULT_PERIOD_TIMES,
            lastViewedWeek = prefs[Keys.LAST_WEEK] ?: 1,
            // 没写过这个 key 时是「关闭」：默认只看本周，非本周灰块要用户自己打开。
            showOtherWeekCourses = prefs[Keys.SHOW_OTHER_WEEK_COURSES] ?: false,
            // 没写过这个 key 时默认「开启」：更新检测只在启动后台静默查一次，不打扰；
            // 明确关过的用户（写了 false）保持关闭。
            autoCheckUpdate = prefs[Keys.AUTO_CHECK_UPDATE] != false,
            // 没写过这个 key 时是「正式版」：默认只收正式渠道，预览版由用户自己切。
            releaseChannel = UpdateChannel.fromKey(prefs[Keys.RELEASE_CHANNEL]),
            // 没写过这个 key 时视为「还没自动建过默认学期」。
            defaultSemesterCreated = prefs[Keys.DEFAULT_SEMESTER_CREATED] == true,
        )
    }

    suspend fun setSelectedSemester(id: String?) = context.dataStore.edit { prefs ->
        if (id == null) prefs.remove(Keys.SEMESTER) else prefs[Keys.SEMESTER] = id
    }

    /**
     * 一次性迁移：旧版把「正在看」和「当前」分开存，现在合并成一个「当前」。
     *
     * 优先沿用用户看过的那张（那是他自己点出来的），没有就沿用旧版自动判定的当前；
     * 指向已经删掉的学期时清空，让用户重新选。迁移完把这个旧键删掉，只迁一次。
     * 返回迁移后选中的 id；旧键本来就不存在（新版或新装）时返回 null，调用方读设置即可。
     */
    suspend fun migrateSelection(validIds: Set<String>): String? {
        var chosen: String? = null
        var migrated = false
        context.dataStore.edit { prefs ->
            val browsing = prefs[Keys.LEGACY_BROWSING] ?: return@edit
            migrated = true
            val next = listOf(browsing, prefs[Keys.SEMESTER])
                .firstOrNull { it != null && it in validIds }
            chosen = next
            if (next == null) prefs.remove(Keys.SEMESTER) else prefs[Keys.SEMESTER] = next
            prefs.remove(Keys.LEGACY_BROWSING)
        }
        return if (migrated) chosen else null
    }

    suspend fun setNotifications(enabled: Boolean) = context.dataStore.edit { it[Keys.NOTIFY] = enabled }

    suspend fun setClassReminderMinutes(minutes: Int) = context.dataStore.edit {
        it[Keys.CLASS_REMINDER_MINUTES] = minutes.coerceIn(1, 60)
    }

    suspend fun setDailyReminder(enabled: Boolean) = context.dataStore.edit {
        it[Keys.DAILY_REMINDER] = enabled
    }

    suspend fun setDailyReminderTime(time: LocalTime) = context.dataStore.edit {
        it[Keys.DAILY_TIME] = time.format(TIME_KEY_FORMAT)
    }

    private fun parseTime(raw: String): LocalTime =
        runCatching { LocalTime.parse(raw, TIME_KEY_FORMAT) }.getOrDefault(LocalTime.of(20, 30))

    suspend fun setLastViewedWeek(week: Int) = context.dataStore.edit { it[Keys.LAST_WEEK] = week }

    suspend fun setShowOtherWeekCourses(enabled: Boolean) = context.dataStore.edit {
        it[Keys.SHOW_OTHER_WEEK_COURSES] = enabled
    }

    suspend fun setAutoCheckUpdate(enabled: Boolean) = context.dataStore.edit {
        it[Keys.AUTO_CHECK_UPDATE] = enabled
    }

    suspend fun setReleaseChannel(channel: UpdateChannel) = context.dataStore.edit {
        it[Keys.RELEASE_CHANNEL] = channel.name
    }

    suspend fun setDefaultSemesterCreated() = context.dataStore.edit {
        it[Keys.DEFAULT_SEMESTER_CREATED] = true
    }

    suspend fun setActiveTemplate(id: String?) = context.dataStore.edit { prefs ->
        if (id == null) prefs.remove(Keys.ACTIVE_TEMPLATE) else prefs[Keys.ACTIVE_TEMPLATE] = id
    }

    suspend fun setPeriodTimes(times: List<PeriodTime>) = context.dataStore.edit { prefs ->
        prefs[Keys.PERIODS] = encodePeriods(times)
    }

    suspend fun setPeriodTime(period: Int, start: LocalTime, end: LocalTime) = context.dataStore.edit { prefs ->
        val current = prefs[Keys.PERIODS]?.let(::decodePeriods) ?: DEFAULT_PERIOD_TIMES
        prefs[Keys.PERIODS] = encodePeriods(
            current.map { if (it.period == period) PeriodTime(period, start, end) else it }
        )
    }

    /** 最近一次完整备份的日期（`2026-12-14`）；没导过就是 null。 */
    val lastBackupAt: Flow<String?> = context.dataStore.data.map { it[Keys.LAST_BACKUP_AT] }

    suspend fun setLastBackupAt(date: String) = context.dataStore.edit {
        it[Keys.LAST_BACKUP_AT] = date
    }

    /**
     * 恢复备份里的设置：**一次 `edit {}` 写全**。
     *
     * 不能沿用上面那十来个 setter 逐个调：每个 setter 都是一次独立事务，中途失败或
     * 被进程杀掉会留下「提醒开关是新值、作息还是旧值」的混合状态，而用户看到的是
     * 「恢复完了，但东西不对」。一次写完要么全生效要么全不生效。
     *
     * [UserSettings.defaultSemesterCreated] 会在 [restore] 里被强制写 true：
     * 备份里可能是「零张课表」的状态，写 false 会让 App 下次启动自动建一张默认学期。
     */
    suspend fun restore(settings: UserSettings) = context.dataStore.edit { prefs ->
        val selected = settings.selectedSemesterId
        if (selected == null) prefs.remove(Keys.SEMESTER) else prefs[Keys.SEMESTER] = selected
        val template = settings.activeTemplateId
        if (template == null) prefs.remove(Keys.ACTIVE_TEMPLATE) else prefs[Keys.ACTIVE_TEMPLATE] = template

        prefs[Keys.NOTIFY] = settings.notificationsEnabled
        prefs[Keys.CLASS_REMINDER_MINUTES] = settings.classReminderMinutes.coerceIn(1, 60)
        prefs[Keys.DAILY_REMINDER] = settings.dailyReminderEnabled
        prefs[Keys.DAILY_TIME] = settings.dailyReminderTime.format(TIME_KEY_FORMAT)
        prefs[Keys.PERIODS] = encodePeriods(settings.periodTimes)
        prefs[Keys.LAST_WEEK] = settings.lastViewedWeek.coerceAtLeast(1)
        prefs[Keys.SHOW_OTHER_WEEK_COURSES] = settings.showOtherWeekCourses
        prefs[Keys.AUTO_CHECK_UPDATE] = settings.autoCheckUpdate
        prefs[Keys.RELEASE_CHANNEL] = settings.releaseChannel.name
        // 恢复完就算「学期这事已经落定」：哪怕备份里一张课表都没有，也不要再自动建。
        prefs[Keys.DEFAULT_SEMESTER_CREATED] = true
        // 旧版「正在看」键已废：留着一个指向备份里学期 id 的值没有意义。
        prefs.remove(Keys.LEGACY_BROWSING)
    }

    private fun encodePeriods(list: List<PeriodTime>): String = list.joinToString(";") {
        "${it.period}|${it.start}|${it.end}"
    }

    private fun decodePeriods(raw: String): List<PeriodTime> = raw.split(";").mapNotNull { part ->
        val p = part.split("|")
        if (p.size == 3) {
            runCatching {
                PeriodTime(p[0].toInt(), LocalTime.parse(p[1]), LocalTime.parse(p[2]))
            }.getOrNull()
        } else null
    }.ifEmpty { DEFAULT_PERIOD_TIMES }
}
