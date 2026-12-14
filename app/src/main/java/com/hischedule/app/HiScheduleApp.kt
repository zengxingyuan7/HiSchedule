package com.hischedule.app

import android.app.Application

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
    }
}
