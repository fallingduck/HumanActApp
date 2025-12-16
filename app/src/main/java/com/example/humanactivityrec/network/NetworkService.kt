package com.example.humanactivityrec.network

import android.content.Context
import android.util.Log
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.logging.HttpLoggingInterceptor
import java.io.IOException
import java.util.concurrent.TimeUnit

class NetworkService(private val context: Context) {

    companion object {
        private const val TAG = "NetworkService"
        
        // 使用NetworkConfig统一管理配置
        private val BASE_URL = NetworkConfig.BASE_URL
        private val ACTIVITY_ENDPOINT = NetworkConfig.ACTIVITY_ENDPOINT
        
        // 调试信息
        init {
            Log.d(TAG, NetworkConfig.getConfigInfo())
        }
    }

    private val gson = Gson()
    private val client: OkHttpClient

    init {
        val loggingInterceptor = HttpLoggingInterceptor { message ->
            Log.d(TAG, message)
        }.apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        client = OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(NetworkConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun sendActivityData(activityData: ActivityData): Result<ApiResponse> = withContext(Dispatchers.IO) {
        try {
            val json = gson.toJson(activityData)
            val requestBody = json.toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url(ACTIVITY_ENDPOINT)
                .post(requestBody)
                .addHeader("Content-Type", "application/json")
                .addHeader("User-Agent", "HumanActivityRec-Android/1.0")
                .build()

            Log.d(TAG, "发送活动数据: $json")

            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string()
                Log.d(TAG, "服务器响应: $responseBody")

                if (response.isSuccessful && responseBody != null) {
                    val apiResponse = gson.fromJson(responseBody, ApiResponse::class.java)
                    Result.success(apiResponse)
                } else {
                    val error = "HTTP ${response.code}: ${response.message}"
                    Log.e(TAG, "请求失败: $error")
                    Result.failure(IOException(error))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "网络请求异常", e)
            Result.failure(e)
        }
    }

    fun isNetworkAvailable(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as android.net.ConnectivityManager
        val activeNetwork = connectivityManager.activeNetworkInfo
        return activeNetwork?.isConnectedOrConnecting == true
    }
}