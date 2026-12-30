package com.citywalk.app.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CitywalkMigrationTest {
    @get:Rule val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), CitywalkDatabase::class.java)

    @Test fun v1RoutePointAndRejectionSurviveV2() {
        val name = "migration-v1-v2"
        helper.createDatabase(name, 1).apply {
            execSQL("""INSERT INTO routes
                (id,title,routeType,publishStatus,recordingStatus,organizeStatus,startedAt,
                 activeDurationMs,distanceMeters,lastSequence)
                VALUES ('r','old','actual','private','completed','pending',1000,0,12.5,1)""")
            execSQL("""INSERT INTO track_segments (id,routeId,sortOrder,startedAt,startReason)
                VALUES ('s','r',1,1000,'start')""")
            execSQL("""INSERT INTO track_points
                (id,routeId,trackSegmentId,sequence,latitude,longitude,coordinateSystem,
                 sourceType,recordedAt,receivedAt,elapsedRealtimeNanos,acceptedForDistance,
                 rejectionReason,distanceFromPreviousMeters)
                VALUES ('p','r','s',1,30,120,'WGS84','gps',1000,1000,1000000000,0,
                 'low_accuracy',0)""")
            close()
        }
        helper.runMigrationsAndValidate(name, 3, true, MIGRATION_1_2, MIGRATION_2_3).apply {
            query("SELECT distanceMeters FROM routes WHERE id='r'").use {
                assertTrue(it.moveToFirst()); assertEquals(12.5, it.getDouble(0), 0.0)
            }
            query("SELECT rejectionReason,captureEpochId,receivedElapsedNanos FROM track_points WHERE id='p'").use {
                assertTrue(it.moveToFirst()); assertEquals("low_accuracy", it.getString(0))
                assertTrue(it.isNull(1)); assertTrue(it.isNull(2))
            }
            close()
        }
    }
}
