package com.citywalk.app.domain;

import com.citywalk.app.data.local.MotionWindowEntity;
import com.citywalk.app.data.local.TrackPointEntity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrackReplayTest {
    private TrackPointEntity point(long n, String segment, long ms, double lat, double meters) {
        return new TrackPointEntity("p"+n,"route",segment,n,lat,120.0,"WGS84","gps",
            5f,0f,null,ms,ms,ms*1_000_000L,true,null,meters,"epoch",ms*1_000_000L,null);
    }
    private MotionWindowEntity window(int n, Integer steps) {
        long start=n*5_000_000_000L;
        return new MotionWindowEntity("w"+n,"route","epoch",start,start+5_000_000_000L,
            1,250,250,1.0,9.8,steps!=null && steps>0?1.0:0.1,11.0,steps,
            steps==null?"UNKNOWN":"REGISTERED",false,true,false,1);
    }
    @Test public void longStaySuppressesDriftAndWalkingResumes() {
        List<TrackPointEntity> points=new ArrayList<>();
        List<MotionWindowEntity> windows=new ArrayList<>();
        for(int i=0;i<36;i++) {
            long ms=i*5_000L;
            double lat=i<24?30.0+(i%4)*0.00005:30.0+(i-24)*0.0001;
            points.add(point(i+1,"s",ms,lat,i==0?0:5));
            windows.add(window(i,i<24?0:8));
        }
        ReplayResult a=TrackReplay.INSTANCE.run(points,windows,SensorCompleteness.WINDOWS_WITH_STEPS,ReplayAlgorithm.A);
        ReplayResult c=TrackReplay.INSTANCE.run(points,windows,SensorCompleteness.WINDOWS_WITH_STEPS,ReplayAlgorithm.C);
        assertTrue(c.getDistanceMeters()<a.getDistanceMeters()*0.6);
        assertTrue(c.getEdges().stream().anyMatch(e->e.getAction()==EdgeAction.SUPPRESS_STAY));
        assertTrue(c.getEdges().subList(28,36).stream().anyMatch(e->e.getAction()==EdgeAction.KEEP));
        ReplayResult homeSlice=TrackReplayKt.slice(c,points,70_000L,115_000L);
        assertEquals(0.0,homeSlice.getDistanceMeters(),0.01);
    }
    @Test public void rawAccelerationWithoutStepsCanStillConfirmStay() {
        List<TrackPointEntity> points=new ArrayList<>();
        List<MotionWindowEntity> windows=new ArrayList<>();
        for(int i=0;i<36;i++) {
            points.add(point(i+1,"s",i*5_000L,30.0+(i%3)*0.00005,i==0?0:5));
            windows.add(window(i,null));
        }
        ReplayResult a=TrackReplay.INSTANCE.run(points,Collections.emptyList(),SensorCompleteness.NONE,ReplayAlgorithm.C);
        ReplayResult c=TrackReplay.INSTANCE.run(points,windows,SensorCompleteness.RAW_ACCEL_ONLY,ReplayAlgorithm.C);
        assertEquals(ReplayAlgorithm.A,a.getAlgorithm());
        assertTrue(c.getDistanceMeters()<a.getDistanceMeters()*0.5);
    }
    @Test public void hardGapIsNeverConnected() {
        List<TrackPointEntity> points=List.of(point(1,"first",0,30,0),point(2,"first",5000,30.0001,10),
            point(3,"second",100000,30.01,0),point(4,"second",105000,30.0101,10));
        ReplayResult c=TrackReplay.INSTANCE.run(points,Collections.emptyList(),SensorCompleteness.NONE,ReplayAlgorithm.C);
        assertEquals(EdgeAction.BREAK,c.getEdges().get(2).getAction());
        assertEquals(20.0,c.getDistanceMeters(),0.01);
    }
}
