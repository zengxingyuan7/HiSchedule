package com.hischedule.app

import android.content.Context
import java.io.File

/**
 * 崩溃感知：进程崩溃时写一个标记文件，下次正常启动读到它，
 * 首页问候语就会从「早上好」换成道歉 + 请用户反馈。
 *
 * 只用文件不用 DataStore：写标记发生在崩溃现场，越简单越可靠。
 */
object CrashMarker {
    private const val FILE_NAME = "crash_marker"

    /** 本次进程启动时读到的情况；启动一次后不再变。 */
    var lastRunCrashed = false
        private set

    /** 启动时调用：读上一次的标记并消费掉（读完即删）。 */
    fun consume(context: Context) {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        lastRunCrashed = file.exists()
        file.delete()
    }

    /** 崩溃现场调用：尽力而为，写失败就算了，别再抛。 */
    fun mark(context: Context) {
        runCatching {
            File(context.applicationContext.filesDir, FILE_NAME).writeText("1")
        }
    }
}
