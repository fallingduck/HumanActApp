package com.example.humanactivityrec

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs

/**
 * 传感器数据管理器
 * 负责同步采集加速度计和陀螺仪数据，提供滑动窗口数据
 */
class SensorDataManager(private val context: Context) : SensorEventListener {

    data class SensorDataPoint(
        val timestamp: Long,
        val accelX: Float, val accelY: Float, val accelZ: Float,
        val gyroX: Float, val gyroY: Float, val gyroZ: Float
    )

    private lateinit var sensorManager: SensorManager
    private var accelerometerSensor: Sensor? = null
    private var gyroscopeSensor: Sensor? = null

    // 数据队列，用于同步传感器数据
    private val accelDataQueue = ConcurrentLinkedQueue<Triple<Long, FloatArray, Int>>()
    private val gyroDataQueue = ConcurrentLinkedQueue<Triple<Long, FloatArray, Int>>()

    // 同步数据缓冲区
    private val synchronizedDataBuffer = mutableListOf<SensorDataPoint>()
    private val maxBufferSize = 200 // 最大缓冲区大小

    // 滑动窗口配置
    private val windowSize = WINDOW_SIZE
    private val slideStep = SLIDE_STEP

    private var lastInferenceTime = 0L
    private val inferenceInterval = INFERENCE_INTERVAL_MS
    private var inferenceCount = 0 // 推理计数器，用于调试
    private var lastDataSyncTime = 0L // 上次数据同步时间
    @Volatile
    private var currentBufferSize = 0
    private var lastReportedBufferSize = -1

    private var scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private var isRunning = false
    private var onDataReadyCallback: ((List<SensorDataPoint>) -> Unit)? = null
    @Volatile
    private var onBufferStatusChangedCallback: ((Int, Int) -> Unit)? = null

    companion object {
        private const val TAG = "SensorDataManager"
        private const val SENSOR_DELAY = SensorManager.SENSOR_DELAY_GAME // 约50-60Hz
        const val WINDOW_SIZE = 120
        const val SLIDE_STEP = 60
        private const val INFERENCE_INTERVAL_MS = 1000L
    }

    init {
        initializeSensors()
    }

    private fun initializeSensors() {
        sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        
        accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        gyroscopeSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        if (accelerometerSensor == null) {
            Log.e(TAG, "加速度计传感器不可用")
        }
        if (gyroscopeSensor == null) {
            Log.e(TAG, "陀螺仪传感器不可用")
        }
    }

    fun startDataCollection(callback: (List<SensorDataPoint>) -> Unit): Boolean {
        if (accelerometerSensor == null || gyroscopeSensor == null) {
            Log.e(TAG, "必要的传感器不可用")
            return false
        }

        // 重置状态变量
        lastInferenceTime = 0L
        inferenceCount = 0
        lastDataSyncTime = 0L
        currentBufferSize = 0
        lastReportedBufferSize = -1
        
        // 重新创建协程作用域（如果之前被取消了）
        if (!scope.isActive) {
            scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
            Log.d(TAG, "重新创建协程作用域")
        }
        
        onDataReadyCallback = callback
        isRunning = true

        Log.d(TAG, "开始数据采集，状态已重置，协程作用域活跃: ${scope.isActive}")
        reportBufferStatusIfChanged()

        // 注册传感器监听器
        val accelSuccess = sensorManager.registerListener(
            this,
            accelerometerSensor,
            SENSOR_DELAY
        )
        
        val gyroSuccess = sensorManager.registerListener(
            this,
            gyroscopeSensor,
            SENSOR_DELAY
        )

        Log.d(TAG, "传感器注册结果: 加速度计=$accelSuccess, 陀螺仪=$gyroSuccess")

        if (!accelSuccess || !gyroSuccess) {
            stopDataCollection()
            Log.e(TAG, "传感器监听器注册失败")
            return false
        }

        // 启动数据同步协程
        Log.d(TAG, "准备启动数据同步协程...")
        startDataSynchronization()

        Log.d(TAG, "传感器数据采集已启动")
        return true
    }

    fun stopDataCollection() {
        Log.d(TAG, "开始停止数据采集，当前状态: 运行=$isRunning, " +
                "缓冲区大小=${synchronizedDataBuffer.size}, " +
                "推理次数=$inferenceCount")
        
        isRunning = false
        sensorManager.unregisterListener(this)
        scope.cancel()
        
        // 清空数据队列和缓冲区
        accelDataQueue.clear()
        gyroDataQueue.clear()
        synchronizedDataBuffer.clear()
        currentBufferSize = 0
        reportBufferStatusIfChanged()
        
        Log.d(TAG, "传感器数据采集已停止，所有缓冲区已清空")
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!isRunning) return

        val timestamp = System.currentTimeMillis()
        
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                accelDataQueue.offer(Triple(timestamp, event.values.clone(), event.accuracy))
                if (accelDataQueue.size % 10 == 0) { // 每10个数据点记录一次
                    Log.d(TAG, "加速度计数据接收: 队列大小=${accelDataQueue.size}, " +
                            "数据=(${event.values[0].format(2)}, ${event.values[1].format(2)}, ${event.values[2].format(2)})")
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                gyroDataQueue.offer(Triple(timestamp, event.values.clone(), event.accuracy))
                if (gyroDataQueue.size % 10 == 0) { // 每10个数据点记录一次
                    Log.d(TAG, "陀螺仪数据接收: 队列大小=${gyroDataQueue.size}, " +
                            "数据=(${event.values[0].format(2)}, ${event.values[1].format(2)}, ${event.values[2].format(2)})")
                }
            }
        }
    }
    
    // 辅助函数：格式化浮点数
    private fun Float.format(digits: Int) = "%.${digits}f".format(this)

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        Log.d(TAG, "传感器精度变化: ${sensor.name}, 精度: $accuracy")
    }

    private fun startDataSynchronization() {
        Log.d(TAG, "启动数据同步协程，作用域活跃状态: ${scope.isActive}")
        
        try {
            scope.launch {
                Log.d(TAG, "数据同步协程已启动，开始循环")
                
                while (isRunning) {
                    try {
                        val syncStart = System.currentTimeMillis()
                        synchronizeSensorData()
                        checkInferenceCondition()
                        reportBufferStatusIfChanged()
                        
                        val syncDuration = System.currentTimeMillis() - syncStart
                        lastDataSyncTime = System.currentTimeMillis()
                        
//                        Log.d(TAG, "数据同步完成，耗时=${syncDuration}ms, " +
//                                "缓冲区大小=${synchronizedDataBuffer.size}, " +
//                                "推理次数=$inferenceCount")
                        
                        delay(50) // 20Hz同步频率
                    } catch (e: Exception) {
                        Log.e(TAG, "数据同步循环错误: ${e.message}", e)
                    }
                }
                
                Log.d(TAG, "数据同步协程循环结束")
            }
            
            Log.d(TAG, "数据同步协程启动成功")
        } catch (e: Exception) {
            Log.e(TAG, "数据同步协程启动失败: ${e.message}", e)
        }
    }

    private fun synchronizeSensorData() {
        val currentTime = System.currentTimeMillis()
        
        // 处理加速度计数据
        while (accelDataQueue.isNotEmpty()) {
            val accelData = accelDataQueue.poll() ?: break
            val (accelTime, accelValues, _) = accelData
            
            // 查找对应的陀螺仪数据（时间差小于20ms）
            val matchingGyro = findMatchingGyroData(accelTime)
            
            if (matchingGyro != null) {
                val sensorDataPoint = SensorDataPoint(
                    timestamp = accelTime,
                    accelX = accelValues[0], accelY = accelValues[1], accelZ = accelValues[2],
                    gyroX = matchingGyro.second[0], 
                    gyroY = matchingGyro.second[1], 
                    gyroZ = matchingGyro.second[2]
                )
                
                synchronizedDataBuffer.add(sensorDataPoint)
                
                // 清理已匹配的陀螺仪数据
                gyroDataQueue.remove(matchingGyro)
            } else {
                // 如果没有找到匹配的数据，重新加入队列
                accelDataQueue.offer(accelData)
                break
            }
        }
        
        // 清理过期的未匹配数据（超过1秒）
        cleanupExpiredData(currentTime)
        
        // 限制缓冲区大小
        trimBuffer()
        currentBufferSize = synchronizedDataBuffer.size
    }

    private fun findMatchingGyroData(accelTime: Long): Triple<Long, FloatArray, Int>? {
        var bestMatch: Triple<Long, FloatArray, Int>? = null
        var minTimeDiff = Long.MAX_VALUE
        
        for (gyroData in gyroDataQueue) {
            val timeDiff = abs(gyroData.first - accelTime)
            if (timeDiff < minTimeDiff && timeDiff < 20) { // 20ms时间窗口
                minTimeDiff = timeDiff
                bestMatch = gyroData
            }
        }
        
        return bestMatch
    }

    private fun cleanupExpiredData(currentTime: Long) {
        val expirationTime = 1000L // 1秒过期时间
        
        // 清理过期的加速度计数据
        while (accelDataQueue.isNotEmpty() && 
               currentTime - accelDataQueue.peek().first > expirationTime) {
            accelDataQueue.poll()
        }
        
        // 清理过期的陀螺仪数据
        while (gyroDataQueue.isNotEmpty() && 
               currentTime - gyroDataQueue.peek().first > expirationTime) {
            gyroDataQueue.poll()
        }
    }

    private fun trimBuffer() {
        if (synchronizedDataBuffer.size > maxBufferSize) {
            val removeCount = synchronizedDataBuffer.size - maxBufferSize + slideStep
            synchronizedDataBuffer.subList(0, removeCount).clear()
        }
        currentBufferSize = synchronizedDataBuffer.size
    }

    private fun checkInferenceCondition() {
        val currentTime = System.currentTimeMillis()
        val timeSinceLastInference = currentTime - lastInferenceTime
        
//        Log.d(TAG, "检查推理条件: 缓冲区大小=${synchronizedDataBuffer.size}, " +
//                "窗口大小=$windowSize, " +
//                "距离上次推理=${timeSinceLastInference}ms, " +
//                "推理间隔=$inferenceInterval ms, " +
//                "上次推理时间=$lastInferenceTime")
        
        // 检查是否满足推理条件
        if (timeSinceLastInference >= inferenceInterval &&
            synchronizedDataBuffer.size >= windowSize) {
            
            // 获取最新的窗口数据
            val windowData = synchronizedDataBuffer.takeLast(windowSize)
            
            Log.d(TAG, "触发推理 #$inferenceCount, 数据窗口大小: ${windowData.size}, " +
                    "时间间隔: ${timeSinceLastInference}ms")
            
            // 回调通知数据就绪
            onDataReadyCallback?.invoke(windowData)
            
            // 更新推理状态
            lastInferenceTime = currentTime
            inferenceCount++
            
            Log.d(TAG, "推理完成，更新推理时间为: $lastInferenceTime")
        } else {
//            // 详细记录为什么不触发推理
//            val reasons = mutableListOf<String>()
//            if (timeSinceLastInference < inferenceInterval) {
//                reasons.add("时间间隔不足 (${timeSinceLastInference}ms < ${inferenceInterval}ms)")
//            }
//            if (synchronizedDataBuffer.size < windowSize) {
//                reasons.add("缓冲区数据不足 (${synchronizedDataBuffer.size} < ${windowSize})")
//            }
//
//            if (reasons.isNotEmpty()) {
//                Log.d(TAG, "未触发推理，原因: ${reasons.joinToString(", ")}")
//            }
        }
    }

    private fun reportBufferStatusIfChanged() {
        if (lastReportedBufferSize == currentBufferSize) return
        lastReportedBufferSize = currentBufferSize
        onBufferStatusChangedCallback?.invoke(currentBufferSize, windowSize)
    }

    fun setOnBufferStatusChanged(callback: ((Int, Int) -> Unit)?) {
        onBufferStatusChangedCallback = callback
        reportBufferStatusIfChanged()
    }

    fun getCurrentDataSize(): Int = currentBufferSize

    fun getWindowSize(): Int = windowSize

    fun isServiceRunning(): Boolean = isRunning

    fun release() {
        stopDataCollection()
    }
}
