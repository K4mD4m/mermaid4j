// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.ArrayList;
import java.util.List;

/**
 * Geometry of the wave-edged document shapes. The width and height passed in are the bounding box of the drawn
 * outline (what the layout uses); the outline is centred in it.
 */
final class WaveGeometry {

    private static final int STEPS = 50;
    private static final double CYCLES = 0.8;
    private static final double OFFSET = 10;

    private WaveGeometry() {
    }

    /**
     * Returns every path of a document shape.
     *
     * @param shape one of the four document shapes
     * @param width the outline bounding box width
     * @param height the outline bounding box height
     * @return the paths, the outline first
     */
    static List<ShapeOutline.Path> paths(NodeShape shape, double width, double height) {
        return switch (shape) {
            case LINED_DOCUMENT -> List.of(lined(width / 1.1, height / 1.5));
            case TAGGED_DOCUMENT -> tagged(width / 1.1, height / 1.25);
            case STACKED_DOCUMENT -> stacked(width - 2 * OFFSET, (height - 2 * OFFSET) / 1.375);
            default -> List.of(plain(width, height / 1.5));
        };
    }

    private static ShapeOutline.Path plain(double w, double h) {
        double amp = h / 4;
        double fh = h + amp;
        double half = w / 2 + Math.max(0, 14 - w) / 2;
        List<double[]> p = new ArrayList<>();
        p.add(new double[] {-half, fh / 2});
        wave(p, -half, fh / 2, half, fh / 2, amp, CYCLES);
        p.add(new double[] {half, -fh / 2});
        p.add(new double[] {-half, -fh / 2});
        return path(p, -amp / 2);
    }

    private static ShapeOutline.Path lined(double w, double h) {
        double amp = h / 4;
        double fh = h + amp;
        double e = w / 2 * 1.1;
        List<double[]> p = new ArrayList<>();
        p.add(new double[] {-e, -fh / 2});
        p.add(new double[] {-e, fh / 2});
        wave(p, -e, fh / 2, e, fh / 2, amp, CYCLES);
        p.add(new double[] {e, -fh / 2});
        p.add(new double[] {-e, -fh / 2});
        p.add(new double[] {-w / 2, -fh / 2});
        p.add(new double[] {-w / 2, fh / 2 * 1.1});
        p.add(new double[] {-w / 2, -fh / 2});
        return path(p, -amp / 2);
    }

    private static List<ShapeOutline.Path> tagged(double w, double h) {
        double amp = h / 8;
        double fh = h + amp;
        double e = w / 2 * 1.1;
        List<double[]> p = new ArrayList<>();
        p.add(new double[] {-e, fh / 2});
        wave(p, -e, fh / 2, e, fh / 2, amp, CYCLES);
        p.add(new double[] {e, -fh / 2});
        p.add(new double[] {-e, -fh / 2});
        double tagW = 0.2 * w;
        double tagH = 0.2 * h;
        double x = -w / 2 + w / 2 * 0.1;
        double y = -fh / 2 - tagH * 0.4;
        List<double[]> t = new ArrayList<>();
        t.add(new double[] {x + w - tagW, (y + h) * 1.3});
        t.add(new double[] {x + w, y + h - tagH});
        t.add(new double[] {x + w, (y + h) * 0.9});
        wave(t, x + w, (y + h) * 1.25, x + w - tagW, (y + h) * 1.3, -h * 0.02, 0.5);
        return List.of(path(p, -amp / 2), path(t, -amp / 2));
    }

    private static List<ShapeOutline.Path> stacked(double w, double h) {
        double amp = h / 4;
        double fh = h + amp / 2;
        double x = -w / 2;
        double y = -fh / 2;
        List<double[]> p = new ArrayList<>();
        p.add(new double[] {x - OFFSET, y + OFFSET});
        p.add(new double[] {x - OFFSET, y + fh + OFFSET});
        wave(p, x - OFFSET, y + fh + OFFSET, x + w - OFFSET, y + fh + OFFSET, amp, CYCLES);
        double last = p.get(p.size() - 1)[1];
        p.add(new double[] {x + w - OFFSET, last - OFFSET});
        p.add(new double[] {x + w, last - OFFSET});
        p.add(new double[] {x + w, last - 2 * OFFSET});
        p.add(new double[] {x + w + OFFSET, last - 2 * OFFSET});
        p.add(new double[] {x + w + OFFSET, y - OFFSET});
        p.add(new double[] {x + OFFSET, y - OFFSET});
        p.add(new double[] {x + OFFSET, y});
        p.add(new double[] {x, y});
        p.add(new double[] {x, y + OFFSET});
        List<double[]> inner = List.of(new double[] {x, y + OFFSET}, new double[] {x + w - OFFSET, y + OFFSET},
                new double[] {x + w - OFFSET, last - OFFSET}, new double[] {x + w, last - OFFSET},
                new double[] {x + w, y}, new double[] {x, y});
        return List.of(path(p, -amp / 2), path(inner, -amp / 2));
    }

    /** Appends a sine wave from (x1, y1) to (x2, y2), mirroring Mermaid's point generator. */
    private static void wave(List<double[]> out, double x1, double y1, double x2, double y2, double amp,
            double cycles) {
        double dx = x2 - x1;
        double freq = 2 * Math.PI / (dx / cycles);
        double mid = y1 + (y2 - y1) / 2;
        for (int i = 0; i <= STEPS; i++) {
            double x = x1 + (double) i / STEPS * dx;
            out.add(new double[] {x, mid + amp * Math.sin(freq * (x - x1))});
        }
    }

    private static ShapeOutline.Path path(List<double[]> points, double dy) {
        List<ShapeOutline.Segment> segments = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            double[] p = points.get(i);
            segments.add(i == 0 ? ShapeOutline.Segment.move(p[0], p[1] + dy) : ShapeOutline.Segment.line(p[0], p[1] + dy));
        }
        // Mermaid closes these paths, so the stroke includes the edge from the last point back to the first.
        segments.add(ShapeOutline.Segment.close());
        return new ShapeOutline.Path(segments);
    }
}
