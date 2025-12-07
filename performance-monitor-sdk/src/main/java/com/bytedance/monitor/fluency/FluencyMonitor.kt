package com.bytedance.monitor.fluency

import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import com.bytedance.monitor.core.LogUtils
import com.bytedance.monitor.core.MonitorCallback
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 最终版真实帧率采集：
 * 1. 替换postCallback为Handler主线程更新（更稳定）
 * 2. 解决所有编译错误
 * 3. 确保数据实时显示
 */
class FluencyMonitor private constructor() {
    // 每帧预期耗时（60Hz=16.67ms）
    private val EXPECT_FRAME_TIME_MS = 16.67
    // 近1秒的帧时间戳（纳秒）
    private val frameTimes = ArrayList<Long>()
    // 监控开关
    private var isRunning = false
    // 回调接口
    private var callback: MonitorCallback? = null
    // 主线程Handler（替代postCallback，更兼容）
    private val mainHandler = Handler(Looper.getMainLooper())

    // VSync回调：每帧渲染时触发
    private val frameCallback: Choreographer.FrameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (isRunning) {
                frameTimes.add(frameTimeNanos)
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    /**
     * 启动监控
     */
    fun start(callback: MonitorCallback) {
        if (isRunning) return
        isRunning = true
        this.callback = callback
        frameTimes.clear()

        // 启动帧监听
        Choreographer.getInstance().postFrameCallback(frameCallback)

        // 每秒计算一次帧率（核心逻辑）
        Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(object : Runnable {
            override fun run() {
                if (!isRunning) return

                // 清理1秒前的旧数据
                val now = SystemClock.elapsedRealtimeNanos()
                val oneSecondAgo = now - 1_000_000_000L
                frameTimes.removeIf { it < oneSecondAgo }

                // 计算真实FPS和丢帧率
                val fps = frameTimes.size
                var dropFrames = 0.0
                var seriousCount = 0

                for (i in 1 until frameTimes.size) {
                    val intervalMs = (frameTimes[i] - frameTimes[i-1]) / 1_000_000.0
                    val drop = (intervalMs / EXPECT_FRAME_TIME_MS) - 1
                    if (drop > 0) {
                        dropFrames += drop
                        if (drop >=3) seriousCount++
                    }
                }

                val totalFrames = fps + dropFrames
                val dropRate = if (totalFrames ==0.0) 0.0 else (dropFrames / totalFrames) *100

                // 修复核心：用Handler.post替代postCallback，兼容所有版本
                mainHandler.post {
                    callback?.onFluencyData(fps, dropRate, seriousCount)
                    LogUtils.d("FPS=$fps, 丢帧率=${String.format("%.2f", dropRate)}%, 严重卡顿=$seriousCount")
                }
            }
        }, 0, 1, TimeUnit.SECONDS)

        LogUtils.d("帧率监控已启动")
    }

    /**
     * 停止监控
     */
    fun stop() {
        isRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        frameTimes.clear()
        callback = null
        LogUtils.d("帧率监控已停止")
    }

    companion object {
        val INSTANCE = FluencyMonitor()
    }
}