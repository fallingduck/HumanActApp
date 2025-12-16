package com.example.humanactivityrec.network

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 网络测试辅助类
 * 用于测试网络连接和服务器可用性
 */
class NetworkTestHelper(private val context: Context) {
    
    companion object {
        private const val TAG = "NetworkTestHelper"
    }
    
    private val networkService = NetworkService(context)
    
    /**
     * 运行完整的网络测试
     */
    fun runNetworkTest() {
        Log.d(TAG, "开始网络连接测试...")
        
        // 测试1: 检查网络可用性
        testNetworkAvailability()
        
        // 测试2: 检查服务器连通性
        testServerConnectivity()
        
        // 测试3: 测试API端点
        testApiEndpoints()
        
        // 测试4: 显示配置信息
        showConfigurationInfo()
    }
    
    /**
     * 测试网络可用性
     */
    private fun testNetworkAvailability() {
        Log.d(TAG, "=== 测试1: 网络可用性 ===")
        val isAvailable = networkService.isNetworkAvailable()
        Log.d(TAG, "网络状态: ${if (isAvailable) "✅ 可用" else "❌ 不可用"}")
        
        if (!isAvailable) {
            Log.w(TAG, "⚠️ 网络不可用，请检查WiFi或移动数据连接")
        }
    }
    
    /**
     * 测试服务器连通性
     */
    private fun testServerConnectivity() {
        Log.d(TAG, "=== 测试2: 服务器连通性 ===")
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val client = OkHttpClient.Builder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .build()
                
                val request = Request.Builder()
                    .url(NetworkConfig.BASE_URL.replace("/api", ""))
                    .get()
                    .build()
                
                Log.d(TAG, "正在连接服务器: ${NetworkConfig.BASE_URL}")
                
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        Log.d(TAG, "✅ 服务器连接成功")
                    } else {
                        Log.w(TAG, "⚠️ 服务器响应异常: ${response.code}")
                    }
                }
            } catch (e: IOException) {
                Log.e(TAG, "❌ 服务器连接失败: ${e.message}")
                Log.e(TAG, "请检查:")
                Log.e(TAG, "1. 服务器IP地址是否正确: ${NetworkConfig.SERVER_IP}")
                Log.e(TAG, "2. 服务器是否正在运行")
                Log.e(TAG, "3. 防火墙设置")
                Log.e(TAG, "4. Android设备和服务器是否在同一网络")
            }
        }
    }
    
    /**
     * 测试API端点
     */
    private fun testApiEndpoints() {
        Log.d(TAG, "=== 测试3: API端点测试 ===")
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 测试获取最新数据端点
                testLatestDataEndpoint()
                
                // 测试统计数据端点
                testStatsEndpoint()
                
            } catch (e: Exception) {
                Log.e(TAG, "❌ API端点测试失败: ${e.message}")
            }
        }
    }
    
    /**
     * 测试获取最新数据端点
     */
    private suspend fun testLatestDataEndpoint() {
        try {
            val client = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .build()
            
            val request = Request.Builder()
                .url("${NetworkConfig.LATEST_DATA_ENDPOINT}?limit=1")
                .get()
                .build()
            
            Log.d(TAG, "测试端点: ${NetworkConfig.LATEST_DATA_ENDPOINT}")
            
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string()
                
                if (response.isSuccessful && responseBody != null) {
                    Log.d(TAG, "✅ 最新数据端点正常")
                    Log.d(TAG, "响应数据: $responseBody")
                } else {
                    Log.w(TAG, "⚠️ 最新数据端点异常: ${response.code}")
                    Log.w(TAG, "响应内容: $responseBody")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 最新数据端点测试失败: ${e.message}")
        }
    }
    
    /**
     * 测试统计数据端点
     */
    private suspend fun testStatsEndpoint() {
        try {
            val client = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .build()
            
            val request = Request.Builder()
                .url(NetworkConfig.STATS_ENDPOINT)
                .get()
                .build()
            
            Log.d(TAG, "测试端点: ${NetworkConfig.STATS_ENDPOINT}")
            
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string()
                
                if (response.isSuccessful && responseBody != null) {
                    Log.d(TAG, "✅ 统计数据端点正常")
                    Log.d(TAG, "响应数据: $responseBody")
                } else {
                    Log.w(TAG, "⚠️ 统计数据端点异常: ${response.code}")
                    Log.w(TAG, "响应内容: $responseBody")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 统计数据端点测试失败: ${e.message}")
        }
    }
    
    /**
     * 显示配置信息
     */
    private fun showConfigurationInfo() {
        Log.d(TAG, "=== 测试4: 配置信息 ===")
        Log.d(TAG, NetworkConfig.getConfigInfo())
        
        // 验证IP地址格式
        val isValidIp = NetworkConfig.isValidIpAddress(NetworkConfig.SERVER_IP)
        Log.d(TAG, "IP地址格式: ${if (isValidIp) "✅ 有效" else "❌ 无效"}")
        
        if (!isValidIp) {
            Log.e(TAG, "⚠️ 请在NetworkConfig中设置正确的服务器IP地址")
        }
    }
    
    /**
     * 发送测试数据
     */
    fun sendTestData() {
        Log.d(TAG, "=== 发送测试数据 ===")
        
        val testActivityData = ActivityData(
            deviceId = "test_device_${System.currentTimeMillis()}",
            timestamp = java.time.Instant.now().toString(),
            activity = "步行",
            confidence = 0.85f,
            isActive = true,
            sensorDataSummary = SensorDataSummary(
                accelMagnitude = 9.8f,
                gyroMagnitude = 0.2f,
                dataPoints = 120
            ),
            batteryLevel = 85
        )
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val result = networkService.sendActivityData(testActivityData)
                
                result.fold(
                    onSuccess = { response ->
                        Log.d(TAG, "✅ 测试数据发送成功")
                        Log.d(TAG, "服务器响应: ${response.message}")
                    },
                    onFailure = { error ->
                        Log.e(TAG, "❌ 测试数据发送失败: ${error.message}")
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "❌ 测试数据发送异常: ${e.message}")
            }
        }
    }
}