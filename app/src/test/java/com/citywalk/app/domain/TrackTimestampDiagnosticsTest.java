package com.citywalk.app.domain;

import org.junit.Test;
import static org.junit.Assert.*;

public class TrackTimestampDiagnosticsTest {
    @Test public void regressionIsDiagnosticAndEpochScoped() {
        assertEquals(Long.valueOf(20), TrackTimestampDiagnosticsKt.elapsedRegressionNs("a", 120L, "a", 100));
        assertNull(TrackTimestampDiagnosticsKt.elapsedRegressionNs("a", 100L, "a", 120));
        assertNull(TrackTimestampDiagnosticsKt.elapsedRegressionNs("a", 120L, "b", 100));
        assertNull(TrackTimestampDiagnosticsKt.elapsedRegressionNs(null, 120L, "a", 100));
    }
}
