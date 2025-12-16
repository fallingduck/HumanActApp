package com.example.humanactivityrec.network

import com.google.gson.annotations.SerializedName

data class ActivityData(
    @SerializedName("deviceId")
    val deviceId: String,

    @SerializedName("timestamp")
    val timestamp: String,

    @SerializedName("activity")
    val activity: String,

    @SerializedName("confidence")
    val confidence: Float,

    @SerializedName("isActive")
    val isActive: Boolean,

    @SerializedName("sensorDataSummary")
    val sensorDataSummary: SensorDataSummary,

    @SerializedName("location")
    val location: LocationData? = null,

    @SerializedName("batteryLevel")
    val batteryLevel: Int? = null
)

data class SensorDataSummary(
    @SerializedName("accelMagnitude")
    val accelMagnitude: Float,

    @SerializedName("gyroMagnitude")
    val gyroMagnitude: Float,

    @SerializedName("dataPoints")
    val dataPoints: Int
)

data class LocationData(
    @SerializedName("latitude")
    val latitude: Double?,

    @SerializedName("longitude")
    val longitude: Double?
)

data class ApiResponse(
    @SerializedName("success")
    val success: Boolean,

    @SerializedName("message")
    val message: String,

    @SerializedName("dataId")
    val dataId: String? = null,

    @SerializedName("timestamp")
    val timestamp: String? = null
)