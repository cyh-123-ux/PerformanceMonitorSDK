//package com.bytedance.monitortest
//
//import android.os.Bundle
//import android.os.SystemClock
//import android.util.Log
//import android.widget.Button
//import android.widget.TextView
//import androidx.appcompat.app.AppCompatActivity
//import com.bytedance.monitor.PerformanceMonitor
//import com.bytedance.monitor.core.MonitorCallback
//import java.util.concurrent.Executors
//
//class MainActivity : AppCompatActivity(), MonitorCallback {
//    private lateinit var tvFluency: TextView
//    private lateinit var tvAnr: TextView
//
//    override fun onCreate(savedInstanceState: Bundle?) {
//        super.onCreate(savedInstanceState)
//        setContentView(R.layout.activity_main)
//
//        // 绑定控件
//        tvFluency = findViewById(R.id.tv_fluency_data)
//        tvAnr = findViewById(R.id.tv_anr_info)
//        val btnAnr: Button = findViewById(R.id.btn_trigger_anr)
//        val btnLag: Button = findViewById(R.id.btn_trigger_lag)
//        val btnStop: Button = findViewById(R.id.btn_stop_monitor)
//
//        // 初始化+启动监控（直接传回调）
//        PerformanceMonitor.init(true)
//        PerformanceMonitor.startAllMonitor(this)
//
//        // 初始数据
//        tvFluency.text = "流畅性数据：\nFPS: --\n丢帧率: --\n严重卡顿: --"
//
//        // 触发ANR
//        btnAnr.setOnClickListener {
//            tvAnr.text = "ANR：正在阻塞主线程3秒..."
//            // 修复：主线程阻塞必须在UI线程执行，之前的Thread写法错误
//            it.postDelayed({
//                SystemClock.sleep(3000) // 阻塞主线程
//            }, 100)
//        }
//
//        // 触发极端卡顿（修复类型不匹配问题）
//        btnLag.setOnClickListener {
//            Executors.newSingleThreadExecutor().submit {
//                // 死循环计算（极端卡顿）
//                var i = 0L
//                while (i < 1000000000L) {
//                    i++
//                    // 修复核心：将Long转为Double后传入Math.sin/cos
//                    Math.sin(i.toDouble()) * Math.cos(i.toDouble())
//                }
//            }
//        }
//
//        // 停止监控
//        btnStop.setOnClickListener {
//            PerformanceMonitor.stopAllMonitor()
//            tvFluency.text = "流畅性数据：监控已停止"
//        }
//    }
//
//    // 核心：帧率数据回调（主线程直接更新）
//    override fun onFluencyData(fps: Int, dropFrameRate: Double, seriousDropCount: Int) {
//        Log.d("MainActivity", "FPS=$fps, 丢帧率=$dropFrameRate")
//        // 强制主线程更新UI
//        runOnUiThread {
//            tvFluency.text = """
//                流畅性数据：
//                FPS: $fps
//                丢帧率: ${String.format("%.2f", dropFrameRate)}%
//                严重卡顿: $seriousDropCount
//            """.trimIndent()
//        }
//    }
//
//    override fun onAnrDetected(stackTrace: String) {
//        runOnUiThread {
//            tvAnr.text = "ANR检测到！\n${stackTrace.take(200)}"
//        }
//    }
//}

package com.bytedance.monitortest

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.bytedance.monitor.PerformanceMonitor
import com.bytedance.monitor.core.MonitorCallback

class MainActivity : AppCompatActivity(), MonitorCallback {
    private lateinit var tvFluency: TextView
    private lateinit var tvAnr: TextView
    private lateinit var btnLag: Button

    // 标记是否正在卡顿
    private var isLagging = false
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // 绑定控件
        tvFluency = findViewById(R.id.tv_fluency_data)
        tvAnr = findViewById(R.id.tv_anr_info)
        val btnAnr: Button = findViewById(R.id.btn_trigger_anr)
        btnLag = findViewById(R.id.btn_trigger_lag)
        val btnStop: Button = findViewById(R.id.btn_stop_monitor)

        // 初始化+启动监控
        PerformanceMonitor.init(true)
        PerformanceMonitor.startAllMonitor(this)

        // 初始数据
        tvFluency.text = "流畅性数据：\nFPS: --\n丢帧率: --\n严重卡顿: --"

        // 触发ANR（主线程阻塞）
        btnAnr.setOnClickListener {
            tvAnr.text = "ANR：正在阻塞主线程3秒..."
            // 直接在UI线程阻塞（必触发ANR）
            Thread {
                runOnUiThread {
                    SystemClock.sleep(3000)
                    tvAnr.text = "ANR：阻塞完成！"
                }
            }.start()
        }

        // 修复卡顿触发：直接阻塞UI线程+极端耗时计算
        // 触发普通卡顿（仅降帧率，不触发ANR）
        btnLag.setOnClickListener {
            if (isLagging) return@setOnClickListener

            isLagging = true
            btnLag.text = "卡顿中..."
            // 第一步：显示临时提示
            tvFluency.text = "流畅性数据：\nFPS: 卡顿中...\n丢帧率: 卡顿中...\n严重卡顿: 卡顿中..."

            // 第二步：1秒后强制切换为真实数据
            mainHandler.postDelayed({
                if (isLagging) {
                    tvFluency.post {
                        Log.d("MainActivity", "强制刷新卡顿数据")
                    }
                }
            }, 1000)

            // 第三步：执行「普通卡顿」逻辑（子线程CPU密集计算 + 轻度UI消耗）
            Thread {
                var i = 0L
                val endTime = System.currentTimeMillis() + 2000 // 卡顿2秒（<5秒，不触发ANR）
                while (isLagging && System.currentTimeMillis() < endTime) {
                    i++
                    // CPU密集计算（消耗资源，导致帧率下降）
                    val sin = Math.sin(i.toDouble())
                    val cos = Math.cos(i.toDouble())
                    val tan = Math.tan(sin + cos)

                    // 轻度UI消耗（每10ms更新一次UI，不阻塞主线程）
                    if (i % 10000L == 0L) {
                        mainHandler.post {
                            tvFluency.invalidate() // 仅刷新UI，不修改文本
                        }
                    }
                }
                // 卡顿结束恢复
                mainHandler.post {
                    isLagging = false
                    btnLag.text = "触发卡顿 (CPU 100%)"
                }
            }.start()
        }
        // 停止监控+停止卡顿
        btnStop.setOnClickListener {
            isLagging = false
            PerformanceMonitor.stopAllMonitor()
            tvFluency.text = "流畅性数据：监控已停止"
            tvAnr.text = "ANR 信息：监控已停止"
            btnLag.text = "触发卡顿 (CPU 100%)"
        }
    }

    // 帧率数据实时更新
    override fun onFluencyData(fps: Int, dropFrameRate: Double, seriousDropCount: Int) {
        Log.d("MainActivity", "FPS=$fps, 丢帧率=$dropFrameRate")
        runOnUiThread {
            tvFluency.text = """
                流畅性数据：
                FPS: $fps
                丢帧率: ${String.format("%.2f", dropFrameRate)}%
                严重卡顿: $seriousDropCount
            """.trimIndent()
        }
    }

    override fun onAnrDetected(stackTrace: String) {
        runOnUiThread {
            tvAnr.text = "ANR检测到！\n${stackTrace.take(200)}"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isLagging = false
        PerformanceMonitor.stopAllMonitor()
    }
}