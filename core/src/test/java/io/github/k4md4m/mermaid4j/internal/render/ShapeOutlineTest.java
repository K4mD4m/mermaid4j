// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShapeOutlineTest {

    private static ShapeOutline.Path path(NodeShape shape) {
        return assertInstanceOf(ShapeOutline.Path.class, ShapeOutline.of(shape, 100, 40).parts().get(0));
    }

    @Test
    void rectShapesAreOneRectangleAroundTheOrigin() {
        ShapeOutline.Rect r = assertInstanceOf(ShapeOutline.Rect.class,
                ShapeOutline.of(NodeShape.RECT, 100, 40).parts().get(0));
        assertEquals(new ShapeOutline.Rect(-50, -20, 100, 40, 0), r);
        assertEquals(12, ((ShapeOutline.Rect) ShapeOutline.of(NodeShape.ROUND, 100, 40).parts().get(0)).radius());
    }

    @Test
    void circleShapesAreCircles() {
        assertEquals(List.of(new ShapeOutline.Circle(50)), ShapeOutline.of(NodeShape.CIRCLE, 100, 40).parts());
        assertEquals(List.of(new ShapeOutline.Circle(50), new ShapeOutline.Circle(38)),
                ShapeOutline.of(NodeShape.DOUBLE_CIRCLE, 100, 40).parts());
    }

    @Test
    void diamondPointsListTheFourCorners() {
        assertEquals("0,-20 50,0 0,20 -50,0", path(NodeShape.DIAMOND).points());
    }

    @Test
    void cylinderUsesRelativeArcsWithRawArguments() {
        String d = path(NodeShape.CYLINDER).data();
        assertTrue(d.startsWith("M -50,-20 a 50,11.111 0 0 0 100,0 a 50,11.111 0 0 0 -100,0 l 0,40 "), d);
        ShapeOutline.Segment arc = path(NodeShape.CYLINDER).segments().get(1);
        assertEquals(ShapeOutline.Segment.Op.ARC, arc.op());
        assertTrue(arc.relative());
        assertArrayEquals(new double[] {50, 50 / 4.5, 0, 0, 0, 100, 0}, arc.args(), 1e-9);
    }

    @Test
    void documentShapesHaveOnePathPerSvgPath() {
        assertEquals(1, ShapeOutline.of(NodeShape.DOCUMENT, 152, 67.5).parts().size());
        assertEquals(2, ShapeOutline.of(NodeShape.TAGGED_DOCUMENT, 165, 63.75).parts().size());
        assertEquals(2, ShapeOutline.of(NodeShape.STACKED_DOCUMENT, 172, 127.25).parts().size());
    }

    @Test
    void shapesWithoutOwnOutlineAreBoxes() {
        assertEquals("M -50,-20 L 50,-20 L 50,20 L -50,20 Z", path(NodeShape.ICON).data());
    }

    private static final String BOX = "M -7,-7 L 7,-7 L 7,7 L -7,7 Z";

    private static List<String> data(NodeShape shape, double w, double h) {
        return ShapeOutline.of(shape, w, h).parts().stream().map(p -> ((ShapeOutline.Path) p).data()).toList();
    }

    @Test
    void framedCircleIsBoxOuterCircleAndInnerDot() {
        List<String> d = data(NodeShape.FRAMED_CIRCLE, 14, 14);
        assertEquals(3, d.size());
        assertEquals(BOX, d.get(0));
        assertTrue(d.get(1).startsWith("M 7,0 a 7,7 0 0 1 -7,7 "), d.get(1));
        assertTrue(d.get(2).startsWith("M 2.5,0 a 2.5,2.5 0 0 1 -2.5,2.5 "), d.get(2));
    }

    @Test
    void filledCircleIsBoxAndCircle() {
        List<String> d = data(NodeShape.FILLED_CIRCLE, 14, 14);
        assertEquals(2, d.size());
        assertEquals(BOX, d.get(0));
        assertTrue(d.get(1).startsWith("M 7,0 a 7,7 0 0 1 -7,7 "), d.get(1));
    }

    @Test
    void crossedCircleAddsTheDiagonalsInsideTheCircle() {
        List<String> d = data(NodeShape.CROSSED_CIRCLE, 60, 60);
        assertEquals(3, d.size());
        assertTrue(d.get(1).startsWith("M 30,0 a 30,30 0 0 1 -30,30 "), d.get(1));
        assertEquals("M -21.213,21.213 L 21.213,-21.213 M -21.213,-21.213 L 21.213,21.213", d.get(2));
    }

    @Test
    void forkIsABarThatFillsItsBox() {
        List<String> d = data(NodeShape.FORK, 70, 10);
        assertEquals(List.of("M -35,-5 L 35,-5 L 35,5 L -35,5 Z", "M -35,-5 L 35,-5 L 35,5 L -35,5 Z"), d);
    }

    @Test
    void hourglassIsABowTie() {
        List<String> d = data(NodeShape.HOURGLASS, 30, 30);
        assertEquals(2, d.size());
        assertEquals("M -15,-15 L 15,-15 L -15,15 L 15,15 Z", d.get(1));
    }

    @Test
    void drawnOutlineDropsTheBoundingBoxOfThoseShapesOnly() {
        assertEquals(2, ShapeOutline.drawn(NodeShape.FRAMED_CIRCLE, 14, 14).parts().size());
        assertEquals(1, ShapeOutline.drawn(NodeShape.HOURGLASS, 30, 30).parts().size());
        assertEquals(ShapeOutline.of(NodeShape.RECT, 100, 40), ShapeOutline.drawn(NodeShape.RECT, 100, 40));
    }

    @Test
    void segmentArgumentsAreCopied() {
        ShapeOutline.Segment s = ShapeOutline.Segment.line(1, 2);
        s.args()[0] = 9;
        assertArrayEquals(new double[] {1, 2}, s.args());
        List<ShapeOutline.Part> parts = new ArrayList<>(List.of(new ShapeOutline.Circle(1)));
        ShapeOutline o = new ShapeOutline(parts);
        parts.add(new ShapeOutline.Circle(2));
        assertEquals(1, o.parts().size());
        assertThrows(UnsupportedOperationException.class, () -> o.parts().add(new ShapeOutline.Circle(3)));
    }

    @Test
    void segmentsFormatAsSvgPathData() {
        ShapeOutline.Path p = new ShapeOutline.Path(List.of(ShapeOutline.Segment.move(0, 0),
                ShapeOutline.Segment.quad(1, 2, 3, 4), ShapeOutline.Segment.cubic(1, 2, 3, 4, 5, 6),
                ShapeOutline.Segment.close()));
        assertEquals("M 0,0 Q 1,2 3,4 C 1,2 3,4 5,6 Z", p.data());
    }

    @Test
    void mediaShiftMovesThePictureAwayFromTheLabel() {
        assertEquals(-12, ShapeOutline.mediaShift(16, false), 1e-9);
        assertEquals(12, ShapeOutline.mediaShift(16, true), 1e-9);
    }
}
