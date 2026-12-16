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
        assertEquals("M -50,-20 L 50,-20 L 50,20 L -50,20 Z", path(NodeShape.FORK).data());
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
