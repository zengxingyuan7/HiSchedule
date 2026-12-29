package com.hischedule.app

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import com.hischedule.app.scraper.JwFingerprintStore
import com.hischedule.app.scraper.JwNativeRouter
import com.hischedule.app.ui.widget.WidgetRefresh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 进程级入口：只做「进程一启动就该装好」的事。
 *
 * 目前有教务设备指纹初始化、网络变化监听与桌面挂件刷新。放在 Application 而不是 MainActivity：
 * 进程一起来就备好这些进程级状态，不必等用户打开 App。
 */
class HiScheduleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 持久化 CAS 设备指纹：让教务每次都把本 App 认作同一台设备。
        JwFingerprintStore.initialize(this)
        installJwNetworkInvalidation()
        // 桌面挂件：进程一起来就按当前数据重画、并把下一批边界闹钟排上。
        // 用户打开过 App 之后回到桌面，看到的不再是上一次的旧内容；
        // 之后即使不打开 App，课上完 / 跨零点也会由 WidgetRefresh 的闹钟接着刷。
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { WidgetRefresh.refresh(this@HiScheduleApp) }
        }
    }

    /**
     * 校内外网络切换后，[JwNativeRouter] 的进程内通道缓存必须失效。
     *
     * 之前缓存只在进程内第一次探测时写入，`invalidate()` 全工程没有调用点：
     * 校园网登录成功后切到蜂窝，下一次刷新/导课/登录还向校内地址发请求，连接超时，
     * 用户只能强制停止 App 才能恢复。这里把系统默认网络的变化（Wi‑Fi ↔ 蜂窝、
     * VPN 开关）映射成一次失效；真正的重新探测仍由下一次 `resolve()` 在 IO 线程完成。
     *
     * 没有该权限 / 系统不支持时静默跳过，后续请求失败路径还会再兜一次
     * （见 `resumeJwSession`）。
     */
    private fun installJwNetworkInvalidation() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    JwNativeRouter.invalidate()
                }

                override fun onLost(network: Network) {
                    JwNativeRouter.invalidate()
                }
            })
        }
    }
}
