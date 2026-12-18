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
 *
 * 2026-12-19 收紧用法：**只发失败 / 关键结果**（如「导入失败」「课表不完整」），
 * 过程播报（正在读取 / 正在更新）和常规成功播报（同步完成 / 已更新 N 条）一律不发——
 * 那些能从界面变化看出来，弹出来只是打扰。会话失效也由各页内横条承载，提示不带动作按钮。
 */
/** 一条轻提示：只有正文。会话失效已改由页面内横条承载，不再往提示上挂按钮。 */
data class UiMessage(
    val text: String,
)

object MessageCenter {

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 16)

    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    /** 发一条纯文字轻提示。非挂起函数：任何地方（包括非 Compose 的回调里）都能直接调用。 */
    fun post(text: String) {
        _messages.tryEmit(UiMessage(text))
    }
}
