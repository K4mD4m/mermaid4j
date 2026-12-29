// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline.Path;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline.Segment;
import java.util.ArrayList;
import java.util.List;

/**
 * The cloud shape as Mermaid draws it: ten arcs around a padded label of {@code w} by {@code h}, whose path starts
 * at the origin and is then translated by {@code (-w/2, -h/2)}. The node box is the bounding box of the arcs, so
 * it is not a fixed multiple of {@code w} and {@code h}; {@link #inner} recovers them from the box.
 */
public final class CloudGeometry {

    /** The padding Mermaid adds to the label on each axis. */
    public static final double PADDING = 15;
    private static final int STEPS = 256;
    private static final int MAX_ITERATIONS = 50;
    private static final double TOLERANCE = 1e-6;

    private CloudGeometry() {
    }

    /**
     * Returns the size of the node box of a cloud around a label.
     *
     * @param labelWidth the label width
     * @param labelHeight the label height
     * @return the width and height of the box
     */
    public static double[] boxOfLabel(double labelWidth, double labelHeight) {
        double[] b = box(labelWidth + PADDING, labelHeight + PADDING);
        return new double[] {b[0], b[1]};
    }

    /**
     * Returns the size of the bounding box of the arcs.
     *
     * @param w the padded label width
     * @param h the padded label height
     * @return the width and height of the box
     */
    public static double[] box(double w, double h) {
        double[] e = extent(w, h);
        return new double[] {e[2] - e[0], e[3] - e[1]};
    }

    /**
     * Recovers the padded label size from the size of the node box, the inverse of {@link #box}. It is a
     * bounded Newton iteration on a finite-difference Jacobian.
     *
     * @param width the box width
     * @param height the box height
     * @return the padded label width and height
     */
    public static double[] inner(double width, double height) {
        double w = width / 1.25;
        double h = height / 2;
        for (int i = 0; i < MAX_ITERATIONS; i++) {
            double[] b = box(w, h);
            double ew = width - b[0];
            double eh = height - b[1];
            if (Math.abs(ew) < TOLERANCE && Math.abs(eh) < TOLERANCE) {
                break;
            }
            double step = 1e-3;
            double[] bw = box(w + step, h);
            double[] bh = box(w, h + step);
            double a = (bw[0] - b[0]) / step;
            double c = (bw[1] - b[1]) / step;
            double d = (bh[0] - b[0]) / step;
            double e = (bh[1] - b[1]) / step;
            double det = a * e - d * c;
            if (Math.abs(det) < 1e-12) {
                break;
            }
            w += (ew * e - d * eh) / det;
            h += (a * eh - c * ew) / det;
        }
        return new double[] {w, h};
    }

    /**
     * Returns how far the middle of the arcs' bounding box lies from the origin of the shape, which {@link #path}
     * keeps at the node centre.
     *
     * @param width the box width
     * @param height the box height
     * @return the horizontal and vertical offset
     */
    static double[] centreOffset(double width, double height) {
        double[] in = inner(width, height);
        double[] e = extent(in[0], in[1]);
        return new double[] {(e[0] + e[2]) / 2, (e[1] + e[3]) / 2};
    }

    /**
     * Builds the path, centred the way Mermaid does: the origin of the shape stays at the node centre.
     *
     * @param inner the padded label width and height
     * @return the closed path
     */
    static Path path(double[] inner) {
        double w = inner[0];
        double h = inner[1];
        List<Segment> segments = new ArrayList<>();
        segments.add(Segment.move(-w / 2, -h / 2));
        for (double[] a : arcs(w, h)) {
            segments.add(Segment.arcBy(a[0], a[1], a[2], true, a[3], a[4]));
        }
        segments.add(Segment.close());
        return new Path(segments);
    }

    /** The arcs as radius x, radius y, rotation and offset to the end. */
    private static double[][] arcs(double w, double h) {
        double r1 = 0.15 * w;
        double r2 = 0.25 * w;
        double r3 = 0.35 * w;
        double r4 = 0.2 * w;
        return new double[][] {
            {r1, r1, 0, w * 0.25, -w * 0.1},
            {r3, r3, 1, w * 0.4, -w * 0.1},
            {r2, r2, 1, w * 0.35, w * 0.2},
            {r1, r1, 1, w * 0.15, h * 0.35},
            {r4, r4, 1, -w * 0.15, h * 0.65},
            {r2, r1, 1, -w * 0.25, w * 0.15},
            {r3, r3, 1, -w * 0.5, 0},
            {r1, r1, 1, -w * 0.25, -w * 0.15},
            {r1, r1, 1, -w * 0.1, -h * 0.35},
            {r4, r4, 1, w * 0.1, -h * 0.65}};
    }

    /** Bounding box minX, minY, maxX, maxY of the sampled arcs in the translated frame. */
    private static double[] extent(double w, double h) {
        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        double x = -w / 2;
        double y = -h / 2;
        include(box, x, y);
        for (double[] a : arcs(w, h)) {
            sample(box, x, y, a);
            x += a[3];
            y += a[4];
        }
        return box;
    }

    private static void include(double[] box, double x, double y) {
        box[0] = Math.min(box[0], x);
        box[1] = Math.min(box[1], y);
        box[2] = Math.max(box[2], x);
        box[3] = Math.max(box[3], y);
    }

    /** Samples a small-arc, positive-sweep ellipse arc from its end-point form, as in the SVG specification. */
    private static void sample(double[] box, double x0, double y0, double[] a) {
        double x = x0 + a[3];
        double y = y0 + a[4];
        double rx = a[0];
        double ry = a[1];
        double phi = Math.toRadians(a[2]);
        double cos = Math.cos(phi);
        double sin = Math.sin(phi);
        double dx = (x0 - x) / 2;
        double dy = (y0 - y) / 2;
        double x1 = cos * dx + sin * dy;
        double y1 = -sin * dx + cos * dy;
        double scale = x1 * x1 / (rx * rx) + y1 * y1 / (ry * ry);
        if (scale > 1) {
            rx *= Math.sqrt(scale);
            ry *= Math.sqrt(scale);
        }
        double num = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1;
        double den = rx * rx * y1 * y1 + ry * ry * x1 * x1;
        // Small arc with positive sweep: the sign of the centre offset is positive (SVG implementation notes F.6.5).
        double k = den == 0 ? 0 : Math.sqrt(Math.max(0, num / den));
        double cx1 = k * rx * y1 / ry;
        double cy1 = -k * ry * x1 / rx;
        double cx = cos * cx1 - sin * cy1 + (x0 + x) / 2;
        double cy = sin * cx1 + cos * cy1 + (y0 + y) / 2;
        double start = Math.atan2((y1 - cy1) / ry, (x1 - cx1) / rx);
        double end = Math.atan2((-y1 - cy1) / ry, (-x1 - cx1) / rx);
        double delta = end - start;
        if (delta < 0) {
            delta += 2 * Math.PI;
        }
        for (int i = 1; i <= STEPS; i++) {
            double t = start + delta * i / STEPS;
            double ex = rx * Math.cos(t);
            double ey = ry * Math.sin(t);
            include(box, cx + cos * ex - sin * ey, cy + sin * ex + cos * ey);
        }
    }
}
