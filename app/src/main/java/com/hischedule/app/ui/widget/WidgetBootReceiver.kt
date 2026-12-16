package com.hischedule.app.ui.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 开机后把挂件的边界闹钟排回来。
 *
 * 为什么在挂件这边：开机时系统会清空所有闹钟，而挂件进程被杀后不会自己恢复，
 * 不重排的话桌面会一直停在关机前那张内容。这里只负责 [WidgetRefresh.refresh]。
 */
class WidgetBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetRefresh.refresh(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
