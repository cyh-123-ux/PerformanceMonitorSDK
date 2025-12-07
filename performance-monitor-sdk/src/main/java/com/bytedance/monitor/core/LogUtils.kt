package com.bytedance.monitor.core

/**
 * SDK 内部日志工具类
 * 可通过开关控制调试日志输出
 */
object LogUtils {
    private const val TAG = "PerformanceMonitor"
    var isDebug = true
        private set

    fun setDebugMode(debug: Boolean) {
        isDebug = debug
    }

    fun d(message: String) {
        if (isDebug) android.util.Log.d(TAG, message)
    }

    fun e(message: String, throwable: Throwable? = null) {
        if (isDebug) {
            if (throwable != null) {
                android.util.Log.e(TAG, message, throwable)
            } else {
                android.util.Log.e(TAG, message)
            }
        }
    }

    fun w(message: String) {
        if (isDebug) android.util.Log.w(TAG, message)
    }
}