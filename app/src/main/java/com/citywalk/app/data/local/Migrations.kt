package com.citywalk.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds local capture evidence; all v1 route and point rows are retained unchanged. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE track_points ADD COLUMN captureEpochId TEXT")
        db.execSQL("ALTER TABLE track_points ADD COLUMN receivedElapsedNanos INTEGER")
        db.execSQL("ALTER TABLE track_points ADD COLUMN speedAccuracyMps REAL")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_track_points_routeId_captureEpochId_elapsedRealtimeNanos ON track_points(routeId,captureEpochId,elapsedRealtimeNanos)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS capture_sessions (
            id TEXT NOT NULL PRIMARY KEY, routeId TEXT NOT NULL, bootId TEXT NOT NULL,
            startElapsedNs INTEGER NOT NULL, startWallMs INTEGER NOT NULL, endElapsedNs INTEGER,
            sensorType INTEGER, sensorName TEXT, stepAvailable INTEGER NOT NULL,
            stepPermissionGranted INTEGER NOT NULL, stepRegistered INTEGER NOT NULL,
            configVersion INTEGER NOT NULL,
            failureReason TEXT,
            FOREIGN KEY(routeId) REFERENCES routes(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_capture_sessions_routeId ON capture_sessions(routeId)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS motion_windows (
            id TEXT NOT NULL PRIMARY KEY, routeId TEXT NOT NULL, captureEpochId TEXT NOT NULL,
            startElapsedNs INTEGER NOT NULL, endElapsedNs INTEGER NOT NULL, sensorType INTEGER,
            sampleCount INTEGER NOT NULL, expectedCount INTEGER NOT NULL, coverage REAL,
            magnitudeMean REAL, magnitudeStd REAL, magnitudeMax REAL, stepCount INTEGER,
            stepAvailability TEXT NOT NULL, gapFlag INTEGER NOT NULL, finalized INTEGER NOT NULL,
            partial INTEGER NOT NULL,
            featureVersion INTEGER NOT NULL,
            FOREIGN KEY(routeId) REFERENCES routes(id) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(captureEpochId) REFERENCES capture_sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_motion_windows_routeId ON motion_windows(routeId)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_motion_windows_captureEpochId_startElapsedNs ON motion_windows(captureEpochId,startElapsedNs)")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS live_observations (
            routeId TEXT NOT NULL, sequence INTEGER NOT NULL, windowEndNs INTEGER NOT NULL,
            PRIMARY KEY(routeId,sequence),
            FOREIGN KEY(routeId) REFERENCES routes(id) ON UPDATE NO ACTION ON DELETE CASCADE)""")
    }
}
