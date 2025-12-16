package com.example.humanactivityrec

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * PyTorch模型文件验证器
 * 用于检查模型文件的完整性和格式
 */
object ModelValidator {
    
    private const val TAG = "ModelValidator"
    
    /**
     * 验证PyTorch模型文件
     */
    fun validateModel(context: Context, assetName: String): ValidationResult {
        return try {
            Log.d(TAG, "开始验证模型: $assetName")
            
            // 复制asset文件到本地
            val modelFile = copyAssetToFile(context, assetName)
            val fileSize = modelFile.length()
            Log.d(TAG, "复制后文件大小: $fileSize 字节")
            Log.d(TAG, "模型文件路径: ${modelFile.absolutePath}")
            
            // 检查文件大小
            if (fileSize == 0L) {
                return ValidationResult(false, "模型文件为空")
            }
            
            // 检查文件大小
            if (fileSize == 0L) {
                return ValidationResult(false, "模型文件为空")
            }
            
            // 检查文件头（PyTorch模型通常以PK开头，表示ZIP格式）
            val fileHeader = readFileHeader(modelFile)
            Log.d(TAG, "文件头: ${fileHeader.joinToString(" ") { "%02X".format(it) }}")
            
            // 检查是否为有效的ZIP文件（PyTorch模型是ZIP格式）
            if (!isValidZipFile(modelFile)) {
                return ValidationResult(false, "不是有效的ZIP文件格式")
            }
            
            // 检查ZIP内容
            val zipContents = getZipContents(modelFile)
            Log.d(TAG, "ZIP内容:\n${zipContents.joinToString("\n")}")
            
            // 检查TorchScript模型文件 - 根据用户提供的格式
            // 你的模型使用 traced_script_module.save() 保存，包含 mobile_ready_model/ 前缀
            val modelPrefix = assetName.removeSuffix(".pt") + '/'
            val requiredFiles = listOf(
                "${modelPrefix}data.pkl",
                "${modelPrefix}constants.pkl",
                "${modelPrefix}version",
                "${modelPrefix}byteorder"
            )
            val missingFiles = requiredFiles.filter { it !in zipContents }
            
            if (missingFiles.isNotEmpty()) {
                return ValidationResult(false, "缺少必需文件: ${missingFiles.joinToString(", ")}")
            }
            
            // 检查是否有TorchScript代码目录
            val hasTorchScriptCode = zipContents.any { it.contains("${modelPrefix}code/__torch__") }
            if (!hasTorchScriptCode) {
                return ValidationResult(false, "缺少TorchScript代码目录")
            }
            
            ValidationResult(true, "TorchScript模型文件验证通过")
            
        } catch (e: Exception) {
            Log.e(TAG, "模型验证失败: ${e.message}", e)
            ValidationResult(false, "验证失败: ${e.message}")
        }
    }
    
    /**
     * 复制asset文件到本地文件系统
     */
    private fun copyAssetToFile(context: Context, assetName: String): File {
        val file = File(context.filesDir, "validated_$assetName")
        
        if (file.exists()) {
            file.delete()
        }
        
        Log.d(TAG, "开始复制asset文件: $assetName")
        
        var bytesCopied = 0L
        file.outputStream().use { outputStream ->
            context.assets.open(assetName).use { inputStream ->
                bytesCopied = inputStream.copyTo(outputStream)
                Log.d(TAG, "复制完成，字节数: $bytesCopied")
            }
            // 确保数据写入磁盘
            outputStream.flush()
        }
        
        Log.d(TAG, "文件复制完成，总字节数: $bytesCopied")
        return file
    }
    
    /**
     * 读取文件头（前16字节）
     */
    private fun readFileHeader(file: File): ByteArray {
        FileInputStream(file).use { fis ->
            val header = ByteArray(16)
            fis.read(header)
            return header
        }
    }
    
    /**
     * 检查是否为有效的ZIP文件
     */
    private fun isValidZipFile(file: File): Boolean {
        return try {
            ZipInputStream(FileInputStream(file)).use { zis ->
                zis.nextEntry != null
            }
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * 获取ZIP文件内容列表
     */
    private fun getZipContents(file: File): List<String> {
        val contents = mutableListOf<String>()
        
        ZipFile(file).use { zipFile ->
            val entries = zipFile.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                contents.add(entry.name)
            }
        }
        
        return contents.sorted()
    }
    
    data class ValidationResult(
        val isValid: Boolean,
        val message: String
    )
}