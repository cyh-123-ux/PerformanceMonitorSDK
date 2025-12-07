package com.bytedance.monitor

import com.bytedance.monitor.anr.AnrMonitor
import com.bytedance.monitor.core.LogUtils
import com.bytedance.monitor.core.MonitorCallback
import com.bytedance.monitor.fluency.FluencyMonitor

object PerformanceMonitor {
    private var isInit = false

    fun init(debug: Boolean = true) {
        if (isInit) return
        LogUtils.setDebugMode(debug)
        isInit = true
    }

    fun startAllMonitor(callback: MonitorCallback) {
        checkInit()
        // 启动帧率监控（直接传回调）
        FluencyMonitor.INSTANCE.start(callback)
        // 启动ANR监控
        AnrMonitor.INSTANCE.startMonitor()
        AnrMonitor.INSTANCE.addCallback(callback)
    }

    fun stopAllMonitor() {
        checkInit()
        FluencyMonitor.INSTANCE.stop()
        AnrMonitor.INSTANCE.stopMonitor()
    }

    private fun checkInit() {
        if (!isInit) throw IllegalStateException("请先调用init()")
    }
}