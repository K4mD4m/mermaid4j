// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.List;

/**
 * The route of one edge.
 *
 * @param index the position of the edge in the flowchart's edge list
 * @param points the points from the source border to the target border, at least two
 * @param label the center of the label
 * @param labelWidth the width of the label text box, 0 if the edge has no label
 * @param labelHeight the height of the label text box, 0 if the edge has no label
 */
public record EdgeRoute(int index, List<Point> points, Point label, double labelWidth, double labelHeight) {

    /** Makes the point list immutable. */
    public EdgeRoute {
        points = List.copyOf(points);
    }
}
