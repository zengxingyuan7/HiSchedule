package com.gdou.schedule.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(CourseReminder.EXTRA_TITLE) ?: "上课提醒"
        val body = intent.getStringExtra(CourseReminder.EXTRA_BODY).orEmpty()
        CourseReminder.show(context.applicationContext, title, body)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = com.gdou.schedule.data.ScheduleRepository.get(context.applicationContext)
                val settings = repo.userSettings.first()
                val semesters = repo.semesters.first()
                val semester = semesters.find { it.id == settings.currentSemesterId } ?: semesters.firstOrNull()
                val courses = semester?.let { repo.courses(it.id).first() }.orEmpty()
                CourseReminder.schedule(context.applicationContext, semester, settings, courses)
            } finally {
                pending.finish()
            }
        }
    }
}
