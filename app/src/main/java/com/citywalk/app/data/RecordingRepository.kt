package com.citywalk.app.data

import android.location.Location
import com.citywalk.app.data.local.LiveObservationEntity
import com.citywalk.app.domain.LiveTrackFilter
import com.citywalk.app.domain.SensorCompleteness
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import androidx.room.withTransaction
import com.citywalk.app.data.local.CitywalkDatabase
import com.citywalk.app.data.local.MediaEntity
import com.citywalk.app.data.local.RouteEntity
import com.citywalk.app.data.local.RouteMomentEntity
import com.citywalk.app.data.local.TrackPointEntity
import com.citywalk.app.data.local.TrackSegmentEntity
import com.citywalk.app.domain.LocationFix
import com.citywalk.app.domain.TrackQualityPolicy
import com.citywalk.app.domain.elapsedRegressionNs
import java.util.UUID

class RecordingRepository(private val db: CitywalkDatabase) {
    data class RecordResult(val saved: Boolean, val accepted: Boolean = false,
                            val rejectionReason: String? = null, val newSegmentReason: String? = null,
                            val elapsedRegressionNs: Long? = null, val previousRawSequence: Long? = null,
                            val previousRawSource: String? = null, val duplicateOfSequence: Long? = null,
                            val duplicateSameCoordinate: Boolean = false)
    private val dao = db.recordingDao()
    val activeRoute = dao.observeActiveRoute()
    val recentRoutes = dao.observeRecentRoutes()
    fun route(id: String) = dao.observeRoute(id)
    fun points(id: String) = dao.observePoints(id)
    suspend fun liveObservations(id: String) = dao.liveObservations(id)
    fun liveTrack(id: String) = dao.observePoints(id).map { points ->
        val windows = dao.motionWindows(id)
        val observations = dao.liveObservations(id)
        if(windows.isEmpty() && observations.isEmpty()) return@map com.citywalk.app.domain.TrackReplay.run(
            points,windows,SensorCompleteness.NONE,com.citywalk.app.domain.ReplayAlgorithm.A)
        val completeness = when {
            windows.isEmpty() -> SensorCompleteness.NONE
            windows.any { it.stepCount != null } -> SensorCompleteness.WINDOWS_WITH_STEPS
            else -> SensorCompleteness.WINDOWS_NO_STEPS
        }
        LiveTrackFilter.run(points, windows, completeness,
            dao.trackSegments(id).associate { it.id to it.startReason },
            observations.associate { it.sequence to it.windowEndNs })
    }.flowOn(Dispatchers.Default)
    fun moments(id: String) = dao.observeMoments(id)
    fun media(id: String) = dao.observeMedia(id)
    suspend fun captureSessions(id: String) = dao.captureSessions(id)
    suspend fun motionWindows(id: String) = dao.motionWindows(id)
    suspend fun trackSegments(id: String) = dao.trackSegments(id)
    suspend fun activeRouteId(): String? = dao.activeRoute()?.id
    suspend fun isRecording(): Boolean = dao.activeRoute()?.recordingStatus == "recording"
    suspend fun locationSnapshot(): Pair<RouteEntity, List<TrackPointEntity>>? {
        val route = dao.activeRoute() ?: return null
        val points = listOfNotNull(dao.lastGpsPoint(route.id), dao.lastAcceptedPoint(route.id))
            .distinctBy { it.id }.sortedBy { it.sequence }
        return route to points
    }

    suspend fun start(now: Long = System.currentTimeMillis()): String? = db.withTransaction {
        if (dao.activeRoute() != null) return@withTransaction null
        val routeId = UUID.randomUUID().toString()
        val segmentId = UUID.randomUUID().toString()
        dao.insertRoute(RouteEntity(id = routeId, title = "本次城市漫游", startedAt = now,
            activeSince = now, currentSegmentId = segmentId))
        dao.insertSegment(TrackSegmentEntity(segmentId, routeId, 1, now, startReason = "start"))
        routeId
    }

    suspend fun pause(now: Long = System.currentTimeMillis()): Boolean = db.withTransaction {
        val route = dao.activeRoute() ?: return@withTransaction false
        if (route.recordingStatus != "recording") return@withTransaction false
        closeSegment(route, now)
        dao.updateRoute(route.copy(recordingStatus = "paused", currentSegmentId = null,
            activeDurationMs = route.activeDurationMs + (now - (route.activeSince ?: now)).coerceAtLeast(0),
            activeSince = null, lastError = null))
        true
    }

    suspend fun resume(now: Long = System.currentTimeMillis()): Boolean = db.withTransaction {
        val route = dao.activeRoute() ?: return@withTransaction false
        if (route.recordingStatus != "paused") return@withTransaction false
        val segmentId = UUID.randomUUID().toString()
        val order = (dao.lastSegment(route.id)?.sortOrder ?: 0) + 1
        dao.insertSegment(TrackSegmentEntity(segmentId, route.id, order, now, startReason = "resume"))
        dao.updateRoute(route.copy(recordingStatus = "recording", activeSince = now,
            currentSegmentId = segmentId, lastPointAt = null, lastReceivedAt = null, lastError = null))
        true
    }

    suspend fun finish(now: Long = System.currentTimeMillis()): Boolean = db.withTransaction {
        val route = dao.activeRoute() ?: return@withTransaction false
        if (route.recordingStatus == "recording") closeSegment(route, now)
        val duration = route.activeDurationMs + if (route.recordingStatus == "recording")
            (now - (route.activeSince ?: now)).coerceAtLeast(0) else 0
        dao.updateRoute(route.copy(recordingStatus = "completed", organizeStatus = "pending",
            endedAt = now, activeSince = null, activeDurationMs = duration,
            currentSegmentId = null, lastError = null))
        true
    }

    suspend fun recover(now: Long = System.currentTimeMillis()): Boolean = db.withTransaction {
        val route = dao.activeRoute() ?: return@withTransaction false
        if (route.recordingStatus != "recording") return@withTransaction false
        closeSegment(route, route.lastReceivedAt ?: route.activeSince ?: now)
        val id = UUID.randomUUID().toString()
        val order = (dao.lastSegment(route.id)?.sortOrder ?: 0) + 1
        dao.insertSegment(TrackSegmentEntity(id, route.id, order, now, startReason = "service_restart"))
        val trustedUntil = route.lastReceivedAt ?: route.activeSince ?: now
        val duration = route.activeDurationMs + (trustedUntil - (route.activeSince ?: trustedUntil)).coerceAtLeast(0)
        dao.updateRoute(route.copy(currentSegmentId = id, activeDurationMs = duration, activeSince = now, lastPointAt = null,
            lastReceivedAt = null, lastError = "服务已重启，轨迹从新段继续"))
        true
    }

    private suspend fun closeSegment(route: RouteEntity, now: Long) {
        val segment = dao.lastSegment(route.id)
        if (segment != null && segment.id == route.currentSegmentId && segment.endedAt == null)
            dao.updateSegment(segment.copy(endedAt = now))
    }

    suspend fun record(fix: LocationFix): RecordResult = db.withTransaction {
        var route = dao.activeRoute() ?: return@withTransaction RecordResult(false)
        if (route.recordingStatus != "recording") return@withTransaction RecordResult(false)
        var segmentId = route.currentSegmentId ?: return@withTransaction RecordResult(false)
        var newSegmentReason: String? = null
        if (route.lastReceivedAt != null && fix.receivedAt - route.lastReceivedAt > TrackQualityPolicy.RAW_CALLBACK_GAP_MS) {
            closeSegment(route, fix.receivedAt)
            segmentId = UUID.randomUUID().toString()
            val order = (dao.lastSegment(route.id)?.sortOrder ?: 0) + 1
            dao.insertSegment(TrackSegmentEntity(segmentId, route.id, order, fix.receivedAt, startReason = "location_gap"))
            route = route.copy(currentSegmentId = segmentId)
            newSegmentReason = "location_gap"
        }
        val reason = when {
            !fix.latitude.isFinite() || !fix.longitude.isFinite() || fix.latitude !in -90.0..90.0 || fix.longitude !in -180.0..180.0 -> "invalid_coordinate"
            fix.recordedAt < (route.activeSince ?: route.startedAt) - 1_000 -> "stale_time"
            fix.recordedAt > fix.receivedAt + 5_000 -> "future_time"
            fix.source != "gps" -> "network_source"
            fix.accuracyMeters == null || fix.accuracyMeters < 0 || fix.accuracyMeters > TrackQualityPolicy.MAX_GPS_ACCURACY_METERS -> "low_accuracy"
            else -> null
        }
        var accepted = reason == null
        var rejection = reason
        var distance = 0.0
        if (accepted) {
            val previous = dao.lastAcceptedPoint(route.id)
            if (previous != null && previous.trackSegmentId == segmentId) {
                val delta = fix.recordedAt - previous.recordedAt
                if (delta in 1L..TrackQualityPolicy.ACCEPTED_POINT_GAP_MS) {
                    val out = FloatArray(1)
                    Location.distanceBetween(previous.latitude, previous.longitude, fix.latitude, fix.longitude, out)
                    if (out[0] / (delta / 1000.0) <= TrackQualityPolicy.MAX_DERIVED_SPEED_METERS_PER_SECOND) distance = out[0].toDouble()
                    else { accepted = false; rejection = "implausible_speed" }
                } else if (delta <= 0) { accepted = false; rejection = "out_of_order" }
                else {
                    closeSegment(route, fix.receivedAt)
                    segmentId = UUID.randomUUID().toString()
                    val order = (dao.lastSegment(route.id)?.sortOrder ?: 0) + 1
                    dao.insertSegment(TrackSegmentEntity(segmentId, route.id, order, fix.receivedAt,
                        startReason = "accepted_point_gap"))
                    route = route.copy(currentSegmentId = segmentId)
                    newSegmentReason = "accepted_point_gap"
                }
            }
        }
        val previousRaw = dao.lastPoint(route.id)
        val regression = elapsedRegressionNs(previousRaw?.captureEpochId, previousRaw?.elapsedRealtimeNanos,
            fix.captureEpochId, fix.elapsedRealtimeNanos)
        val duplicate = if (fix.captureEpochId != null && fix.source == "gps")
            dao.gpsPointAtElapsed(route.id, fix.captureEpochId, fix.elapsedRealtimeNanos) else null
        dao.insertPoint(TrackPointEntity(
            id = UUID.randomUUID().toString(), routeId = route.id, trackSegmentId = segmentId,
            sequence = route.lastSequence + 1, latitude = fix.latitude, longitude = fix.longitude,
            sourceType = fix.source, accuracyMeters = fix.accuracyMeters,
            speedMetersPerSecond = fix.speedMetersPerSecond, altitudeMeters = fix.altitudeMeters,
            recordedAt = fix.recordedAt, receivedAt = fix.receivedAt,
            elapsedRealtimeNanos = fix.elapsedRealtimeNanos,
            acceptedForDistance = accepted, rejectionReason = rejection,
            distanceFromPreviousMeters = distance,
            captureEpochId = fix.captureEpochId,
            receivedElapsedNanos = fix.receivedElapsedNanos,
            speedAccuracyMps = fix.speedAccuracyMps,
        ))
        dao.insertLiveObservation(LiveObservationEntity(route.id, route.lastSequence + 1,
            dao.latestWindowEnd(fix.captureEpochId)))
        dao.updateRoute(route.copy(lastSequence = route.lastSequence + 1, currentSegmentId = segmentId,
            lastPointAt = fix.recordedAt, lastReceivedAt = fix.receivedAt,
            distanceMeters = route.distanceMeters + distance, lastError = if (accepted) null else route.lastError))
        RecordResult(true, accepted, rejection, newSegmentReason, regression,
            previousRaw?.sequence, previousRaw?.sourceType, duplicate?.sequence,
            duplicate != null && duplicate.latitude == fix.latitude && duplicate.longitude == fix.longitude)
    }

    suspend fun setError(message: String) = db.withTransaction {
        dao.activeRoute()?.let { dao.updateRoute(it.copy(lastError = message)) }
    }

    suspend fun addMoment(routeId: String, content: String?, imagePath: String?, markLocation: Boolean): Boolean = db.withTransaction {
        val route = dao.route(routeId) ?: return@withTransaction false
        if (route.recordingStatus == "completed") return@withTransaction false
        val location = if (markLocation) dao.lastAcceptedPoint(routeId)?.takeIf {
            it.acceptedForDistance && System.currentTimeMillis() - it.receivedAt <= 60_000
        } else null
        if (content.isNullOrBlank() && imagePath == null && location == null) return@withTransaction false
        val now = System.currentTimeMillis()
        val momentId = UUID.randomUUID().toString()
        dao.insertMoment(RouteMomentEntity(momentId, routeId, content?.trim(), now, now,
            location?.latitude, location?.longitude, if (location != null) "WGS84" else null,
            sortOrder = dao.nextMomentOrder(routeId)))
        if (imagePath != null) dao.insertMedia(MediaEntity(UUID.randomUUID().toString(), routeId,
            momentId, imagePath, 1, now))
        true
    }
}
