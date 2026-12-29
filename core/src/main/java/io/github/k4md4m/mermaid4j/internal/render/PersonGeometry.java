// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

/**
 * The person shape as Mermaid draws it: a round head that dips into a rounded body around the label. Everything
 * follows from the size of the node box.
 */
public final class PersonGeometry {

    private static final double PADDING = 15;
    private static final double MIN_WIDTH = 100;
    private static final double HEAD_RATIO = 0.23;
    private static final double MIN_HEAD_RADIUS = 16;
    private static final double MAX_HEAD_RADIUS = 56;
    /** How deep the head dips into the body, as a fraction of its radius. */
    private static final double OVERLAP = 0.27;
    private static final double CORNER_RATIO = 0.177;
    private static final double MAX_CORNER_OF_HEIGHT = 0.45;
    /** Points Mermaid samples on the head and on each corner of the body to intersect edges with. */
    private static final int HEAD_POINTS = 24;
    private static final int CORNER_POINTS = 12;

    private PersonGeometry() {
    }

    /**
     * Returns the size of the node box of a person around a label.
     *
     * @param labelWidth the label width
     * @param labelHeight the label height
     * @return the width and height of the box
     */
    public static double[] boxOfLabel(double labelWidth, double labelHeight) {
        double width = Math.max(labelWidth + 2 * PADDING, MIN_WIDTH);
        return new double[] {width, labelHeight + 2 * PADDING + headDrop(width)};
    }

    static double headRadius(double width) {
        return Math.min(Math.max(width * HEAD_RATIO, MIN_HEAD_RADIUS), MAX_HEAD_RADIUS);
    }

    /** How far the top of the body lies below the top of the head. */
    static double headDrop(double width) {
        return (2 - OVERLAP) * headRadius(width);
    }

    static ShapeOutline.Rect body(double width, double height) {
        double bodyHeight = height - headDrop(width);
        return new ShapeOutline.Rect(-width / 2, height / 2 - bodyHeight, width, bodyHeight,
                Math.min(width * CORNER_RATIO, bodyHeight * MAX_CORNER_OF_HEIGHT));
    }

    static ShapeOutline.Circle head(double width, double height) {
        double radius = headRadius(width);
        return new ShapeOutline.Circle(radius, radius - height / 2);
    }

    /**
     * Returns the closed polygon Mermaid ends edges on: the head above the body, then the rest of the body.
     * Mermaid puts the highest sampled point, just short of the top of the head, on the top of the box, so the
     * polygon sits a fraction of a pixel higher than the drawn shape.
     *
     * @param width the box width
     * @param height the box height
     * @return x, y pairs from the top left corner of the box
     */
    public static double[] edgeOutline(double width, double height) {
        ShapeOutline.Rect body = body(width, height);
        ShapeOutline.Circle head = head(width, height);
        double r = body.radius();
        double top = body.y() + r;
        double bottom = height / 2 - r;
        double left = -width / 2 + r;
        double right = width / 2 - r;
        // the angle above the horizontal at which the head leaves the body, negative below the centre
        double joint = Math.toDegrees(Math.asin(Math.min(1, (head.cy() - body.y()) / head.radius())));
        double[] points = new double[2 * (HEAD_POINTS + 4 * CORNER_POINTS)];
        int at = arc(points, 0, 0, head.cy(), head.radius(), joint, 180 - joint, HEAD_POINTS);
        at = arc(points, at, left, top, r, 90, 180, CORNER_POINTS);
        at = arc(points, at, left, bottom, r, 180, 270, CORNER_POINTS);
        at = arc(points, at, right, bottom, r, 270, 360, CORNER_POINTS);
        arc(points, at, right, top, r, 0, 90, CORNER_POINTS);
        double highest = 0;
        for (int i = 1; i < points.length; i += 2) {
            highest = Math.min(highest, points[i]);
        }
        for (int i = 0; i < points.length; i += 2) {
            points[i] += width / 2;
            points[i + 1] -= highest;
        }
        return points;
    }

    /** Samples an arc; angles are in degrees, counterclockwise on screen from the positive x axis. */
    private static int arc(double[] out, int at, double cx, double cy, double radius, double from, double to,
            int count) {
        for (int i = 0; i < count; i++) {
            double angle = Math.toRadians(from + i * (to - from) / (count - 1));
            out[at + 2 * i] = cx + radius * Math.cos(angle);
            out[at + 2 * i + 1] = cy - radius * Math.sin(angle);
        }
        return at + 2 * count;
    }
}
