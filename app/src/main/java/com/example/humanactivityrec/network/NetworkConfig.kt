package com.example.humanactivityrec.network

/**
 * 网络配置类
 * 用于管理服务器地址和网络相关配置
 */
object NetworkConfig {
    
    // 🔧 服务器配置 - 请根据您的实际情况修改这些值
    // Android模拟器使用 10.0.2.2 访问主机，真机使用实际IP地址
    const val SERVER_IP = "10.0.2.2"       // Android模拟器访问主机的特殊地址
    const val SERVER_PORT = "3000"          // 服务器端口
    const val USE_HTTPS = false             // 是否使用HTTPS（开发环境建议使用false）
    
    // 如果在真机上测试，请取消注释并设置正确的IP地址
    // const val SERVER_IP = "192.168.1.100"  // 真机测试时的实际IP地址
    
    // 自动构建的URL
    val BASE_URL: String get() = if (USE_HTTPS) {
        "https://$SERVER_IP:$SERVER_PORT/api"
    } else {
        "http://$SERVER_IP:$SERVER_PORT/api"
    }
    
    val ACTIVITY_ENDPOINT: String get() = "$BASE_URL/activity-recognition"
    val LATEST_DATA_ENDPOINT: String get() = "$BASE_URL/activity-recognition/latest"
    val STATS_ENDPOINT: String get() = "$BASE_URL/activity-recognition/stats"
    
    // 网络请求配置
    const val CONNECT_TIMEOUT_SECONDS = 10L
    const val READ_TIMEOUT_SECONDS = 30L
    const val WRITE_TIMEOUT_SECONDS = 30L
    
    // 重试配置
    const val MAX_RETRY_COUNT = 3
    const val RETRY_DELAY_MS = 1000L
    
    /**
     * 获取当前配置信息
     */
    fun getConfigInfo(): String {
        return buildString {
            appendLine("=== 网络配置信息 ===")
            appendLine("服务器IP: $SERVER_IP")
            appendLine("端口: $SERVER_PORT")
            appendLine("协议: ${if (USE_HTTPS) "HTTPS" else "HTTP"}")
            appendLine("基础URL: $BASE_URL")
            appendLine("活动识别端点: $ACTIVITY_ENDPOINT")
            appendLine("==================")
        }
    }
    
    /**
     * 验证IP地址格式
     */
    fun isValidIpAddress(ip: String): Boolean {
        val ipPattern = "^((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$"
        return ip.matches(ipPattern.toRegex())
    }
    
    /**
     * 更新服务器IP地址
     */
    fun updateServerIp(newIp: String): Boolean {
        return if (isValidIpAddress(newIp)) {
            // 这里可以使用反射或其他方式动态更新配置
            // 目前只是验证，实际更新需要重新编译
            android.util.Log.d("NetworkConfig", "新的IP地址 $newIp 验证通过")
            true
        } else {
            android.util.Log.e("NetworkConfig", "无效的IP地址: $newIp")
            false
        }
    }
}