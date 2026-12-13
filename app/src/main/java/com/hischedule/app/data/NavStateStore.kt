package com.hischedule.app.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/**
 * 「上次离开时停在哪」：底部 tab 序号 + 打开着的二级页路由。
 *
 * 只在**进程被系统回收、任务还在**的时候用：那种情况下切回 App 应该还停在原来那页。
 * 用户主动关掉 App（从最近任务里划掉、连按返回退到底）之后重开，应该老老实实回今日页，
 * 所以这里除了落点，还记了当时的 **taskId**：
 *
 * - 任务还在（系统只杀了进程）→ 恢复落的 activity 还是同一条任务，taskId 一样 → 恢复。
 * - 任务被划掉 → 重开是一个新任务，taskId 变了 → 不恢复，从今日页开始。
 *
 * 这个判断比 Activity 的 `isFinishing` 可靠：划掉最近任务时系统往往直接把进程杀掉，
 * 根本不会走 `onDestroy`（真机实测），只能靠任务身份来分辨。
 *
 * 用 SharedPreferences 而不是 DataStore：恢复要赶在第一帧之前完成，DataStore 首个
 * 值得等异步读盘，会先画一帧今日页再跳走；这里是一次同步读，几毫秒，没有闪烁。
 * 写入用 apply()，不阻塞主线程。
 */
object NavStateStore {

    private const val PREF = "nav_state"
    private const val KEY_TAB = "last_tab"
    private const val KEY_ROUTE = "last_route"
    private const val KEY_TASK = "last_task"

    /** [tab] 为负表示没记录过（新装 / 清过数据）。 */
    data class Snapshot(val tab: Int, val route: String?, val taskId: Int)

    fun read(context: Context): Snapshot? {
        val prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val tab = prefs.getInt(KEY_TAB, -1)
        if (tab < 0) return null
        return Snapshot(
            tab = tab,
            route = prefs.getString(KEY_ROUTE, null),
            taskId = prefs.getInt(KEY_TASK, -1),
        )
    }

    fun save(context: Context, tab: Int, route: String?) {
        val editor = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
        editor.putInt(KEY_TAB, tab)
        editor.putInt(KEY_TASK, currentTaskId(context))
        // 回到 tab 层就把路由清掉：下次冷启动不该又把某个二级页翻出来。
        if (route == null) editor.remove(KEY_ROUTE) else editor.putString(KEY_ROUTE, route)
        editor.apply()
    }

    /**
     * 用户主动关掉 App 时调用：下次打开老老实实从今日页开始。
     *
     * 现在这条兜的是「Activity 真的走了 onDestroy」的路径（连按返回退到底）。
     * 划掉最近任务不走这里，靠上面的 taskId 比对来认。
     */
    fun clear(context: Context) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** 当前这条任务的身份；拿不到 Activity 时返回 -1，那种情况一律不恢复。 */
    fun currentTaskId(context: Context): Int = context.findActivity()?.taskId ?: -1
}

/** Compose 的 context 外面包了几层 ContextWrapper，往里面扒到 Activity 为止。 */
private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
