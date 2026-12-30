package com.citywalk.app.core.map;

import com.citywalk.app.domain.EdgeAction;
import com.citywalk.app.domain.ReplayEdge;
import com.citywalk.app.core.map.RouteGeometry.Pixel;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class RouteGeometryTest {
    private final RouteGeometry geometry = RouteGeometry.INSTANCE;
    @Test public void onlyPositiveKeptEdgesSupplyEndpointsWithoutBridgingGaps() {
        var paths=geometry.sections(List.of(
            new ReplayEdge(1,null,EdgeAction.REJECTED,0,"bad"),
            new ReplayEdge(2,null,EdgeAction.BREAK,0,"anchor"),
            new ReplayEdge(3,2L,EdgeAction.KEEP,12,"walk"),
            new ReplayEdge(4,3L,EdgeAction.SUPPRESS_STAY,0,"stay"),
            new ReplayEdge(5,null,EdgeAction.BREAK,0,"new"),
            new ReplayEdge(6,5L,EdgeAction.KEEP,32,"walk"),
            new ReplayEdge(7,6L,EdgeAction.KEEP,0,"duplicate"),
            new ReplayEdge(8,7L,EdgeAction.SUPPRESS_STAY,0,"stay")));
        assertEquals(List.of(List.of(2L,3L),List.of(5L,6L)),paths);
        assertTrue(geometry.sections(List.of(new ReplayEdge(2,null,EdgeAction.BREAK,0,"alone"))).isEmpty());
    }
    @Test public void arrowsFollowEachSectionAndSkipTheGap() {
        var arrows=geometry.arrows(List.of(List.of(new Pixel(0,0),new Pixel(120,0)),
            List.of(new Pixel(400,120),new Pixel(400,0))),100,500,500);
        assertEquals(2,arrows.size());
        assertEquals(0,arrows.get(0).getDegrees(),.01);
        assertEquals(-90,arrows.get(1).getDegrees(),.01);
        assertEquals(400,arrows.get(1).getPoint().getX(),.01);
        assertTrue(geometry.overlapping(new Pixel(0,0),new Pixel(12,12),32));
        assertFalse(geometry.overlapping(new Pixel(0,0),new Pixel(36,36),32));
    }
}
