package com.citywalk.app.feature.record

import com.citywalk.app.data.local.RouteEntity
import com.citywalk.app.data.local.TrackPointEntity

internal const val LOCATION_TIMEOUT_MS = 30_000L
private val timeoutSeconds get() = LOCATION_TIMEOUT_MS / 1_000

internal data class LocationStatus(val code: String, val message: String, val canRetry: Boolean)

internal fun locationStatus(route: RouteEntity, points: List<TrackPointEntity>, now: Long): LocationStatus {
    route.lastError?.let { return LocationStatus("error", it, true) }
    val recent = points.asReversed()
    val gps = recent.firstOrNull { it.sourceType == "gps" }
    val accepted = recent.firstOrNull { it.acceptedForDistance }
    val rawAt = route.lastReceivedAt
    if (rawAt == null) return if (now - (route.activeSince ?: now) > LOCATION_TIMEOUT_MS)
        LocationStatus("raw_timeout", "尚未收到定位回调，请检查权限和系统定位", true)
    else LocationStatus("waiting", "等待首个定位点", false)
    if (now - rawAt > LOCATION_TIMEOUT_MS)
        return LocationStatus("raw_timeout", "定位回调超过 $timeoutSeconds 秒未更新", true)
    if (gps == null || gps.receivedAt < (route.activeSince ?: route.startedAt) ||
        now - gps.receivedAt > LOCATION_TIMEOUT_MS)
        return LocationStatus("gps_timeout", "网络定位仍在更新，但 GPS 已超过 $timeoutSeconds 秒未更新", true)
    if (accepted == null || accepted.receivedAt < (route.activeSince ?: route.startedAt) ||
        now - accepted.receivedAt > LOCATION_TIMEOUT_MS) {
        val reason = when (gps.rejectionReason) {
            "low_accuracy" -> "GPS 精度不足"
            "implausible_speed" -> "GPS 点位跳变"
            else -> "GPS 有回调，但没有新的有效轨迹点"
        }
        return LocationStatus("poor_quality", "$reason，轨迹超过 $timeoutSeconds 秒未更新", true)
    }
    return LocationStatus("healthy", "已保存 ${route.lastSequence} 个原始点 · 最近有效轨迹点正常", false)
}
