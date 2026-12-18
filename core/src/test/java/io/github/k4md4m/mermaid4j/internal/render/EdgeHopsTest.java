// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute;
import io.github.k4md4m.mermaid4j.internal.layout.Point;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EdgeHopsTest {

    private static EdgeRoute route(Point... points) {
        return new EdgeRoute(0, List.of(points), new Point(0, 0), 0, 0);
    }

    @Test
    void horizontalPieceJumpsOverVerticalOne() {
        Map<Integer, List<EdgeHops.Hop>> hops = EdgeHops.find(List.of(
                route(new Point(0, 50), new Point(100, 50)), route(new Point(50, 0), new Point(50, 100))));
        assertEquals(1, hops.size());
        EdgeHops.Hop h = hops.get(0).get(0);
        assertEquals(new Point(44, 50), h.before());
        assertEquals(new Point(56, 50), h.after());
        assertEquals(1, h.sweep());
    }

    @Test
    void leftwardPieceSweepsTheOtherWay() {
        Map<Integer, List<EdgeHops.Hop>> hops = EdgeHops.find(List.of(
                route(new Point(50, 0), new Point(50, 100)), route(new Point(100, 50), new Point(0, 50))));
        assertEquals(0, hops.get(1).get(0).sweep());
    }

    @Test
    void touchingEndsAreNoCrossing() {
        assertTrue(EdgeHops.find(List.of(
                route(new Point(0, 50), new Point(50, 50)), route(new Point(50, 0), new Point(50, 100)))).isEmpty());
    }

    @Test
    void hopTooCloseToABendIsDropped() {
        Map<Integer, List<EdgeHops.Hop>> hops = EdgeHops.find(List.of(
                route(new Point(0, 0), new Point(100, 0), new Point(100, 80)),
                route(new Point(94, -10), new Point(94, 10))));
        assertNull(hops.get(0));
    }
}
