package com.hischedule.app.ui.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * 挂件的接收器：系统在「添加到桌面 / 尺寸变化 / 主动 updateAll」时回调它。
 *
 * 真正的内容在 [TodayWidget] 里；这里只是把两者接上。
 * 刷新时机见 `WidgetRefresh`（下一步）：这节课上完、跨零点、App 里改了课表。
 */
class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}
