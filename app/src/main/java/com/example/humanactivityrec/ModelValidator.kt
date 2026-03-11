package com.example.humanactivityrec

import android.content.Context
import android.util.Log
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream

/**
 * TorchScript model validator.
 *
 * Notes:
 * - Different export pipelines may produce slightly different internal paths.
 * - Some Android environments may fail with ZipFile(CEN) parsing for valid model files.
 *   We therefore read entries sequentially via ZipInputStream.
 */
object ModelValidator {

    private const val TAG = "ModelValidator"

    fun validateModel(context: Context, assetName: String): ValidationResult {
        return try {
            Log.d(TAG, "Start validating model: $assetName")

            val modelFile = copyAssetToFile(context, assetName)
            val fileSize = modelFile.length()
            Log.d(TAG, "Copied model size: $fileSize bytes, path=${modelFile.absolutePath}")

            if (fileSize <= 0L) {
                return ValidationResult(false, "模型文件为空")
            }

            val header = readFileHeader(modelFile)
            Log.d(TAG, "Model header: ${header.joinToString(" ") { "%02X".format(it) }}")

            if (!hasZipMagic(header)) {
                return ValidationResult(false, "模型文件不是TorchScript ZIP容器")
            }

            val zipContents = getZipContents(modelFile)
            if (zipContents.isEmpty()) {
                return ValidationResult(false, "无法读取模型压缩包条目")
            }

            Log.d(TAG, "ZIP entries count=${zipContents.size}")

            val normalizedEntries = zipContents.map { it.trim().replace('\\', '/') }
            val hasDataPkl = hasEntrySuffix(normalizedEntries, "data.pkl")
            val hasAnyDataShard = normalizedEntries.any { it.contains("/data/") }
            val hasConstantsPkl = hasEntrySuffix(normalizedEntries, "constants.pkl")
            val hasVersion = hasEntrySuffix(normalizedEntries, "version")
            val hasByteorder = hasEntrySuffix(normalizedEntries, "byteorder")
            val hasTorchScriptCode = normalizedEntries.any { it.contains("/code/__torch__/") }

            // Minimum requirement: either data.pkl or tensor shards under /data/.
            if (!hasDataPkl && !hasAnyDataShard) {
                return ValidationResult(false, "缺少TorchScript核心数据(data.pkl 或 data/*)")
            }

            val missingMetadata = mutableListOf<String>()
            if (!hasConstantsPkl) missingMetadata.add("constants.pkl")
            if (!hasVersion) missingMetadata.add("version")
            if (!hasByteorder) missingMetadata.add("byteorder")

            if (missingMetadata.isNotEmpty()) {
                Log.w(TAG, "Metadata partially missing: ${missingMetadata.joinToString(", ")}")
            }
            if (!hasTorchScriptCode) {
                Log.w(TAG, "No code/__torch__ directory found; treating as compatible format")
            }

            val mode = if (missingMetadata.isEmpty() && hasTorchScriptCode) {
                "标准模式"
            } else {
                "兼容模式"
            }
            ValidationResult(true, "TorchScript模型验证通过($mode)")
        } catch (e: Exception) {
            Log.e(TAG, "Model validation failed: ${e.message}", e)
            ValidationResult(false, "验证失败: ${e.message}")
        }
    }

    private fun copyAssetToFile(context: Context, assetName: String): File {
        val file = File(context.filesDir, "validated_$assetName")
        if (file.exists()) {
            file.delete()
        }

        file.outputStream().use { output ->
            context.assets.open(assetName).use { input ->
                val bytesCopied = input.copyTo(output)
                Log.d(TAG, "Copied $bytesCopied bytes for $assetName")
            }
            output.flush()
        }

        return file
    }

    private fun readFileHeader(file: File, size: Int = 16): ByteArray {
        FileInputStream(file).use { fis ->
            val header = ByteArray(size)
            val read = fis.read(header)
            return if (read <= 0) ByteArray(0) else header.copyOf(read)
        }
    }

    private fun hasZipMagic(header: ByteArray): Boolean {
        return header.size >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
    }

    private fun getZipContents(file: File): List<String> {
        val contents = mutableListOf<String>()

        ZipInputStream(BufferedInputStream(FileInputStream(file))).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                contents.add(entry.name)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        return contents
    }

    private fun hasEntrySuffix(entries: List<String>, name: String): Boolean {
        return entries.any { it == name || it.endsWith("/$name") }
    }

    data class ValidationResult(
        val isValid: Boolean,
        val message: String
    )
}
