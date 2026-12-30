package com.citywalk.app.domain

import com.citywalk.app.data.local.MotionWindowEntity

enum class MotionEvidence { UNKNOWN, LOW_DEVICE_MOTION, DEVICE_MOVING, WALK_EVIDENCE }

data class MotionStateInterval(
    val captureEpochId: String,
    val startElapsedNs: Long,
    val endElapsedNs: Long,
    val evidence: MotionEvidence,
    val reason: String,
    val featureVersion: Int,
    val stateVersion: Int = 1,
)

/** Exploratory evidence states, not a claim that a person is stationary or walking. */
object MotionStateEstimator {
    const val MIN_COVERAGE = 0.8
    const val LOW_STD = 0.25
    const val MOVING_STD = 0.8

    fun estimate(windows: List<MotionWindowEntity>): List<MotionStateInterval> {
        var previousEpoch: String? = null
        var previousCandidate = MotionEvidence.UNKNOWN
        var previousEnd = Long.MIN_VALUE
        return windows.sortedWith(compareBy({ it.captureEpochId }, { it.startElapsedNs })).map { w ->
            val candidate = candidate(w)
            val contiguous = previousEpoch == w.captureEpochId && previousEnd == w.startElapsedNs
            val confirmed = if (candidate == MotionEvidence.UNKNOWN) MotionEvidence.UNKNOWN
                else if (candidate == MotionEvidence.WALK_EVIDENCE) candidate
                else if (contiguous && candidate == previousCandidate) candidate
                else MotionEvidence.UNKNOWN
            previousEpoch = w.captureEpochId
            previousCandidate = candidate
            previousEnd = w.endElapsedNs
            MotionStateInterval(w.captureEpochId, w.startElapsedNs, w.endElapsedNs, confirmed,
                when {
                    w.partial -> "partial_window"
                    w.sensorType == null -> "sensor_unavailable"
                    (w.coverage ?: 0.0) < MIN_COVERAGE -> "insufficient_coverage"
                    w.stepCount != null && w.stepCount > 0 -> "step_detector_event"
                    confirmed == MotionEvidence.LOW_DEVICE_MOTION -> "low_acceleration_two_windows"
                    confirmed == MotionEvidence.DEVICE_MOVING -> "acceleration_two_windows"
                    else -> "transition_or_ambiguous"
                }, w.featureVersion)
        }
    }

    private fun candidate(w: MotionWindowEntity): MotionEvidence {
        if (w.partial || w.sensorType == null || (w.coverage ?: 0.0) < MIN_COVERAGE) return MotionEvidence.UNKNOWN
        if (w.stepCount != null && w.stepCount > 0) return MotionEvidence.WALK_EVIDENCE
        val std = w.magnitudeStd ?: return MotionEvidence.UNKNOWN
        return when {
            std < LOW_STD && w.stepCount == 0 -> MotionEvidence.LOW_DEVICE_MOTION
            std >= MOVING_STD -> MotionEvidence.DEVICE_MOVING
            else -> MotionEvidence.UNKNOWN
        }
    }
}
