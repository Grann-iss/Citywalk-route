package com.citywalk.app.domain;

import com.citywalk.app.data.local.MotionWindowEntity;
import com.citywalk.app.data.local.TrackPointEntity;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrackReplayC3Test {
    private final List<TrackPointEntity> points = new ArrayList<>();
    private final List<MotionWindowEntity> windows = new ArrayList<>();

    private void add(int sec, double x, float speed, String segment) {
        long t = sec * 1000000000L;
        int i = points.size();
        points.add(new TrackPointEntity("p"+i,"r",segment,i,30+x/111195,120,"WGS84","gps",
            5f,speed,null,sec*1000L,sec*1000L,t,false,"implausible_speed",0,"epoch",t,1f));
        windows.add(new MotionWindowEntity("w"+i,"r","epoch",t-5000000000L,t,1,250,250,
            1.,9.8,.08,11.,0,"REGISTERED",false,true,false,1));
    }
    private ReplayResult replay(String reason) {
        return TrackReplay.INSTANCE.run(points,windows,SensorCompleteness.WINDOWS_WITH_STEPS,
            ReplayAlgorithm.C3,Map.of("s","start","next",reason));
    }
    @Test public void rebuildsRejectedGpsAcrossArtificialGapsOnly() {
        for(int i=1;i<=10;i++) add(i*5,i*80,16,i<=5?"s":"next");
        assertEquals(720,replay("accepted_point_gap").getDistanceMeters(),1);
        for(String reason:List.of("resume","service_restart","location_gap","unknown")) {
            ReplayResult r=replay(reason);
            assertEquals(640,r.getDistanceMeters(),1);
            assertNull(r.getEdges().get(5).getFromSequence());
            assertTrue(r.getDisplayTransfers().isEmpty());
        }
        assertFalse(points.get(2).getAcceptedForDistance());
    }
    @Test public void redLightThenCreepAndRestartWithoutSteps() {
        for(int i=1;i<=5;i++) add(i*5,i*60,12,"s");
        add(30,330,0,"s");
        for(int i=7;i<=18;i++) add(i*5,330+i%2,0,"s");
        add(95,337,2,"s"); add(100,349,3,"s"); add(105,374,7,"s");
        for(int i=22;i<=26;i++) add(i*5,374+(i-21)*60,12,"s");
        ReplayResult r=replay("start");
        assertEquals(0,TrackReplayKt.slice(r,points,30000,90000).getDistanceMeters(),0);
        assertEquals(344,TrackReplayKt.slice(r,points,90000,130000).getDistanceMeters(),1);
    }
    @Test public void slowQueueWithNoHighSpeedAndNoStepsCanMove() {
        for(int i=1;i<=20;i++) add(i*5,10*i,2,"s");
        assertEquals(190,replay("start").getDistanceMeters(),1);
    }
    @Test public void rejectsFastOutAndBackAndUncorroboratedDrift() {
        int i=0;
        for(int x:new int[]{0,70,0,70,0}) add(++i*5,x,14,"s");
        for(int j=1;j<=8;j++) add(++i*5,j*70,0,"s");
        assertEquals(0,replay("start").getDistanceMeters(),0);
    }
    @Test public void duplicateClockDoesNotBridgeOrChangeSource() {
        add(5,0,1,"s"); add(10,5,1,"s"); add(10,20,1,"s"); add(15,10,1,"s");
        ReplayResult r=replay("start");
        assertEquals("gps_elapsed_regression",r.getEdges().get(2).getReason());
        assertNull(r.getEdges().get(3).getFromSequence());
        assertEquals(5,r.getDistanceMeters(),.05);
    }
    @Test public void realGpsOutageIsDisplayOnly() {
        add(5,0,1,"s"); add(10,5,1,"s"); add(100,200,1,"next"); add(105,205,1,"next");
        assertEquals(1,replay("location_gap").getDisplayTransfers().size());
        assertEquals(10,replay("location_gap").getDistanceMeters(),.1);
        assertTrue(replay("resume").getDisplayTransfers().isEmpty());
    }
}
