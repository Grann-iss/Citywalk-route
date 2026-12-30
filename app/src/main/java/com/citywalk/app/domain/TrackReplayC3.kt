package com.citywalk.app.domain

import com.citywalk.app.data.local.MotionWindowEntity
import com.citywalk.app.data.local.TrackPointEntity
import kotlin.math.abs
import kotlin.math.max

/** Offline only. Sequence is the observation order; distances and continuity are rebuilt from GPS. */
internal object TrackReplayC3 {
    private const val FAST = TrackQualityPolicy.MAX_DERIVED_SPEED_METERS_PER_SECOND
    private const val NS = 1_000_000_000L

    private data class Leg(val a: TrackPointEntity, val b: TrackPointEntity, val meters: Double) {
        val seconds = (b.elapsedRealtimeNanos - a.elapsedRealtimeNanos) / 1e9
        val speed = meters / seconds
        val fast = speed > FAST
        private val v0 = a.speedMetersPerSecond?.toDouble() ?: -1.0
        private val v1 = b.speedMetersPerSecond?.toDouble() ?: -1.0
        private val uncertainty = max(a.speedAccuracyMps ?: 3f, b.speedAccuracyMps ?: 3f).toDouble()
        // Reported speed is instantaneous. Allow for acceleration during the sampling interval.
        val consistent = seconds in 1.0..10.0 && v0 >= 0 && v1 >= 0 &&
            uncertainty in 0.0..10.0 && abs(v1 - v0) <= 4.0 * seconds &&
            abs(speed - (v0 + v1) / 2) <= max(3.0, uncertainty.coerceAtMost(6.0) + 0.2 * speed)
        val moving = consistent && speed >= 1.0 && max(v0, v1) >= 1.0 &&
            (!fast || max(v0, v1) >= FAST)
        val stopped = v0 in 0.0..0.5 && v1 in 0.0..0.5 && speed <= 1.0
        val strong = moving && speed >= 4 && max(v0, v1) >= 5
        val slowProgress = moving && !fast && v0 >= 1 && v1 >= 1 &&
            uncertainty <= 3 && abs(speed - (v0 + v1) / 2) <= 1.5
    }

    private fun invalid(p: TrackPointEntity): String? = when {
        p.sourceType != "gps" -> "network_source"
        p.latitude !in -90.0..90.0 || p.longitude !in -180.0..180.0 -> "invalid_coordinate"
        p.accuracyMeters == null || p.accuracyMeters !in 0f..TrackQualityPolicy.MAX_GPS_ACCURACY_METERS -> "low_accuracy"
        p.recordedAt > p.receivedAt + 5000 || p.elapsedRealtimeNanos <= 0 -> "invalid_time"
        // The original active-session start is not present in every legacy export.
        p.rejectionReason == "stale_time" -> "stale_time"
        else -> null
    }

    /** Three consecutive displacements with sustained progress. Short queues may contain just
     * one fast leg. Two slow legs also qualify near a confirmed run, never across a break. */
    private fun classify(legs: List<Leg>, movement: MutableSet<Long>, idle: MutableSet<Long>) {
        val confirmed = BooleanArray(legs.size)
        for (i in 2 until legs.size) {
            val group = legs.subList(i - 2, i + 1)
            if (!group.all { it.moving } || group.count { it.strong } < 2) continue
            if (group.zipWithNext().any { (l, r) ->
                    abs(l.speed - r.speed) > 4 * (l.seconds + r.seconds) / 2 ||
                    TrackReplayC2.distance(l.a, r.b) < (l.meters + r.meters) * 0.55
                }) continue
            if (TrackReplayC2.distance(group.first().a, group.last().b) < group.sumOf { it.meters } * 0.60) continue
            for (j in i - 2..i) confirmed[j] = true
        }
        // A queue can crawl for the whole trip. Require net progress well beyond position noise.
        for (i in 4 until legs.size) {
            val group = legs.subList(i - 4, i + 1)
            if (!group.all { it.slowProgress }) continue
            val first = group.first().a
            val last = group.last().b
            val displacement = TrackReplayC2.distance(first, last)
            val noise = 2.0 * (first.accuracyMeters!! + last.accuracyMeters!!)
            if (displacement >= max(40.0, noise) && displacement >= group.sumOf { it.meters } * 0.85)
                for (j in i - 4..i) confirmed[j] = true
        }
        // Context persists through short red lights. It cannot promote an isolated high-speed fix.
        val near = BooleanArray(legs.size)
        for (order in listOf(legs.indices, legs.indices.reversed())) {
            var last: Long? = null
            for (i in order) {
                val t = legs[i].b.elapsedRealtimeNanos
                if (confirmed[i]) last = t
                if (last != null && abs(t - last) <= 90 * NS) near[i] = true
            }
        }
        for ((i, leg) in legs.withIndex()) {
            if (!near[i]) continue
            if (leg.stopped) idle += leg.b.sequence
            val creep = !leg.fast && leg.moving && listOfNotNull(legs.getOrNull(i-1), legs.getOrNull(i+1))
                .any { other -> other.moving && (if (other.a == leg.b)
                    TrackReplayC2.distance(leg.a, other.b) else TrackReplayC2.distance(other.a, leg.b)) >=
                    (leg.meters + other.meters) * 0.65 }
            if (confirmed[i] || creep) movement += leg.b.sequence
        }
    }

    fun run(points: List<TrackPointEntity>, windows: List<MotionWindowEntity>,
            completeness: SensorCompleteness, reasons: Map<String, String>): ReplayResult {
        val movement = mutableSetOf<Long>()
        val idle = mutableSetOf<Long>()
        val resets = mutableSetOf<Long>()
        val chain = mutableListOf<Leg>()
        fun flush() { classify(chain, movement, idle); chain.clear() }
        val legs = mutableMapOf<Long, Leg>()
        val errors = mutableMapOf<Long, String>()
        var previous: TrackPointEntity? = null
        var hardBoundary = false
        var segment: String? = null
        var lastTime = Long.MIN_VALUE
        var epoch: String? = null
        for (p in points) {
            if (segment != p.trackSegmentId && segment != null && reasons[p.trackSegmentId] != "accepted_point_gap") {
                flush()
                previous = null
                if (reasons[p.trackSegmentId] != "location_gap") hardBoundary = true
            }
            segment = p.trackSegmentId
            if (p.captureEpochId != epoch) {
                flush()
                epoch = p.captureEpochId
                lastTime = Long.MIN_VALUE
                previous = null
                hardBoundary = true
            }
            val error = invalid(p)
            if (error != null) { errors[p.sequence] = error; continue }
            if (p.elapsedRealtimeNanos <= lastTime) {
                errors[p.sequence] = "gps_elapsed_regression"
                flush()
                previous = null
                hardBoundary = true
                continue
            }
            lastTime = p.elapsedRealtimeNanos
            val a = previous
            previous = p
            if (hardBoundary) { resets += p.sequence; hardBoundary = false }
            if (a == null) continue
            val leg = Leg(a, p, TrackReplayC2.distance(a, p))
            if (leg.seconds > 30 || p.recordedAt - a.recordedAt !in 1L..30_000L ||
                p.receivedAt - a.receivedAt !in 0L..60_000L) {
                flush()
                continue
            }
            legs[p.sequence] = leg
            chain += leg
        }
        flush()
        val derived = points.map { p ->
            p.copy(acceptedForDistance = p.sequence !in errors, rejectionReason = errors[p.sequence])
        }
        val rebuilt = derived.map { p ->
            val leg = legs[p.sequence]
            val error = errors[p.sequence]
            when {
                error != null -> ReplayEdge(p.sequence, null, EdgeAction.REJECTED, 0.0, error)
                leg == null -> ReplayEdge(p.sequence, null, EdgeAction.BREAK, 0.0, "new_fragment")
                leg.fast && p.sequence !in movement ->
                    ReplayEdge(p.sequence, null, EdgeAction.BREAK, 0.0, "unconfirmed_fast_displacement")
                p.sequence in idle -> ReplayEdge(p.sequence, null, EdgeAction.SUPPRESS_STAY, 0.0, "short_stop")
                else -> ReplayEdge(p.sequence, leg.a.sequence, EdgeAction.KEEP, leg.meters, when {
                    leg.fast -> "continuous_fast_motion"
                    p.sequence in movement -> "continuous_motion"
                    else -> "gps_continuity"
                })
            }
        }
        val result = TrackReplayC2.process(derived, windows, rebuilt, completeness, reasons, movement, resets)
        val transfers = result.transfers.filter { transfer ->
            resets.none { it > transfer.fromSequence && it <= transfer.toSequence }
        }
        return ReplayResult(ReplayAlgorithm.C3, result.edges, completeness, 4, result.stays, transfers)
    }
}
