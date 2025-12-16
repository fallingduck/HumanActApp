package com.example.humanactivityrec.network

import android.content.Context
import android.util.Log
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * 网络配置验证器
 * 用于验证网络安全配置是否正确加载和生效
 */
class NetworkConfigValidator(private val context: Context) {
    
    companion object {
        private const val TAG = "NetworkConfigValidator"
    }
    
    /**
     * 运行完整的配置验证
     */
    fun validateConfiguration() {
        Log.d(TAG, "=== 开始网络配置验证 ===")
        
        // 验证1: 检查应用配置
        validateAppConfiguration()
        
        // 验证2: 检查网络安全配置
        validateNetworkSecurityConfig()
        
        // 验证3: 测试HTTP连接
        testHttpConnection()
        
        // 验证4: 显示当前配置
        showCurrentConfiguration()
        
        Log.d(TAG, "=== 网络配置验证完成 ===")
    }
    
    /**
     * 验证应用配置
     */
    private fun validateAppConfiguration() {
        Log.d(TAG, "--- 验证1: 应用配置 ---")
        
        try {
            val appInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
            val metaData = appInfo.metaData
            
            // 检查网络安全配置
            val networkSecurityConfig = appInfo.targetSdkVersion
            Log.d(TAG, "目标SDK版本: $networkSecurityConfig")
            
            // 检查应用标志
            val flags = appInfo.flags
            val hasClearTextTraffic = (flags and android.content.pm.ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0
            Log.d(TAG, "允许明文流量标志: $hasClearTextTraffic")
            
            if (hasClearTextTraffic) {
                Log.d(TAG, "✅ 应用级别允许明文流量")
            } else {
                Log.w(TAG, "⚠️ 应用级别未设置允许明文流量")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ 应用配置验证失败: ${e.message}")
        }
    }
    
    /**
     * 验证网络安全配置
     */
    private fun validateNetworkSecurityConfig() {
        Log.d(TAG, "--- 验证2: 网络安全配置 ---")
        
        try {
            // 检查网络安全配置文件是否存在
            val configResId = context.resources.getIdentifier(
                "network_security_config", 
                "xml", 
                context.packageName
            )
            
            if (configResId != 0) {
                Log.d(TAG, "✅ 网络安全配置文件存在 (资源ID: $configResId)")
                
                // 尝试读取配置文件内容
                val configXml = context.resources.openRawResource(configResId).bufferedReader().use {
                    it.readText()
                }
                Log.d(TAG, "配置文件内容预览:")
                configXml.lines().take(10).forEach { line ->
                    Log.d(TAG, "  $line")
                }
                
            } else {
                Log.e(TAG, "❌ 网络安全配置文件不存在")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ 网络安全配置验证失败: ${e.message}")
        }
    }
    
    /**
     * 测试HTTP连接
     */
    private fun testHttpConnection() {
        Log.d(TAG, "--- 验证3: HTTP连接测试 ---")
        
        val testUrls = listOf(
            "http://192.168.1.100:3000",
            "http://192.168.1.100:3000/api",
            "http://192.168.1.100:3000/api/activity-recognition/latest"
        )
        
        testUrls.forEach { url ->
            testSingleUrl(url)
        }
    }
    
    /**
     * 测试单个URL的连接
     */
    private fun testSingleUrl(url: String) {
        Log.d(TAG, "测试URL: $url")
        
        try {
            val urlConnection = URL(url).openConnection() as HttpURLConnection
            urlConnection.requestMethod = "GET"
            urlConnection.connectTimeout = 5000
            urlConnection.readTimeout = 5000
            
            urlConnection.connect()
            val responseCode = urlConnection.responseCode
            
            Log.d(TAG, "✅ 连接成功 - 响应码: $responseCode")
            
            if (responseCode == 200) {
                val response = urlConnection.inputStream.bufferedReader().use {
                    it.readText()
                }
                Log.d(TAG, "响应内容: ${response.take(100)}...")
            }
            
        } catch (e: IOException) {
            if (e.message?.contains("CLEARTEXT communication") == true) {
                Log.e(TAG, "❌ 网络安全策略阻止明文通信")
                Log.e(TAG, "   这意味着网络安全配置没有正确生效")
                Log.e(TAG, "   请检查:")
                Log.e(TAG, "   1. AndroidManifest.xml中的networkSecurityConfig配置")
                Log.e(TAG, "   2. network_security_config.xml文件内容")
                Log.e(TAG, "   3. 是否需要重新安装应用")
            } else {
                Log.w(TAG, "⚠️ 连接失败: ${e.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 连接异常: ${e.message}")
        }
    }
    
    /**
     * 显示当前配置
     */
    private fun showCurrentConfiguration() {
        Log.d(TAG, "--- 验证4: 当前配置信息 ---")
        
        Log.d(TAG, "NetworkConfig配置:")
        Log.d(TAG, "  服务器IP: ${NetworkConfig.SERVER_IP}")
        Log.d(TAG, "  服务器端口: ${NetworkConfig.SERVER_PORT}")
        Log.d(TAG, "  使用HTTPS: ${NetworkConfig.USE_HTTPS}")
        Log.d(TAG, "  基础URL: ${NetworkConfig.BASE_URL}")
        Log.d(TAG, "  活动端点: ${NetworkConfig.ACTIVITY_ENDPOINT}")
        
        // 验证IP地址格式
        val isValidIp = NetworkConfig.isValidIpAddress(NetworkConfig.SERVER_IP)
        Log.d(TAG, "  IP地址格式: ${if (isValidIp) "✅ 有效" else "❌ 无效"}")
        
        if (!isValidIp) {
            Log.e(TAG, "⚠️ 请在NetworkConfig中设置正确的服务器IP地址")
        }
    }
    
    /**
     * 生成诊断报告
     */
    fun generateDiagnosticReport(): String {
        return buildString {
            appendLine("=== 网络配置诊断报告 ===")
            appendLine("时间: ${java.time.Instant.now()}")
            appendLine()
            
            appendLine("应用信息:")
            appendLine("  包名: ${context.packageName}")
            appendLine("  目标SDK: ${android.os.Build.VERSION.SDK_INT}")
            appendLine()
            
            appendLine("网络配置:")
            appendLine("  服务器IP: ${NetworkConfig.SERVER_IP}")
            appendLine("  服务器端口: ${NetworkConfig.SERVER_PORT}")
            appendLine("  基础URL: ${NetworkConfig.BASE_URL}")
            appendLine()
            
            appendLine("建议的修复步骤:")
            appendLine("1. 清理并重新编译应用")
            appendLine("2. 完全卸载并重新安装应用")
            appendLine("3. 检查服务器是否正在运行")
            appendLine("4. 确认IP地址是否正确")
            appendLine("5. 检查防火墙设置")
            appendLine("========================")
        }
    }
    
    /**
     * 打印诊断报告到日志
     */
    fun printDiagnosticReport() {
        val report = generateDiagnosticReport()
        report.lines().forEach { line ->
            Log.i(TAG, line)
        }
    }
}