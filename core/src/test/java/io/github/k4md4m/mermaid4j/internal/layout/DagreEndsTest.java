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

    /** The end of the edge S-->A relative to the centre of A, which has S before it and a sibling y. */
    private static void assertEndsBesideCentre(String shape, String direction, boolean classic, double x) {
        Layout layout = DagreLayout.of(FlowchartParser.parse("""
                ---
                config:
                  layout: dagre
                %sflowchart %s
                A@{shape: %s, label: Hello}
                S[x]
                S --> A
                S --> C[y]
                """.formatted(classic ? "  look: classic\n  theme: default\n---\n" : "---\n", direction,
                shape))).orElseThrow();
        NodeBox a = layout.nodes().stream().filter(n -> n.id().equals("A")).findFirst().orElseThrow();
        List<Point> points = layout.edges().get(0).points();
        Point end = points.get(points.size() - 1);
        assertEquals(x, end.x() - a.cx(), 0.2, shape + " " + direction);
        assertEquals(0, end.y() - a.cy(), 0.2, shape + " " + direction);
    }

    @Test
    void endsOnSlantedSides() {
        for (String shape : List.of("lean-r", "lean-l", "trap-b")) {
            assertEndsBesideCentre(shape, "LR", false, -84);
            assertEndsBesideCentre(shape, "RL", false, 84);
            assertEndsBesideCentre(shape, "LR", true, -77.25);
        }
        assertEndsBesideCentre("trap-t", "LR", false, -102.75);
        assertEndsBesideCentre("trap-t", "RL", false, 102.75);
        assertEndsBesideCentre("trap-t", "LR", true, -88.5);
    }

    @Test
    void endsInTheNotchOfTheFlag() {
        assertEndsBesideCentre("odd", "LR", false, -75.38);
        assertEndsBesideCentre("odd", "RL", false, 86.62);
        assertEndsBesideCentre("odd", "LR", true, -62.6);
    }

    @Test
    void keepsEndOnFlatTopOfParallelogram() {
        Point boxEnd = new Point(105, 80);

        Point end = DagreEnds.onOutline(NodeShape.PARALLELOGRAM, NODE, boxEnd, new Point(110, 60), false);

        assertEquals(boxEnd.x(), end.x(), 1e-9);
        assertEquals(boxEnd.y(), end.y(), 1e-9);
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
