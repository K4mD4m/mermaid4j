// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.Point;
import io.github.k4md4m.mermaid4j.internal.render.EdgeHops;
import java.awt.geom.Path2D;
import java.util.List;
import org.junit.jupiter.api.Test;

class EdgePainterHopTest {

    private static EdgeHops.Hop hop() {
        return new EdgeHops.Hop(0, 40, new Point(34, 0), new Point(46, 0), 6, 1);
    }

    @Test
    void hopArcsUpOverTheCrossing() {
        Path2D path = EdgePainter.rounded(List.of(new Point(0, 0), new Point(100, 0)), List.of(hop()));
        assertEquals(-6, path.getBounds2D().getMinY(), 1e-6);
        assertEquals(100, path.getCurrentPoint().getX(), 1e-9);
    }

    @Test
    void hopOnVerticalPieceArcsRight() {
        EdgeHops.Hop h = new EdgeHops.Hop(0, 40, new Point(0, 34), new Point(0, 46), 6, 1);
        Path2D path = EdgePainter.rounded(List.of(new Point(0, 0), new Point(0, 100)), List.of(h));
        assertTrue(path.getBounds2D().getMaxX() > 5.9);
        assertEquals(0, path.getBounds2D().getMinX(), 1e-6);
    }
}
