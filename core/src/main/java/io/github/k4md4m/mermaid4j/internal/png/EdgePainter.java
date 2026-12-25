// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute;
import io.github.k4md4m.mermaid4j.internal.layout.Point;
import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.Stroke;
import io.github.k4md4m.mermaid4j.internal.render.EdgeHops;
import io.github.k4md4m.mermaid4j.internal.render.EdgePath;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.FlatteningPathIterator;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Draws the edges of a flowchart with {@code java.awt}: the line, its markers and the label backgrounds. */
final class EdgePainter {

    private static final Color INK = Color.BLACK;
    /** The reference label background, opaque. */
    private static final Color LABEL_BACKGROUND = Color.decode("#cccccc");
    /** The reference background of an SVG label: the same grey at half opacity. */
    private static final Color HALF_LABEL_BACKGROUND = new Color(0xcc, 0xcc, 0xcc, 128);
    private static final double WIDTH = 2;
    static final double THICK_WIDTH = 3.5;
    // SVG's default miter limit; java.awt's own is 10.
    private static final float MITER_LIMIT = 4;
    private static final double DOT = 2;
    private static final double FLATNESS = 0.05;
    private static final double EPSILON = 1e-9;

    private EdgePainter() {
    }

    /**
     * Draws the line and the markers of one edge.
     *
     * @param g the graphics to paint on, in diagram coordinates
     * @param chart the flowchart that owns the edge
     * @param edge the edge
     * @param route the route of the edge
     */
    static void paint(Graphics2D g, Flowchart chart, FlowEdge edge, EdgeRoute route) {
        paint(g, chart, edge, route, PngStyle.NONE);
    }

    /**
     * Draws the line and the markers of one edge, with the stroke colour, width and dashes of a style.
     *
     * @param g the graphics to paint on, in diagram coordinates
     * @param chart the flowchart that owns the edge
     * @param edge the edge
     * @param route the route of the edge
     * @param style the style of the edge
     */
    static void paint(Graphics2D g, Flowchart chart, FlowEdge edge, EdgeRoute route, PngStyle style) {
        paint(g, chart, edge, route, style, List.of(), new DashBudget());
    }

    /**
     * Draws the line and the markers of one edge, with hops over the edges it crosses.
     *
     * @param g the graphics to paint on, in diagram coordinates
     * @param chart the flowchart that owns the edge
     * @param edge the edge
     * @param route the route of the edge
     * @param style the style of the edge
     * @param hops the hops of the route, ordered along it; ignored for the dagre layout
     * @param budget the dashes the picture may still draw; a line that exceeds it is drawn solid
     */
    static void paint(Graphics2D g, Flowchart chart, FlowEdge edge, EdgeRoute route, PngStyle style,
            List<EdgeHops.Hop> hops, DashBudget budget) {
        if (edge.stroke() == Stroke.INVISIBLE || route.points().size() < 2) {
            return;
        }
        boolean plain = edge.animated(chart.classDefs()) || "classic".equals(chart.config().look());
        Path2D path = path(chart, edge, route, hops);
        Color ink = style.stroke().orElse(INK);
        double opacity = style.opacity().orElse(1);
        Color lineInk = faded(ink, style.strokeOpacity().orElse(1));
        double width = style.strokeWidth().orElse(edge.stroke() == Stroke.THICK ? THICK_WIDTH : WIDTH);
        double length = length(path);
        float[] dashes = style.dashes().isPresent() ? userDashes(style, length, budget)
                : dashes(edge, plain, length, budget);
        List<Point> tips = tips(path);
        List<Placed> markers = new ArrayList<>(2);
        if (tips.size() == 4) {
            addMarker(markers, edge.startHead(), false, !plain, tips.get(0), tips.get(1));
            addMarker(markers, edge.endHead(), true, !plain, tips.get(3), tips.get(2));
        }
        BasicStroke stroke = null;
        // Width 0 draws nothing in SVG, but Java2D would draw a hairline.
        if (width > 0 && (dashes == null || dashes.length > 0)) {
            stroke = dashes == null
                    ? new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, MITER_LIMIT)
                    : new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, MITER_LIMIT,
                            dashes, 0);
        }
        if (opacity >= 1) {
            draw(g, path, stroke, lineInk, markers, ink);
            return;
        }
        // The line and its markers fade as one group, so they are drawn opaque on a layer first.
        Rectangle2D bounds = path.getBounds2D();
        for (Placed marker : markers) {
            bounds.add(marker.place().createTransformedShape(marker.marker().shape).getBounds2D());
        }
        double pad = Math.max(width, THICK_WIDTH) * MITER_LIMIT;
        Rectangle area = g.getTransform()
                .createTransformedShape(new Rectangle2D.Double(bounds.getX() - pad, bounds.getY() - pad,
                        bounds.getWidth() + 2 * pad, bounds.getHeight() + 2 * pad))
                .getBounds()
                .intersection(g.getDeviceConfiguration().getBounds());
        if (area.isEmpty()) {
            return;
        }
        BufferedImage layer = new BufferedImage(area.width, area.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D over = layer.createGraphics();
        over.setRenderingHints(g.getRenderingHints());
        over.translate(-area.x, -area.y);
        over.transform(g.getTransform());
        draw(over, path, stroke, lineInk, markers, ink);
        over.dispose();
        Graphics2D flat = (Graphics2D) g.create();
        flat.setTransform(new AffineTransform());
        flat.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) opacity));
        flat.drawImage(layer, area.x, area.y, null);
        flat.dispose();
    }

    /** The line that is drawn for an edge. */
    static Path2D path(Flowchart chart, FlowEdge edge, EdgeRoute route, List<EdgeHops.Hop> hops) {
        boolean dagre = "dagre".equals(chart.config().layout());
        return EdgePath.toPath2D(EdgePath.of(route.points(), edge.startHead(), edge.endHead(), dagre, hops));
    }

    /** Draws the line, unless {@code stroke} is null, and then the markers over it. */
    private static void draw(Graphics2D g, Path2D path, BasicStroke stroke, Color lineInk, List<Placed> markers,
            Color markerInk) {
        if (stroke != null) {
            g.setColor(lineInk);
            g.setStroke(stroke);
            g.draw(path);
        }
        for (Placed marker : markers) {
            paintMarker(g, markerInk, marker);
        }
    }

    private static Color faded(Color ink, double opacity) {
        return opacity >= 1 ? ink
                : new Color(ink.getRed(), ink.getGreen(), ink.getBlue(), (int) Math.round(ink.getAlpha() * opacity));
    }

    /**
     * Fills the label background of an edge in the colour of the neo look.
     *
     * @param g the graphics to paint on, in diagram coordinates
     * @param route the route of the edge
     * @param htmlLabels whether the labels are HTML, whose background is opaque
     */
    static void paintLabelBackground(Graphics2D g, EdgeRoute route, boolean htmlLabels) {
        // SVG labels (htmlLabels off) draw the background as a rect at half opacity; HTML labels are opaque.
        paintLabelBackground(g, route, htmlLabels ? LABEL_BACKGROUND : HALF_LABEL_BACKGROUND);
    }

    /**
     * Fills the label background of an edge.
     *
     * @param g the graphics to paint on, in diagram coordinates
     * @param route the route of the edge
     * @param color the background colour
     */
    static void paintLabelBackground(Graphics2D g, EdgeRoute route, Color color) {
        g.setColor(color);
        g.fill(new Rectangle2D.Double(route.label().x() - route.labelWidth() / 2,
                route.label().y() - route.labelHeight() / 2, route.labelWidth(), route.labelHeight()));
    }

    private static List<Point> flatten(Shape path) {
        List<Point> out = new ArrayList<>();
        double[] c = new double[6];
        PathIterator it = new FlatteningPathIterator(path.getPathIterator(null), FLATNESS, 10);
        while (!it.isDone()) {
            if (it.currentSegment(c) != PathIterator.SEG_CLOSE) {
                out.add(new Point(c[0], c[1]));
            }
            it.next();
        }
        return out;
    }

    private static double length(Shape path) {
        List<Point> pts = flatten(path);
        double total = 0;
        for (int i = 1; i < pts.size(); i++) {
            total += Math.hypot(pts.get(i).x() - pts.get(i - 1).x(), pts.get(i).y() - pts.get(i - 1).y());
        }
        return total;
    }

    /**
     * The first point of the path, the first point after it that differs, the last point before the end
     * that differs and the last point; empty if the path has no length. They give the tangents at both ends.
     */
    private static List<Point> tips(Shape path) {
        List<Point> pts = flatten(path);
        if (pts.size() < 2) {
            return List.of();
        }
        Point first = pts.get(0);
        Point last = pts.get(pts.size() - 1);
        Point next = null;
        for (int i = 1; i < pts.size() && next == null; i++) {
            if (distinct(first, pts.get(i))) {
                next = pts.get(i);
            }
        }
        Point prev = null;
        for (int i = pts.size() - 2; i >= 0 && prev == null; i--) {
            if (distinct(last, pts.get(i))) {
                prev = pts.get(i);
            }
        }
        return next == null || prev == null ? List.of() : List.of(first, next, prev, last);
    }

    private static boolean distinct(Point a, Point b) {
        return Math.hypot(a.x() - b.x(), a.y() - b.y()) > 1e-6;
    }

    // The gap the neo look leaves between the line and a marker that does not overlap it.
    private static double gap(ArrowHead head) {
        return switch (head) {
            case NONE -> 0;
            case POINT -> 4;
            default -> 12.5;
        };
    }

    /**
     * The dash array of an edge, or {@code null} for a continuous line. An empty array means that nothing
     * of the line remains visible.
     */
    private static float[] dashes(FlowEdge edge, boolean plain, double length, DashBudget budget) {
        boolean dotted = edge.stroke() == Stroke.DOTTED;
        if (plain) {
            float[] dots = {(float) DOT, (float) DOT};
            return dotted && budget.take(length, dots) ? dots : null;
        }
        double start = gap(edge.startHead());
        double end = gap(edge.endHead());
        double room = length - start - end;
        if (start == 0 && end == 0 && !dotted) {
            return null;
        }
        if (room <= EPSILON) {
            return new float[0];
        }
        List<Float> list = new ArrayList<>();
        list.add(0f);
        list.add((float) start);
        if (!dotted || !budget.take(room, new float[] {(float) DOT, (float) DOT})) {
            list.add((float) room);
        } else {
            double left = room;
            while (left > 2 * DOT) {
                list.add((float) DOT);
                list.add((float) DOT);
                left -= 2 * DOT;
            }
            list.add((float) Math.min(left, DOT));
            list.add((float) Math.max(0, left - DOT));
        }
        list.add((float) end);
        float[] out = new float[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = list.get(i);
        }
        return out;
    }

    /** The dashes a style asks for; null, a solid line, when it asks for none. */
    private static float[] userDashes(PngStyle style, double length, DashBudget budget) {
        float[] dashes = PngStyle.toArray(style.dashes().orElseThrow());
        return dashes.length > 0 && budget.take(length, dashes) ? dashes : null;
    }

    /**
     * Places a marker with its reference point on {@code at}, turned along the line.
     *
     * @param along a point further along the line from {@code at} for a start marker, or before it for an
     *        end marker: the direction of the line is {@code at - along} for an end marker and
     *        {@code along - at} for a start marker
     */
    private static void addMarker(List<Placed> out, ArrowHead head, boolean end, boolean margin, Point at,
            Point along) {
        if (head == ArrowHead.NONE) {
            return;
        }
        Marker m = Marker.of(head, end, margin);
        double dx = end ? at.x() - along.x() : along.x() - at.x();
        double dy = end ? at.y() - along.y() : along.y() - at.y();
        AffineTransform place = AffineTransform.getTranslateInstance(at.x(), at.y());
        place.rotate(Math.atan2(dy, dx));
        double scale = Math.min(m.width / m.viewWidth, m.height / m.viewHeight);
        place.scale(scale, scale);
        place.translate(-m.refX, -m.refY);
        out.add(new Placed(m, place));
    }

    private static void paintMarker(Graphics2D g, Color ink, Placed placed) {
        Marker m = placed.marker();
        AffineTransform saved = g.getTransform();
        g.transform(placed.place());
        g.setColor(ink);
        g.fill(m.shape);
        if (m.strokeWidth > 0) {
            g.setStroke(m.pen());
            g.draw(m.shape);
        }
        g.setTransform(saved);
    }

    /** A marker and the transform that puts it on the line. */
    private record Placed(Marker marker, AffineTransform place) {
    }

    /**
     * The geometry of one marker, copied from the SVG marker definitions of {@code FlowchartSvg}: the view
     * box size, the reference point, the size on the page, the shape and the stroke width.
     */
    private record Marker(double viewWidth, double viewHeight, double refX, double refY, double width,
            double height, Shape shape, double strokeWidth) {

        BasicStroke pen() {
            return new BasicStroke((float) strokeWidth, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, MITER_LIMIT);
        }

        static Marker of(ArrowHead head, boolean end, boolean margin) {
            return switch (head) {
                case CIRCLE -> margin
                        ? new Marker(10, 10, end ? 12.25 : -2, 5, 14, 14, circle(), 0)
                        : new Marker(10, 10, end ? 11 : -1, 5, 11, 11, circle(), 1);
                case CROSS -> margin
                        ? new Marker(15, 15, end ? 17.7 : -3.5, 7.5, 12, 12, cross(1, 14), 2.5)
                        : new Marker(11, 11, end ? 12 : -1, 5.2, 11, 11, cross(1, 10), 2);
                default -> margin
                        ? new Marker(11.5, 14, end ? 11.5 : 1, 7, end ? 10.5 : 11.5, 14, arrow(end, true), 0)
                        : new Marker(10, 10, end ? 5 : 4.5, 5, 8, 8, arrow(end, false), 1);
            };
        }

        private static Shape circle() {
            return new Ellipse2D.Double(0, 0, 10, 10);
        }

        /** The two diagonals of the square from {@code lo} to {@code hi}. */
        private static Shape cross(double lo, double hi) {
            Path2D.Double p = new Path2D.Double();
            p.moveTo(lo, lo);
            p.lineTo(hi, hi);
            p.moveTo(lo, hi);
            p.lineTo(hi, lo);
            return p;
        }

        private static Shape arrow(boolean end, boolean margin) {
            Path2D.Double p = new Path2D.Double();
            if (margin) {
                if (end) {
                    poly(p, 0, 0, 11.5, 7, 0, 14);
                } else {
                    poly(p, 0, 7, 11.5, 14, 11.5, 0);
                }
            } else if (end) {
                poly(p, 0, 0, 10, 5, 0, 10);
            } else {
                poly(p, 0, 5, 10, 10, 10, 0);
            }
            return p;
        }

        private static void poly(Path2D.Double p, double x1, double y1, double x2, double y2, double x3,
                double y3) {
            p.moveTo(x1, y1);
            p.lineTo(x2, y2);
            p.lineTo(x3, y3);
            p.closePath();
        }
    }
}
