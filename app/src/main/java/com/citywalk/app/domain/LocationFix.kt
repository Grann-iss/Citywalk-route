package com.citywalk.app.domain

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val source: String,
    val accuracyMeters: Float?,
    val speedMetersPerSecond: Float?,
    val altitudeMeters: Double?,
    val recordedAt: Long,
    val receivedAt: Long,
    val elapsedRealtimeNanos: Long,
    val receivedElapsedNanos: Long? = null,
    val speedAccuracyMps: Float? = null,
    val captureEpochId: String? = null,
)
