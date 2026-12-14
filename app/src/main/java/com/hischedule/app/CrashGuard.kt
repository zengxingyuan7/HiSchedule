package com.hischedule.app

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃兜底：把未捕获异常的堆栈落一份到私有目录，下次启动能拿出来看 / 复制。
 *
 * 为什么要有：App 没有后端、也没有崩溃上报，用户一句「闪退了」背后通常是
 * `NullPointerException` 这种一改就好的东西，但没人看得到堆栈，只能靠猜。
 * 这里不做上报——只把最后一份留在本机，用户愿意贴到 Issues 就贴。
 *
 * 三条边界：
 * - **只记录、不吞掉**：写完照旧交给系统默认处理器，系统该弹「应用无响应/屡次停止」还弹，
 *   用户不会以为「没事了」。
 * - **只留最近几份**：闪退一次连写几十份没有意义，[MAX_REPORTS] 以后的旧文件直接删。
 * - **不写敏感信息**：只记版本、机型、系统版本和堆栈，不记学号、课表或任何账号数据。
 */
object CrashGuard {

    private const val TAG = "CrashGuard"
    private const val DIR = "crash"
    private const val MAX_REPORTS = 3

    private var installed = false

    /** 在 [HiScheduleApp.onCreate] 里装一次；重复调用无副作用。 */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // 记录本身失败（磁盘满、权限异常）绝不能盖掉原始崩溃：
            // 包一层 runCatching，出什么事都继续往下交给系统处理。
            runCatching { write(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** 最近一份崩溃报告；没有（或读不出来）返回 null。 */
    fun lastReport(context: Context): String? = runCatching {
        reportsDir(context).listFiles()
            ?.filter { it.isFile }
            ?.maxByOrNull { it.name }
            ?.readText()
    }.getOrNull()

    /** 清掉全部记录：用户复制完、或看过了想收拾干净时用。 */
    fun clear(context: Context) {
        runCatching { reportsDir(context).listFiles()?.forEach { it.delete() } }
    }

    private fun write(context: Context, thread: Thread, error: Throwable) {
        val dir = reportsDir(context)
        if (!dir.isDirectory && !dir.mkdirs()) return

        val sw = StringWriter()
        PrintWriter(sw).use { writer -> error.printStackTrace(writer) }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

        val report = buildString {
            appendLine("时间：${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("版本：${versionName(context)}（versionCode ${versionCode(context)}）")
            appendLine("机型：${Build.MANUFACTURER} ${Build.MODEL}，Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）")
            appendLine("线程：${thread.name}")
            appendLine()
            appendLine(sw.toString())
        }
        File(dir, "$stamp.txt").writeText(report)

        // 只留最近几份：按文件名（时间戳）从旧到新删。
        dir.listFiles()
            ?.filter { it.isFile }
            ?.sortedBy { it.name }
            ?.dropLast(MAX_REPORTS)
            ?.forEach { runCatching { it.delete() } }

        Log.e(TAG, "已记录崩溃报告：$stamp")
    }

    private fun reportsDir(context: Context): File = File(context.filesDir, DIR)

    private fun versionName(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty().ifEmpty { "未知" }

    private fun versionCode(context: Context): Long = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }.getOrDefault(0L)
}
