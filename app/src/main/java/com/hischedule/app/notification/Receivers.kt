package com.hischedule.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hischedule.app.ui.widget.WidgetRefresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // 凌晨补排的维护闹钟：只重排、不弹通知。
        if (intent.action == CourseReminder.ACTION_REFRESH) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    CourseReminder.rescheduleFromStore(context.applicationContext)
                } finally {
                    pending.finish()
                }
            }
            return
        }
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
                CourseReminder.rescheduleFromStore(context.applicationContext)
                // 开机后挂件进程被杀、闹钟也随之清空：和课提醒一起把挂件的边界闹钟排回来。
                WidgetRefresh.refresh(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
