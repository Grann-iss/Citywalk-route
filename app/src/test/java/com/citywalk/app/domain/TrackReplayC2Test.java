package com.citywalk.app.domain;

import com.citywalk.app.data.local.MotionWindowEntity;
import com.citywalk.app.data.local.TrackPointEntity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrackReplayC2Test {
    private TrackPointEntity point(long seq, String segment, long seconds, double lat,
                                   double meters, float accuracy) {
        long ms = seconds * 1000;
        return new TrackPointEntity("p" + seq, "r", segment, seq, lat, 120.0,
            "WGS84", "gps", accuracy, 0f, null, ms, ms, ms * 1_000_000,
            true, null, meters, "epoch", ms * 1_000_000, null);
    }

    private MotionWindowEntity window(int endSeconds, double std, Integer steps) {
        long end = endSeconds * 1_000_000_000L;
        return new MotionWindowEntity("w" + endSeconds, "r", "epoch",
            end - 5_000_000_000L, end, 1, 250, 250, 1.0, 9.8, std,
            11.0, steps, steps == null ? "UNKNOWN" : "REGISTERED",
            false, true, false, 1);
    }

    @Test public void directionalDriftIsRetroactivelySuppressedDespiteGoodGpsAccuracy() {
        List<TrackPointEntity> points = new ArrayList<>();
        List<MotionWindowEntity> windows = new ArrayList<>();
        for (int i = 0; i <= 15; i++) {
            points.add(point(i + 1, "home", i * 5, 30.0 + i * 0.00008,
                i == 0 ? 0 : 9, 5f));
            if (i > 0) windows.add(window(i * 5, 0.08, 0));
        }
        ReplayResult a = TrackReplay.INSTANCE.run(points, windows,
            SensorCompleteness.WINDOWS_WITH_STEPS, ReplayAlgorithm.A);
        ReplayResult c2 = TrackReplay.INSTANCE.run(points, windows,
            SensorCompleteness.WINDOWS_WITH_STEPS, ReplayAlgorithm.C2);
        assertEquals(135.0, a.getDistanceMeters(), 0.001);
        assertTrue(c2.getDistanceMeters() <= 36.0);
        assertTrue(c2.getStayCandidates().stream().anyMatch(StayCandidate::getConfirmed));
        assertTrue(c2.getEdges().stream().anyMatch(e ->
            e.getAction() == EdgeAction.SUPPRESS_STAY && e.getReason().contains("retroactive")));
        assertEquals(0.0, TrackReplayKt.slice(c2, points, 35_000, 70_000).getDistanceMeters(), 0.001);
    }

    @Test public void walkingRecoveryStartsNewFragmentAndThenKeepsWalking() {
        List<TrackPointEntity> points = new ArrayList<>();
        List<MotionWindowEntity> windows = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            points.add(point(i + 1, "same", i * 5, 30.0 + i * 0.00005,
                i == 0 ? 0 : 5, 5f));
            if (i > 0) windows.add(window(i * 5, i < 13 ? 0.1 : 2.0, i < 13 ? 0 : 8));
        }
        ReplayResult c2 = TrackReplay.INSTANCE.run(points, windows,
            SensorCompleteness.WINDOWS_WITH_STEPS, ReplayAlgorithm.C2);
        assertTrue(c2.getEdges().stream().anyMatch(e -> e.getAction() == EdgeAction.SUPPRESS_RECOVERY));
        assertTrue(c2.getEdges().subList(16, 20).stream().anyMatch(e -> e.getAction() == EdgeAction.KEEP));
    }

    @Test public void gpsGapTransferIsDisplayOnlyAndPauseOrUntrustedEndpointStaysOpen() {
        List<TrackPointEntity> points = List.of(
            point(1, "before", 0, 30.0, 0, 5f),
            point(2, "before", 5, 30.0001, 10, 5f),
            point(3, "after", 120, 30.002, 0, 5f),
            point(4, "after", 125, 30.0021, 10, 5f));
        List<MotionWindowEntity> windows = List.of(window(5, 2.0, 8), window(120, 2.0, 8));
        ReplayResult gap = TrackReplay.INSTANCE.run(points, windows,
            SensorCompleteness.WINDOWS_WITH_STEPS, ReplayAlgorithm.C2,
            Map.of("before", "start", "after", "location_gap"));
        assertEquals(20.0, gap.getDistanceMeters(), 0.001);
        assertEquals(1, gap.getDisplayTransfers().size());
        assertEquals(2L, gap.getDisplayTransfers().get(0).getFromSequence());
        assertEquals(3L, gap.getDisplayTransfers().get(0).getToSequence());
        assertEquals(EdgeAction.BREAK, gap.getEdges().get(2).getAction());
        assertEquals(0.0, gap.getEdges().get(2).getMeters(), 0.001);
        assertTrue(TrackReplayKt.slice(gap, points, 120_000, 125_000).getDisplayTransfers().isEmpty());

        ReplayResult pause = TrackReplay.INSTANCE.run(points, windows,
            SensorCompleteness.WINDOWS_WITH_STEPS, ReplayAlgorithm.C2,
            Map.of("before", "start", "after", "resume"));
        assertTrue(pause.getDisplayTransfers().isEmpty());

        List<TrackPointEntity> untrusted = List.of(points.get(0),
            point(2, "before", 5, 30.0001, 10, 15f), points.get(2), points.get(3));
        ReplayResult uncertain = TrackReplay.INSTANCE.run(untrusted, windows,
            SensorCompleteness.WINDOWS_WITH_STEPS, ReplayAlgorithm.C2,
            Map.of("before", "start", "after", "location_gap"));
        assertTrue(uncertain.getDisplayTransfers().isEmpty());
    }

    @Test public void rawAccelerationCanConfirmStayWithoutInventingStepEvidence() {
        List<TrackPointEntity> points = new ArrayList<>();
        List<MotionWindowEntity> windows = new ArrayList<>();
        for (int i = 0; i <= 16; i++) {
            points.add(point(i + 1, "raw", i * 5, 30.0 + i * 0.00005,
                i == 0 ? 0 : 5, 5f));
            if (i > 0) windows.add(window(i * 5, 0.1, null));
        }
        ReplayResult raw = TrackReplay.INSTANCE.run(points, windows,
            SensorCompleteness.RAW_ACCEL_ONLY, ReplayAlgorithm.C2);
        ReplayResult absent = TrackReplay.INSTANCE.run(points, Collections.emptyList(),
            SensorCompleteness.NONE, ReplayAlgorithm.C2);
        assertEquals(ReplayAlgorithm.A, absent.getAlgorithm());
        assertTrue(raw.getStayCandidates().stream().anyMatch(StayCandidate::getConfirmed));
        assertTrue(raw.getDistanceMeters() < absent.getDistanceMeters());
    }

    @Test public void elapsedTimeRegressionBreaksC2WithoutChangingBaselineOrRawPoints() {
        TrackPointEntity first = point(1, "s", 10, 30.0, 0, 5f);
        TrackPointEntity second = new TrackPointEntity("p2", "r", "s", 2, 30.0001,
            120.0, "WGS84", "gps", 5f, 0f, null, 15_000, 15_000,
            9_000_000_000L, true, null, 10, "epoch", 15_000_000_000L, null);
        TrackPointEntity third = point(3, "s", 20, 30.0002, 10, 5f);
        List<TrackPointEntity> points = List.of(first, second, third);
        ReplayResult a = TrackReplay.INSTANCE.run(points, Collections.emptyList(),
            SensorCompleteness.WINDOWS_NO_STEPS, ReplayAlgorithm.A);
        ReplayResult c2 = TrackReplay.INSTANCE.run(points, Collections.emptyList(),
            SensorCompleteness.WINDOWS_NO_STEPS, ReplayAlgorithm.C2);
        assertEquals(20.0, a.getDistanceMeters(), 0.001);
        assertEquals(0.0, c2.getDistanceMeters(), 0.001);
        assertEquals("gps_elapsed_regression", c2.getEdges().get(1).getReason());
        assertEquals("post_regression_new_fragment", c2.getEdges().get(2).getReason());
        assertEquals(9_000_000_000L, points.get(1).getElapsedRealtimeNanos());
    }
}
