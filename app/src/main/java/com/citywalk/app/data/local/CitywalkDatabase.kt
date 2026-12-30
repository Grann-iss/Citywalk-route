package com.citywalk.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [RouteEntity::class, TrackSegmentEntity::class, TrackPointEntity::class, RouteMomentEntity::class,
        MediaEntity::class, CaptureSessionEntity::class, MotionWindowEntity::class, LiveObservationEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class CitywalkDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
}
