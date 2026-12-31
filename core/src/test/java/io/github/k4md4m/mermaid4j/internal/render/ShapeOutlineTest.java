// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void stadiumCapsAreCircularCurves() {
        List<ShapeOutline.Segment> segments = path(NodeShape.STADIUM).segments();
        ShapeOutline.Segment cap = segments.get(2);
        assertEquals(ShapeOutline.Segment.Op.CUBIC, cap.op());
        // The cap ends at the middle of the right side and its control points stay within the box.
        assertEquals(50, cap.args()[4]);
        assertEquals(0, cap.args()[5]);
        assertEquals(30 + 20 * 0.5522847498307936, cap.args()[0], 1e-9);
    }

    @Test
    void documentOutlinesAreClosed() {
        for (NodeShape s : new NodeShape[] {NodeShape.DOCUMENT, NodeShape.LINED_DOCUMENT, NodeShape.TAGGED_DOCUMENT,
                NodeShape.STACKED_DOCUMENT}) {
            for (ShapeOutline.Part part : ShapeOutline.of(s, 100, 60).parts()) {
                List<ShapeOutline.Segment> segs = ((ShapeOutline.Path) part).segments();
                assertEquals(ShapeOutline.Segment.Op.CLOSE, segs.get(segs.size() - 1).op());
            }
        }
    }

    @Test
    void linedRectHasInnerLine() {
        ShapeOutline.Path p = (ShapeOutline.Path) ShapeOutline.of(NodeShape.LINED_RECT, 160, 45).parts().get(0);
        assertEquals("M -72,-22.5 L 80,-22.5 L 80,22.5 L -80,22.5 L -80,-22.5 L -72,-22.5 L -72,22.5 Z", p.data());
    }

    @Test
    void dividedRectHasInnerLine() {
        ShapeOutline.Path p = (ShapeOutline.Path) ShapeOutline.of(NodeShape.DIVIDED_RECT, 136, 44.4).parts().get(0);
        assertEquals("M -68,-14.8 L 68,-14.8 L 68,22.2 L -68,22.2 L -68,-22.2 L 68,-22.2 L 68,-14.8 Z", p.data());
    }

    @Test
    void stackedRectIsOuterAndInnerPath() {
        List<String> d = data(NodeShape.STACKED_RECT, 172, 65);
        assertEquals(List.of("M -86,-12.5 L -86,32.5 L 66,32.5 L 66,22.5 L 76,22.5 L 76,12.5 L 86,12.5 L 86,-32.5 "
                + "L -66,-32.5 L -66,-22.5 L -76,-22.5 L -76,-12.5 Z",
                "M -76,-12.5 L 66,-12.5 L 66,22.5 L 76,22.5 L 76,-22.5 L -76,-22.5 Z"), d);
    }

    @Test
    void taggedRectIsTheBoxAndACornerTriangle() {
        List<String> d = data(NodeShape.TAGGED_RECT, 161, 45);
        assertEquals(List.of("M -80.5,-22.5 L 80.5,-22.5 L 80.5,22.5 L -80.5,22.5 Z",
                "M 71.5,22.5 L 80.5,22.5 L 80.5,13.5 Z"), d);
    }

    @Test
    void diamondIsShiftedHalfPixelRight() {
        assertEquals("0.5,-20 50.5,0 0.5,20 -49.5,0", path(NodeShape.DIAMOND).points());
    }

    @Test
    void cylinderUsesRelativeArcsWithRawArguments() {
        String d = path(NodeShape.CYLINDER).data();
        assertTrue(d.startsWith("M -50,-8.889 a 50,11.111 0 0 0 100,0 a 50,11.111 0 0 0 -100,0 l 0,17.778 "), d);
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

    @Test
    void bangOutlineFillsItsBox() {
        ShapeOutline outline = ShapeOutline.drawn(NodeShape.BANG, 250, 100);
        assertEquals(1, outline.parts().size());
        ShapeOutline.Path p = (ShapeOutline.Path) outline.parts().get(0);
        assertTrue(p.data().startsWith("M -100,-40 a 30,30 0 0 0 50,-8 a 30,30 0 0 0 50,0"), p.data());
        assertTrue(p.data().contains("a 24,24 0 0 0 0,27.2"), p.data());
        // Every arc ends at a tip; the tips span the box, shifted right and down by a fortieth of the path size.
        assertArrayEquals(new double[] {-120, -48, 130, 52}, endPointBounds(p), 1e-9);
    }

    @Test
    void folderHasATab() {
        ShapeOutline outline = ShapeOutline.drawn(NodeShape.FOLDER, 150, 58);
        assertEquals("M -75,-29 L -18,-29 L -18,-21 L 75,-21 L 75,29 L -75,29 Z",
                ((ShapeOutline.Path) outline.parts().get(0)).data());
    }

    /** Walks a path and returns the bounding box of its end points as {minX, minY, maxX, maxY}. */
    private static double[] endPointBounds(ShapeOutline.Path p) {
        double[] b = {1e9, 1e9, -1e9, -1e9};
        double x = 0;
        double y = 0;
        for (ShapeOutline.Segment s : p.segments()) {
            double[] a = s.args();
            if (a.length == 0) {
                continue;
            }
            double ex = a[a.length - 2];
            double ey = a[a.length - 1];
            x = s.relative() ? x + ex : ex;
            y = s.relative() ? y + ey : ey;
            b[0] = Math.min(b[0], x);
            b[1] = Math.min(b[1], y);
            b[2] = Math.max(b[2], x);
            b[3] = Math.max(b[3], y);
        }
        return b;
    }

    private static ShapeOutline.Path second(NodeShape shape, double w, double h) {
        List<ShapeOutline.Part> parts = ShapeOutline.of(shape, w, h).parts();
        assertEquals(2, parts.size());
        assertEquals(ShapeOutline.box(w, h).data(), ((ShapeOutline.Path) parts.get(0)).data());
        return assertInstanceOf(ShapeOutline.Path.class, parts.get(1));
    }

    @Test
    void braceRightIsAnOpenStrokeOnTheRightOfItsBox() {
        ShapeOutline.Path p = second(NodeShape.BRACE_RIGHT, 166, 55);
        assertEquals("M 73,-27.5 a 5,5 0 0 1 5,5 L 78,-5 a 5,5 0 0 0 5,5 a 5,5 0 0 0 -5,5 L 78,22.5 a 5,5 0 0 1 -5,5",
                p.data());
        assertEquals(ShapeOutline.Segment.Op.ARC, p.segments().get(p.segments().size() - 1).op());
        assertFalse(p.data().contains("Z"));
        assertArrayEquals(new double[] {73, -27.5, 83, 27.5}, endPointBounds(p), 1e-9);
    }

    @Test
    void bracesAreTwoOpenStrokesInsideTheBox() {
        ShapeOutline.Path p = second(NodeShape.BRACES, 173, 55);
        assertFalse(p.data().contains("Z"));
        assertEquals(2, p.segments().stream().filter(s -> s.op() == ShapeOutline.Segment.Op.MOVE).count());
        double[] b = endPointBounds(p);
        assertEquals(-27.5, b[1], 1e-9);
        assertEquals(27.5, b[3], 1e-9);
        assertEquals(-b[0], b[2], 1e-9);
    }

    @Test
    void bracesGrowWithTheHeightOfTheBox() {
        double[] b = endPointBounds(second(NodeShape.BRACE_RIGHT, 300, 120));
        assertEquals(-60, b[1], 1e-9);
        assertEquals(60, b[3], 1e-9);
        assertEquals(150, b[2], 1e-9);
    }

    @Test
    void boltIsAClosedZigzagInsideItsBox() {
        ShapeOutline.Path p = second(NodeShape.BOLT, 35, 70);
        assertEquals("M 17.5,-35 L -17.5,3.5 L 3.5,3.5 L -17.5,35 L 17.5,-3.5 L -3.5,-3.5 Z", p.data());
    }

    @Test
    void flagIsASineWaveRectangle() {
        ShapeOutline.Path p = second(NodeShape.FLAG, 152, 61.5);
        assertTrue(p.data().startsWith("M -76,25.625 L -76,25.625 L "), p.data());
        assertTrue(p.data().endsWith("Z"));
        double[] b = endPointBounds(p);
        assertEquals(-76, b[0], 1e-9);
        assertEquals(76, b[2], 1e-9);
        assertEquals(-30.75, b[1], 0.3);
        assertEquals(30.75, b[3], 0.3);
        assertEquals(105, p.segments().size());
    }

    @Test
    void delayHasAHalfRoundRightEnd() {
        assertEquals("M -78.6,-22.5 L 56.1,-22.5 a 22.5,22.5 0 0 1 22.5,22.5 a 22.5,22.5 0 0 1 -22.5,22.5 L -78.6,22.5 Z",
                second(NodeShape.DELAY, 157.2, 45).data());
    }

    @Test
    void curvedTrapezoidIsPointedOnTheLeftAndRoundOnTheRight() {
        assertEquals("M 72.5,-22.5 L -83.75,-22.5 L -95,0 L -83.75,22.5 L 72.5,22.5 a 22.5,22.5 0 0 0 22.5,-22.5 a 22.5,22.5 0 0 0 -22.5,-22.5 Z",
                second(NodeShape.CURVED_TRAPEZOID, 190, 45).data());
    }

    @Test
    void bowRectBulgesOnTheLeftAndIsHollowOnTheRight() {
        double rx = 16.5 / (2.5 + 33 / 50.0);
        ShapeOutline.Path p = second(NodeShape.BOW_RECT, 152 + rx, 33);
        assertEquals("M " + SvgWriter.num(76 + rx / 2) + ",-16.5", p.data().substring(0, p.data().indexOf(" L")));
        String r = SvgWriter.num(rx);
        assertTrue(p.data().contains(" a " + r + ",16.5 0 0 0 -" + r + ",16.5 a " + r + ",16.5 0 0 0 " + r + ",16.5 L "),
                p.data());
        assertTrue(p.data().contains(" a " + r + ",16.5 0 0 1 -" + r + ",-16.5 a " + r + ",16.5 0 0 1 " + r + ",-16.5 Z"),
                p.data());
    }

    @Test
    void notchedPentagonCutsBothTopCorners() {
        ShapeOutline outline = ShapeOutline.drawn(NodeShape.NOTCHED_PENTAGON, 150, 50);
        assertEquals(1, outline.parts().size());
        assertEquals("M -60,-25 L 60,-25 L 75,-15 L 75,25 L -75,25 L -75,-15 Z",
                ((ShapeOutline.Path) outline.parts().get(0)).data());
    }

    @Test
    void braceLeftIsAnOpenUnfilledStrokeOnTheLeftOfItsBox() {
        ShapeOutline.Path p = second(NodeShape.BRACE_LEFT, 151.8, 43);
        assertEquals("M -62.1,21.5 a 5,5 0 0 1 -5,-5 L -67.1,5 a 5,5 0 0 0 -5,-5 a 5,5 0 0 0 5,-5 L -67.1,-16.5"
                + " a 5,5 0 0 1 5,-5", p.data());
        assertFalse(p.data().contains("Z"));
        assertFalse(ShapeOutline.isFilled(NodeShape.BRACE_LEFT));
        assertEquals(1, ShapeOutline.drawn(NodeShape.BRACE_LEFT, 151.8, 43).parts().size());
    }

    @Test
    void tallBraceLeftReachesTheLeftEdgeOfItsBox() {
        double[] b = endPointBounds(second(NodeShape.BRACE_LEFT, 162, 120));
        assertEquals(-81, b[0], 1e-9);
        assertEquals(-60, b[1], 1e-9);
        assertEquals(60, b[3], 1e-9);
    }

    @Test
    void onlyTheBracesAreUnfilled() {
        assertFalse(ShapeOutline.isFilled(NodeShape.BRACES));
        assertFalse(ShapeOutline.isFilled(NodeShape.BRACE_RIGHT));
        assertTrue(ShapeOutline.isFilled(NodeShape.BOLT));
        assertEquals(1, ShapeOutline.drawn(NodeShape.BOW_RECT, 157.2, 33).parts().size());
    }

    @Test
    void hourglassStrokesFourOpenEdgesAndFillsOneClosedPath() {
        ShapeOutline outline = ShapeOutline.drawn(NodeShape.HOURGLASS, 40, 40);
        ShapeOutline.Path fill = assertInstanceOf(ShapeOutline.Path.class, outline.parts().get(0));
        assertEquals(1, outline.parts().size());
        assertEquals(ShapeOutline.Segment.Op.CLOSE, fill.segments().get(fill.segments().size() - 1).op());
        List<ShapeOutline.Part> strokes = outline.strokes();
        assertEquals(4, strokes.size());
        for (ShapeOutline.Part edge : strokes) {
            List<ShapeOutline.Segment> segments = assertInstanceOf(ShapeOutline.Path.class, edge).segments();
            assertEquals(2, segments.size());
            assertEquals(ShapeOutline.Segment.Op.MOVE, segments.get(0).op());
            assertEquals(ShapeOutline.Segment.Op.LINE, segments.get(1).op());
        }
    }

    @Test
    void classicLookDrawsShallowerHexagonPointsAndCloserRings() {
        ShapeOutline.Path neo = assertInstanceOf(ShapeOutline.Path.class,
                ShapeOutline.drawn(NodeShape.HEXAGON, 140, 40, false).parts().get(0));
        ShapeOutline.Path classic = assertInstanceOf(ShapeOutline.Path.class,
                ShapeOutline.drawn(NodeShape.HEXAGON, 140, 40, true).parts().get(0));
        assertTrue(neo.points().contains("-58.57"), neo.points());
        assertTrue(classic.points().contains("-60"), classic.points());
        assertEquals(List.of(new ShapeOutline.Circle(50), new ShapeOutline.Circle(45)),
                ShapeOutline.drawn(NodeShape.DOUBLE_CIRCLE, 100, 100, true).parts());
        assertEquals(List.of(new ShapeOutline.Circle(50), new ShapeOutline.Circle(38)),
                ShapeOutline.drawn(NodeShape.DOUBLE_CIRCLE, 100, 100, false).parts());
    }
}
