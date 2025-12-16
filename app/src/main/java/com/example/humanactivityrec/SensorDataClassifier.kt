package com.example.humanactivityrec

import android.content.Context
import android.util.Log
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.Tensor
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * 传感器数据分类助手类
 * 使用预训练模型和分类器模型协作处理传感器数据
 */
class SensorDataClassifier(context: Context) {

    private var pretrainModule: Module? = null
    private var classifierModule: Module? = null

    init {
        try {
            Log.d("SensorDataClassifier", "开始加载TorchScript模型...")
            
            // 加载预训练模型
            Log.d("SensorDataClassifier", "正在加载预训练模型: mobile_pretrain_model.pt")
            val pretrainModelPath = assetFilePath(context, "mobile_pretrain_model.pt")
            Log.d("SensorDataClassifier", "预训练模型路径: $pretrainModelPath")
            Log.d("SensorDataClassifier", "预训练模型文件存在: ${File(pretrainModelPath).exists()}")
            Log.d("SensorDataClassifier", "预训练模型文件大小: ${File(pretrainModelPath).length()} 字节")
            
            // 使用Module.load加载TorchScript模型
            pretrainModule = Module.load(pretrainModelPath)
            Log.d("SensorDataClassifier", "预训练模型加载成功")

            // 加载分类器模型
            Log.d("SensorDataClassifier", "正在加载分类器模型: mobile_classifier_model.pt")
            val classifierModelPath = assetFilePath(context, "mobile_classifier_model.pt")
            Log.d("SensorDataClassifier", "分类器模型路径: $classifierModelPath")
            Log.d("SensorDataClassifier", "分类器模型文件存在: ${File(classifierModelPath).exists()}")
            Log.d("SensorDataClassifier", "分类器模型文件大小: ${File(classifierModelPath).length()} 字节")
            
            // 使用Module.load加载TorchScript模型
            classifierModule = Module.load(classifierModelPath)
            Log.d("SensorDataClassifier", "分类器模型加载成功")
            
            Log.d("SensorDataClassifier", "所有模型加载完成")
        } catch (e: Exception) {
            Log.e("SensorDataClassifier", "模型加载失败: ${e.message}", e)
            throw RuntimeException("Failed to load TorchScript models: ${e.message}")
        }
    }

    /**
     * 执行传感器数据推理（两阶段流程）
     * @param accelData 加速度计数据数组 [x, y, z, x, y, z, ...] - 多个时间步
     * @param gyroData 陀螺仪数据数组 [x, y, z, x, y, z, ...] - 多个时间步
     * @param timeSteps 时间步数量
     * @return 分类结果 (0, 1, 2, 3)
     */
    fun classifySensorData(accelData: FloatArray, gyroData: FloatArray, timeSteps: Int): Int {
        return try {
            // 1. 合并传感器数据
            val combinedData = combineSensorData(accelData, gyroData)

            // 2. 创建输入张量（形状需要根据预训练模型的输入要求调整）
            // 假设输入形状为 [1, timeSteps, 6] 或 [1, 6, timeSteps]
            val inputShape = longArrayOf(1, timeSteps.toLong(), 6)
            val inputTensor = Tensor.fromBlob(combinedData, inputShape)

            // 3. 第一阶段：使用预训练模型提取72维特征
            val featuresTensor = pretrainModule!!.forward(IValue.from(inputTensor)).toTensor()

            // 4. 第二阶段：使用分类器模型进行分类
            val outputTensor = classifierModule!!.forward(IValue.from(featuresTensor)).toTensor()

            // 5. 获取输出并解析为类别
            val scores = outputTensor.dataAsFloatArray
            getPredictedClass(scores)

        } catch (e: Exception) {
            throw RuntimeException("Sensor data classification failed: ${e.message}")
        }
    }

    /**
     * 仅提取特征（适用于需要中间特征的其他用途）
     */
    fun extractFeatures(accelData: FloatArray, gyroData: FloatArray, timeSteps: Int): FloatArray {
        val combinedData = combineSensorData(accelData, gyroData)
        val inputShape = longArrayOf(1, timeSteps.toLong(), 6)
        val inputTensor = Tensor.fromBlob(combinedData, inputShape)

        val featuresTensor = pretrainModule!!.forward(IValue.from(inputTensor)).toTensor()
        return featuresTensor.dataAsFloatArray
    }

    /**
     * 使用已提取的特征进行分类（适用于批量处理）
     */
    fun classifyFromFeatures(features: FloatArray): Int {
        // 创建特征张量（形状需要根据分类器模型的输入要求调整）
        val featuresShape = longArrayOf(1, 72) // 假设特征维度为72
        val featuresTensor = Tensor.fromBlob(features, featuresShape)

        val outputTensor = classifierModule!!.forward(IValue.from(featuresTensor)).toTensor()
        val scores = outputTensor.dataAsFloatArray
        return getPredictedClass(scores)
    }

    /**
     * 合并加速度计和陀螺仪数据
     */
    private fun combineSensorData(accelData: FloatArray, gyroData: FloatArray): FloatArray {
        require(accelData.size == gyroData.size) { "Accelerometer and gyroscope data must have same length" }

        val timePoints = accelData.size / 3
        val combined = FloatArray(timePoints * 6)

        for (i in 0 until timePoints) {
            val accelIndex = i * 3
            val gyroIndex = i * 3
            val combinedIndex = i * 6

            // 加速度计数据
            combined[combinedIndex] = accelData[accelIndex]      // accel_x
            combined[combinedIndex + 1] = accelData[accelIndex + 1] // accel_y
            combined[combinedIndex + 2] = accelData[accelIndex + 2] // accel_z

            // 磁力计数据
            combined[combinedIndex + 3] = gyroData[gyroIndex]      // gyro_x
            combined[combinedIndex + 4] = gyroData[gyroIndex + 1] // gyro_y
            combined[combinedIndex + 5] = gyroData[gyroIndex + 2] // gyro_z
        }

        return combined
    }

    /**
     * 从模型输出中获取预测类别
     */
    private fun getPredictedClass(scores: FloatArray): Int {
        var maxIndex = 0
        var maxScore = scores[0]

        for (i in 1 until scores.size) {
            if (scores[i] > maxScore) {
                maxScore = scores[i]
                maxIndex = i
            }
        }

        return maxIndex
    }

    /**
     * 批量分类（适用于连续数据流）
     */
    fun classifySensorDataBatch(dataBatch: List<Pair<FloatArray, FloatArray>>, timeSteps: Int): List<Int> {
        return dataBatch.map { (accel, gyro) ->
            classifySensorData(accel, gyro, timeSteps)
        }
    }

    /**
     * 批量特征提取和分类（更高效的方式）
     */
    fun batchFeatureExtractionAndClassification(dataBatch: List<Pair<FloatArray, FloatArray>>, timeSteps: Int): List<Int> {
        // 先提取所有特征
        val featuresList = dataBatch.map { (accel, gyro) ->
            extractFeatures(accel, gyro, timeSteps)
        }

        // 然后批量分类
        return featuresList.map { features ->
            classifyFromFeatures(features)
        }
    }

    fun release() {
        pretrainModule = null
        classifierModule = null
    }

    private fun assetFilePath(context: Context, assetName: String): String {
        Log.d("SensorDataClassifier", "处理asset文件: $assetName")
        val file = File(context.filesDir, assetName)
        Log.d("SensorDataClassifier", "目标文件路径: ${file.absolutePath}")

        if (file.exists() && file.length() > 0) {
            Log.d("SensorDataClassifier", "文件已存在，大小: ${file.length()} 字节")
            return file.absolutePath
        }

        Log.d("SensorDataClassifier", "文件不存在，需要从assets复制")
        
        try {
            Log.d("SensorDataClassifier", "打开asset文件: $assetName")
            val assetManager = context.assets
            val assetList = assetManager.list("")
            Log.d("SensorDataClassifier", "可用assets: ${assetList?.contentToString()}")
            
            context.assets.open(assetName).use { inputStream ->
                Log.d("SensorDataClassifier", "Asset文件打开成功，开始复制")
                FileOutputStream(file).use { outputStream ->
                    val buffer = ByteArray(4 * 1024)
                    var read: Int
                    var totalBytes = 0
                    while (inputStream.read(buffer).also { read = it } != -1) {
                        outputStream.write(buffer, 0, read)
                        totalBytes += read
                    }
                    outputStream.flush()
                    Log.d("SensorDataClassifier", "文件复制完成，总字节数: $totalBytes")
                }
            }
            Log.d("SensorDataClassifier", "文件复制成功: ${file.absolutePath}")
            return file.absolutePath
        } catch (e: IOException) {
            Log.e("SensorDataClassifier", "Asset文件处理失败: ${e.message}", e)
            throw RuntimeException("Error processing asset $assetName to file path: ${e.message}")
        }
    }
}