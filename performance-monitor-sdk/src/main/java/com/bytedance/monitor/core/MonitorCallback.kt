package com.bytedance.monitor.core

/**
 * 监控数据回调接口
 * 供业务层接收流畅性、ANR 数据
 */
interface MonitorCallback {
    /**
     * 流畅性数据回调
     * @param fps 当前帧率
     * @param dropFrameRate 丢帧率(%)
     * @param seriousDropCount 严重卡顿次数（丢3帧及以上）
     */
    fun onFluencyData(fps: Int, dropFrameRate: Double, seriousDropCount: Int)

    /**
     * ANR 事件回调
     * @param stackTrace 主线程堆栈信息
     */
    fun onAnrDetected(stackTrace: String)
}