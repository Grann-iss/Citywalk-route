package com.citywalk.app.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.citywalk.app.data.local.CitywalkDatabase
import com.citywalk.app.domain.LocationFix
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecordingBaselineTest {
    @Test fun sensorFieldsDoNotChangeGpsAcceptanceAndGapBoundary() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CitywalkDatabase::class.java).build()
        try {
            val repo = RecordingRepository(db)
            val route = requireNotNull(repo.start(1_000L))
            fun fix(time: Long, latitude: Double = 30.0, received: Long = time) =
                LocationFix(latitude, 120.0, "gps", 15f, 0f, null, time, received,
                    time * 1_000_000, received * 1_000_000, 0.2f, "epoch")
            assertTrue(repo.record(fix(1_000)).accepted)
            assertTrue(repo.record(fix(31_000)).accepted) // exactly 30 s stays in one segment
            val jump = repo.record(fix(36_000, 30.01))
            assertFalse(jump.accepted)
            assertEquals("implausible_speed", jump.rejectionReason)
            val gap = repo.record(fix(61_001)) // >30 s since previous accepted point
            assertTrue(gap.accepted)
            assertEquals("accepted_point_gap", gap.newSegmentReason)
            val points = repo.points(route).first()
            assertEquals(4, points.size)
            assertEquals(0.0, points.last().distanceFromPreviousMeters, 0.0)
            assertEquals("epoch", points.last().captureEpochId)
            assertEquals(0.2f, points.last().speedAccuracyMps ?: -1f, 0f)
            val repeated = repo.record(fix(66_001).copy(elapsedRealtimeNanos = 31_000_000_000L))
            assertTrue(repeated.accepted) // Baseline A remains unchanged.
            assertEquals(2L, repeated.duplicateOfSequence)
            assertNotNull(repeated.elapsedRegressionNs)
        } finally { db.close() }
    }

    @Test fun sensorAvailabilityIsStoredWithEachPointAndDoesNotChangeLater() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(context,CitywalkDatabase::class.java).build()
        try {
            val repo=RecordingRepository(db)
            val route=requireNotNull(repo.start(1000))
            val dao=db.recordingDao()
            dao.insertCaptureSession(com.citywalk.app.data.local.CaptureSessionEntity("e",route,"boot",0,0))
            fun fix(t: Long)=LocationFix(30.0,120.0,"gps",5f,0f,null,t,t,t*1000000,t*1000000,1f,"e")
            repo.record(fix(1000))
            fun window(end: Long)=com.citywalk.app.data.local.MotionWindowEntity("w$end",route,"e",end-5000000000,end,
                1,250,250,1.0,9.8,.1,10.0,0,"REGISTERED",false,true,false)
            dao.insertMotionWindow(window(5000000000))
            repo.record(fix(10000))
            dao.insertMotionWindow(window(10000000000))
            val marks=repo.liveObservations(route)
            assertEquals(listOf(0L,5000000000L),marks.map { it.windowEndNs })
            assertEquals(2,repo.points(route).first().size)
        } finally { db.close() }
    }
}
