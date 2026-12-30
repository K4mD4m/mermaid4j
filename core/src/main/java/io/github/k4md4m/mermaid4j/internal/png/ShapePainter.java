// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

/** Draws shape outlines with {@code java.awt}: the drop shadow first, then the fill, then the stroke. */
final class ShapePainter {

    /** The reference drop shadow: black at 6% opacity, moved right and down, not blurred. */
    private static final float SHADOW_OPACITY = 0.06f;
    // SVG's default miter limit; java.awt's own is 10.
    private static final float MITER_LIMIT = 4;
    /** Control point distance of a cubic quarter circle, as a fraction of the radius. */
    private static final double KAPPA = 0.5522847498307936;
    /** Largest distance in device pixels between a curve and the line segments that replace it. */
    private static final double FLATNESS = 0.05;

    /** The drop shadow of a shape, as the reference theme CSS and inline styles select it. */
    enum Shadow {
        /** No shadow: plain paths and shapes whose group has no {@code outer-path} class. */
        NONE(0),
        /** The small shadow, moved 2 pixels, set inline on the small and framed circles. */
        SMALL(2),
        /** The normal shadow, moved 4 pixels, for rects, polygons, circles and {@code outer-path} elements. */
        NORMAL(4);

        private final double offset;

        Shadow(double offset) {
            this.offset = offset;
        }

        /**
         * Returns the shadow the reference draws for a node shape.
         *
         * @param shape the node shape
         * @return the shadow kind
         */
        static Shadow of(NodeShape shape) {
            return switch (shape) {
                case SMALL_CIRCLE, FRAMED_CIRCLE -> SMALL;
                // The reference draws these without the outer-path class, so no CSS rule matches.
                case FORK, FILLED_CIRCLE, BRACE_LEFT, BRACE_RIGHT, BRACES, FLAG, BANG, FOLDER, CLOUD, BUCKET -> NONE;
                default -> NORMAL;
            };
        }
    }

    private ShapePainter() {
    }

    /**
     * Paints an outline around the origin of the current transform, taking fill, stroke, width and dashes from
     * a style where it sets them. A style with an opacity below 1 fades the shadow, fill and stroke as one.
     *
     * @param g the graphics to paint on
     * @param outline the outline
     * @param style the style of the element
     * @param fill the fill colour when the style sets none
     * @param stroke the stroke colour when the style sets none
     * @param strokeWidth the stroke width when the style sets none
     * @param shadow the drop shadow to draw
     * @param twice whether to stroke the outline twice, as the reference does for shapes it draws as a fill
     *     path plus an outline path that both get the stroke
     * @param budget the dashes the picture may still draw; an outline that exceeds it is stroked solid
     */
    static void paint(Graphics2D g, ShapeOutline outline, PngStyle style, Color fill, Color stroke,
            double strokeWidth, Shadow shadow, boolean twice, DashBudget budget) {
        if (outline.ink() == ShapeOutline.Ink.LAYERED) {
            // Like separate SVG elements, each part has its own shadow and covers the parts before it.
            for (ShapeOutline.Part part : outline.parts()) {
                paint(g, new ShapeOutline(List.of(part)), style, fill, stroke, strokeWidth, shadow, twice, budget);
            }
            return;
        }
        stroke = style.stroke().orElse(stroke);
        fill = style.fill().orElse(outline.ink() == ShapeOutline.Ink.SOLID ? stroke : fill);
        fill = faded(fill, style.fillOpacity().orElse(1));
        strokeWidth = style.strokeWidth().orElse(strokeWidth);
        List<Shape> shapes = outline.parts().stream().map(ShapePainter::toShape).toList();
        List<Shape> strokes = outline.ink() == ShapeOutline.Ink.EDGES
                ? outline.strokes().stream().map(ShapePainter::toShape).toList()
                : shapes;
        BasicStroke pen = stroke(strokeWidth, style, outline, strokes, budget);
        stroke = faded(stroke, style.strokeOpacity().orElse(1));
        double opacity = style.opacity().orElse(1);
        if (opacity >= 1) {
            draw(g, shapes, fill, strokes, stroke, pen, shadow, twice);
            return;
        }
        // Shadow, fill and stroke fade as one element, so they are drawn on a layer first.
        Rectangle area = layerArea(g, shapes, strokes, strokeWidth * MITER_LIMIT + shadow.offset);
        if (area.isEmpty()) {
            return;
        }
        BufferedImage layer = new BufferedImage(area.width, area.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D over = layer.createGraphics();
        over.setRenderingHints(g.getRenderingHints());
        over.translate(-area.x, -area.y);
        over.transform(g.getTransform());
        draw(over, shapes, fill, strokes, stroke, pen, shadow, twice);
        over.dispose();
        Graphics2D flat = (Graphics2D) g.create();
        flat.setTransform(new AffineTransform());
        flat.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) opacity));
        flat.drawImage(layer, area.x, area.y, null);
        flat.dispose();
    }

    private static Color faded(Color ink, double opacity) {
        return opacity >= 1 ? ink
                : new Color(ink.getRed(), ink.getGreen(), ink.getBlue(), (int) Math.round(ink.getAlpha() * opacity));
    }

    /** The device pixels that painting can touch, clipped to the canvas so that a layer is never larger. */
    private static Rectangle layerArea(Graphics2D g, List<Shape> fills, List<Shape> strokes, double pad) {
        Rectangle2D bounds = fills.get(0).getBounds2D();
        fills.forEach(s -> bounds.add(s.getBounds2D()));
        strokes.forEach(s -> bounds.add(s.getBounds2D()));
        Rectangle2D padded = new Rectangle2D.Double(bounds.getX() - pad, bounds.getY() - pad,
                bounds.getWidth() + 2 * pad, bounds.getHeight() + 2 * pad);
        // The device configuration of an image is unbounded, so the canvas is known from the clip only.
        Graphics2D device = (Graphics2D) g.create();
        device.setTransform(new AffineTransform());
        Rectangle canvas = device.getClipBounds();
        device.dispose();
        if (canvas == null) {
            canvas = g.getDeviceConfiguration().getBounds();
        }
        return g.getTransform().createTransformedShape(padded).getBounds2D()
                .createIntersection(canvas)
                .getBounds();
    }

    private static void draw(Graphics2D g, List<Shape> shapes, Color fill, List<Shape> strokes, Color stroke,
            BasicStroke pen, Shadow shadow, boolean twice) {
        if (shadow != Shadow.NONE) {
            int strokeAlpha = pen.getLineWidth() > 0 ? stroke.getAlpha() : 0;
            paintShadow(g, shadow, shapes, fill.getAlpha(), strokes, pen, strokeAlpha);
        }
        g.setColor(fill);
        for (Shape s : shapes) {
            g.fill(s);
        }
        // Width 0 is no stroke in SVG, but the thinnest possible line to BasicStroke.
        if (pen.getLineWidth() == 0) {
            return;
        }
        g.setColor(stroke);
        g.setStroke(pen);
        if (!twice) {
            strokes.forEach(g::draw);
            return;
        }
        AffineTransform toDevice = g.getTransform();
        List<Path2D.Double> snapped = strokes.stream()
                .map(s -> snapToQuarterRows(toDevice.createTransformedShape(pen.createStrokedShape(s))))
                .toList();
        g.setTransform(new AffineTransform());
        for (int pass = 0; pass < 2; pass++) {
            snapped.forEach(g::fill);
        }
        g.setTransform(toDevice);
    }

    /**
     * Draws the shadow of what is painted: like the CSS drop shadow it scales with the alpha of what casts it.
     * Where the fill and the stroke overlap, the stronger of the two counts.
     */
    private static void paintShadow(Graphics2D g, Shadow shadow, List<Shape> fills, int fillAlpha,
            List<Shape> strokes, BasicStroke pen, int strokeAlpha) {
        Area fillArea = new Area();
        if (fillAlpha > 0) {
            fills.forEach(s -> fillArea.add(new Area(s)));
        }
        Area strokeArea = new Area();
        if (strokeAlpha > 0) {
            strokes.forEach(s -> strokeArea.add(new Area(pen.createStrokedShape(s))));
        }
        boolean fillStronger = fillAlpha >= strokeAlpha;
        Area strong = fillStronger ? fillArea : strokeArea;
        Area weak = fillStronger ? strokeArea : fillArea;
        if (fillAlpha == strokeAlpha) {
            // One silhouette, so that no antialiasing seam shows between the two.
            strong.add(weak);
            weak.reset();
        } else {
            weak.subtract(strong);
        }
        castShadow(g, shadow, strong, Math.max(fillAlpha, strokeAlpha));
        castShadow(g, shadow, weak, Math.min(fillAlpha, strokeAlpha));
    }

    private static void castShadow(Graphics2D g, Shadow shadow, Area area, int alpha) {
        if (area.isEmpty()) {
            return;
        }
        g.setColor(new Color(0f, 0f, 0f, SHADOW_OPACITY * alpha / 255f));
        g.fill(AffineTransform.getTranslateInstance(shadow.offset, shadow.offset).createTransformedShape(area));
    }

    /**
     * Flattens a device space shape and moves every point to the nearest quarter pixel row, which is where the
     * reference starts and ends the horizontal edges of an outline it strokes twice. x stays exact.
     */
    private static Path2D.Double snapToQuarterRows(Shape shape) {
        PathIterator it = shape.getPathIterator(null, FLATNESS);
        Path2D.Double out = new Path2D.Double(it.getWindingRule());
        double[] c = new double[6];
        for (; !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            if (type == PathIterator.SEG_CLOSE) {
                out.closePath();
            } else if (type == PathIterator.SEG_MOVETO) {
                out.moveTo(c[0], Math.round(c[1] * 4) / 4.0);
            } else {
                out.lineTo(c[0], Math.round(c[1] * 4) / 4.0);
            }
        }
        return out;
    }

    private static BasicStroke stroke(double width, PngStyle style, ShapeOutline outline, List<Shape> strokes,
            DashBudget budget) {
        float[] dashes = style.dashes().map(PngStyle::toArray).orElse(new float[0]);
        if (dashes.length == 0 && outline.ink() == ShapeOutline.Ink.TOP_BOTTOM
                && outline.parts().get(0) instanceof ShapeOutline.Rect r) {
            // The reference dashes the rectangle as (width, height): top and bottom drawn, sides left out.
            dashes = new float[] {(float) r.width(), (float) r.height()};
        } else if (dashes.length > 0 && (width == 0 || !budget.take(DashBudget.length(strokes), dashes))) {
            dashes = new float[0];
        }
        return dashes.length == 0
                ? new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, MITER_LIMIT)
                : new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, MITER_LIMIT, dashes,
                        0);
    }

    /**
     * A rounded rectangle as a path that starts on the top edge and runs clockwise, as an SVG {@code rect}
     * does; {@code RoundRectangle2D} starts on the left edge, which shifts where a dash pattern begins.
     */
    private static Path2D.Double roundedRect(ShapeOutline.Rect r) {
        double rx = Math.min(r.radius(), r.width() / 2);
        double ry = Math.min(r.radius(), r.height() / 2);
        double x1 = r.x() + r.width();
        double y1 = r.y() + r.height();
        Path2D.Double p = new Path2D.Double();
        p.moveTo(r.x() + rx, r.y());
        p.lineTo(x1 - rx, r.y());
        p.curveTo(x1 - rx + KAPPA * rx, r.y(), x1, r.y() + ry - KAPPA * ry, x1, r.y() + ry);
        p.lineTo(x1, y1 - ry);
        p.curveTo(x1, y1 - ry + KAPPA * ry, x1 - rx + KAPPA * rx, y1, x1 - rx, y1);
        p.lineTo(r.x() + rx, y1);
        p.curveTo(r.x() + rx - KAPPA * rx, y1, r.x(), y1 - ry + KAPPA * ry, r.x(), y1 - ry);
        p.lineTo(r.x(), r.y() + ry);
        p.curveTo(r.x(), r.y() + ry - KAPPA * ry, r.x() + rx - KAPPA * rx, r.y(), r.x() + rx, r.y());
        p.closePath();
        return p;
    }

    /**
     * Converts one part of an outline to a {@code java.awt} shape.
     *
     * @param part the part
     * @return the shape
     */
    static Shape toShape(ShapeOutline.Part part) {
        if (part instanceof ShapeOutline.Rect r) {
            return r.radius() > 0
                    ? roundedRect(r)
                    : new Rectangle2D.Double(r.x(), r.y(), r.width(), r.height());
        }
        if (part instanceof ShapeOutline.Circle c) {
            return new Ellipse2D.Double(-c.radius(), c.cy() - c.radius(), 2 * c.radius(), 2 * c.radius());
        }
        return toPath((ShapeOutline.Path) part);
    }

    /**
     * Converts a path, resolving relative segments against the current point and arcs to cubic curves.
     *
     * @param path the path
     * @return the {@code java.awt} path
     */
    static Path2D.Double toPath(ShapeOutline.Path path) {
        Path2D.Double out = new Path2D.Double();
        for (ShapeOutline.Segment s : path.segments()) {
            append(out, s);
        }
        return out;
    }

    private static void append(Path2D.Double out, ShapeOutline.Segment s) {
        double[] a = s.args();
        Point2D cur = out.getCurrentPoint();
        double ox = s.relative() && cur != null ? cur.getX() : 0;
        double oy = s.relative() && cur != null ? cur.getY() : 0;
        switch (s.op()) {
            case MOVE -> out.moveTo(ox + a[0], oy + a[1]);
            case LINE -> out.lineTo(ox + a[0], oy + a[1]);
            case QUAD -> out.quadTo(ox + a[0], oy + a[1], ox + a[2], oy + a[3]);
            case CUBIC -> out.curveTo(ox + a[0], oy + a[1], ox + a[2], oy + a[3], ox + a[4], oy + a[5]);
            case ARC -> arc(out, a[0], a[1], a[2], a[3] != 0, a[4] != 0, ox + a[5], oy + a[6]);
            case CLOSE -> out.closePath();
        }
    }

    /** Appends an SVG elliptical arc (endpoint form) as cubic curves of at most a quarter turn each. */
    private static void arc(Path2D.Double out, double rxIn, double ryIn, double rotation, boolean large,
            boolean sweep, double x, double y) {
        Point2D cur = out.getCurrentPoint();
        if (cur == null) {
            out.moveTo(x, y);
            return;
        }
        double x0 = cur.getX();
        double y0 = cur.getY();
        double rx = Math.abs(rxIn);
        double ry = Math.abs(ryIn);
        if (x0 == x && y0 == y) {
            return;
        }
        if (rx == 0 || ry == 0) {
            out.lineTo(x, y);
            return;
        }
        double phi = Math.toRadians(rotation);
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
        double rx2 = rx * rx;
        double ry2 = ry * ry;
        double denominator = rx2 * y1 * y1 + ry2 * x1 * x1;
        double k = Math.sqrt(Math.max(0, (rx2 * ry2 - denominator) / denominator)) * (large == sweep ? -1 : 1);
        double cx1 = k * rx * y1 / ry;
        double cy1 = -k * ry * x1 / rx;
        double cx = cos * cx1 - sin * cy1 + (x0 + x) / 2;
        double cy = sin * cx1 + cos * cy1 + (y0 + y) / 2;
        double start = Math.atan2((y1 - cy1) / ry, (x1 - cx1) / rx);
        double end = Math.atan2((-y1 - cy1) / ry, (-x1 - cx1) / rx);
        double delta = end - start;
        if (!sweep && delta > 0) {
            delta -= 2 * Math.PI;
        } else if (sweep && delta < 0) {
            delta += 2 * Math.PI;
        }
        int pieces = (int) Math.ceil(Math.abs(delta) / (Math.PI / 2) - 1e-9);
        double step = delta / Math.max(1, pieces);
        double alpha = 4.0 / 3 * Math.tan(step / 4);
        for (int i = 0; i < pieces; i++) {
            double t1 = start + i * step;
            double t2 = t1 + step;
            double[] c1 = ellipsePoint(cx, cy, rx, ry, cos, sin, Math.cos(t1) - alpha * Math.sin(t1),
                    Math.sin(t1) + alpha * Math.cos(t1));
            double[] c2 = ellipsePoint(cx, cy, rx, ry, cos, sin, Math.cos(t2) + alpha * Math.sin(t2),
                    Math.sin(t2) - alpha * Math.cos(t2));
            double[] p = i == pieces - 1 ? new double[] {x, y}
                    : ellipsePoint(cx, cy, rx, ry, cos, sin, Math.cos(t2), Math.sin(t2));
            out.curveTo(c1[0], c1[1], c2[0], c2[1], p[0], p[1]);
        }
    }

    /** Maps a point of the unit circle onto the rotated ellipse. */
    private static double[] ellipsePoint(double cx, double cy, double rx, double ry, double cos, double sin,
            double ux, double uy) {
        return new double[] {cx + rx * ux * cos - ry * uy * sin, cy + rx * ux * sin + ry * uy * cos};
    }
}
