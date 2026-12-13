// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.List;

/**
 * Computes the frame of an ELK subgraph from the boxes of its members.
 */
final class ClusterFrame {

    /** Horizontal and bottom padding around the members. */
    static final double PADDING = 24;
    /** Top padding, leaving room for the title. */
    static final double TOP_PADDING = 48;

    private ClusterFrame() {
    }

    /**
     * Returns the bounding box of the members widened by the frame padding.
     *
     * @param members member boxes as {x, y, width, height}; must not be empty
     * @return the frame as {x, y, width, height}
     */
    static double[] of(List<double[]> members) {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (double[] m : members) {
            minX = Math.min(minX, m[0]);
            minY = Math.min(minY, m[1]);
            maxX = Math.max(maxX, m[0] + m[2]);
            maxY = Math.max(maxY, m[1] + m[3]);
        }
        return new double[] {minX - PADDING, minY - TOP_PADDING, maxX - minX + 2 * PADDING,
                maxY - minY + TOP_PADDING + PADDING};
    }
}
