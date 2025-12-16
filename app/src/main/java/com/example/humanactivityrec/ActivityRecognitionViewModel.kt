package com.example.humanactivityrec

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.humanactivityrec.network.DataTransmissionManager
import kotlinx.coroutines.launch

/**
 * 活动识别视图模型
 * 管理识别状态和数据，提供UI绑定
 */
class ActivityRecognitionViewModel : ViewModel() {

    data class RecognitionResult(
        val activity: String,
        val confidence: Float,
        val isActive: Boolean
    )

    // 当前识别状态
    private val _recognitionState = MutableLiveData<RecognitionResult>()
    val recognitionState: LiveData<RecognitionResult> = _recognitionState

    // 在类中添加网络传输管理器
    private var dataTransmissionManager: DataTransmissionManager? = null

    // 识别服务运行状态
    private val _isServiceRunning = MutableLiveData<Boolean>()
    val isServiceRunning: LiveData<Boolean> = _isServiceRunning

    // 错误信息
    private val _errorMessage = MutableLiveData<String>()
    val errorMessage: LiveData<String> = _errorMessage

    // 数据管理器
    private var sensorDataManager: SensorDataManager? = null
    private var sensorDataClassifier: SensorDataClassifier? = null

    // 活动类型映射
    private val activityLabels = mapOf(
        0 to "步行",
        1 to "静止",
        2 to "上楼",
        3 to "下楼"
    )

    init {
        _recognitionState.value = RecognitionResult("未开始", 0f, false)
        _isServiceRunning.value = false
    }

    fun initializeManagers(context: android.content.Context) {
        Log.d("ActivityRecognitionVM", "开始初始化管理器...")
        try {
            Log.d("ActivityRecognitionVM", "初始化SensorDataManager...")
            sensorDataManager = SensorDataManager(context)
            Log.d("ActivityRecognitionVM", "SensorDataManager初始化成功")
            
            Log.d("ActivityRecognitionVM", "初始化SensorDataClassifier...")
            sensorDataClassifier = SensorDataClassifier(context)
            Log.d("ActivityRecognitionVM", "SensorDataClassifier初始化成功")

            // 初始化网络传输管理器
            dataTransmissionManager = DataTransmissionManager(context)
            Log.d("ActivityRecognitionVM", "数据传输管理器初始化成功")
            
            Log.d("ActivityRecognitionVM", "所有管理器初始化完成")
        } catch (e: Exception) {
            Log.e("ActivityRecognitionVM", "管理器初始化失败: ${e.message}", e)
            _errorMessage.value = "初始化失败: ${e.message}"
            throw e
        }
    }

    fun startRecognition() {
        if (sensorDataManager == null || sensorDataClassifier == null) {
            _errorMessage.value = "服务未初始化"
            return
        }

        viewModelScope.launch {
            try {
                val success = sensorDataManager?.startDataCollection { sensorData ->
                    processSensorData(sensorData)
                }

                if (success == true) {
                    _isServiceRunning.value = true
                    _recognitionState.value = RecognitionResult("等待数据...", 0f, true)
                    _errorMessage.value = ""
                } else {
                    _errorMessage.value = "无法启动传感器数据采集"
                }
            } catch (e: Exception) {
                _errorMessage.value = "启动识别失败: ${e.message}"
            }
        }
    }

    fun stopRecognition() {
        sensorDataManager?.stopDataCollection()
        _isServiceRunning.value = false
        _recognitionState.value = RecognitionResult("已停止", 0f, false)
    }

    private fun processSensorData(sensorData: List<SensorDataManager.SensorDataPoint>) {
        viewModelScope.launch {
            try {
                Log.d("ActivityRecognitionVM", "开始处理传感器数据，数据点数量: ${sensorData.size}")
                
                // 准备模型输入数据
                val accelData = FloatArray(sensorData.size * 3)
                val gyroData = FloatArray(sensorData.size * 3)

                for (i in sensorData.indices) {
                    val dataPoint = sensorData[i]
                    accelData[i * 3] = dataPoint.accelX
                    accelData[i * 3 + 1] = dataPoint.accelY
                    accelData[i * 3 + 2] = dataPoint.accelZ

                    gyroData[i * 3] = dataPoint.gyroX
                    gyroData[i * 3 + 1] = dataPoint.gyroY
                    gyroData[i * 3 + 2] = dataPoint.gyroZ
                }

                Log.d("ActivityRecognitionVM", "数据准备完成，开始模型推理")

                // 执行模型推理
                val result = sensorDataClassifier?.classifySensorData(
                    accelData,
                    gyroData,
                    sensorData.size
                )

                result?.let {
                    Log.d("ActivityRecognitionVM", "模型推理完成，结果: $it")
                    updateRecognitionResult(it, sensorData)
                } ?: run {
                    Log.w("ActivityRecognitionVM", "模型推理返回null结果")
                    _errorMessage.value = "模型推理失败：返回空结果"
                }

            } catch (e: Exception) {
                Log.e("ActivityRecognitionVM", "数据处理错误: ${e.message}", e)
                _errorMessage.value = "数据处理错误: ${e.message}"
            }
        }
    }

    private fun updateRecognitionResult(classIndex: Int, sensorData: List<SensorDataManager.SensorDataPoint>? = null) {
        val activityLabel = activityLabels[classIndex] ?: "未知"
        val confidence = getSimulatedConfidence(classIndex)

        _recognitionState.value = RecognitionResult(
            activity = activityLabel,
            confidence = confidence,
            isActive = true
        )

        // 发送数据到网站
        sensorData?.let { data ->
            dataTransmissionManager?.sendRecognitionResult(
                activity = activityLabel,
                confidence = confidence,
                isActive = true,
                sensorData = data
            )
        }
    }
    
    /**
     * 获取模拟的置信度（临时方案）
     * TODO: 模型加载问题解决后，从模型输出中获取真实置信度
     */
    private fun getSimulatedConfidence(classIndex: Int): Float {
        return when (classIndex) {
            0 -> 0.85f // 步行
            1 -> 0.92f // 跑步
            2 -> 0.78f // 站立
            3 -> 0.83f // 坐下
            else -> 0.5f
        }
    }

    fun getActivityIcon(activity: String): Int {
        return when (activity) {
            "步行" -> android.R.drawable.ic_menu_directions
            "静止" -> android.R.drawable.ic_menu_rotate
            "上楼" -> android.R.drawable.ic_menu_myplaces
            "下楼" -> android.R.drawable.ic_menu_recent_history
            else -> android.R.drawable.ic_menu_help
        }
    }

    fun getActivityColor(activity: String): Int {
        return when (activity) {
            "步行" -> android.graphics.Color.GREEN
            "静止" -> android.graphics.Color.RED
            "上楼" -> android.graphics.Color.BLUE
            "下楼" -> android.graphics.Color.MAGENTA
            else -> android.graphics.Color.GRAY
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopRecognition()
        sensorDataManager?.release()
        sensorDataClassifier?.release()
    }
}