package com.citywalk.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Insert suspend fun insertLiveObservation(value: LiveObservationEntity)
    @Query("SELECT COALESCE(MAX(endElapsedNs),0) FROM motion_windows WHERE captureEpochId=:epoch AND finalized=1 AND partial=0")
    suspend fun latestWindowEnd(epoch: String?): Long
    @Query("SELECT * FROM live_observations WHERE routeId=:routeId ORDER BY sequence")
    suspend fun liveObservations(routeId: String): List<LiveObservationEntity>

    @Query("SELECT * FROM routes WHERE recordingStatus IN ('recording','paused') ORDER BY startedAt DESC LIMIT 1")
    suspend fun activeRoute(): RouteEntity?

    @Query("SELECT * FROM routes WHERE recordingStatus IN ('recording','paused') ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveRoute(): Flow<RouteEntity?>

    @Query("SELECT * FROM routes ORDER BY startedAt DESC")
    fun observeRecentRoutes(): Flow<List<RouteEntity>>

    @Query("SELECT * FROM routes WHERE id=:id LIMIT 1")
    suspend fun route(id: String): RouteEntity?

    @Query("SELECT * FROM routes WHERE id=:id LIMIT 1")
    fun observeRoute(id: String): Flow<RouteEntity?>

    @Query("SELECT * FROM track_segments WHERE routeId=:routeId ORDER BY sortOrder DESC LIMIT 1")
    suspend fun lastSegment(routeId: String): TrackSegmentEntity?

    @Query("SELECT * FROM track_segments WHERE routeId=:routeId ORDER BY sortOrder")
    suspend fun trackSegments(routeId: String): List<TrackSegmentEntity>

    @Query("SELECT * FROM track_points WHERE routeId=:routeId AND acceptedForDistance=1 ORDER BY sequence DESC LIMIT 1")
    suspend fun lastAcceptedPoint(routeId: String): TrackPointEntity?

    @Query("SELECT * FROM track_points WHERE routeId=:routeId AND sourceType='gps' ORDER BY sequence DESC LIMIT 1")
    suspend fun lastGpsPoint(routeId: String): TrackPointEntity?

    @Query("SELECT * FROM track_points WHERE routeId=:routeId ORDER BY sequence DESC LIMIT 1")
    suspend fun lastPoint(routeId: String): TrackPointEntity?

    @Query("SELECT * FROM track_points WHERE routeId=:routeId AND captureEpochId=:epochId AND sourceType='gps' AND elapsedRealtimeNanos=:elapsedNs ORDER BY sequence DESC LIMIT 1")
    suspend fun gpsPointAtElapsed(routeId: String, epochId: String, elapsedNs: Long): TrackPointEntity?

    @Query("SELECT * FROM track_points WHERE routeId=:routeId ORDER BY sequence")
    fun observePoints(routeId: String): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM route_moments WHERE routeId=:routeId ORDER BY sortOrder DESC")
    fun observeMoments(routeId: String): Flow<List<RouteMomentEntity>>

    @Query("SELECT * FROM media WHERE routeId=:routeId ORDER BY createdAt DESC")
    fun observeMedia(routeId: String): Flow<List<MediaEntity>>

    @Query("SELECT COALESCE(MAX(sortOrder),0)+1 FROM route_moments WHERE routeId=:routeId")
    suspend fun nextMomentOrder(routeId: String): Int

    @Insert suspend fun insertRoute(value: RouteEntity)
    @Update suspend fun updateRoute(value: RouteEntity)
    @Insert suspend fun insertSegment(value: TrackSegmentEntity)
    @Update suspend fun updateSegment(value: TrackSegmentEntity)
    @Insert suspend fun insertPoint(value: TrackPointEntity)
    @Insert suspend fun insertMoment(value: RouteMomentEntity)
    @Insert suspend fun insertMedia(value: MediaEntity)
    @Insert suspend fun insertCaptureSession(value: CaptureSessionEntity)
    @Update suspend fun updateCaptureSession(value: CaptureSessionEntity)
    @Insert suspend fun insertMotionWindow(value: MotionWindowEntity)

    @Query("SELECT * FROM capture_sessions WHERE routeId=:routeId ORDER BY startWallMs")
    suspend fun captureSessions(routeId: String): List<CaptureSessionEntity>

    @Query("SELECT * FROM motion_windows WHERE routeId=:routeId ORDER BY captureEpochId,startElapsedNs")
    suspend fun motionWindows(routeId: String): List<MotionWindowEntity>

    @Query("SELECT * FROM capture_sessions WHERE id=:id LIMIT 1")
    suspend fun captureSession(id: String): CaptureSessionEntity?
}
