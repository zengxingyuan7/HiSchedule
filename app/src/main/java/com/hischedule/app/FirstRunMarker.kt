package com.hischedule.app

import android.content.Context
import java.io.File

/**
 * 「Hi，初次见面」的首次启动感知。
 *
 * 和 CrashMarker 一样只用一个内部存储文件：首次启动（文件不存在）时问候语
 * 才有机会说「初次见面」，问候语真正展示过之后写入标记，之后永远不再出现。
 *
 * 「第一次」必须是**真的零数据状态**，而不是「课表为空」：后者在用户删光
 * 课程后同样成立，那样每删一次课都要再「初次见面」一次就很奇怪了。
 * 所以标记文件 + 首页的空课表判断要同时成立才算数（见 HomeScreen）。
 */
object FirstRunMarker {
    private const val FILE_NAME = "first_run_done"

    /** 本次进程启动时读到的情况；启动一次后不再变。 */
    var isFirstRun = false
        private set

    /** 启动时调用：读文件是否存在。文件此刻不删，由问候语展示后统一写入。 */
    fun consume(context: Context) {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        isFirstRun = !file.exists()
    }

    /** 问候语展示后调用：写入标记，之后每次启动都是 false。 */
    fun mark(context: Context) {
        runCatching {
            File(context.applicationContext.filesDir, FILE_NAME).writeText("1")
        }
    }
}
