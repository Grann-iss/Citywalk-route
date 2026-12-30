package com.citywalk.app.domain

import com.citywalk.app.data.local.MotionWindowEntity
import com.citywalk.app.data.local.TrackPointEntity
import kotlin.math.*

enum class SensorCompleteness { NONE, RAW_ACCEL_ONLY, WINDOWS_NO_STEPS, WINDOWS_WITH_STEPS }
enum class ReplayAlgorithm { A, B, C, C2, C3, LIVE }
enum class EdgeAction { REJECTED, KEEP, BREAK, SUPPRESS_STAY, SUPPRESS_RECOVERY }

data class ReplayEdge(val sequence: Long, val fromSequence: Long?, val action: EdgeAction,
                      val meters: Double, val reason: String)
data class ReplayResult(val algorithm: ReplayAlgorithm, val edges: List<ReplayEdge>,
                        val sensorCompleteness: SensorCompleteness, val version: Int,
                        val stayCandidates: List<StayCandidate> = emptyList(),
                        val displayTransfers: List<DisplayTransfer> = emptyList()) {
    val distanceMeters: Double get() = edges.sumOf { it.meters }
}

/** Full-route deterministic replay. A and B retain their recorded and v1 semantics. */
object TrackReplay {
    fun run(points: List<TrackPointEntity>, windows: List<MotionWindowEntity>,
            completeness: SensorCompleteness, algorithm: ReplayAlgorithm): ReplayResult =
        run(points, windows, completeness, algorithm, emptyMap())

    fun run(points: List<TrackPointEntity>, windows: List<MotionWindowEntity>,
            completeness: SensorCompleteness, algorithm: ReplayAlgorithm,
            segmentReasons: Map<String, String>): ReplayResult {
        val ordered = points.sortedBy { it.sequence }
        if (algorithm == ReplayAlgorithm.LIVE) return LiveTrackFilter.run(ordered, windows, completeness, segmentReasons)
        if (algorithm == ReplayAlgorithm.C3 && completeness != SensorCompleteness.NONE)
            return TrackReplayC3.run(ordered, windows, completeness, segmentReasons)
        val baseline = baseline(ordered)
        if (algorithm == ReplayAlgorithm.A || completeness == SensorCompleteness.NONE)
            return ReplayResult(ReplayAlgorithm.A, baseline, completeness, 1)
        if (algorithm == ReplayAlgorithm.B) {
            val shadow = ShadowTrackProcessor.process(ordered, MotionStateEstimator.estimate(windows))
            return ReplayResult(ReplayAlgorithm.B, shadow.mapIndexed { i, d ->
                val old = baseline[i]
                ReplayEdge(d.sequence, old.fromSequence,
                    when {
                        !d.baselineAccepted -> EdgeAction.REJECTED
                        d.action == ShadowAction.HARD_BREAK -> EdgeAction.BREAK
                        d.action == ShadowAction.KEEP || d.action == ShadowAction.REVIEW_TIME -> EdgeAction.KEEP
                        else -> EdgeAction.SUPPRESS_STAY
                    }, d.shadowDistanceMeters, d.reason)
            }, completeness, 1)
        }
        if (algorithm == ReplayAlgorithm.C)
            return ReplayResult(ReplayAlgorithm.C, optimized(ordered, windows, baseline, completeness), completeness, 2)
        val c2 = TrackReplayC2.process(ordered, windows, baseline, completeness, segmentReasons)
        return ReplayResult(ReplayAlgorithm.C2, c2.edges, completeness, 3, c2.stays, c2.transfers)
    }

    private fun baseline(points: List<TrackPointEntity>): List<ReplayEdge> {
        var previous: TrackPointEntity? = null
        return points.map { p ->
            val before = previous
            if (p.acceptedForDistance) previous = p
            val connected = p.acceptedForDistance && before != null &&
                before.trackSegmentId == p.trackSegmentId &&
                p.recordedAt - before.recordedAt in 1L..TrackQualityPolicy.ACCEPTED_POINT_GAP_MS
            ReplayEdge(p.sequence, if (connected) before!!.sequence else null,
                when { !p.acceptedForDistance -> EdgeAction.REJECTED
                    connected -> EdgeAction.KEEP else -> EdgeAction.BREAK },
                if (connected) p.distanceFromPreviousMeters else 0.0,
                p.rejectionReason ?: if (connected) "baseline_kept" else "segment_boundary")
        }
    }

    private data class MotionSummary(val sufficient: Boolean, val lowFraction: Double,
                                     val steps: Int, val walkingWindows: Int, val movingWindows: Int)

    private fun optimized(points: List<TrackPointEntity>, windows: List<MotionWindowEntity>,
                          baseline: List<ReplayEdge>, completeness: SensorCompleteness): List<ReplayEdge> {
        val byEpoch = windows.groupBy { it.captureEpochId }.mapValues { (_, v) -> v.sortedBy { it.startElapsedNs } }
        val result = baseline.toMutableList()
        var candidateStart = -1
        var candidateSince = 0L
        var staying = false
        var stayAnchor: TrackPointEntity? = null
        var lastAccepted: TrackPointEntity? = null
        var lastMotionKnownNs = 0L
        for (i in points.indices) {
            val p = points[i]
            if (!p.acceptedForDistance) continue
            val base = baseline[i]
            val before = lastAccepted
            lastAccepted = p
            val epochWindows = byEpoch[p.captureEpochId].orEmpty()
            val summary = summarize(epochWindows, p.elapsedRealtimeNanos, 90_000_000_000L)
            if (base.action == EdgeAction.BREAK || before?.captureEpochId != p.captureEpochId) {
                val continuingStay = staying && before?.captureEpochId == p.captureEpochId &&
                    summary.sufficient && summary.lowFraction >= 0.55 && summary.walkingWindows == 0
                candidateStart = -1
                if (!continuingStay) { staying = false; stayAnchor = null; lastMotionKnownNs = 0L }
                continue
            }
            val recovery = summarize(epochWindows, p.elapsedRealtimeNanos, 30_000_000_000L)
            if (summary.sufficient) lastMotionKnownNs = p.elapsedRealtimeNanos
            val hasSteps = completeness == SensorCompleteness.WINDOWS_WITH_STEPS
            val quiet = summary.sufficient && summary.lowFraction >= (if (hasSteps) 0.55 else 0.75) &&
                summary.walkingWindows == 0 && summary.movingWindows <= 2 &&
                (!hasSteps || summary.steps <= 2) &&
                (p.speedMetersPerSecond ?: 0f) <= 0.8f
            val walking = recovery.walkingWindows >= 3 && recovery.steps >= 18
            val coherentGps = stayAnchor?.let { anchor ->
                val meters = distance(anchor, p)
                val fast = points.asSequence().take(i + 1).filter { it.acceptedForDistance &&
                    it.trackSegmentId == p.trackSegmentId &&
                    it.elapsedRealtimeNanos in (p.elapsedRealtimeNanos - 30_000_000_000L)..p.elapsedRealtimeNanos &&
                    (it.speedMetersPerSecond ?: 0f) > 1.2f }.count()
                meters > 150 && fast >= 4 && recovery.movingWindows >= 3
            } ?: false
            if (staying) {
                if (walking || coherentGps ||
                    (lastMotionKnownNs > 0 && p.elapsedRealtimeNanos - lastMotionKnownNs > 60_000_000_000L)) {
                    staying = false; candidateStart = -1; stayAnchor = null
                    result[i] = base.copy(action = EdgeAction.SUPPRESS_RECOVERY, meters = 0.0,
                        reason = "movement_resumed_new_fragment")
                } else {
                    result[i] = base.copy(action = EdgeAction.SUPPRESS_STAY, meters = 0.0,
                        reason = "sustained_low_motion_stay")
                }
                continue
            }
            if (quiet) {
                if (candidateStart < 0) { candidateStart = i; candidateSince = p.elapsedRealtimeNanos; stayAnchor = before }
                if (p.elapsedRealtimeNanos - candidateSince >= 45_000_000_000L) {
                    staying = true
                    var retro = candidateStart
                    while (retro > 0 &&
                        points[retro - 1].trackSegmentId == p.trackSegmentId &&
                        p.elapsedRealtimeNanos - points[retro - 1].elapsedRealtimeNanos <= 1_200_000_000_000L &&
                        baseline[retro].action == EdgeAction.KEEP &&
                        (points[retro - 1].speedMetersPerSecond ?: 0f) <= 0.8f) {
                        val evidence = summarize(epochWindows, points[retro - 1].elapsedRealtimeNanos, 30_000_000_000L)
                        if (evidence.walkingWindows >= 2 && evidence.steps >= 12) break
                        retro--
                    }
                    for (j in retro..i) if (baseline[j].action == EdgeAction.KEEP)
                        result[j] = baseline[j].copy(action = EdgeAction.SUPPRESS_STAY, meters = 0.0,
                            reason = "confirmed_low_motion_stay")
                }
            } else if (summary.sufficient || p.elapsedRealtimeNanos - candidateSince > 30_000_000_000L) {
                candidateStart = -1; stayAnchor = null
            }
        }
        return result
    }

    private fun summarize(windows: List<MotionWindowEntity>, at: Long, lookback: Long): MotionSummary {
        if (windows.isEmpty()) return MotionSummary(false, 0.0, 0, 0, 0)
        val recent = windows.filter { it.endElapsedNs <= at && it.endElapsedNs > at - lookback &&
            !it.partial && (it.coverage ?: 0.0) >= 0.8 && it.magnitudeStd != null }
        val expected = lookback / 5_000_000_000L
        if (recent.size < expected * 0.6) return MotionSummary(false, 0.0, 0, 0, 0)
        return MotionSummary(true, recent.count { it.magnitudeStd!! < 0.25 } / recent.size.toDouble(),
            recent.sumOf { it.stepCount ?: 0 }, recent.count { (it.stepCount ?: 0) >= 3 },
            recent.count { it.magnitudeStd!! >= 0.8 })
    }

    private fun distance(a: TrackPointEntity, b: TrackPointEntity): Double {
        val lat = Math.toRadians(b.latitude - a.latitude)
        val lon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(lat / 2).pow(2) + cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(lon / 2).pow(2)
        return 6_371_000.0 * 2 * atan2(sqrt(h), sqrt((1 - h).coerceAtLeast(0.0)))
    }
}

/** Called only after the full route has been processed, so state survives a time selection. */
fun ReplayResult.slice(points: List<TrackPointEntity>, fromMs: Long, toMs: Long): ReplayResult {
    val selected = points.filter { it.receivedAt in fromMs..toMs }.map { it.sequence }.toSet()
    val first = selected.minOrNull()
    val last = selected.maxOrNull()
    return copy(edges = edges.filter { it.sequence in selected }.map { edge ->
        if (edge.fromSequence != null && edge.fromSequence !in selected)
            edge.copy(action = EdgeAction.BREAK, fromSequence = null, meters = 0.0, reason = "slice_boundary")
        else edge
    }, stayCandidates = if (first == null || last == null) emptyList() else stayCandidates.filter {
        it.endSequence >= first && it.startSequence <= last
    }.map { it.copy(startSequence = maxOf(it.startSequence, first),
        endSequence = minOf(it.endSequence, last)) },
        displayTransfers = displayTransfers.filter { it.fromSequence in selected && it.toSequence in selected })
}
