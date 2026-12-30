package com.citywalk.app.domain

import com.citywalk.app.data.local.MotionWindowEntity
import com.citywalk.app.data.local.TrackPointEntity
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Derived replay metadata. Neither a candidate nor a display transfer changes raw track points. */
data class StayCandidate(val startSequence: Long, val endSequence: Long,
                         val anchorSequence: Long, val confirmed: Boolean, val reason: String)
data class DisplayTransfer(val fromSequence: Long, val toSequence: Long,
                           val straightLineMeters: Double, val reason: String)

internal data class C2Replay(val edges: List<ReplayEdge>, val stays: List<StayCandidate>,
                             val transfers: List<DisplayTransfer>)

/** Sensor-led pedestrian replay. Position transfers are a separate, zero-distance display layer. */
internal object TrackReplayC2 {
    private const val SECOND = 1_000_000_000L
    private const val MIN_WINDOW_COVERAGE = 0.8
    private const val LOW_STD = 0.25
    private const val HIGH_STD = 0.8

    private data class Evidence(val valid: Int = 0, val low: Int = 0, val high: Int = 0,
                                val steps: Int = 0, val steppedWindows: Int = 0,
                                val stepsKnown: Boolean = false) {
        val sufficient get() = valid >= 4
        fun stillCompatible(hasSteps: Boolean) = sufficient && low >= 3 && high <= 1 &&
            (!hasSteps || stepsKnown && steps == 0)
        fun stillConfirmed(hasSteps: Boolean) = sufficient && low >= (if (hasSteps) 4 else 5) &&
            (!hasSteps || stepsKnown && steps == 0)
        val walking get() = stepsKnown && steps >= 6 && steppedWindows >= 2
    }

    fun process(points: List<TrackPointEntity>, windows: List<MotionWindowEntity>,
                baseline: List<ReplayEdge>, completeness: SensorCompleteness,
                segmentReasons: Map<String, String>, movement: Set<Long> = emptySet(),
                resets: Set<Long> = emptySet()): C2Replay {
        val byEpoch = windows.groupBy { it.captureEpochId }.mapValues { (_, rows) -> rows.sortedBy { it.endElapsedNs } }
        val evidence = points.map { p -> summarize(byEpoch[p.captureEpochId].orEmpty(), p.elapsedRealtimeNanos) }
        val withSteps = completeness == SensorCompleteness.WINDOWS_WITH_STEPS
        val result = baseline.toMutableList()
        val candidates = mutableListOf<StayCandidate>()
        var candidateStart = -1
        var candidateSince = 0L
        var anchorSequence = 0L
        var staying = false
        var lastKnown = 0L
        var previousAccepted: TrackPointEntity? = null
        var previousRegressed = false

        fun finishCandidate(end: Int) {
            if (candidateStart >= 0 && end >= candidateStart)
                candidates += StayCandidate(points[candidateStart].sequence, points[end].sequence,
                    anchorSequence, staying, if (staying) "confirmed_low_motion" else "unconfirmed_low_motion")
            candidateStart = -1
            staying = false
        }

        for (i in points.indices) {
            val p = points[i]
            if (!p.acceptedForDistance) continue
            val base = baseline[i]
            val before = previousAccepted
            previousAccepted = p
            val e = evidence[i]
            if (e.sufficient) lastKnown = p.elapsedRealtimeNanos
            val regression = before != null && before.captureEpochId != null &&
                before.captureEpochId == p.captureEpochId && p.elapsedRealtimeNanos <= before.elapsedRealtimeNanos
            val restart = before != null && before.trackSegmentId != p.trackSegmentId &&
                segmentReasons[p.trackSegmentId] in setOf("resume", "service_restart")
            val newEpoch = before != null && before.captureEpochId != p.captureEpochId
            if (regression || restart || newEpoch || p.sequence in resets) {
                finishCandidate(i - 1)
                lastKnown = if (e.sufficient) p.elapsedRealtimeNanos else 0L
                previousRegressed = regression
                if (regression) result[i] = base.copy(action = EdgeAction.BREAK, fromSequence = null,
                    meters = 0.0, reason = "gps_elapsed_regression")
                continue
            }
            if (previousRegressed) {
                previousRegressed = false
                result[i] = base.copy(action = EdgeAction.BREAK, fromSequence = null,
                    meters = 0.0, reason = "post_regression_new_fragment")
                continue
            }

            // Only C3 supplies independently confirmed motion. A zero step count can coexist with travel.
            if (p.sequence in movement) {
                finishCandidate(i - 1)
                continue
            }
            val walking = e.walking || (!withSteps && e.sufficient && e.high >= 4 && e.low <= 1)
            val stillCompatible = e.stillCompatible(withSteps)
            val stillConfirmed = e.stillConfirmed(withSteps)
            if (staying) {
                if (walking || lastKnown > 0 && p.elapsedRealtimeNanos - lastKnown > 60 * SECOND) {
                    finishCandidate(i - 1)
                    result[i] = base.copy(action = EdgeAction.SUPPRESS_RECOVERY, fromSequence = null,
                        meters = 0.0, reason = if (e.walking) "steps_confirmed_new_fragment"
                            else if (walking) "sustained_acceleration_new_fragment" else "motion_coverage_lost")
                } else if (base.action == EdgeAction.KEEP) {
                    result[i] = base.copy(action = EdgeAction.SUPPRESS_STAY, meters = 0.0,
                        reason = "confirmed_sensor_stay")
                }
                continue
            }

            if (stillCompatible && !walking) {
                if (candidateStart < 0) {
                    candidateStart = i
                    candidateSince = p.elapsedRealtimeNanos
                    anchorSequence = if (base.action == EdgeAction.KEEP && before != null) before.sequence else p.sequence
                }
                if (stillConfirmed && p.elapsedRealtimeNanos - candidateSince >= 20 * SECOND) {
                    staying = true
                    while (candidateStart > 0 && baseline[candidateStart].action == EdgeAction.KEEP) {
                        val previous = points[candidateStart - 1]
                        val current = points[candidateStart]
                        val prior = evidence[candidateStart - 1]
                        if (previous.trackSegmentId != current.trackSegmentId ||
                            previous.sequence in movement || current.sequence in movement ||
                            previous.captureEpochId != current.captureEpochId ||
                            p.elapsedRealtimeNanos - previous.elapsedRealtimeNanos > 60 * SECOND ||
                            prior.valid == 0 || prior.low != prior.valid || prior.high > 0 ||
                            (withSteps && (!prior.stepsKnown || prior.steps > 0))) break
                        candidateStart--
                    }
                    anchorSequence = if (baseline[candidateStart].action == EdgeAction.KEEP && candidateStart > 0)
                        points[candidateStart - 1].sequence else points[candidateStart].sequence
                    for (j in candidateStart..i) if (baseline[j].action == EdgeAction.KEEP)
                        result[j] = baseline[j].copy(action = EdgeAction.SUPPRESS_STAY, meters = 0.0,
                            reason = "retroactive_sensor_stay")
                }
            } else if (candidateStart >= 0) {
                finishCandidate(i - 1)
            }
        }
        finishCandidate(points.lastIndex)
        suppressIsolatedSpikes(points, result, evidence, withSteps, movement)
        return C2Replay(result, candidates, displayTransfers(points, result, candidates, segmentReasons))
    }

    private fun summarize(windows: List<MotionWindowEntity>, at: Long): Evidence {
        if (windows.isEmpty() || at <= 0) return Evidence()
        var index = windows.binarySearchBy(at) { it.endElapsedNs }
        if (index < 0) index = -index - 2
        else while (index + 1 < windows.size && windows[index + 1].endElapsedNs <= at) index++
        var valid = 0; var low = 0; var high = 0; var steps = 0; var stepped = 0; var known = true
        while (index >= 0 && windows[index].endElapsedNs > at - 30 * SECOND) {
            val w = windows[index--]
            if (w.endElapsedNs > at || w.partial || w.gapFlag ||
                (w.coverage ?: 0.0) < MIN_WINDOW_COVERAGE || w.magnitudeStd == null) continue
            valid++
            if (w.magnitudeStd < LOW_STD) low++
            if (w.magnitudeStd >= HIGH_STD) high++
            if (w.stepAvailability != "REGISTERED" || w.stepCount == null) known = false
            else { steps += w.stepCount; if (w.stepCount > 0) stepped++ }
        }
        return Evidence(valid, low, high, steps, stepped, valid > 0 && known)
    }

    private fun suppressIsolatedSpikes(points: List<TrackPointEntity>,
                                       result: MutableList<ReplayEdge>, evidence: List<Evidence>,
                                       withSteps: Boolean, movement: Set<Long>) {
        val indexBySequence = points.indices.associateBy { points[it].sequence }
        for (i in points.indices) {
            val incoming = result[i]
            if (incoming.action != EdgeAction.KEEP || incoming.fromSequence == null) continue
            val fromIndex = indexBySequence[incoming.fromSequence] ?: continue
            val nextIndex = (i + 1 until points.size).firstOrNull {
                result[it].action == EdgeAction.KEEP && result[it].fromSequence == points[i].sequence
            } ?: continue
            val outgoing = result[nextIndex]
            if (incoming.sequence in movement || outgoing.sequence in movement) continue
            val before = points[fromIndex]; val current = points[i]; val after = points[nextIndex]
            if (before.trackSegmentId != after.trackSegmentId ||
                before.captureEpochId != after.captureEpochId ||
                after.elapsedRealtimeNanos - before.elapsedRealtimeNanos !in 1L..30 * SECOND ||
                !evidence[i].stillCompatible(withSteps) ||
                !evidence[nextIndex].stillCompatible(withSteps) ||
                (withSteps && (!evidence[i].stepsKnown || evidence[i].walking || evidence[nextIndex].walking))) continue
            val direct = distance(before, after)
            val detour = incoming.meters + outgoing.meters
            if (detour - direct < 25.0 || direct > detour * 0.4) continue
            result[i] = incoming.copy(action = EdgeAction.SUPPRESS_RECOVERY, meters = 0.0,
                reason = "isolated_gps_spike")
            result[nextIndex] = outgoing.copy(fromSequence = before.sequence, meters = direct,
                reason = "spike_rejoined_trusted_points")
        }
    }

    private fun displayTransfers(points: List<TrackPointEntity>, edges: List<ReplayEdge>,
                                 stays: List<StayCandidate>, reasons: Map<String, String>): List<DisplayTransfer> {
        if (reasons.isEmpty()) return emptyList()
        val suppressed = stays.filter { it.confirmed }.flatMap { stay ->
            (stay.startSequence..stay.endSequence).toList()
        }.toSet()
        val trusted = mutableSetOf<Long>()
        for (edge in edges) if (edge.action == EdgeAction.KEEP && edge.fromSequence != null) {
            trusted += edge.sequence
            trusted += edge.fromSequence
        }
        val segmentIds = points.map { it.trackSegmentId }.distinct()
        val acceptedBySegment = points.filter { it.acceptedForDistance }.groupBy { it.trackSegmentId }
        fun endpointTrusted(p: TrackPointEntity) = p.sequence in trusted && p.sequence !in suppressed &&
            p.accuracyMeters != null && p.accuracyMeters <= 10f
        val transfers = mutableListOf<DisplayTransfer>()
        var previousIndex = -1
        for (index in segmentIds.indices) {
            val currentPoints = acceptedBySegment[segmentIds[index]].orEmpty()
            if (currentPoints.isEmpty()) continue
            if (previousIndex < 0) { previousIndex = index; continue }
            val precedingPoints = acceptedBySegment[segmentIds[previousIndex]].orEmpty()
            val start = precedingPoints.last(); val end = currentPoints.first()
            val gapReasons = segmentIds.subList(previousIndex + 1, index + 1).map { reasons[it] }
            previousIndex = index
            if (gapReasons.isEmpty() || gapReasons.any { it != "location_gap" && it != "accepted_point_gap" }) continue
            if (!endpointTrusted(start) || !endpointTrusted(end)) continue
            if (end.receivedAt - start.receivedAt < 60_000) continue
            val gapMeters = distance(start, end)
            val threshold = max(100.0, 4.0 * ((start.accuracyMeters ?: 15f) + (end.accuracyMeters ?: 15f)))
            if (gapMeters <= threshold) continue
            transfers += DisplayTransfer(start.sequence, end.sequence, gapMeters, "gps_gap_spatial_transfer")
        }
        return transfers
    }

    internal fun distance(a: TrackPointEntity, b: TrackPointEntity): Double {
        val lat = Math.toRadians(b.latitude - a.latitude)
        val lon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(lat / 2).pow(2) + cos(Math.toRadians(a.latitude)) *
            cos(Math.toRadians(b.latitude)) * sin(lon / 2).pow(2)
        return 6_371_000.0 * 2 * atan2(sqrt(h), sqrt((1 - h).coerceAtLeast(0.0)))
    }
}
