package com.hischedule.app.ui

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 全 App 唯一一条轻提示通道。
 *
 * 以前有两套：Compose 页面走 ViewModel 的 `messages`（课表页下方那行灰字），
 * 而导入页、关于页、通知设置、更新下载这些地方各自 `Toast.makeText`，
 * 于是同一种「操作结果」在系统黑气泡和我们自己的灰字之间来回跳，观感割裂。
 *
 * 现在所有来源都往这里报，由 [com.hischedule.app.ui.AppRoot] 统一画、统一计时。
 * 放在进程级单例里，是因为发提示的不一定拿得到 ViewModel（例如更新下载器）。
 *
 * 缓冲区给足：短时连续操作（如连续导入）不能把中间那条提示挤掉；
 * 收集端（[com.hischedule.app.ui.AppRoot]）按事件逐条处理，新的直接顶掉旧的、
 * 不排队；只有「同一句话还在屏幕上」时才忽略重复，免得连点同一个按钮把胶囊闪两下。
 */
object MessageCenter {

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    val messages: SharedFlow<String> = _messages.asSharedFlow()

    /** 发一条轻提示。非挂起函数：任何地方（包括非 Compose 的回调里）都能直接调用。 */
    fun post(text: String) {
        _messages.tryEmit(text)
    }
}
