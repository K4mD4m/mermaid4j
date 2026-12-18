// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute;
import io.github.k4md4m.mermaid4j.internal.layout.Point;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the crossings of edge routes and the hops (small arcs) that the edge drawn across a crossing makes,
 * as Mermaid's line jumps do: where a horizontal piece meets a vertical one the horizontal piece jumps.
 */
public final class EdgeHops {

    /** The radius of a hop. */
    public static final double RADIUS = 6;
    private static final double CORNER_RADIUS = 5;
    private static final double CLEARANCE = 2;
    private static final double MIN_RADIUS = RADIUS * 0.6;
    private static final double EPSILON = 1e-6;

    private EdgeHops() {
    }

    /**
     * One hop on a straight piece of a route.
     *
     * @param segment index of the piece: from point {@code segment} to point {@code segment + 1}
     * @param distance distance of the crossing from the start of the piece
     * @param before where the line leaves the piece to start the arc
     * @param after where the arc ends
     * @param radius the radius of the arc
     * @param sweep the SVG sweep flag of the arc: 1 when the piece runs towards larger x, else 0
     */
    public record Hop(int segment, double distance, Point before, Point after, double radius, int sweep) {
    }

    /**
     * Finds the hops of all routes.
     *
     * @param routes the final routes
     * @return the hops of each route by its position in {@code routes}, ordered along the route; routes
     *         without a hop are absent
     */
    public static Map<Integer, List<Hop>> find(List<EdgeRoute> routes) {
        Map<Integer, List<Hop>> out = new HashMap<>();
        for (int a = 0; a < routes.size(); a++) {
            for (int b = a + 1; b < routes.size(); b++) {
                crossings(routes, a, b, out);
            }
        }
        for (List<Hop> hops : out.values()) {
            hops.sort((x, y) -> x.segment() != y.segment() ? Integer.compare(x.segment(), y.segment())
                    : Double.compare(x.distance(), y.distance()));
        }
        return out;
    }

    private static void crossings(List<EdgeRoute> routes, int a, int b, Map<Integer, List<Hop>> out) {
        List<Point> pa = routes.get(a).points();
        List<Point> pb = routes.get(b).points();
        for (int i = 0; i + 1 < pa.size(); i++) {
            for (int j = 0; j + 1 < pb.size(); j++) {
                double[] hit = intersection(pa.get(i), pa.get(i + 1), pb.get(j), pb.get(j + 1));
                if (hit == null || inCorner(pa, i, hit[0]) || inCorner(pb, j, hit[1])) {
                    continue;
                }
                boolean horizontalA = horizontal(pa.get(i), pa.get(i + 1));
                boolean horizontalB = horizontal(pb.get(j), pb.get(j + 1));
                boolean onA = horizontalA != horizontalB && horizontalA;
                Hop hop = onA ? hop(pa, i, hit[0]) : hop(pb, j, hit[1]);
                if (hop != null) {
                    out.computeIfAbsent(onA ? a : b, k -> new ArrayList<>()).add(hop);
                }
            }
        }
    }

    /** The parameters of the crossing on both pieces, or null; meeting at an end of a piece is no crossing. */
    private static double[] intersection(Point a1, Point a2, Point b1, Point b2) {
        double dxa = a2.x() - a1.x();
        double dya = a2.y() - a1.y();
        double dxb = b2.x() - b1.x();
        double dyb = b2.y() - b1.y();
        double denom = dxa * dyb - dya * dxb;
        if (denom == 0) {
            return null;
        }
        double dx = b1.x() - a1.x();
        double dy = b1.y() - a1.y();
        double ta = (dx * dyb - dy * dxb) / denom;
        double tb = (dx * dya - dy * dxa) / denom;
        boolean inside = ta > EPSILON && ta < 1 - EPSILON && tb > EPSILON && tb < 1 - EPSILON;
        return inside ? new double[] {ta, tb} : null;
    }

    private static boolean horizontal(Point a, Point b) {
        return Math.abs(b.x() - a.x()) >= Math.abs(b.y() - a.y());
    }

    private static boolean inCorner(List<Point> pts, int seg, double t) {
        double len = length(pts.get(seg), pts.get(seg + 1));
        double d = t * len;
        return d < cut(pts, seg) || len - d < cut(pts, seg + 1);
    }

    /** How far the rounded corner at point {@code at} eats into the piece before it; 0 at the ends. */
    private static double cut(List<Point> pts, int at) {
        if (at <= 0 || at >= pts.size() - 1) {
            return 0;
        }
        Point prev = pts.get(at - 1);
        Point p = pts.get(at);
        Point next = pts.get(at + 1);
        double len1 = length(prev, p);
        double len2 = length(p, next);
        if (len1 < EPSILON || len2 < EPSILON) {
            return 0;
        }
        double cos = ((p.x() - prev.x()) * (next.x() - p.x()) + (p.y() - prev.y()) * (next.y() - p.y()))
                / (len1 * len2);
        double angle = Math.acos(Math.max(-1, Math.min(1, cos)));
        double sin = Math.sin((Math.PI - angle) / 2);
        if (sin < EPSILON) {
            return 0;
        }
        return Math.min(CORNER_RADIUS / sin, Math.min(len1, len2) / 2);
    }

    private static Hop hop(List<Point> pts, int seg, double t) {
        Point s = pts.get(seg);
        Point e = pts.get(seg + 1);
        double len = length(s, e);
        double d = t * len;
        double room = Math.min(d - cut(pts, seg), len - cut(pts, seg + 1) - d) - CLEARANCE;
        double r = Math.min(RADIUS, room);
        if (r < MIN_RADIUS) {
            return null;
        }
        double ux = (e.x() - s.x()) / len;
        double uy = (e.y() - s.y()) / len;
        double cx = s.x() + ux * d;
        double cy = s.y() + uy * d;
        int sweep = horizontal(s, e) ? (e.x() >= s.x() ? 1 : 0) : (e.y() >= s.y() ? 1 : 0);
        return new Hop(seg, d, new Point(cx - ux * r, cy - uy * r), new Point(cx + ux * r, cy + uy * r), r, sweep);
    }

    private static double length(Point a, Point b) {
        return Math.hypot(b.x() - a.x(), b.y() - a.y());
    }
}
