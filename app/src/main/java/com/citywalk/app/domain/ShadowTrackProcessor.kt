package com.citywalk.app.domain

import com.citywalk.app.data.local.TrackPointEntity
import kotlin.math.*

enum class ShadowAction { BASELINE_REJECTED, KEEP, HARD_BREAK, REVIEW_TIME, SUPPRESS_EDGE_CANDIDATE }

data class ShadowDecision(
    val sequence: Long,
    val trackSegmentId: String,
    val baselineAccepted: Boolean,
    val baselineDistanceMeters: Double,
    val motionEvidence: MotionEvidence,
    val areaStayCandidate: Boolean,
    val action: ShadowAction,
    val shadowEdgeKept: Boolean,
    val shadowDistanceMeters: Double,
    val reason: String,
    val algorithmVersion: Int = 1,
)

/** P3 shadow output. It never updates TrackPoint, TrackSegment, distance, or the map. */
object ShadowTrackProcessor {
    private const val STAY_LOOKBACK_MS = 120_000L
    private const val STAY_MIN_MS = 60_000L
    private const val STAY_RADIUS_M = 35.0

    fun process(points: List<TrackPointEntity>, states: List<MotionStateInterval>): List<ShadowDecision> {
        val sorted = points.sortedBy { it.sequence }
        val byEpoch = states.groupBy { it.captureEpochId }
        var previousRaw: TrackPointEntity? = null
        var previousAccepted: TrackPointEntity? = null
        val recent = ArrayDeque<TrackPointEntity>()
        return sorted.map { point ->
            val motion = point.captureEpochId?.let { byEpoch[it] }
                ?.firstOrNull { point.elapsedRealtimeNanos >= it.startElapsedNs &&
                    point.elapsedRealtimeNanos < it.endElapsedNs }?.evidence ?: MotionEvidence.UNKNOWN
            val regression = elapsedRegressionNs(previousRaw?.captureEpochId, previousRaw?.elapsedRealtimeNanos,
                point.captureEpochId, point.elapsedRealtimeNanos) != null
            val before = previousAccepted
            val hardBreak = point.acceptedForDistance && before != null &&
                (before.trackSegmentId != point.trackSegmentId ||
                 point.recordedAt - before.recordedAt !in 1L..TrackQualityPolicy.ACCEPTED_POINT_GAP_MS)
            if (hardBreak) recent.clear()
            if (point.acceptedForDistance) {
                while (recent.isNotEmpty() && point.recordedAt - recent.first().recordedAt > STAY_LOOKBACK_MS)
                    recent.removeFirst()
                recent.addLast(point)
            }
            val stay = point.acceptedForDistance && recent.size >= 2 &&
                point.recordedAt - recent.first().recordedAt >= STAY_MIN_MS &&
                recent.all { it.trackSegmentId == point.trackSegmentId &&
                    distanceMeters(it.latitude, it.longitude, point.latitude, point.longitude) <= STAY_RADIUS_M }
            val edgeMeters = if (before != null && !hardBreak && point.acceptedForDistance)
                distanceMeters(before.latitude, before.longitude, point.latitude, point.longitude) else 0.0
            val driftCandidate = stay && motion == MotionEvidence.LOW_DEVICE_MOTION &&
                point.speedMetersPerSecond != null && point.speedMetersPerSecond <= 0.5f &&
                edgeMeters > maxOf(5.0, point.accuracyMeters?.toDouble() ?: 0.0,
                    before?.accuracyMeters?.toDouble() ?: 0.0)
            val action = when {
                !point.acceptedForDistance -> ShadowAction.BASELINE_REJECTED
                hardBreak -> ShadowAction.HARD_BREAK
                regression -> ShadowAction.REVIEW_TIME
                driftCandidate -> ShadowAction.SUPPRESS_EDGE_CANDIDATE
                else -> ShadowAction.KEEP
            }
            val shadowEdgeKept = (action == ShadowAction.KEEP || action == ShadowAction.REVIEW_TIME) &&
                point.distanceFromPreviousMeters > 0.0
            val reason = when (action) {
                ShadowAction.BASELINE_REJECTED -> point.rejectionReason ?: "baseline_rejected"
                ShadowAction.HARD_BREAK -> "baseline_segment_boundary"
                ShadowAction.REVIEW_TIME -> "gps_elapsed_timestamp_regressed"
                ShadowAction.SUPPRESS_EDGE_CANDIDATE -> "low_motion_stay_gps_displacement"
                ShadowAction.KEEP -> if (stay) "bounded_area_stay_candidate" else "baseline_kept"
            }
            if (point.acceptedForDistance) previousAccepted = point
            previousRaw = point
            ShadowDecision(point.sequence, point.trackSegmentId, point.acceptedForDistance,
                point.distanceFromPreviousMeters, motion, stay, action, shadowEdgeKept,
                if (shadowEdgeKept) point.distanceFromPreviousMeters else 0.0, reason)
        }
    }

    private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 6_371_000.0 * 2 * atan2(sqrt(a), sqrt((1 - a).coerceAtLeast(0.0)))
    }
}
