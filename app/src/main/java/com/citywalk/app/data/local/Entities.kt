package com.citywalk.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "routes")
data class RouteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val routeType: String = "actual",
    val publishStatus: String = "private",
    val recordingStatus: String = "recording",
    val organizeStatus: String = "pending",
    val sourceRouteId: String? = null,
    val startedAt: Long,
    val endedAt: Long? = null,
    val activeSince: Long? = null,
    val activeDurationMs: Long = 0,
    val distanceMeters: Double = 0.0,
    val lastSequence: Long = 0,
    val currentSegmentId: String? = null,
    val lastPointAt: Long? = null,
    val lastReceivedAt: Long? = null,
    val lastError: String? = null,
)

@Entity(
    tableName = "track_segments",
    foreignKeys = [ForeignKey(entity = RouteEntity::class, parentColumns = ["id"], childColumns = ["routeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["routeId", "sortOrder"], unique = true)],
)
data class TrackSegmentEntity(
    @PrimaryKey val id: String,
    val routeId: String,
    val sortOrder: Int,
    val startedAt: Long,
    val endedAt: Long? = null,
    val startReason: String,
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(entity = RouteEntity::class, parentColumns = ["id"], childColumns = ["routeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TrackSegmentEntity::class, parentColumns = ["id"], childColumns = ["trackSegmentId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["routeId", "sequence"], unique = true), Index("trackSegmentId"),
        Index(value = ["routeId", "captureEpochId", "elapsedRealtimeNanos"])],
)
data class TrackPointEntity(
    @PrimaryKey val id: String,
    val routeId: String,
    val trackSegmentId: String,
    val sequence: Long,
    val latitude: Double,
    val longitude: Double,
    val coordinateSystem: String = "WGS84",
    val sourceType: String,
    val accuracyMeters: Float?,
    val speedMetersPerSecond: Float?,
    val altitudeMeters: Double?,
    val recordedAt: Long,
    val receivedAt: Long,
    val elapsedRealtimeNanos: Long,
    val acceptedForDistance: Boolean,
    val rejectionReason: String?,
    val distanceFromPreviousMeters: Double,
    val captureEpochId: String? = null,
    val receivedElapsedNanos: Long? = null,
    val speedAccuracyMps: Float? = null,
)

@Entity(
    tableName = "capture_sessions",
    foreignKeys = [ForeignKey(entity = RouteEntity::class, parentColumns = ["id"], childColumns = ["routeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("routeId")],
)
data class CaptureSessionEntity(
    @PrimaryKey val id: String,
    val routeId: String,
    val bootId: String,
    val startElapsedNs: Long,
    val startWallMs: Long,
    val endElapsedNs: Long? = null,
    val sensorType: Int? = null,
    val sensorName: String? = null,
    val stepAvailable: Boolean = false,
    val stepPermissionGranted: Boolean = false,
    val stepRegistered: Boolean = false,
    val configVersion: Int = 1,
    val failureReason: String? = null,
)

@Entity(
    tableName = "motion_windows",
    foreignKeys = [
        ForeignKey(entity = RouteEntity::class, parentColumns = ["id"], childColumns = ["routeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CaptureSessionEntity::class, parentColumns = ["id"], childColumns = ["captureEpochId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("routeId"), Index(value = ["captureEpochId", "startElapsedNs"], unique = true)],
)
data class MotionWindowEntity(
    @PrimaryKey val id: String,
    val routeId: String,
    val captureEpochId: String,
    val startElapsedNs: Long,
    val endElapsedNs: Long,
    val sensorType: Int?,
    val sampleCount: Int,
    val expectedCount: Int,
    val coverage: Double?,
    val magnitudeMean: Double?,
    val magnitudeStd: Double?,
    val magnitudeMax: Double?,
    val stepCount: Int?,
    val stepAvailability: String,
    val gapFlag: Boolean,
    val finalized: Boolean,
    val partial: Boolean,
    val featureVersion: Int = 1,
)

@Entity(
    tableName = "route_moments",
    foreignKeys = [ForeignKey(entity = RouteEntity::class, parentColumns = ["id"], childColumns = ["routeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["routeId", "sortOrder"], unique = true)],
)
data class RouteMomentEntity(
    @PrimaryKey val id: String,
    val routeId: String,
    val content: String?,
    val recordedAt: Long,
    val createdAt: Long,
    val latitude: Double?,
    val longitude: Double?,
    val coordinateSystem: String?,
    val entrySource: String = "recording",
    val sortOrder: Int,
)

@Entity(
    tableName = "media",
    foreignKeys = [
        ForeignKey(entity = RouteEntity::class, parentColumns = ["id"], childColumns = ["routeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = RouteMomentEntity::class, parentColumns = ["id"], childColumns = ["momentId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("routeId"), Index("momentId")],
)
data class MediaEntity(
    @PrimaryKey val id: String,
    val routeId: String,
    val momentId: String?,
    val localPath: String,
    val sortOrder: Int,
    val createdAt: Long,
)

/** Sensor watermark actually visible inside the GPS persistence transaction. */
@Entity(tableName = "live_observations", primaryKeys = ["routeId", "sequence"],
    foreignKeys = [ForeignKey(entity = RouteEntity::class, parentColumns = ["id"], childColumns = ["routeId"], onDelete = ForeignKey.CASCADE)])
data class LiveObservationEntity(val routeId: String, val sequence: Long, val windowEndNs: Long)
