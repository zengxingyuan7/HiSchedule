package com.hischedule.app

import android.app.Application
import com.hischedule.app.ui.widget.WidgetRefresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 进程级入口：只做「进程一启动就该装好」的事。
 *
 * 目前只有崩溃兜底（[CrashGuard]）。放在 Application 而不是 MainActivity：
 * Activity 创建前就可能崩（比如导航恢复、主题初始化），那时还没装处理器就什么都记不到。
 */
class HiScheduleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashGuard.install(this)
        // 桌面挂件：进程一起来就按当前数据重画、并把下一批边界闹钟排上。
        // 用户打开过 App 之后回到桌面，看到的不再是上一次的旧内容；
        // 之后即使不打开 App，课上完 / 跨零点也会由 WidgetRefresh 的闹钟接着刷。
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { WidgetRefresh.refresh(this@HiScheduleApp) }
        }
    }
}
