// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import java.awt.Shape;
import java.awt.geom.PathIterator;
import java.util.List;

/**
 * The dashes one picture may still draw. Stroking makes one piece per dash, and dash lengths are in diagram
 * units, so a long outline costs time and memory however small it ends up in the picture. A line that would
 * exceed the limit is drawn solid. One instance serves one picture.
 */
final class DashBudget {

    /** The most dashes on one outline or edge line. */
    static final int MAX_PER_LINE = 20_000;
    /** The most dashes in one picture. */
    static final int MAX_TOTAL = 200_000;
    /** Flatness in diagram units; an estimate of the length needs no more. */
    private static final double FLATNESS = 1;

    private int left = MAX_TOTAL;

    /**
     * Takes the dashes of one line from the budget, if it allows them.
     *
     * @param length the length of the line
     * @param dashes alternating dash and gap lengths, with a positive sum
     * @return whether the line may be dashed
     */
    boolean take(double length, float[] dashes) {
        double period = 0;
        for (float d : dashes) {
            period += d;
        }
        // Every pair of the pattern is a dash, also one of length zero.
        double count = length / period * (dashes.length / 2.0);
        if (!(count <= Math.min(MAX_PER_LINE, left))) {
            return false;
        }
        left -= (int) Math.ceil(count);
        return true;
    }

    /** The total length of the outlines, closing segments included. */
    static double length(List<Shape> shapes) {
        double total = 0;
        double[] c = new double[6];
        for (Shape shape : shapes) {
            double startX = 0;
            double startY = 0;
            double x = 0;
            double y = 0;
            for (PathIterator it = shape.getPathIterator(null, FLATNESS); !it.isDone(); it.next()) {
                int type = it.currentSegment(c);
                if (type == PathIterator.SEG_CLOSE) {
                    c[0] = startX;
                    c[1] = startY;
                }
                if (type == PathIterator.SEG_MOVETO) {
                    startX = c[0];
                    startY = c[1];
                } else {
                    total += Math.hypot(c[0] - x, c[1] - y);
                }
                x = c[0];
                y = c[1];
            }
        }
        return total;
    }
}
