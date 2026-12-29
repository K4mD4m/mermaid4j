// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.layout.Point;
import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The geometry of the line of an edge: shortened under an arrow head, then with rounded bends and hops, or,
 * for the dagre layout, as the curve of the edge or of the diagram.
 */
public final class EdgePath {

    private static final double CORNER_RADIUS = 5;
    private static final double EPSILON = 1e-9;

    private EdgePath() {
    }

    /** What a command draws. */
    public enum Kind {
        /** Starts the line. */
        MOVE,
        /** A straight piece. */
        LINE,
        /** A quadratic curve: the control point and the end. */
        QUAD,
        /** A cubic curve: both control points and the end. */
        CUBIC,
        /** The arc of a hop. */
        ARC
    }

    /**
     * One drawing command.
     *
     * @param kind what it draws
     * @param points its control points, if any, followed by its end
     * @param hop the hop of an arc, empty for the other kinds
     */
    public record Command(Kind kind, List<Point> points, Optional<EdgeHops.Hop> hop) {

        /** Copies the points, so that a command cannot change. */
        public Command {
            points = List.copyOf(points);
        }

        Command(Kind kind, Point... points) {
            this(kind, List.of(points), Optional.empty());
        }
    }

    /**
     * Builds the line of an edge.
     *
     * @param route the points of the route, at least two
     * @param start the marker at the start
     * @param end the marker at the end
     * @param dagre whether the dagre layout made the route, which draws it without hops
     * @param curve the curve of the edge or of the diagram, empty if none; only a dagre route follows it: {@code linear},
     *        {@code step}, {@code stepBefore}, {@code stepAfter}, {@code bumpX}, {@code bumpY}, {@code monotoneX},
     *        {@code monotoneY}, and a B-spline for every other name
     * @param hops the hops of the route, ordered along it
     * @return the commands that draw the line
     */
    public static List<Command> of(List<Point> route, ArrowHead start, ArrowHead end, boolean dagre,
            String curve, List<EdgeHops.Hop> hops) {
        List<Point> points = trim(route, start, end);
        if (!dagre) {
            return rounded(points, hops);
        }
        return switch (curve) {
            case "linear" -> linear(points);
            case "step" -> step(points, 0.5);
            case "stepBefore" -> step(points, 0);
            case "stepAfter" -> step(points, 1);
            case "bumpX" -> bump(points, true);
            case "bumpY" -> bump(points, false);
            case "monotoneX" -> monotoneX(points);
            case "monotoneY" -> monotoneY(points);
            default -> basis(points);
        };
    }

    /**
     * Converts commands to a {@code java.awt} path.
     *
     * @param commands the commands of a line
     * @return the path
     */
    public static Path2D toPath2D(List<Command> commands) {
        Path2D.Double path = new Path2D.Double();
        for (Command command : commands) {
            List<Point> p = command.points();
            switch (command.kind()) {
                case MOVE -> path.moveTo(p.get(0).x(), p.get(0).y());
                case LINE -> path.lineTo(p.get(0).x(), p.get(0).y());
                case QUAD -> path.quadTo(p.get(0).x(), p.get(0).y(), p.get(1).x(), p.get(1).y());
                case CUBIC -> path.curveTo(p.get(0).x(), p.get(0).y(), p.get(1).x(), p.get(1).y(), p.get(2).x(),
                        p.get(2).y());
                case ARC -> path.append(arc(command.hop().orElseThrow()), true);
            }
        }
        return path;
    }

    private static Arc2D arc(EdgeHops.Hop h) {
        double cx = (h.before().x() + h.after().x()) / 2;
        double cy = (h.before().y() + h.after().y()) / 2;
        double r = h.radius();
        // The arc bumps up on a horizontal piece and right on a vertical one.
        boolean horizontal = Math.abs(h.after().x() - h.before().x()) > Math.abs(h.after().y() - h.before().y());
        double start;
        if (horizontal) {
            start = h.sweep() == 1 ? 180 : 0;
        } else {
            start = h.sweep() == 1 ? 90 : 270;
        }
        double extent = h.sweep() == 1 ? -180 : 180;
        return new Arc2D.Double(cx - r, cy - r, 2 * r, 2 * r, start, extent, Arc2D.OPEN);
    }

    // Where a marker pulls the end of the line back: the arrow head overlaps the line, the others do not.
    private static double offset(ArrowHead head) {
        return head == ArrowHead.POINT ? 4 : 0;
    }

    /** Moves the first and last point towards their neighbours by the offsets of the markers. */
    static List<Point> trim(List<Point> points, ArrowHead start, ArrowHead end) {
        List<Point> out = new ArrayList<>(points);
        int n = out.size();
        out.set(0, towards(out.get(0), out.get(1), offset(start)));
        out.set(n - 1, towards(out.get(n - 1), out.get(n - 2), offset(end)));
        return out;
    }

    private static Point towards(Point from, Point to, double distance) {
        double dx = to.x() - from.x();
        double dy = to.y() - from.y();
        double len = Math.hypot(dx, dy);
        if (len < EPSILON || distance == 0) {
            return from;
        }
        double d = Math.min(distance, len / 2);
        return new Point(from.x() + dx / len * d, from.y() + dy / len * d);
    }

    /**
     * A polyline whose bends are rounded: the line stops short of each bend and a quadratic curve turns it.
     * An arc jumps over each hop; a hop belongs to the piece it names.
     */
    static List<Command> rounded(List<Point> points, List<EdgeHops.Hop> hops) {
        List<Command> path = new ArrayList<>();
        path.add(new Command(Kind.MOVE, points.get(0)));
        for (int i = 1; i < points.size() - 1; i++) {
            Point a = points.get(i - 1);
            Point p = points.get(i);
            Point b = points.get(i + 1);
            double len1 = Math.hypot(a.x() - p.x(), a.y() - p.y());
            double len2 = Math.hypot(b.x() - p.x(), b.y() - p.y());
            if (len1 < EPSILON || len2 < EPSILON) {
                continue;
            }
            hop(path, hops, i - 1);
            double cos = ((a.x() - p.x()) * (b.x() - p.x()) + (a.y() - p.y()) * (b.y() - p.y())) / (len1 * len2);
            double half = Math.acos(Math.max(-1, Math.min(1, cos))) / 2;
            double sin = Math.sin(half);
            double cut = Math.min(sin < EPSILON ? Double.MAX_VALUE : CORNER_RADIUS / sin, Math.min(len1, len2) / 2);
            path.add(new Command(Kind.LINE,
                    new Point(p.x() + (a.x() - p.x()) / len1 * cut, p.y() + (a.y() - p.y()) / len1 * cut)));
            path.add(new Command(Kind.QUAD, p,
                    new Point(p.x() + (b.x() - p.x()) / len2 * cut, p.y() + (b.y() - p.y()) / len2 * cut)));
        }
        hop(path, hops, points.size() - 2);
        path.add(new Command(Kind.LINE, points.get(points.size() - 1)));
        return path;
    }

    private static void hop(List<Command> path, List<EdgeHops.Hop> hops, int segment) {
        for (EdgeHops.Hop h : hops) {
            if (h.segment() == segment) {
                path.add(new Command(Kind.LINE, h.before()));
                path.add(new Command(Kind.ARC, List.of(h.after()), Optional.of(h)));
            }
        }
    }

    /** Straight lines through the points. */
    private static List<Command> linear(List<Point> points) {
        List<Command> path = new ArrayList<>();
        path.add(new Command(Kind.MOVE, points.get(0)));
        for (int i = 1; i < points.size(); i++) {
            path.add(new Command(Kind.LINE, points.get(i)));
        }
        return path;
    }

    /**
     * Horizontal and vertical lines, as d3's step curves draw them: between two points the line changes its y
     * at the fraction {@code t} of the way from the first x to the second.
     */
    private static List<Command> step(List<Point> points, double t) {
        List<Command> path = new ArrayList<>();
        path.add(new Command(Kind.MOVE, points.get(0)));
        for (int i = 1; i < points.size(); i++) {
            Point a = points.get(i - 1);
            Point b = points.get(i);
            if (t == 0) {
                path.add(new Command(Kind.LINE, new Point(a.x(), b.y())));
                path.add(new Command(Kind.LINE, b));
            } else {
                double x = a.x() * (1 - t) + b.x() * t;
                path.add(new Command(Kind.LINE, new Point(x, a.y())));
                path.add(new Command(Kind.LINE, new Point(x, b.y())));
            }
        }
        // A change halfway leaves a horizontal piece to the last point.
        if (t > 0 && t < 1) {
            path.add(new Command(Kind.LINE, points.get(points.size() - 1)));
        }
        return path;
    }

    /**
     * S-shaped curves from point to point, as d3's bump curves draw them: each leaves and arrives along x
     * if {@code alongX}, else along y.
     */
    private static List<Command> bump(List<Point> points, boolean alongX) {
        List<Command> path = new ArrayList<>();
        path.add(new Command(Kind.MOVE, points.get(0)));
        for (int i = 1; i < points.size(); i++) {
            Point a = points.get(i - 1);
            Point b = points.get(i);
            double x = (a.x() + b.x()) / 2;
            double y = (a.y() + b.y()) / 2;
            path.add(new Command(Kind.CUBIC, alongX ? new Point(x, a.y()) : new Point(a.x(), y),
                    alongX ? new Point(x, b.y()) : new Point(b.x(), y), b));
        }
        return path;
    }

    /**
     * A cubic spline through the points that does not overshoot in y between them, as d3's
     * {@code curveMonotoneX} draws it.
     */
    private static List<Command> monotoneX(List<Point> points) {
        // A repeated point has no slope, so d3 skips it.
        List<Point> p = new ArrayList<>();
        for (Point q : points) {
            if (p.isEmpty() || q.x() != p.get(p.size() - 1).x() || q.y() != p.get(p.size() - 1).y()) {
                p.add(q);
            }
        }
        List<Command> path = new ArrayList<>();
        path.add(new Command(Kind.MOVE, p.get(0)));
        int n = p.size();
        if (n == 2) {
            path.add(new Command(Kind.LINE, p.get(1)));
        }
        if (n < 3) {
            return path;
        }
        double t0 = endSlope(p.get(0), p.get(1), slope(p.get(0), p.get(1), p.get(2)));
        for (int i = 1; i < n; i++) {
            Point a = p.get(i - 1);
            Point b = p.get(i);
            double t1 = i < n - 1 ? slope(a, b, p.get(i + 1)) : endSlope(a, b, t0);
            double dx = (b.x() - a.x()) / 3;
            path.add(new Command(Kind.CUBIC, new Point(a.x() + dx, a.y() + dx * t0),
                    new Point(b.x() - dx, b.y() - dx * t1), b));
            t0 = t1;
        }
        return path;
    }

    /** {@link #monotoneX} with x and y exchanged, as d3's {@code curveMonotoneY} draws it. */
    private static List<Command> monotoneY(List<Point> points) {
        return monotoneX(points.stream().map(EdgePath::swap).toList()).stream()
                .map(c -> new Command(c.kind(), c.points().stream().map(EdgePath::swap).toList(), c.hop()))
                .toList();
    }

    private static Point swap(Point p) {
        return new Point(p.y(), p.x());
    }

    // The slope at b, between a and c (Steffen 1990). Where x stands still, the sign of the zero step keeps
    // the infinite slope on the side the line runs to; 0 where no slope is defined.
    private static double slope(Point a, Point b, Point c) {
        double h0 = b.x() - a.x();
        double h1 = c.x() - b.x();
        double s0 = (b.y() - a.y()) / (h0 != 0 ? h0 : h1 < 0 ? -0.0 : 0.0);
        double s1 = (c.y() - b.y()) / (h1 != 0 ? h1 : h0 < 0 ? -0.0 : 0.0);
        double mean = (s0 * h1 + s1 * h0) / (h0 + h1);
        double t = ((s0 < 0 ? -1 : 1) + (s1 < 0 ? -1 : 1))
                * Math.min(Math.min(Math.abs(s0), Math.abs(s1)), 0.5 * Math.abs(mean));
        return Double.isNaN(t) ? 0 : t;
    }

    // The slope at the free end of the piece from a to b, given the slope t at its other end.
    private static double endSlope(Point a, Point b, double t) {
        double h = b.x() - a.x();
        return h != 0 ? (3 * (b.y() - a.y()) / h - t) / 2 : t;
    }

    /** A uniform cubic B-spline through the points, as d3's {@code curveBasis} draws it. */
    static List<Command> basis(List<Point> points) {
        List<Command> path = new ArrayList<>();
        path.add(new Command(Kind.MOVE, points.get(0)));
        double x0 = 0;
        double y0 = 0;
        double x1 = 0;
        double y1 = 0;
        int count = 0;
        for (Point p : points) {
            double x = p.x();
            double y = p.y();
            if (count == 2) {
                path.add(new Command(Kind.LINE, new Point((5 * x0 + x1) / 6, (5 * y0 + y1) / 6)));
            }
            if (count >= 2) {
                segment(path, x0, y0, x1, y1, x, y);
            }
            x0 = x1;
            y0 = y1;
            x1 = x;
            y1 = y;
            count++;
        }
        if (count >= 3) {
            segment(path, x0, y0, x1, y1, x1, y1);
        }
        if (count >= 2) {
            path.add(new Command(Kind.LINE, new Point(x1, y1)));
        }
        return path;
    }

    private static void segment(List<Command> path, double x0, double y0, double x1, double y1, double x,
            double y) {
        path.add(new Command(Kind.CUBIC,
                new Point((2 * x0 + x1) / 3, (2 * y0 + y1) / 3),
                new Point((x0 + 2 * x1) / 3, (y0 + 2 * y1) / 3),
                new Point((x0 + 4 * x1 + x) / 6, (y0 + 4 * y1 + y) / 6)));
    }
}
