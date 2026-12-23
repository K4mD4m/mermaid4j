// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline.Path;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline.Segment;
import java.util.ArrayList;
import java.util.List;

/**
 * Geometry of the curly braces, the bolt, the flag, the delay, the curved trapezoid and the bow-tie rectangle shapes. The width
 * and height passed in are the bounding box of the drawn outline (what the layout uses); the outline is centred
 * in it. Mermaid draws these with point lists, here the quarter and half circles are real arcs.
 */
final class OutlineGeometry {

    private static final double MIN_BRACE_RADIUS = 5;
    private static final double BOLT_GAP = 7;
    private static final int WAVE_STEPS = 50;

    private OutlineGeometry() {
    }

    /** The radius of the braces: a tenth of the brace height (the box height without the two radii, so a twelfth of {@code height}), at least 5. */
    private static double braceRadius(double height) {
        return Math.max(MIN_BRACE_RADIUS, height / 12);
    }

    /** Open brace on the right of a box that is {@code width - 2r} wide; the left part of the box is not drawn. */
    static Path braceRight(double width, double height) {
        double r = braceRadius(height);
        double h = height - 2 * r;
        double w = width - 2 * r;
        Pen pen = new Pen(w / 2 - r, -h / 2 - r);
        pen.arc(r, true, r, r);
        pen.line(w / 2, -r);
        pen.arc(r, false, r, r);
        pen.arc(r, false, -r, r);
        pen.line(w / 2, h / 2);
        pen.arc(r, true, -r, r);
        return pen.path();
    }

    /**
     * Open brace on the left of its box. Mermaid draws it inside an invisible outline that is the wider of a tenth
     * and two radii wider than the padded label, which sets the box width; the rest of the box is not drawn.
     */
    static Path braceLeft(double width, double height) {
        double r = braceRadius(height);
        double extra = width - Math.min(width / 1.1, width - 2 * r);
        return leftBrace(-width / 2 + extra, height - 2 * r, r).path();
    }

    /** A brace with its tip on the left, {@code h} between the centres of its end arcs and both ends at {@code x}. */
    private static Pen leftBrace(double x, double h, double r) {
        Pen pen = new Pen(x, h / 2 + r);
        pen.arc(r, true, -r, -r);
        pen.line(x - r, r);
        pen.arc(r, false, -r, -r);
        pen.arc(r, false, r, -r);
        pen.line(x - r, -h / 2);
        pen.arc(r, true, r, -r);
        return pen;
    }

    /** Two open braces, one on each side, each with its tip pointing outwards. */
    static Path braces(double width, double height) {
        double r = braceRadius(height);
        double h = height - 2 * r;
        double w = width - 2.5 * r;
        double shift = r * 0.75;
        Pen left = leftBrace(-w / 2 + shift, h, r);
        Pen right = new Pen(w / 2 - 1.5 * r + shift, h / 2 + r);
        right.arc(r, false, r, -r);
        right.line(w / 2 - r / 2 + shift, r);
        right.arc(r, true, r, -r);
        right.arc(r, true, -r, -r);
        right.line(w / 2 - r / 2 + shift, -h / 2);
        right.arc(r, false, -r, -r);
        List<Segment> all = new ArrayList<>(left.path().segments());
        all.addAll(right.path().segments());
        return new Path(all);
    }

    /** Lightning bolt: two zigzag strokes in a box twice as tall as the base height. */
    static Path bolt(double width, double height) {
        double h = height / 2;
        double[] p = {width, 0, 0, h + BOLT_GAP / 2, width - 2 * BOLT_GAP, h + BOLT_GAP / 2, 0, 2 * h, width,
            h - BOLT_GAP / 2, 2 * BOLT_GAP, h - BOLT_GAP / 2};
        List<Segment> s = new ArrayList<>();
        for (int i = 0; i < p.length; i += 2) {
            double x = p[i] - width / 2;
            double y = p[i + 1] - h;
            s.add(i == 0 ? Segment.move(x, y) : Segment.line(x, y));
        }
        s.add(Segment.close());
        return new Path(s);
    }

    /** Paper tape: a rectangle whose top and bottom edges are one full sine wave, bottom edge first. */
    static Path flag(double width, double height) {
        double h = height / 1.5;
        double amp = h / 8;
        double fh = h + 2 * amp;
        List<Segment> s = new ArrayList<>();
        s.add(Segment.move(-width / 2, fh / 2));
        wave(s, -width / 2, fh / 2, width / 2, amp, 1);
        s.add(Segment.line(width / 2, -fh / 2));
        wave(s, width / 2, -fh / 2, -width / 2, amp, -1);
        s.add(Segment.close());
        return new Path(s);
    }

    /** Appends a sine wave of {@code cycles} periods from (x1, y) to (x2, y), as Mermaid's point generator does. */
    private static void wave(List<Segment> out, double x1, double y, double x2, double amp, double cycles) {
        double dx = x2 - x1;
        double freq = 2 * Math.PI / (dx / cycles);
        for (int i = 0; i <= WAVE_STEPS; i++) {
            double x = x1 + (double) i / WAVE_STEPS * dx;
            out.add(Segment.line(x, y + amp * Math.sin(freq * (x - x1))));
        }
    }

    /** Delay: a rectangle with a half-round right end, drawn as two quarter arcs so the path reaches the box edge. */
    static Path delay(double width, double height) {
        double r = height / 2;
        return new Path(List.of(Segment.move(-width / 2, -r), Segment.line(width / 2 - r, -r),
                Segment.arcBy(r, r, true, r, r), Segment.arcBy(r, r, true, -r, r), Segment.line(-width / 2, r),
                Segment.close()));
    }

    /** Display: pointed on the left, round on the right (two quarter arcs). */
    static Path curvedTrapezoid(double width, double height) {
        double r = height / 2;
        double rw = width - r;
        double tw = height / 4;
        double l = -width / 2;
        double t = -r;
        return new Path(List.of(Segment.move(l + rw, t), Segment.line(l + tw, t), Segment.line(l, 0),
                Segment.line(l + tw, r), Segment.line(l + rw, r), Segment.arcBy(r, r, false, r, -r),
                Segment.arcBy(r, r, false, -r, -r), Segment.close()));
    }

    /** Stored data: both short sides are two quarter ellipses, the left one bulging out and the right one in. */
    static Path bowRect(double width, double height) {
        double ry = height / 2;
        double rx = ry / (2.5 + height / 50);
        double w = width - rx;
        double shift = rx / 2;
        return new Path(List.of(Segment.move(w / 2 + shift, -ry), Segment.line(-w / 2 + shift, -ry),
                Segment.arcBy(rx, ry, false, -rx, ry), Segment.arcBy(rx, ry, false, rx, ry),
                Segment.line(w / 2 + shift, ry), Segment.arcBy(rx, ry, true, -rx, -ry),
                Segment.arcBy(rx, ry, true, rx, -ry), Segment.close()));
    }

    /** Builds an open path from absolute lines and relative quarter arcs. */
    private static final class Pen {
        private final List<Segment> segments = new ArrayList<>();

        Pen(double x, double y) {
            segments.add(Segment.move(x, y));
        }

        void line(double x, double y) {
            segments.add(Segment.line(x, y));
        }

        void arc(double r, boolean sweep, double dx, double dy) {
            segments.add(Segment.arcBy(r, r, sweep, dx, dy));
        }

        Path path() {
            return new Path(segments);
        }
    }
}
