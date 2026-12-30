package com.citywalk.app.domain

import com.citywalk.app.data.local.MotionWindowEntity
import com.citywalk.app.data.local.TrackPointEntity
import org.junit.Assert.*
import org.junit.Test

class LiveTrackFilterTest {
    private fun p(sec: Int,x: Double,speed: Float=1f,seq: Long=sec.toLong(),segment: String="s",accuracy: Float=5f) =
        TrackPointEntity("p$seq","r",segment,seq,30+x/111195,120.0,"WGS84","gps",accuracy,speed,null,
            sec*1000L,sec*1000L,sec*1_000_000_000L,false,"implausible_speed",0.0,"e",sec*1_000_000_000L,1f)
    private fun w(sec: Int,steps: Int=0,std: Double=.08) =
        MotionWindowEntity("w$sec","r","e",(sec-5)*1_000_000_000L,sec*1_000_000_000L,1,250,250,
            1.0,9.8,std,10.0,steps,"REGISTERED",false,true,false)
    private fun run(ps: List<TrackPointEntity>,ws: List<MotionWindowEntity> = emptyList(), reason: String="location_gap", marks: Map<Long,Long> = emptyMap()) =
        LiveTrackFilter.run(ps,ws,if(ws.isEmpty()) SensorCompleteness.NONE else SensorCompleteness.WINDOWS_WITH_STEPS,
            mapOf("s" to "start","next" to reason),marks)
    @Test fun fastMovementIgnoresAButSingleSpikeDoesNotPass() {
        val ps=(1..12).map { p(it*5,it*80.0,16f) }
        val result=run(ps)
        assertEquals(880.0,result.distanceMeters,1.0)
        assertTrue(ps.all { !it.acceptedForDistance && it.distanceFromPreviousMeters==0.0 })
        val spike=listOf(p(5,0.0),p(10,200.0,40f),p(15,0.0),p(20,5.0))
        assertEquals(0.0,run(spike).distanceMeters,0.0)
    }
    @Test fun duplicateDoesNotDestroyContinuity() {
        val ps=(1..6).map { p(it*5,it*5.0) }.toMutableList()
        ps.add(4,p(20,500.0,1f,21))
        val result=run(ps)
        assertEquals(25.0,result.distanceMeters,.1)
        assertEquals("isolated_old_or_duplicate_fix",result.edges.first { it.sequence==21L }.reason)
    }
    @Test fun missingMotionIsNotStillAndOutageIsDisplayOnly() {
        val ps=(1..5).map { p(it*5,it*5.0) }+(20..25).map { p(it*5,1000+(it-20)*5.0,segment="next") }
        val result=run(ps)
        assertEquals(45.0,result.distanceMeters,.1)
        assertEquals(1,result.displayTransfers.size)
        assertTrue(result.displayTransfers.first().straightLineMeters>900)
        for(reason in listOf("resume","service_restart","unknown")) assertTrue(run(ps,reason=reason).displayTransfers.isEmpty())
    }
    @Test fun watermarksPreventUsingLaterPersistedWindows() {
        val ps=(1..20).map { p(it*5,it*5.0,0f) }
        val ws=(1..20).map { w(it*5) }
        val marks=ps.associate { it.sequence to 0L }
        assertEquals(run(ps).edges,run(ps,ws,marks=marks).edges)
        assertTrue(run(ps,ws).edges.any { it.action==EdgeAction.SUPPRESS_STAY })
    }
    @Test fun stationaryDriftIsSuppressedThenWalkingCanRecover() {
        val ps=(1..25).map { p(it*5,it*10.0,0f) }+(26..40).map { p(it*5,250+(it-25)*6.0,1.2f) }
        val ws=(1..25).map { w(it*5) }+(26..40).map { w(it*5,8,1.5) }
        val result=run(ps,ws)
        assertEquals(0.0,result.edges.filter { it.sequence<=125 }.sumOf { it.meters },0.0)
        assertTrue(result.edges.last().action==EdgeAction.KEEP)
    }
    @Test fun completedPrefixOlderThanConfirmationHorizonDoesNotChange() {
        val ps=(1..60).map { p(it*5,it*7.0,1.4f) }
        val full=run(ps)
        for(n in 10..50 step 5) {
            val prefix=run(ps.take(n))
            val frozen=ps[n-1].elapsedRealtimeNanos-60_000_000_000L
            val seq=ps.filter { it.elapsedRealtimeNanos<frozen }.map { it.sequence }.toSet()
            assertEquals(prefix.edges.filter { it.sequence in seq },full.edges.filter { it.sequence in seq })
        }
    }
    @Test fun lowAccuracyRequiresContinuousSpeedEvidence() {
        val ps=(1..10).map { p(it*5,it*60.0,12f,accuracy=if(it in 5..8) 25f else 5f) }
        assertEquals(540.0,run(ps).distanceMeters,1.0)
        val bad=ps.map { it.copy(speedMetersPerSecond=0f) }
        assertEquals(0.0,run(bad).distanceMeters,0.0)
    }

    @Test fun vehicleSpeedUncertaintyAndRestartsDoNotLeaveBackwardOrDuplicateTransfers() {
        val ps=(1..10).map { p(it*5,it*60.0,12f).copy(speedAccuracyMps=7f) }+
            (11..22).map { p(it*5,600.0,0f) }+
            (23..35).map { p(it*5,600+(it-22)*60.0,12f).copy(speedAccuracyMps=7f) }
        val ws=(1..35).map { w(it*5) }
        val result=run(ps,ws)
        assertTrue(result.distanceMeters>1200)
        for(t in result.displayTransfers) {
            assertTrue(t.fromSequence<t.toSequence)
            assertFalse(result.edges.any { it.action==EdgeAction.KEEP && it.fromSequence==t.fromSequence && it.sequence==t.toSequence })
        }
    }

    @Test fun lowMotionWithPlausibleGpsSpeedIsNotEnoughToExitStay() {
        val ps=(1..30).map { p(it*5,0.0,0f) }+
            (31..40).map { p(it*5,(it-30)*10.0,2f).copy(speedAccuracyMps=4f) }
        assertEquals(0.0,run(ps,(1..40).map { w(it*5) }).distanceMeters,0.0)
        val queue=(1..20).map { p(it*5,it*10.0,2f) }
        assertEquals(190.0,run(queue,(1..20).map { w(it*5) }).distanceMeters,1.0)
    }
}
