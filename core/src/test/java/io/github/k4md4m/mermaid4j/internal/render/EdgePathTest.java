// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.Point;
import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class EdgePathTest {

    private static Path2D basis(List<Point> points) {
        return EdgePath.toPath2D(EdgePath.basis(points));
    }

    @Test
    void trimPullsArrowHeadEndBack() {
        List<Point> out = EdgePath.trim(List.of(new Point(0, 0), new Point(40, 0)), ArrowHead.NONE,
                ArrowHead.POINT);
        assertEquals(new Point(0, 0), out.get(0));
        assertEquals(36, out.get(1).x(), 1e-9);
    }

    @Test
    void trimKeepsCircleEnds() {
        List<Point> in = List.of(new Point(0, 0), new Point(40, 0));
        assertEquals(in, EdgePath.trim(in, ArrowHead.CIRCLE, ArrowHead.CROSS));
    }

    @Test
    void roundedCornerStaysInsideTheBend() {
        List<EdgePath.Command> path = EdgePath.rounded(
                List.of(new Point(0, 0), new Point(50, 0), new Point(50, 50)), List.of());
        assertEquals(List.of(EdgePath.Kind.MOVE, EdgePath.Kind.LINE, EdgePath.Kind.QUAD, EdgePath.Kind.LINE),
                path.stream().map(EdgePath.Command::kind).toList());
        double cut = 5 * Math.sqrt(2);
        assertEquals(50 - cut, path.get(1).points().get(0).x(), 1e-9);
        assertEquals(new Point(50, 0), path.get(2).points().get(0));
        assertEquals(cut, path.get(2).points().get(1).y(), 1e-9);
        assertEquals(new Point(50, 50), path.get(3).points().get(0));
    }

    @Test
    void basisOfTwoPointsIsALine() {
        Path2D path = basis(List.of(new Point(0, 0), new Point(10, 0)));
        assertEquals(10, path.getCurrentPoint().getX(), 1e-9);
        assertEquals(0, path.getBounds2D().getHeight(), 1e-9);
    }

    @Test
    void basisEndsOnTheLastPointAndCutsTheCorner() {
        Path2D path = basis(List.of(new Point(0, 0), new Point(50, 0), new Point(50, 50)));
        assertEquals(50, path.getCurrentPoint().getX(), 1e-9);
        assertEquals(50, path.getCurrentPoint().getY(), 1e-9);
        assertFalse(path.contains(49.5, 0.5), "path is a curve, not a filled corner");
        assertTrue(path.getBounds2D().getMaxX() <= 50 + 1e-9);
    }

    @Test
    void ofTrimsTheRouteAndJumpsOverHops() {
        EdgeHops.Hop hop = new EdgeHops.Hop(0, 20, new Point(14, 0), new Point(26, 0), 6, 1);
        List<EdgePath.Command> path = EdgePath.of(List.of(new Point(0, 0), new Point(100, 0)), ArrowHead.NONE,
                ArrowHead.POINT, false, "linear", List.of(hop));
        assertEquals(List.of(EdgePath.Kind.MOVE, EdgePath.Kind.LINE, EdgePath.Kind.ARC, EdgePath.Kind.LINE),
                path.stream().map(EdgePath.Command::kind).toList());
        assertEquals(new Point(14, 0), path.get(1).points().get(0));
        assertEquals(new Point(26, 0), path.get(2).points().get(0));
        assertEquals(Optional.of(hop), path.get(2).hop());
        assertEquals(new Point(96, 0), path.get(3).points().get(0));
    }

    @Test
    void ofDrawsDagreRoutesAsCurvesWithoutHops() {
        EdgeHops.Hop hop = new EdgeHops.Hop(0, 20, new Point(14, 0), new Point(26, 0), 6, 1);
        List<EdgePath.Command> path = EdgePath.of(
                List.of(new Point(0, 0), new Point(50, 0), new Point(50, 50)), ArrowHead.NONE, ArrowHead.NONE,
                true, "", List.of(hop));
        assertEquals(List.of(EdgePath.Kind.MOVE, EdgePath.Kind.LINE, EdgePath.Kind.CUBIC, EdgePath.Kind.CUBIC,
                EdgePath.Kind.LINE), path.stream().map(EdgePath.Command::kind).toList());
    }

    @Test
    void drawsLinearAndStepCurves() {
        assertEquals("M0,0 L10,20 L30,60", dagre("linear"));
        assertEquals("M0,0 L5,0 L5,20 L20,20 L20,60 L30,60", dagre("step"));
        assertEquals("M0,0 L0,20 L10,20 L10,60 L30,60", dagre("stepBefore"));
        assertEquals("M0,0 L10,0 L10,20 L30,20 L30,60", dagre("stepAfter"));
    }

    @Test
    void unknownCurveIsBasis() {
        List<Point> route = List.of(new Point(0, 0), new Point(10, 20), new Point(30, 60));
        for (String curve : List.of("", "basis", "Linear", "cardinal", "rounded")) {
            assertEquals(EdgePath.basis(route),
                    EdgePath.of(route, ArrowHead.NONE, ArrowHead.NONE, true, curve, List.of()), curve);
        }
    }

    // The data-points of the edges A to B (straight on after one bend) and B to E (bends twice) of
    // "A --> B & C & D, B --> E, C --> F --> E, D --> E, A --> E", laid out by dagre.
    private static final List<Point> A_TO_B = List.of(new Point(311, 42.414191419141915), new Point(84, 78),
            new Point(84, 125.5), new Point(84, 173), new Point(84, 198));
    private static final List<Point> B_TO_E = List.of(new Point(84, 243), new Point(84, 268),
            new Point(311, 303.5858085808581));

    @Test
    void drawsBumpAndMonotoneCurves() {
        // The d attributes of the reference SVGs of mermaid-cli with mermaid 12.4.1.
        assertPath("M311,42.414C197.5,42.414,197.5,78,84,78C84,78,84,125.5,84,125.5C84,125.5,84,173,84,173"
                + "C84,173,84,194,84,194", "bumpX", A_TO_B);
        assertPath("M311,42.414C311,60.207,84,60.207,84,78C84,101.75,84,101.75,84,125.5"
                + "C84,149.25,84,149.25,84,173C84,183.5,84,183.5,84,194", "bumpY", A_TO_B);
        assertPath("M311,42.414C235.333,48.345,159.667,54.276,84,78C84,78,84,125.5,84,125.5"
                + "C84,125.5,84,173,84,173C84,173,84,194,84,194", "monotoneX", A_TO_B);
        assertPath("M311,42.414C197.5,54.276,84,66.138,84,78C84,93.833,84,109.667,84,125.5"
                + "C84,141.333,84,157.167,84,173C84,180,84,187,84,194", "monotoneY", A_TO_B);
        assertPath("M84,243C84,243,84,268,84,268C195.524,268,195.524,302.966,307.048,302.966", "bumpX", B_TO_E);
        assertPath("M84,243C84,255.5,84,255.5,84,268C84,285.483,307.048,285.483,307.048,302.966", "bumpY",
                B_TO_E);
        assertPath("M84,243C84,243,84,268,84,268C158.349,291.311,232.699,297.139,307.048,302.966", "monotoneX",
                B_TO_E);
        assertPath("M84,243C84,251.333,84,259.667,84,268C84,279.655,195.524,291.311,307.048,302.966",
                "monotoneY", B_TO_E);
    }

    @Test
    void monotoneCurvesTurnAsD3Does() {
        // Printed by d3-shape 3.2.1: the route goes up and down, stands still in x and in y, and turns back.
        List<Point> route = List.of(new Point(0, 0), new Point(10, 20), new Point(10, 20), new Point(30, 5),
                new Point(30, 40), new Point(20, 40));
        assertUntrimmedPath("M0,0C3.333,10,6.667,20,10,20C16.667,20,23.333,5,30,5C30,5,30,40,30,40"
                + "C26.667,40,23.333,40,20,40", "monotoneX", route);
        assertUntrimmedPath("M0,0C5,6.667,10,13.333,10,20C10,15,30,10,30,5C30,16.667,30,28.333,30,40"
                + "C30,40,20,40,20,40", "monotoneY", route);
    }

    @Test
    void repeatedPointsGiveFiniteCoordinates() {
        Point p = new Point(5, 5);
        Point q = new Point(10, 20);
        for (String curve : List.of("bumpX", "bumpY", "monotoneX", "monotoneY")) {
            for (List<Point> route : List.of(List.of(p, p), List.of(p, p, p), List.of(p, p, q), List.of(p, q, q),
                    List.of(p, q, q, p), List.of(p, q, p))) {
                for (EdgePath.Command command : EdgePath.of(route, ArrowHead.POINT, ArrowHead.POINT, true, curve,
                        List.of())) {
                    for (Point point : command.points()) {
                        assertTrue(Double.isFinite(point.x()) && Double.isFinite(point.y()), curve + " " + route);
                    }
                }
            }
        }
        // Printed by d3-shape 3.2.1: two points that differ are left, so the line is straight.
        assertUntrimmedPath("M0,0L10,20", "monotoneX", List.of(new Point(0, 0), new Point(0, 0), new Point(10, 20)));
        assertUntrimmedPath("M0,0L10,20", "monotoneY", List.of(new Point(0, 0), new Point(0, 0), new Point(10, 20)));
    }

    // An edge with an arrow head at its end, as the reference draws it.
    private static void assertPath(String expected, String curve, List<Point> route) {
        assertCommands(expected,
                EdgePath.of(route, ArrowHead.NONE, ArrowHead.POINT, true, curve, List.of()), curve);
    }

    private static void assertUntrimmedPath(String expected, String curve, List<Point> route) {
        assertCommands(expected,
                EdgePath.of(route, ArrowHead.NONE, ArrowHead.NONE, true, curve, List.of()), curve);
    }

    /** Compares the commands with SVG path data of M, L and C commands, to 0.01. */
    private static void assertCommands(String expected, List<EdgePath.Command> actual, String curve) {
        String[] parts = expected.split("(?=[MLC])");
        assertEquals(parts.length, actual.size(), curve);
        for (int i = 0; i < parts.length; i++) {
            EdgePath.Command command = actual.get(i);
            assertEquals(parts[i].charAt(0), command.kind().name().charAt(0), curve);
            String[] numbers = parts[i].substring(1).split(",");
            assertEquals(numbers.length, 2 * command.points().size(), curve);
            for (int j = 0; j < numbers.length; j++) {
                Point point = command.points().get(j / 2);
                assertEquals(Double.parseDouble(numbers[j]), j % 2 == 0 ? point.x() : point.y(), 0.01,
                        curve + " command " + i);
            }
        }
    }

    /** The commands of a three-point dagre route, as move and line letters with their points. */
    private static String dagre(String curve) {
        List<EdgePath.Command> path = EdgePath.of(
                List.of(new Point(0, 0), new Point(10, 20), new Point(30, 60)), ArrowHead.NONE, ArrowHead.NONE,
                true, curve, List.of());
        return path.stream()
                .map(c -> (c.kind() == EdgePath.Kind.MOVE ? "M" : c.kind() == EdgePath.Kind.LINE ? "L" : "?")
                        + (int) c.points().get(0).x() + "," + (int) c.points().get(0).y())
                .collect(Collectors.joining(" "));
    }
}
