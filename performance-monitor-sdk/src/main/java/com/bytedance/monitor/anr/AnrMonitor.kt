package com.bytedance.monitor.anr

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.bytedance.monitor.core.LogUtils
import com.bytedance.monitor.core.MonitorCallback
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 安全版ANR监控：支持即时停止，避免线程泄漏
 */
class AnrMonitor private constructor() {
    // ANR 判定阈值（3秒，更快检测）
    private val ANR_THRESHOLD_MS = 3000L
    // 心跳检测间隔（1秒）
    private val HEARTBEAT_INTERVAL_MS = 1000L
    // 主线程Handler
    private val mainHandler = Handler(Looper.getMainLooper())
    // 最后一次收到心跳响应的时间
    @Volatile
    private var lastResponseTime = SystemClock.uptimeMillis()
    // 回调列表
    private val callbacks = CopyOnWriteArrayList<MonitorCallback>()
    // 原子布尔值：标记是否监控中
    private val isMonitoring = AtomicBoolean(false)
    // 心跳检测线程（守护线程）
    private var heartbeatExecutor = Executors.newSingleThreadScheduledExecutor {
        Thread(it, "AnrMonitor-Thread").apply {
            isDaemon = true // 守护线程，APP退出时自动销毁
        }
    }

    /**
     * 启动ANR监控
     */
    fun startMonitor() {
        if (isMonitoring.get()) return
        isMonitoring.set(true)
        lastResponseTime = SystemClock.uptimeMillis()
        startHeartbeatCheck()
        LogUtils.d("ANR监控初始化成功（WatchDog方案）")
    }

    /**
     * 启动心跳检测
     */
    private fun startHeartbeatCheck() {
        // 1. 主线程心跳响应Runnable
        val heartbeatRunnable = Runnable {
            if (isMonitoring.get()) {
                lastResponseTime = SystemClock.uptimeMillis()
            }
        }

        // 2. 子线程定时发送心跳
        heartbeatExecutor.scheduleAtFixedRate({
            if (!isMonitoring.get()) return@scheduleAtFixedRate

            val currentTime = SystemClock.uptimeMillis()
            // 发送心跳消息到主线程
            mainHandler.post(heartbeatRunnable)

            // 检查主线程是否响应
            val delay = currentTime - lastResponseTime
            if (delay > ANR_THRESHOLD_MS) {
                val stackTrace = getMainThreadStackTrace()
                LogUtils.e("检测到ANR！主线程阻塞时长：${delay}ms，堆栈:\n$stackTrace")
                callbacks.forEach { it.onAnrDetected(stackTrace) }
                lastResponseTime = currentTime
            }
        }, 0, HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS)
    }

    /**
     * 获取主线程堆栈信息
     */
    private fun getMainThreadStackTrace(): String {
        val mainThread = Looper.getMainLooper().thread
        val stackTrace = StringBuilder()
        mainThread.stackTrace.forEachIndexed { index, element ->
            stackTrace.append("${index + 1}. ${element.toString()}\n")
        }
        return stackTrace.toString()
    }

    /**
     * 安全停止ANR监控
     */
    fun stopMonitor() {
        if (!isMonitoring.get()) return
        isMonitoring.set(false)

        // 关闭线程池
        heartbeatExecutor.shutdown()
        try {
            if (!heartbeatExecutor.awaitTermination(1, TimeUnit.SECONDS)) {
                heartbeatExecutor.shutdownNow()
            }
        } catch (e: InterruptedException) {
            heartbeatExecutor.shutdownNow()
        }

        // 重置状态
        callbacks.clear()
        lastResponseTime = 0
        LogUtils.d("ANR监控已安全停止")
    }

    /**
     * 添加数据回调
     */
    fun addCallback(callback: MonitorCallback) {
        if (isMonitoring.get() && !callbacks.contains(callback)) {
            callbacks.add(callback)
        }
    }

    /**
     * 移除数据回调
     */
    fun removeCallback(callback: MonitorCallback) {
        callbacks.remove(callback)
    }

    companion object {
        val INSTANCE: AnrMonitor by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            AnrMonitor()
        }
    }
}