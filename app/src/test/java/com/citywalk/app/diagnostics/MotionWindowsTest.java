package com.citywalk.app.diagnostics;

import com.citywalk.app.data.local.MotionWindowEntity;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class MotionWindowsTest {
    private static final long ORIGIN = 10_000_000_000L;

    private MotionWindows reducer(boolean stepAvailable, Integer sensorType) {
        return new MotionWindows("route", "epoch", ORIGIN, sensorType, stepAvailable,
                50, 5_000_000_000L, 2_000_000_000L);
    }

    @Test public void eventTimeBoundaryAndLateEvent() {
        MotionWindows r = reducer(true, 1);
        assertTrue(r.acceleration(ORIGIN + 4_999_999_999L, ORIGIN + 5_000_000_000L,
                0, 0, 9).isEmpty());
        List<MotionWindowEntity> first = r.acceleration(ORIGIN + 5_000_000_000L,
                ORIGIN + 7_000_000_000L, 0, 0, 10);
        assertEquals(1, first.size());
        assertEquals(1, first.get(0).getSampleCount());
        assertEquals(Integer.valueOf(0), first.get(0).getStepCount());
        r.step(ORIGIN + 1_000_000_000L, ORIGIN + 8_000_000_000L);
        assertEquals(1, r.getLateEvents());
        assertTrue(r.flush(ORIGIN + 8_000_000_000L).get(0).getPartial());
    }

    @Test public void missingSensorAndStepsRemainUnknown() {
        MotionWindowEntity w = reducer(false, null).flush(ORIGIN + 5_000_000_000L).get(0);
        assertNull(w.getMagnitudeMean());
        assertNull(w.getCoverage());
        assertNull(w.getStepCount());
        assertEquals("UNKNOWN", w.getStepAvailability());
    }

    @Test public void stepBoundaryIsHalfOpen() {
        MotionWindows r = reducer(true, 1);
        r.step(ORIGIN + 4_999_999_999L, ORIGIN + 5_100_000_000L);
        r.step(ORIGIN + 5_000_000_000L, ORIGIN + 5_100_000_000L);
        List<MotionWindowEntity> windows = r.flush(ORIGIN + 10_000_000_000L);
        assertEquals(Integer.valueOf(1), windows.get(0).getStepCount());
        assertEquals(Integer.valueOf(1), windows.get(1).getStepCount());
    }
}
