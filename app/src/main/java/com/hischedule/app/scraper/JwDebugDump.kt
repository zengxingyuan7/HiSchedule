package com.hischedule.app.scraper

/** 调试包（可直接 installed 的 debug 构建）才写快照，正式包不留垃圾文件。 */
internal fun isDebuggable(context: android.content.Context): Boolean =
    (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

/**
 * 把拿到的教务返回存成快照，便于对照真实结构修正解析规则。
 * 路径：内部存储 files/dump/jw_时间戳.html。
 *
 * 只在调试包里写（见调用处），并且只留最近 5 份：一次课表快照有 170KB 上下，
 * 每次同步都留一份会把手机存储堆满。
 * 用内部存储而不是 Android/data：卸载时随应用数据一起删干净，绝不留快照在机器上。
 */
internal fun saveDump(context: android.content.Context, html: String): String? = runCatching {
    val dir = java.io.File(context.filesDir, "dump").apply { mkdirs() }
    val file = java.io.File(dir, "jw_${System.currentTimeMillis()}.html")
    file.writeText(html)
    dir.listFiles()
        ?.filter { it.isFile && it.name.startsWith("jw_") }
        ?.sortedByDescending { it.name }
        ?.drop(5)
        ?.forEach { runCatching { it.delete() } }
    file.absolutePath
}.getOrNull()
