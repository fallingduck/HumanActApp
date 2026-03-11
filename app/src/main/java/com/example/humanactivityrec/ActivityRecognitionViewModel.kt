package com.example.humanactivityrec

import android.content.Context
import android.graphics.Color
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class ActivityRecognitionViewModel : ViewModel() {

    data class RecognitionResult(
        val activity: String,
        val isActive: Boolean,
        val bufferSize: Int,
        val windowSize: Int,
        val inferenceCount: Int
    )

    private val _recognitionState = MutableLiveData<RecognitionResult>()
    val recognitionState: LiveData<RecognitionResult> = _recognitionState

    private val _isServiceRunning = MutableLiveData<Boolean>()
    val isServiceRunning: LiveData<Boolean> = _isServiceRunning

    private val _errorMessage = MutableLiveData<String>()
    val errorMessage: LiveData<String> = _errorMessage

    private var sensorDataManager: SensorDataManager? = null
    private var sensorDataClassifier: SensorDataClassifier? = null

    private val isInferenceInProgress = AtomicBoolean(false)
    private var inferenceCount = 0

    @Volatile
    private var latestBufferSize = 0

    @Volatile
    private var latestWindowSize = SensorDataManager.WINDOW_SIZE

    init {
        _recognitionState.value = RecognitionResult(
            activity = ActivityLabelMapper.labelFor(-1),
            isActive = false,
            bufferSize = 0,
            windowSize = SensorDataManager.WINDOW_SIZE,
            inferenceCount = 0
        )
        _isServiceRunning.value = false
    }

    fun initializeManagers(context: Context) {
        try {
            sensorDataManager = SensorDataManager(context)
            latestWindowSize = sensorDataManager?.getWindowSize() ?: SensorDataManager.WINDOW_SIZE

            sensorDataManager?.setOnBufferStatusChanged { bufferSize, windowSize ->
                latestBufferSize = bufferSize
                latestWindowSize = windowSize
                updateBufferState(bufferSize, windowSize)
            }

            sensorDataClassifier = SensorDataClassifier(context)
        } catch (e: Exception) {
            Log.e("ActivityRecognitionVM", "Manager initialization failed", e)
            _errorMessage.value = "Initialization failed: ${e.message}"
            throw e
        }
    }

    fun startRecognition() {
        if (sensorDataManager == null || sensorDataClassifier == null) {
            _errorMessage.value = "Service is not initialized"
            return
        }

        try {
            val success = sensorDataManager?.startDataCollection { sensorData ->
                processSensorData(sensorData)
            }

            if (success == true) {
                inferenceCount = 0
                _isServiceRunning.value = true
                _recognitionState.value = RecognitionResult(
                    activity = ActivityLabelMapper.labelFor(-1),
                    isActive = true,
                    bufferSize = latestBufferSize,
                    windowSize = latestWindowSize,
                    inferenceCount = inferenceCount
                )
                _errorMessage.value = ""
            } else {
                _errorMessage.value = "Unable to start sensor data collection"
            }
        } catch (e: Exception) {
            _errorMessage.value = "Failed to start recognition: ${e.message}"
        }
    }

    fun stopRecognition() {
        _isServiceRunning.value = false
        sensorDataManager?.stopDataCollection()
        isInferenceInProgress.set(false)
        latestBufferSize = sensorDataManager?.getCurrentDataSize() ?: 0

        _recognitionState.value = RecognitionResult(
            activity = ActivityLabelMapper.labelFor(-1),
            isActive = false,
            bufferSize = latestBufferSize,
            windowSize = latestWindowSize,
            inferenceCount = inferenceCount
        )
    }

    private fun processSensorData(sensorData: List<SensorDataManager.SensorDataPoint>) {
        if (_isServiceRunning.value != true) return
        if (!isInferenceInProgress.compareAndSet(false, true)) return

        viewModelScope.launch(Dispatchers.Default) {
            try {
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

                val result = sensorDataClassifier?.classifySensorData(accelData, gyroData, sensorData.size)
                if (result != null) {
                    updateRecognitionResult(result)
                } else {
                    _errorMessage.postValue("Model inference failed: empty result")
                }
            } catch (e: Exception) {
                Log.e("ActivityRecognitionVM", "Sensor processing failed", e)
                _errorMessage.postValue("Data processing failed: ${e.message}")
            } finally {
                isInferenceInProgress.set(false)
            }
        }
    }

    private fun updateRecognitionResult(classIndex: Int) {
        val activityLabel = ActivityLabelMapper.labelFor(classIndex)
        inferenceCount += 1
        _recognitionState.postValue(
            RecognitionResult(
                activity = activityLabel,
                isActive = true,
                bufferSize = latestBufferSize,
                windowSize = latestWindowSize,
                inferenceCount = inferenceCount
            )
        )
    }

    private fun updateBufferState(bufferSize: Int, windowSize: Int) {
        if (_isServiceRunning.value != true) return

        val currentActivity = _recognitionState.value?.activity ?: ActivityLabelMapper.labelFor(-1)
        _recognitionState.postValue(
            RecognitionResult(
                activity = currentActivity,
                isActive = true,
                bufferSize = bufferSize,
                windowSize = windowSize,
                inferenceCount = inferenceCount
            )
        )
    }

    fun getActivityIcon(activity: String): Int {
        return when (activity) {
            ActivityLabelMapper.labelFor(0) -> android.R.drawable.ic_menu_directions
            ActivityLabelMapper.labelFor(1) -> android.R.drawable.arrow_up_float
            ActivityLabelMapper.labelFor(2) -> android.R.drawable.arrow_down_float
            ActivityLabelMapper.labelFor(3) -> android.R.drawable.ic_lock_idle_lock
            else -> android.R.drawable.ic_menu_help
        }
    }

    fun getActivityColor(activity: String): Int {
        return when (activity) {
            ActivityLabelMapper.labelFor(0) -> Color.parseColor("#1E9B67")
            ActivityLabelMapper.labelFor(1) -> Color.parseColor("#0A84FF")
            ActivityLabelMapper.labelFor(2) -> Color.parseColor("#8E54E9")
            ActivityLabelMapper.labelFor(3) -> Color.parseColor("#D64545")
            else -> Color.parseColor("#5B667A")
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopRecognition()
        sensorDataManager?.release()
        sensorDataClassifier?.release()
    }
}
