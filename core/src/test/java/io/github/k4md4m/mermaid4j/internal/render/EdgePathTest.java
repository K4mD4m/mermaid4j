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
