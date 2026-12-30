package com.citywalk.app.domain;

import com.citywalk.app.data.local.TrackPointEntity;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ShadowTrackProcessorTest {
    private TrackPointEntity p(long seq, String segment, long ms, double lat, boolean accepted,
                               String rejection, long elapsedNs) {
        return new TrackPointEntity("p" + seq, "route", segment, seq, lat, 120.0, "WGS84",
                "gps", 5f, 0f, null, ms, ms, elapsedNs, accepted, rejection,
                0.0, "epoch", elapsedNs + 1_000_000L, null);
    }

    @Test public void undergroundGapAndExitNeverGetAShadowConnection() {
        List<TrackPointEntity> input = Arrays.asList(
                p(1,"outdoor",1_000,30.0,true,null,1_000_000_000L),
                p(2,"outdoor",6_000,30.0001,true,null,6_000_000_000L),
                p(3,"outdoor",40_000,30.0002,false,"low_accuracy",40_000_000_000L),
                p(4,"exit",100_000,30.001,true,null,100_000_000_000L));
        List<ShadowDecision> result = ShadowTrackProcessor.INSTANCE.process(input, Collections.emptyList());
        assertEquals(ShadowAction.BASELINE_REJECTED, result.get(2).getAction());
        assertEquals(ShadowAction.HARD_BREAK, result.get(3).getAction());
        assertEquals(MotionEvidence.UNKNOWN, result.get(3).getMotionEvidence());
        assertEquals(4, result.size());
    }

    @Test public void timeRegressionIsReportedWithoutChangingBaselineAcceptance() {
        List<TrackPointEntity> input = Arrays.asList(
                p(1,"s",1_000,30.0,true,null,10_000_000_000L),
                p(2,"s",6_000,30.0,true,null,9_000_000_000L));
        List<ShadowDecision> result = ShadowTrackProcessor.INSTANCE.process(input, Collections.emptyList());
        assertEquals(ShadowAction.REVIEW_TIME, result.get(1).getAction());
        assertTrue(result.get(1).getBaselineAccepted());
        assertEquals(0.0, result.get(1).getBaselineDistanceMeters(), 0.0);
        assertEquals(result, ShadowTrackProcessor.INSTANCE.process(input, Collections.emptyList()));
    }

    @Test public void lowMotionAreaStayOnlyProducesReviewCandidate() {
        List<TrackPointEntity> input = Arrays.asList(
                p(1,"s",1_000,30.0,true,null,1_000_000_000L),
                p(2,"s",31_000,30.00005,true,null,31_000_000_000L),
                p(3,"s",61_000,30.00015,true,null,61_000_000_000L));
        List<MotionStateInterval> states = Collections.singletonList(new MotionStateInterval(
                "epoch",60_000_000_000L,65_000_000_000L,MotionEvidence.LOW_DEVICE_MOTION,
                "test",1,1));
        List<ShadowDecision> result = ShadowTrackProcessor.INSTANCE.process(input, states);
        assertTrue(result.get(2).getAreaStayCandidate());
        assertEquals(ShadowAction.SUPPRESS_EDGE_CANDIDATE, result.get(2).getAction());
        assertFalse(result.get(2).getShadowEdgeKept());
        assertTrue(input.get(2).getAcceptedForDistance());
    }
}
