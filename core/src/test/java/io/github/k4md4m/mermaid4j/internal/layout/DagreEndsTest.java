// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.util.List;
import org.junit.jupiter.api.Test;

class DagreEndsTest {

    private static final NodeBox NODE = new NodeBox("a", 100, 100, 80, 40, 0, 0);

    /** The end of the edge B-->C, which arrives from above the middle of the left side of C. */
    private static void assertEndsAt(String nodeC, double x, double y) {
        Layout layout = DagreLayout.of(FlowchartParser.parse("""
                ---
                config:
                  layout: dagre
                ---
                flowchart LR
                B-->%s
                A-->C
                A-->D-->C
                """.formatted(nodeC))).orElseThrow();
        List<Point> points = layout.edges().get(0).points();
        Point end = points.get(points.size() - 1);
        assertEquals(x, end.x(), 0.5);
        assertEquals(y, end.y(), 0.5);
    }

    @Test
    void endsOnDiamond() {
        assertEndsAt("C{dia}", 441.3, 64.2);
    }

    @Test
    void endsOnHexagon() {
        assertEndsAt("C{{hexagon}}", 433.0, 51.3);
    }

    @Test
    void endsOnCircle() {
        assertEndsAt("C((cir))", 421.3, 66.4);
    }

    @Test
    void endsOnDoubleCircle() {
        assertEndsAt("C(((dbl)))", 422.2, 60.2);
    }

    @Test
    void endsOnCylinderCap() {
        assertEndsAt("C[(db)]", 412.2, 57.9);
    }

    @Test
    void keepsEndOnRectangle() {
        Point boxEnd = new Point(60, 90);

        assertSame(boxEnd, DagreEnds.onOutline(NodeShape.RECT, NODE, boxEnd, new Point(20, 80), false));
    }

    @Test
    void keepsBoxPointWhenNeighbourIsInsideOutline() {
        Point boxEnd = new Point(60, 100);

        assertSame(boxEnd, DagreEnds.onOutline(NodeShape.DIAMOND, NODE, boxEnd, new Point(90, 100), false));
    }

    @Test
    void keepsEndOnStraightSideOfCylinder() {
        Point boxEnd = new Point(60, 102);

        assertEquals(boxEnd, DagreEnds.onOutline(NodeShape.CYLINDER, NODE, boxEnd, new Point(20, 104), false));
    }

    @Test
    void usesShallowerHexagonSidesInClassicLook() {
        Point neighbour = new Point(40, 60);
        Point neo = DagreEnds.onOutline(NodeShape.HEXAGON, NODE, new Point(70, 80), neighbour, false);
        Point classic = DagreEnds.onOutline(NodeShape.HEXAGON, NODE, new Point(70, 80), neighbour, true);

        assertEquals(71.03, neo.x(), 0.01);
        assertEquals(80.69, neo.y(), 0.01);
        assertEquals(70, classic.x(), 0.01);
        assertEquals(80, classic.y(), 0.01);
    }
}
