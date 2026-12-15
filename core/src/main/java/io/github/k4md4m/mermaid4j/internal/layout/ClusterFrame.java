// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.List;

/**
 * Computes the frame of an ELK subgraph from the boxes of its members.
 */
final class ClusterFrame {

    /** Horizontal and bottom padding around the members. */
    static final double PADDING = 24;
    /** Top padding with HTML labels, leaving room for the title. */
    static final double TOP_PADDING = 48;
    /** Top padding with SVG labels, whose title is 4 px lower than an HTML one. */
    static final double SVG_TOP_PADDING = 44;

    private ClusterFrame() {
    }

    /**
     * Returns the bounding box of the members widened by the frame padding.
     *
     * @param members member boxes as {x, y, width, height}; must not be empty
     * @return the frame as {x, y, width, height}
     */
    static double[] of(List<double[]> members) {
        return of(members, true);
    }

    /**
     * Returns the bounding box of the members widened by the frame padding.
     *
     * @param members member boxes as {x, y, width, height}; must not be empty
     * @param htmlLabels whether labels are HTML, which sets the room for the title
     * @return the frame as {x, y, width, height}
     */
    static double[] of(List<double[]> members, boolean htmlLabels) {
        double top = htmlLabels ? TOP_PADDING : SVG_TOP_PADDING;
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
        return new double[] {minX - PADDING, minY - top, maxX - minX + 2 * PADDING,
                maxY - minY + top + PADDING};
    }
}
