package com.citywalk.app.diagnostics

import com.citywalk.app.data.local.MotionWindowEntity
import java.util.UUID
import kotlin.math.sqrt

/** Event-time windows. No wall-clock time or Android dependencies enter this reducer. */
class MotionWindows(
    private val routeId: String,
    private val epochId: String,
    private val originNs: Long,
    private val sensorType: Int?,
    private val stepAvailable: Boolean,
    private val requestedHz: Int = 50,
    private val windowNs: Long = 5_000_000_000L,
    private val latenessNs: Long = 2_000_000_000L,
) {
    private data class Stats(var n: Int = 0, var mean: Double = 0.0, var m2: Double = 0.0,
                             var max: Double = 0.0, var steps: Int = 0)
    private val pending = sortedMapOf<Long, Stats>()
    private var nextFinalize = 0L
    var lateEvents: Long = 0
        private set

    fun acceleration(eventNs: Long, receivedNs: Long, x: Float, y: Float, z: Float): List<MotionWindowEntity> {
        if (eventNs >= originNs) {
            val index = (eventNs - originNs) / windowNs
            if (index < nextFinalize) lateEvents++ else {
                val value = sqrt((x * x + y * y + z * z).toDouble())
                val s = pending.getOrPut(index) { Stats() }
                s.n++
                val delta = value - s.mean
                s.mean += delta / s.n
                s.m2 += delta * (value - s.mean)
                if (value > s.max) s.max = value
            }
        } else lateEvents++
        return finalizeBefore(receivedNs - latenessNs)
    }

    fun step(eventNs: Long, receivedNs: Long): List<MotionWindowEntity> {
        if (eventNs >= originNs) {
            val index = (eventNs - originNs) / windowNs
            if (index < nextFinalize) lateEvents++ else pending.getOrPut(index) { Stats() }.steps++
        } else lateEvents++
        return finalizeBefore(receivedNs - latenessNs)
    }

    fun tick(receivedNs: Long): List<MotionWindowEntity> = finalizeBefore(receivedNs - latenessNs)

    fun flush(endNs: Long): List<MotionWindowEntity> {
        val result = mutableListOf<MotionWindowEntity>()
        if (endNs <= originNs) return result
        while (originNs + nextFinalize * windowNs < endNs) {
            val start = originNs + nextFinalize * windowNs
            val end = minOf(start + windowNs, endNs)
            result += make(nextFinalize, end, end < start + windowNs)
            nextFinalize++
        }
        pending.clear()
        return result
    }

    private fun finalizeBefore(watermarkNs: Long): List<MotionWindowEntity> {
        val result = mutableListOf<MotionWindowEntity>()
        while (originNs + (nextFinalize + 1) * windowNs <= watermarkNs) {
            result += make(nextFinalize, originNs + (nextFinalize + 1) * windowNs, false)
            nextFinalize++
        }
        return result
    }

    private fun make(index: Long, endNs: Long, partial: Boolean): MotionWindowEntity {
        val s = pending.remove(index) ?: Stats()
        val start = originNs + index * windowNs
        val expected = if (sensorType == null) 0 else (requestedHz * ((endNs - start) / 1e9)).toInt()
        return MotionWindowEntity(
            id = UUID.randomUUID().toString(), routeId = routeId, captureEpochId = epochId,
            startElapsedNs = start, endElapsedNs = endNs, sensorType = sensorType,
            sampleCount = s.n, expectedCount = expected,
            coverage = if (expected > 0) (s.n.toDouble() / expected).coerceAtMost(1.0) else null,
            magnitudeMean = s.mean.takeIf { s.n > 0 },
            magnitudeStd = sqrt(s.m2 / s.n).takeIf { s.n > 0 },
            magnitudeMax = s.max.takeIf { s.n > 0 },
            stepCount = s.steps.takeIf { stepAvailable },
            stepAvailability = if (stepAvailable) "REGISTERED" else "UNKNOWN",
            gapFlag = expected > 0 && s.n < expected * 0.8,
            finalized = true, partial = partial,
        )
    }
}
