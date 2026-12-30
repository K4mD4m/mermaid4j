// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline.Segment;
import java.awt.geom.Ellipse2D;
import java.util.List;

/**
 * The geometry of the bucket shape: a container with an elliptical rim whose sides narrow towards a curved
 * base. The layout box holds the whole outline, but Mermaid draws it half a rim radius below the box centre.
 */
public final class BucketGeometry {

    private static final double PADDING = 30;
    private static final double MIN_WIDTH = 80;
    private static final double BASE_RATIO = 0.72;
    /** Segments that replace each half ellipse for edge ends; even, so that the outermost point is one of them. */
    private static final int ARC_STEPS = 32;

    private BucketGeometry() {
    }

    /**
     * Returns the box of a bucket around a label.
     *
     * @param labelWidth the label width
     * @param labelHeight the label height
     * @return {width, height}
     */
    public static double[] boxOfLabel(double labelWidth, double labelHeight) {
        double width = Math.max(labelWidth + PADDING, MIN_WIDTH);
        return new double[] {width, labelHeight + PADDING + 2 * rimRadius(width)};
    }

    /** The vertical radius of the rim and of the base. */
    static double rimRadius(double width) {
        return Math.max(5, Math.min(12, 0.08 * width));
    }

    /** How far below the box centre the outline is drawn. */
    static double drop(double width) {
        return rimRadius(width) / 2;
    }

    /** The height of the rim centre, relative to the node centre, as drawn. */
    static double rimY(double width, double height) {
        return -height / 2 + rimRadius(width) + drop(width);
    }

    /**
     * Returns the rim ellipse as drawn.
     *
     * @param width the box width
     * @param height the box height
     * @return the ellipse, relative to the node centre
     */
    public static Ellipse2D rim(double width, double height) {
        double ry = rimRadius(width);
        return new Ellipse2D.Double(-width / 2, rimY(width, height) - ry, width, 2 * ry);
    }

    /** The outline as drawn, relative to the node centre; the rim line is not part of it. */
    static ShapeOutline.Path path(double width, double height) {
        double ry = rimRadius(width);
        double top = rimY(width, height);
        double bottom = height / 2 - ry + drop(width);
        double rim = width / 2;
        double base = BASE_RATIO * width / 2;
        return new ShapeOutline.Path(List.of(Segment.move(-rim, top), Segment.line(-base, bottom),
                Segment.arcBy(base, ry, false, 2 * base, 0), Segment.line(rim, top),
                Segment.arcBy(rim, ry, false, -width, 0), Segment.close()));
    }

    /**
     * Returns the outline that edges end on: centred in the box, without the drop of the drawing.
     *
     * @param width the box width
     * @param height the box height
     * @return the corners of a polygon as x, y pairs from the top left of the box
     */
    public static double[] edgeOutline(double width, double height) {
        double ry = rimRadius(width);
        double[] corners = new double[4 * (ARC_STEPS + 1)];
        for (int i = 0; i <= ARC_STEPS; i++) {
            double cos = Math.cos(Math.PI * i / ARC_STEPS);
            double sin = Math.sin(Math.PI * i / ARC_STEPS);
            // the far half of the rim from left to right, then the base from right to left
            corners[2 * i] = width / 2 * (1 - cos);
            corners[2 * i + 1] = ry * (1 - sin);
            int j = 2 * (ARC_STEPS + 1 + i);
            corners[j] = width / 2 * (1 + BASE_RATIO * cos);
            corners[j + 1] = height - ry * (1 - sin);
        }
        return corners;
    }
}
