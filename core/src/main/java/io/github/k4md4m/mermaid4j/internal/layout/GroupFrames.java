// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.List;

/**
 * Pulls a subgraph frame in to its contents, as Mermaid does after the ELK layout. The frame shrinks to the
 * member boxes plus the edge points inside it (including those of edges that end at the subgraph), plus a
 * padding. The frame is only ever pulled in: its top edge stays, and no side moves outwards. It never gets
 * narrower than the title, which is centred on the original frame and kept inside it.
 *
 * <p>Nested subgraphs are handled by the caller, innermost first, by passing the already adjusted frames of
 * the inner subgraphs as members.
 */
final class GroupFrames {

    /** Space between the contents and the frame. */
    static final double PADDING = 24;

    private GroupFrames() {
    }

    /**
     * Computes the pulled-in frame.
     *
     * @param frame the original frame as {x, y, width, height} (top left corner)
     * @param members member boxes as {centre x, centre y, width, height}
     * @param points edge points that must stay inside the frame
     * @param titleWidth the width of the title, 0 for none
     * @return the new frame as {x, y, width, height}
     */
    static double[] pullIn(double[] frame, List<double[]> members, List<Point> points, double titleWidth) {
        double left = Double.POSITIVE_INFINITY;
        double right = Double.NEGATIVE_INFINITY;
        double bottom = Double.NEGATIVE_INFINITY;
        for (double[] m : members) {
            left = Math.min(left, m[0] - m[2] / 2);
            right = Math.max(right, m[0] + m[2] / 2);
            bottom = Math.max(bottom, m[1] + m[3] / 2);
        }
        for (Point p : points) {
            left = Math.min(left, p.x());
            right = Math.max(right, p.x());
            bottom = Math.max(bottom, p.y());
        }
        double frameRight = frame[0] + frame[2];
        double frameBottom = frame[1] + frame[3];
        if (left > right) {
            return frame.clone();
        }
        left = Math.max(frame[0], left - PADDING);
        right = Math.min(frameRight, right + PADDING);
        bottom = Math.min(frameBottom, bottom + PADDING);
        double title = Math.min(titleWidth, frame[2]);
        double centre = frame[0] + frame[2] / 2;
        left = Math.min(left, centre - title / 2);
        right = Math.max(right, centre + title / 2);
        left = Math.max(left, frame[0]);
        right = Math.min(right, frameRight);
        return new double[] {left, frame[1], right - left, Math.max(bottom, frame[1]) - frame[1]};
    }
}
