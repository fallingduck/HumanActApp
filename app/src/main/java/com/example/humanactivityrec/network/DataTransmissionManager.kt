package com.example.humanactivityrec.network

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.work.*
import com.example.humanactivityrec.ActivityRecognitionViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.*

class DataTransmissionManager(private val context: Context) {

    companion object {
        private const val TAG = "DataTransmissionManager"
        private const val WORK_NAME = "ActivityDataTransmission"
    }

    private val networkService = NetworkService(context)
    private val workManager = WorkManager.getInstance(context)

    fun startTransmission() {
        Log.d(TAG, "启动数据传输")
        // 可以在这里设置定期传输任务
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun sendRecognitionResult(
        activity: String,
        confidence: Float,
        isActive: Boolean,
        sensorData: List<com.example.humanactivityrec.SensorDataManager.SensorDataPoint>
    ) {
        if (!networkService.isNetworkAvailable()) {
            Log.w(TAG, "网络不可用，跳过数据传输")
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val activityData = createActivityData(activity, confidence, isActive, sensorData)
                val result = networkService.sendActivityData(activityData)

                result.fold(
                    onSuccess = { response ->
                        Log.i(TAG, "数据传输成功: ${response.message}")
                    },
                    onFailure = { error ->
                        Log.e(TAG, "数据传输失败: ${error.message}", error)
                        // 可以在这里实现重试逻辑或本地缓存
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "数据传输异常", e)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createActivityData(
        activity: String,
        confidence: Float,
        isActive: Boolean,
        sensorData: List<com.example.humanactivityrec.SensorDataManager.SensorDataPoint>
    ): ActivityData {
        val deviceId = getDeviceId()
        val timestamp = java.time.Instant.now().toString()

        // 计算传感器数据摘要
        val accelMagnitude = calculateAccelMagnitude(sensorData)
        val gyroMagnitude = calculateGyroMagnitude(sensorData)

        val sensorSummary = SensorDataSummary(
            accelMagnitude = accelMagnitude,
            gyroMagnitude = gyroMagnitude,
            dataPoints = sensorData.size
        )

        return ActivityData(
            deviceId = deviceId,
            timestamp = timestamp,
            activity = activity,
            confidence = confidence,
            isActive = isActive,
            sensorDataSummary = sensorSummary,
            batteryLevel = getBatteryLevel()
        )
    }

    private fun getDeviceId(): String {
        return android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ANDROID_ID
        ) ?: UUID.randomUUID().toString()
    }

    private fun calculateAccelMagnitude(sensorData: List<com.example.humanactivityrec.SensorDataManager.SensorDataPoint>): Float {
        if (sensorData.isEmpty()) return 0f

        val totalMagnitude = sensorData.sumOf { data ->
            kotlin.math.sqrt(
                (data.accelX * data.accelX +
                        data.accelY * data.accelY +
                        data.accelZ * data.accelZ).toDouble()
            )
        }

        return (totalMagnitude / sensorData.size).toFloat()
    }

    private fun calculateGyroMagnitude(sensorData: List<com.example.humanactivityrec.SensorDataManager.SensorDataPoint>): Float {
        if (sensorData.isEmpty()) return 0f

        val totalMagnitude = sensorData.sumOf { data ->
            kotlin.math.sqrt(
                (data.gyroX * data.gyroX +
                        data.gyroY * data.gyroY +
                        data.gyroZ * data.gyroZ).toDouble()
            )
        }

        return (totalMagnitude / sensorData.size).toFloat()
    }

    private fun getBatteryLevel(): Int? {
        return try {
            val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
            batteryManager.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        } catch (e: Exception) {
            Log.w(TAG, "获取电池电量失败", e)
            null
        }
    }
}