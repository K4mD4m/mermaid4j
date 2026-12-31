// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import org.junit.jupiter.api.Test;

class OutlineEndsTest {

    /** Asserts both sides of a w by h box at 100, 200, for a port {@code port} from its left (or top) border. */
    private static void assertSides(NodeShape shape, double w, double h, int main, double port,
            double near, double far) {
        double[] box = {100, 200, w, h};
        double cross = box[1 - main] + port;
        assertEquals(box[main] + near, OutlineEnds.main(shape, box, main, cross, false), 1e-6, "near side");
        assertEquals(box[main] + far, OutlineEnds.main(shape, box, main, cross, true), 1e-6, "far side");
    }

    @Test
    void diamondOutline() {
        assertSides(NodeShape.DIAMOND, 80, 80, 1, 40, 0, 80);
        assertSides(NodeShape.DIAMOND, 80, 80, 1, 20, 20, 60);
        assertSides(NodeShape.DIAMOND, 80, 80, 0, 60, 20, 60);
    }

    @Test
    void triangleOutline() {
        assertSides(NodeShape.TRIANGLE, 80, 80, 1, 40, 0, 80);
        assertSides(NodeShape.TRIANGLE, 80, 80, 1, 20, 40, 80);
        assertSides(NodeShape.TRIANGLE, 80, 80, 0, 40, 20, 60);
        assertSides(NodeShape.TRIANGLE, 80, 80, 0, 60, 10, 70);
    }

    @Test
    void flippedTriangleOutline() {
        assertSides(NodeShape.FLIPPED_TRIANGLE, 80, 80, 1, 40, 0, 80);
        assertSides(NodeShape.FLIPPED_TRIANGLE, 80, 80, 1, 60, 0, 40);
        assertSides(NodeShape.FLIPPED_TRIANGLE, 80, 80, 0, 40, 20, 60);
        assertSides(NodeShape.FLIPPED_TRIANGLE, 80, 80, 0, 20, 10, 70);
    }

    @Test
    void invertedTrapezoidOutline() {
        assertSides(NodeShape.INV_TRAPEZOID, 160, 40, 1, 80, 0, 40);
        assertSides(NodeShape.INV_TRAPEZOID, 160, 40, 1, 10, 0, 20);
        assertSides(NodeShape.INV_TRAPEZOID, 160, 40, 0, 20, 10, 150);
        assertSides(NodeShape.INV_TRAPEZOID, 160, 40, 0, 10, 5, 155);
    }

    @Test
    void asymmetricOutlineFollowsTheNotch() {
        assertSides(NodeShape.ASYMMETRIC, 100, 40, 0, 20, 10, 100);
        assertSides(NodeShape.ASYMMETRIC, 100, 40, 0, 10, 5, 100);
        assertSides(NodeShape.ASYMMETRIC, 100, 40, 0, 30, 5, 100);
        assertSides(NodeShape.ASYMMETRIC, 100, 40, 0, 0, 0, 100);
    }

    @Test
    void asymmetricFlatSidesStayOnTheBoxBorder() {
        assertSides(NodeShape.ASYMMETRIC, 100, 40, 1, 5, 0, 40);
        assertSides(NodeShape.ASYMMETRIC, 100, 40, 1, 50, 0, 40);
    }

    @Test
    void boltOutline() {
        assertSides(NodeShape.BOLT, 35, 70, 1, 17.5, 19.25, 50.75);
        assertSides(NodeShape.BOLT, 35, 70, 1, 28, 7.7, 39.2);
        assertSides(NodeShape.BOLT, 35, 70, 0, 35, 35 * 3.5 / 38.5, 35 * 35 / 38.5);
        assertSides(NodeShape.BOLT, 35, 70, 0, 49, 14, 35 * 21 / 38.5);
    }

    @Test
    void circleOutlines() {
        for (NodeShape shape : new NodeShape[] {NodeShape.CIRCLE, NodeShape.DOUBLE_CIRCLE}) {
            assertSides(shape, 100, 100, 1, 50, 0, 100);
            assertSides(shape, 100, 100, 1, 20, 10, 90);
            assertSides(shape, 100, 100, 0, 50, 0, 100);
            assertSides(shape, 100, 100, 0, 90, 20, 80);
        }
    }

    @Test
    void personEndsOnTheHeadAndBody() {
        double[] box = {-75, -55.3425, 150, 110.685};
        // at the centre height the port line meets the head, as far out as mermaid-cli ends the edge
        assertEquals(-27.2, OutlineEnds.main(NodeShape.PERSON, box, 0, 0, false), 0.5);
        assertEquals(27.2, OutlineEnds.main(NodeShape.PERSON, box, 0, 0, true), 0.5);
        // lower down it meets the side of the body
        assertEquals(75, OutlineEnds.main(NodeShape.PERSON, box, 0, 30, true), 0.01);
        // from above and below the middle meets the top of the head and the bottom of the body
        assertEquals(-55.3425, OutlineEnds.main(NodeShape.PERSON, box, 1, 0, false), 0.5);
        assertEquals(55.3425, OutlineEnds.main(NodeShape.PERSON, box, 1, 0, true), 0.5);
    }

    @Test
    void bucketEndsOnTheSidesAndTheBoxBorder() {
        double[] box = {-75, -37.5, 150, 75};
        assertEquals(-64.5, OutlineEnds.main(NodeShape.BUCKET, box, 0, 0, false), 0.5);
        assertEquals(64.5, OutlineEnds.main(NodeShape.BUCKET, box, 0, 0, true), 0.5);
        assertEquals(-37.5, OutlineEnds.main(NodeShape.BUCKET, box, 1, 0, false), 0.01);
        assertEquals(37.5, OutlineEnds.main(NodeShape.BUCKET, box, 1, 0, true), 0.01);
    }

    @Test
    void keepsTheBoxBorderWhenThePortLineMisses() {
        for (NodeShape shape : new NodeShape[] {NodeShape.CIRCLE, NodeShape.TRIANGLE, NodeShape.BOLT,
                NodeShape.FLIPPED_TRIANGLE, NodeShape.INV_TRAPEZOID}) {
            assertSides(shape, 60, 60, 1, 70, 0, 60);
        }
    }

    @Test
    void otherShapesKeepTheBoxBorder() {
        assertSides(NodeShape.RECT, 80, 40, 1, 5, 0, 40);
        assertSides(NodeShape.CYLINDER, 80, 40, 0, 5, 0, 80);
    }
}
