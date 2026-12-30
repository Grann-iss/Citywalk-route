package com.citywalk.app.domain;

import com.citywalk.app.data.local.MotionWindowEntity;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class MotionStateEstimatorTest {
    private MotionWindowEntity w(String epoch, long start, Double coverage, Double std, Integer steps) {
        return new MotionWindowEntity(epoch + start, "r", epoch, start, start + 5_000_000_000L,
                1, 250, 250, coverage, 9.8, std, 12.0, steps,
                steps == null ? "UNKNOWN" : "REGISTERED", false, true, false, 1);
    }

    @Test public void transitionsRequireConfirmationAndDoNotCrossEpoch() {
        List<MotionStateInterval> result = MotionStateEstimator.INSTANCE.estimate(Arrays.asList(
                w("a", 0, 1.0, 0.02, 0),
                w("a", 5_000_000_000L, 1.0, 0.02, 0),
                w("a", 10_000_000_000L, 1.0, 1.2, 0),
                w("a", 15_000_000_000L, 1.0, 1.2, 0),
                w("b", 0, 1.0, 0.02, 0)));
        assertEquals(MotionEvidence.UNKNOWN, result.get(0).getEvidence());
        assertEquals(MotionEvidence.LOW_DEVICE_MOTION, result.get(1).getEvidence());
        assertEquals(MotionEvidence.UNKNOWN, result.get(2).getEvidence());
        assertEquals(MotionEvidence.DEVICE_MOVING, result.get(3).getEvidence());
        assertEquals(MotionEvidence.UNKNOWN, result.get(4).getEvidence());
    }

    @Test public void stepsArePositiveEvidenceButAbsenceIsNotProofOfStillness() {
        List<MotionStateInterval> result = MotionStateEstimator.INSTANCE.estimate(Arrays.asList(
                w("a", 0, 1.0, 1.1, 2),
                w("a", 5_000_000_000L, 1.0, 0.02, null),
                w("a", 10_000_000_000L, 0.2, 0.02, 0)));
        assertEquals(MotionEvidence.WALK_EVIDENCE, result.get(0).getEvidence());
        assertEquals(MotionEvidence.UNKNOWN, result.get(1).getEvidence());
        assertEquals(MotionEvidence.UNKNOWN, result.get(2).getEvidence());
    }
}
