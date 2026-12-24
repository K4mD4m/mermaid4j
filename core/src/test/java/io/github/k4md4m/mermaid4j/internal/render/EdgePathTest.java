// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.Point;
import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import java.awt.geom.Path2D;
import java.util.List;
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
}
