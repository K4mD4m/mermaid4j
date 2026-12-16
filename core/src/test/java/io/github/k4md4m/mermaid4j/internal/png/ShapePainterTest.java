// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline.Segment;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShapePainterTest {

    @Test
    void relativeSegmentsStartAtTheCurrentPoint() {
        Path2D.Double p = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(10, 20),
                Segment.lineBy(5, 0), Segment.lineBy(0, 7))));
        assertEquals(new Rectangle2D.Double(10, 20, 5, 7), p.getBounds2D());
        assertEquals(15, p.getCurrentPoint().getX(), 1e-9);
        assertEquals(27, p.getCurrentPoint().getY(), 1e-9);
    }

    @Test
    void arcEndsAtItsEndPointAndBulgesOnTheSweepSide() {
        // From (-50, 0) to (50, 0): sweep on turns clockwise on screen, over the top; sweep off goes below.
        Path2D.Double up = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(-50, 0),
                Segment.arcBy(50, 10, true, 100, 0))));
        assertEquals(50, up.getCurrentPoint().getX(), 1e-9);
        assertEquals(0, up.getCurrentPoint().getY(), 1e-9);
        assertEquals(-10, up.getBounds2D().getMinY(), 1e-6);
        assertEquals(0, up.getBounds2D().getMaxY(), 1e-9);
        Path2D.Double down = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(-50, 0),
                Segment.arcBy(50, 10, false, 100, 0))));
        assertEquals(10, down.getBounds2D().getMaxY(), 1e-6);
    }

    @Test
    void radiiTooSmallForTheChordAreScaledUp() {
        Path2D.Double p = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(0, 0),
                Segment.arcBy(1, 1, false, 20, 0))));
        assertEquals(10, p.getBounds2D().getMaxY(), 1e-6);
        assertEquals(20, p.getCurrentPoint().getX(), 1e-9);
    }

    @Test
    void cylinderCapsReachBeyondTheLayoutBox() {
        Path2D.Double p = ShapePainter.toPath((ShapeOutline.Path) ShapeOutline.of(NodeShape.CYLINDER, 100, 40)
                .parts().get(0));
        double ry = 50 / (2.5 + 100.0 / 50);
        assertEquals(-20 - ry, p.getBounds2D().getMinY(), 1e-6);
        assertEquals(20 + ry, p.getBounds2D().getMaxY(), 1e-6);
        assertEquals(-50, p.getBounds2D().getMinX(), 1e-6);
        assertEquals(50, p.getBounds2D().getMaxX(), 1e-6);
    }

    @Test
    void curvesAndCloseConvert() {
        Path2D.Double p = ShapePainter.toPath(new ShapeOutline.Path(List.of(Segment.move(0, 0),
                Segment.quad(5, 5, 10, 0), Segment.cubic(10, 5, 5, 10, 0, 10), Segment.close())));
        assertTrue(p.contains(5, 4));
    }

    @Test
    void partsBecomeAwtShapes() {
        Shape rect = ShapePainter.toShape(new ShapeOutline.Rect(-5, -5, 10, 10, 0));
        assertInstanceOf(Rectangle2D.class, rect);
        assertInstanceOf(RoundRectangle2D.class, ShapePainter.toShape(new ShapeOutline.Rect(-5, -5, 10, 10, 3)));
        Shape circle = ShapePainter.toShape(new ShapeOutline.Circle(4));
        assertInstanceOf(Ellipse2D.class, circle);
        assertEquals(new Rectangle2D.Double(-4, -4, 8, 8), circle.getBounds2D());
    }
}
