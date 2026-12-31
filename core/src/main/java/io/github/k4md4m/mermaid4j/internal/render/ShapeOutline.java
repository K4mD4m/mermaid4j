// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static io.github.k4md4m.mermaid4j.internal.render.SvgWriter.num;

import io.github.k4md4m.mermaid4j.internal.layout.MediaBox;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The outline of a node shape around the centre of the node, independent of the output format. The SVG
 * writer turns the parts into element attributes and the PNG painter into {@code java.awt} shapes, so both
 * draw the same geometry. An outline is immutable.
 *
 * @param parts the rectangles, circles and paths that make up the outline, in drawing order
 * @param ink how the reference paints the outline, when it differs from a filled and fully stroked shape
 */
public record ShapeOutline(List<Part> parts, Ink ink) {

    /** How the reference paints a shape. */
    public enum Ink {
        /** A fill and a stroke in the theme colours. */
        NORMAL,
        /** The fill takes the stroke colour, as for the filled circle. */
        SOLID,
        /** Only the top and bottom edges of the rectangle are stroked, as for the data store. */
        TOP_BOTTOM,
        /** Every edge of the closed path is stroked as its own open line with butt ends, as for the hourglass. */
        EDGES,
        /** Each part is filled and stroked on its own, so that a later part covers the outline of an earlier one. */
        LAYERED
    }

    /**
     * Creates an outline painted in the usual way.
     *
     * @param parts the parts of the outline
     */
    public ShapeOutline(List<Part> parts) {
        this(parts, Ink.NORMAL);
    }

    /** Mermaid's question shape is drawn this far to the right of its node centre. */
    static final double DIAMOND_SHIFT = 0.5;
    private static final double ROUND_RADIUS = 12;
    private static final double NOTCH = 12;
    private static final double KAPPA = 0.5522847498307936;
    private static final double SUBROUTINE_BAR = 8;
    private static final double SMALL_RADIUS = 7;
    private static final double INNER_RING = 12;
    /** Gap between the two circles of a double circle in the classic look. */
    private static final double CLASSIC_RING = 5;
    private static final double PANE_BAR = 10;
    private static final double FRAME_DOT = 2.5;
    private static final double LINED_FRAME = 8;
    private static final double STACK_OFFSET = 10;
    private static final double TAG_RATIO = 0.2;

    /**
     * Creates an outline.
     *
     * @param parts the parts of the outline
     */
    public ShapeOutline {
        parts = List.copyOf(parts);
        Objects.requireNonNull(ink);
    }

    /**
     * Builds the outline of a node shape. Shapes Mermaid draws with a more complicated outline than is
     * modelled here, and icon and image shapes, come out as a box.
     *
     * @param shape the node shape
     * @param width the box width
     * @param height the box height
     * @return the outline, centred on the origin
     */
    public static ShapeOutline of(NodeShape shape, double width, double height) {
        return of(shape, width, height, false);
    }

    private static ShapeOutline of(NodeShape shape, double width, double height, boolean classic) {
        return new ShapeOutline(parts(shape, width, height, classic), ink(shape));
    }

    private static Ink ink(NodeShape shape) {
        return switch (shape) {
            case FILLED_CIRCLE -> Ink.SOLID;
            case DATA_STORE -> Ink.TOP_BOTTOM;
            case HOURGLASS -> Ink.EDGES;
            case PERSON -> Ink.LAYERED;
            default -> Ink.NORMAL;
        };
    }

    private static List<Part> parts(NodeShape shape, double width, double height, boolean classic) {
        return (switch (shape) {
            case RECT, DATA_STORE, TEXT -> List.of(new Rect(-width / 2, -height / 2, width, height, 0));
            case ROUND, BROWSER, CONSOLE -> List.of(new Rect(-width / 2, -height / 2, width, height, ROUND_RADIUS));
            case DIAMOND, PARALLELOGRAM, PARALLELOGRAM_ALT, TRAPEZOID, INV_TRAPEZOID, HEXAGON, NOTCHED_RECT,
                    SUBROUTINE -> List.of(polygon(shape, width, height, classic));
            case CYLINDER -> List.of(cylinder(width, height, false));
            case LINED_CYLINDER -> List.of(cylinder(width, height, true));
            case H_CYLINDER -> List.of(tiltedCylinder(width, height));
            case CIRCLE -> List.of(new Circle(width / 2));
            case SMALL_CIRCLE -> List.of(new Circle(SMALL_RADIUS));
            case DOUBLE_CIRCLE -> List.of(new Circle(width / 2), new Circle(width / 2 - (classic ? CLASSIC_RING : INNER_RING)));
            case STADIUM -> List.of(rounded(width, height, height / 2));
            case ASYMMETRIC -> List.of(asymmetric(width, height));
            case WINDOW_PANE -> List.of(windowPane(width, height));
            case SLOPED_RECT -> List.of(slopedRect(width, height));
            case LINED_RECT -> List.of(linedRect(width, height));
            case DIVIDED_RECT -> List.of(dividedRect(width, height));
            case STACKED_RECT -> stackedRect(width, height);
            case TAGGED_RECT -> List.of(box(width, height), tag(width, height));
            case TRIANGLE -> List.of(triangle(width, height, 1));
            case FLIPPED_TRIANGLE -> List.of(triangle(width, height, -1));
            case DOCUMENT, LINED_DOCUMENT, TAGGED_DOCUMENT, STACKED_DOCUMENT ->
                    List.copyOf(WaveGeometry.paths(shape, width, height));
            case FRAMED_CIRCLE -> List.of(box(width, height), circlePath(width / 2), circlePath(FRAME_DOT));
            case FILLED_CIRCLE -> List.of(box(width, height), circlePath(width / 2));
            case CROSSED_CIRCLE -> List.of(box(width, height), circlePath(width / 2), cross(width / 2));
            case BRACE_RIGHT -> List.of(box(width, height), OutlineGeometry.braceRight(width, height));
            case BRACES -> List.of(box(width, height), OutlineGeometry.braces(width, height));
            case BOLT -> List.of(box(width, height), OutlineGeometry.bolt(width, height));
            case FLAG -> List.of(box(width, height), OutlineGeometry.flag(width, height));
            case DELAY -> List.of(box(width, height), OutlineGeometry.delay(width, height));
            case CURVED_TRAPEZOID -> List.of(box(width, height), OutlineGeometry.curvedTrapezoid(width, height));
            case BOW_RECT -> List.of(box(width, height), OutlineGeometry.bowRect(width, height));
            case FORK -> List.of(box(width, height), box(width, height));
            case HOURGLASS -> List.of(box(width, height), hourglass(width, height));
            case BRACE_LEFT -> List.of(box(width, height), OutlineGeometry.braceLeft(width, height));
            case NOTCHED_PENTAGON -> List.of(notchedPentagon(width, height));
            case BANG -> List.of(OutlineGeometry.bang(width, height));
            case FOLDER -> List.of(OutlineGeometry.folder(width, height));
            case CLOUD -> List.of(CloudGeometry.path(CloudGeometry.inner(width, height)));
            case PERSON -> List.of(PersonGeometry.body(width, height), PersonGeometry.head(width, height));
            case BUCKET -> List.of(BucketGeometry.path(width, height));
            default -> List.of(box(width, height));
        });
    }

    /**
     * Builds the outline that is drawn for a node shape. It is {@link #of} without the leading bounding box
     * part of the shapes whose real outline follows it.
     *
     * @param shape the node shape
     * @param width the box width
     * @param height the box height
     * @return the outline to draw, centred on the origin
     */
    public static ShapeOutline drawn(NodeShape shape, double width, double height) {
        return drawn(shape, width, height, false);
    }

    /**
     * Like {@link #drawn(NodeShape, double, double)}, for a box sized by the classic rules when {@code classic}
     * is set: the hexagon points are a fourth of the height deep and the double circle rings are 5 px apart.
     *
     * @param shape the node shape
     * @param width the box width
     * @param height the box height
     * @param classic whether the box was sized by the classic rules
     * @return the outline to draw, centred on the origin
     */
    public static ShapeOutline drawn(NodeShape shape, double width, double height, boolean classic) {
        ShapeOutline outline = of(shape, width, height, classic);
        return switch (shape) {
            case FRAMED_CIRCLE, FILLED_CIRCLE, CROSSED_CIRCLE, FORK, HOURGLASS, BRACE_LEFT, BRACE_RIGHT, BRACES,
                    BOLT, FLAG, DELAY, CURVED_TRAPEZOID, BOW_RECT ->
                new ShapeOutline(outline.parts().subList(1, outline.parts().size()), outline.ink());
            default -> outline;
        };
    }

    /**
     * Returns the parts to stroke. They are the parts themselves, except for {@link Ink#EDGES}, where each
     * straight edge of a path becomes an open subpath so that the corners get no joins. The parts stay the
     * closed shapes for the fill and the shadow.
     *
     * @return the parts to stroke
     */
    public List<Part> strokes() {
        if (ink != Ink.EDGES) {
            return parts;
        }
        List<Part> edges = new ArrayList<>();
        for (Part part : parts) {
            if (part instanceof Path path) {
                edges.addAll(edgesOf(path));
            } else {
                edges.add(part);
            }
        }
        return edges;
    }

    private static List<Part> edgesOf(Path path) {
        List<Part> edges = new ArrayList<>();
        double[] start = new double[2];
        double[] cur = new double[2];
        for (Segment s : path.segments()) {
            double[] a = s.args();
            switch (s.op()) {
                case MOVE -> {
                    start = new double[] {a[0], a[1]};
                    cur = start;
                }
                case LINE -> {
                    edges.add(edge(cur, new double[] {a[0], a[1]}));
                    cur = new double[] {a[0], a[1]};
                }
                case CLOSE -> {
                    if (cur[0] != start[0] || cur[1] != start[1]) {
                        edges.add(edge(cur, start));
                    }
                    cur = start;
                }
                default -> throw new IllegalStateException("edges of curves are not split: " + s.op());
            }
        }
        return edges;
    }

    private static Path edge(double[] from, double[] to) {
        return new Path(List.of(Segment.move(from[0], from[1]), Segment.line(to[0], to[1])));
    }

    /**
     * Tells whether the outline of a shape is filled; Mermaid draws the curly braces as open strokes.
     *
     * @param shape the node shape
     * @return {@code false} for the braces
     */
    public static boolean isFilled(NodeShape shape) {
        return shape != NodeShape.BRACE_LEFT && shape != NodeShape.BRACE_RIGHT && shape != NodeShape.BRACES;
    }

    /**
     * Builds a closed box path, the outline of shapes that are drawn as plain boxes.
     *
     * @param width the box width
     * @param height the box height
     * @return a closed path around the origin
     */
    public static Path box(double width, double height) {
        return new Path(List.of(Segment.move(-width / 2, -height / 2), Segment.line(width / 2, -height / 2),
                Segment.line(width / 2, height / 2), Segment.line(-width / 2, height / 2), Segment.close()));
    }

    /**
     * Returns how far the picture of an icon or image node is shifted from the node centre, away from its label.
     *
     * @param labelHeight the label height
     * @param labelTop whether the label is above the picture
     * @return the vertical shift of the picture
     */
    public static double mediaShift(double labelHeight, boolean labelTop) {
        return (labelHeight + MediaBox.LABEL_GAP) / 2 * (labelTop ? 1 : -1);
    }

    private static Path polygon(NodeShape shape, double width, double height, boolean classic) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        double k = shape == NodeShape.HEXAGON ? height / (classic ? 4 : 3.5) : height / 2;
        double[] p = switch (shape) {
            case DIAMOND -> new double[] {DIAMOND_SHIFT, t, r + DIAMOND_SHIFT, 0, DIAMOND_SHIFT, b, l + DIAMOND_SHIFT, 0};
            case PARALLELOGRAM -> new double[] {l + k, t, r, t, r - k, b, l, b};
            case PARALLELOGRAM_ALT -> new double[] {l, t, r - k, t, r, b, l + k, b};
            case TRAPEZOID -> new double[] {l + k, t, r - k, t, r, b, l, b};
            case INV_TRAPEZOID -> new double[] {l, t, r, t, r - k, b, l + k, b};
            case HEXAGON -> new double[] {l, 0, l + k, t, r - k, t, r, 0, r - k, b, l + k, b};
            case NOTCHED_RECT -> new double[] {l + NOTCH, t, r, t, r, b, l, b, l, t + NOTCH, l + NOTCH, t};
            // Mermaid's order: inner rectangle, then outer, both in the same direction so nonzero fill covers all
            default -> new double[] {l + SUBROUTINE_BAR, t, r - SUBROUTINE_BAR, t, r - SUBROUTINE_BAR, b,
                l + SUBROUTINE_BAR, b, l + SUBROUTINE_BAR, t, l, t, r, t, r, b, l, b, l, t};
        };
        return closed(p);
    }

    /** A closed path through the given x, y pairs. */
    private static Path closed(double... p) {
        List<Segment> segments = new ArrayList<>();
        for (int i = 0; i < p.length; i += 2) {
            segments.add(i == 0 ? Segment.move(p[i], p[i + 1]) : Segment.line(p[i], p[i + 1]));
        }
        segments.add(Segment.close());
        return new Path(segments);
    }

    /** Rectangle with a second line 8px inside its left side; one path that runs back over itself. */
    private static Path linedRect(double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        double x = l + LINED_FRAME;
        return closed(x, t, r, t, r, b, l, b, l, t, x, t, x, b);
    }

    /** Rectangle divided by a line a sixth of the box height below its top; one path, as Mermaid draws it. */
    private static Path dividedRect(double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        double divider = t + height / 6;
        return closed(l, divider, r, divider, r, b, l, b, l, t, r, t, r, divider);
    }

    /** The front sheet with the edges of the sheets behind it, then the front sheet alone on top. */
    private static List<Part> stackedRect(double width, double height) {
        double o = STACK_OFFSET;
        double w = width - 2 * o;
        double h = height - 2 * o;
        double x = -w / 2;
        double y = -h / 2;
        Path outer = closed(x - o, y + o, x - o, y + h + o, x + w - o, y + h + o, x + w - o, y + h, x + w, y + h,
                x + w, y + h - o, x + w + o, y + h - o, x + w + o, y - o, x + o, y - o, x + o, y, x, y, x, y + o);
        Path inner = closed(x, y + o, x + w - o, y + o, x + w - o, y + h, x + w, y + h, x + w, y, x, y);
        return List.of(outer, inner);
    }

    /** The triangle in the bottom right corner of a tagged rectangle. */
    private static Path tag(double width, double height) {
        double r = width / 2;
        double b = height / 2;
        double size = TAG_RATIO * height;
        return closed(r - size, b, r, b, r, b - size);
    }

    /** Rectangle with both top corners cut off: a tenth of the width in, a fifth of the height down. */
    private static Path notchedPentagon(double width, double height) {
        double r = width / 2;
        double b = height / 2;
        return closed(-0.8 * r, -b, 0.8 * r, -b, r, -0.6 * b, r, b, -r, b, -r, -0.6 * b);
    }

    /** Upright cylinder filling the box, caps included; the lined variant adds a second rim. */
    private static Path cylinder(double width, double height, boolean lined) {
        double rx = width / 2;
        double ry = rx / (2.5 + width / 50);
        double body = height - 2 * ry;
        List<Segment> s = new ArrayList<>(List.of(
                Segment.move(-rx, -body / 2),
                Segment.arcBy(rx, ry, false, width, 0),
                Segment.arcBy(rx, ry, false, -width, 0),
                Segment.lineBy(0, body),
                Segment.arcBy(rx, ry, false, width, 0),
                Segment.lineBy(0, -body)));
        if (lined) {
            s.add(Segment.move(-rx, -body / 2 + body * 0.1));
            s.add(Segment.arcBy(rx, ry, false, width, 0));
        }
        return new Path(s);
    }

    /** Horizontal cylinder filling the box, caps included. */
    private static Path tiltedCylinder(double width, double height) {
        double ry = height / 2;
        double rx = ry / (2.5 + height / 50);
        double body = width - 2 * rx;
        return new Path(List.of(
                Segment.move(-body / 2, height / 2),
                Segment.arcBy(rx, ry, true, 0, -height),
                Segment.lineBy(body, 0),
                Segment.arcBy(rx, ry, true, 0, height),
                Segment.move(body / 2, -height / 2),
                Segment.arcBy(rx, ry, false, 0, height),
                Segment.lineBy(-body, 0)));
    }

    /** Rectangle with a notch cut into the left side; the notch depth is a quarter of the label box height. */
    private static Path asymmetric(double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        return new Path(List.of(Segment.move(l, t), Segment.line(l + height / 4, 0), Segment.line(l, b),
                Segment.line(r, b), Segment.line(r, t), Segment.close()));
    }

    /** Rectangle with a 10px bar along the top and the left side. */
    private static Path windowPane(double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        return new Path(List.of(Segment.move(l, t), Segment.line(r, t), Segment.line(r, b), Segment.line(l, b),
                Segment.line(l, t), Segment.move(l, t + PANE_BAR), Segment.line(r, t + PANE_BAR),
                Segment.move(l + PANE_BAR, t), Segment.line(l + PANE_BAR, b)));
    }

    /** Rectangle whose top edge slopes up to the right; the box is a third taller than the rectangle. */
    private static Path slopedRect(double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double h = height / 1.5;
        return new Path(List.of(Segment.move(l, -h / 4), Segment.line(l, 3 * h / 4), Segment.line(r, 3 * h / 4),
                Segment.line(r, -3 * h / 4), Segment.close()));
    }

    /** Circle as four quarter arcs, so that the path ends lie on the box edges like the corners of a box. */
    private static Path circlePath(double r) {
        return new Path(List.of(Segment.move(r, 0), Segment.arcBy(r, r, true, -r, r), Segment.arcBy(r, r, true, -r, -r),
                Segment.arcBy(r, r, true, r, -r), Segment.arcBy(r, r, true, r, r), Segment.close()));
    }

    /** The two diagonals of the crossed circle, which end on the circle. */
    private static Path cross(double r) {
        double d = r * Math.sqrt(0.5);
        return new Path(List.of(Segment.move(-d, d), Segment.line(d, -d), Segment.move(-d, -d), Segment.line(d, d)));
    }

    /** Two triangles that meet in the centre: a bow tie standing on its top and bottom edges. */
    private static Path hourglass(double width, double height) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        return new Path(List.of(Segment.move(l, t), Segment.line(r, t), Segment.line(l, b), Segment.line(r, b),
                Segment.close()));
    }

    /** Triangle with the apex up ({@code dir} 1) or down ({@code dir} -1). */
    private static Path triangle(double width, double height, int dir) {
        double base = dir * height / 2;
        return new Path(List.of(Segment.move(-width / 2, base), Segment.line(width / 2, base),
                Segment.line(0, -base), Segment.close()));
    }

    /**
     * A rectangle whose short sides are half circles of the given radius (the stadium). The caps are cubic
     * curves with the usual circle constant, so they stay circular and their control points stay in the box.
     */
    private static Path rounded(double width, double height, double radius) {
        double l = -width / 2;
        double r = width / 2;
        double t = -height / 2;
        double b = height / 2;
        double k = radius * KAPPA;
        return new Path(List.of(Segment.move(l + radius, t), Segment.line(r - radius, t),
                Segment.cubic(r - radius + k, t, r, -k, r, 0), Segment.cubic(r, k, r - radius + k, b, r - radius, b),
                Segment.line(l + radius, b), Segment.cubic(l + radius - k, b, l, k, l, 0),
                Segment.cubic(l, -k, l + radius - k, t, l + radius, t), Segment.close()));
    }

    /** A part of an outline. */
    public sealed interface Part permits Rect, Circle, Path {
    }

    /**
     * A rectangle with optionally rounded corners.
     *
     * @param x the left edge
     * @param y the top edge
     * @param width the width
     * @param height the height
     * @param radius the corner radius, 0 for square corners
     */
    public record Rect(double x, double y, double width, double height, double radius) implements Part {
    }

    /**
     * A circle centred on the vertical axis of the shape.
     *
     * @param radius the radius
     * @param cy the centre, relative to the origin
     */
    public record Circle(double radius, double cy) implements Part {

        /**
         * Creates a circle around the origin.
         *
         * @param radius the radius
         */
        public Circle(double radius) {
            this(radius, 0);
        }
    }

    /**
     * A sequence of path segments, as in the {@code d} attribute of an SVG path.
     *
     * @param segments the segments, the first one a move
     */
    public record Path(List<Segment> segments) implements Part {

        /**
         * Creates a path.
         *
         * @param segments the segments
         */
        public Path {
            segments = List.copyOf(segments);
        }

        /**
         * Formats the path as the {@code d} attribute of an SVG path.
         *
         * @return the path data
         */
        public String data() {
            StringBuilder sb = new StringBuilder();
            for (Segment s : segments) {
                sb.append(sb.length() == 0 ? "" : " ").append(s.svg());
            }
            return sb.toString();
        }

        /**
         * Formats the end points of the move and line segments as the {@code points} attribute of an SVG polygon.
         * Other segments are skipped, so use this for polygon outlines only.
         *
         * @return the points, as {@code x,y} pairs separated by spaces
         */
        public String points() {
            StringBuilder sb = new StringBuilder();
            for (Segment s : segments) {
                if (s.op() == Segment.Op.MOVE || s.op() == Segment.Op.LINE) {
                    sb.append(sb.length() == 0 ? "" : " ").append(num(s.args()[0])).append(',').append(num(s.args()[1]));
                }
            }
            return sb.toString();
        }
    }

    /** One command of a path: the operation, its raw arguments and whether they are relative to the current point. */
    public static final class Segment {

        /** The path commands. */
        public enum Op {
            /** Starts a subpath. */
            MOVE('M'),
            /** Straight line. */
            LINE('L'),
            /** Quadratic curve: control point, end point. */
            QUAD('Q'),
            /** Cubic curve: two control points, end point. */
            CUBIC('C'),
            /** Elliptical arc: radii, rotation, large-arc flag, sweep flag, end point. */
            ARC('A'),
            /** Closes the subpath. */
            CLOSE('Z');

            private final char letter;

            Op(char letter) {
                this.letter = letter;
            }
        }

        private final Op op;
        private final double[] args;
        private final boolean relative;

        private Segment(Op op, boolean relative, double... args) {
            this.op = Objects.requireNonNull(op, "op");
            this.relative = relative;
            this.args = args.clone();
        }

        /**
         * Creates an absolute move.
         *
         * @param x the x coordinate
         * @param y the y coordinate
         * @return the segment
         */
        public static Segment move(double x, double y) {
            return new Segment(Op.MOVE, false, x, y);
        }

        /**
         * Creates an absolute line.
         *
         * @param x the x coordinate of the end
         * @param y the y coordinate of the end
         * @return the segment
         */
        public static Segment line(double x, double y) {
            return new Segment(Op.LINE, false, x, y);
        }

        /**
         * Creates a line relative to the current point.
         *
         * @param dx the x offset of the end
         * @param dy the y offset of the end
         * @return the segment
         */
        public static Segment lineBy(double dx, double dy) {
            return new Segment(Op.LINE, true, dx, dy);
        }

        /**
         * Creates an absolute quadratic curve.
         *
         * @param cx the x coordinate of the control point
         * @param cy the y coordinate of the control point
         * @param x the x coordinate of the end
         * @param y the y coordinate of the end
         * @return the segment
         */
        public static Segment quad(double cx, double cy, double x, double y) {
            return new Segment(Op.QUAD, false, cx, cy, x, y);
        }

        /**
         * Creates an absolute cubic curve.
         *
         * @param c1x the x coordinate of the first control point
         * @param c1y the y coordinate of the first control point
         * @param c2x the x coordinate of the second control point
         * @param c2y the y coordinate of the second control point
         * @param x the x coordinate of the end
         * @param y the y coordinate of the end
         * @return the segment
         */
        public static Segment cubic(double c1x, double c1y, double c2x, double c2y, double x, double y) {
            return new Segment(Op.CUBIC, false, c1x, c1y, c2x, c2y, x, y);
        }

        /**
         * Creates an unrotated elliptical arc relative to the current point.
         *
         * @param rx the horizontal radius
         * @param ry the vertical radius
         * @param sweep the sweep flag: {@code true} draws the arc in the positive angle direction
         * @param dx the x offset of the end
         * @param dy the y offset of the end
         * @return the segment, with the large-arc flag off
         */
        public static Segment arcBy(double rx, double ry, boolean sweep, double dx, double dy) {
            return arcBy(rx, ry, 0, sweep, dx, dy);
        }

        /**
         * Creates an elliptical arc relative to the current point.
         *
         * @param rx the horizontal radius
         * @param ry the vertical radius
         * @param rotation the rotation of the ellipse in degrees
         * @param sweep the sweep flag: {@code true} draws the arc in the positive angle direction
         * @param dx the x offset of the end
         * @param dy the y offset of the end
         * @return the segment, with the large-arc flag off
         */
        public static Segment arcBy(double rx, double ry, double rotation, boolean sweep, double dx, double dy) {
            return new Segment(Op.ARC, true, rx, ry, rotation, 0, sweep ? 1 : 0, dx, dy);
        }

        /**
         * Creates a close segment.
         *
         * @return the segment
         */
        public static Segment close() {
            return new Segment(Op.CLOSE, false);
        }

        /**
         * Returns the operation.
         *
         * @return the operation
         */
        public Op op() {
            return op;
        }

        /**
         * Returns a copy of the arguments, in the order of the SVG path syntax.
         *
         * @return the arguments, empty for a close
         */
        public double[] args() {
            return args.clone();
        }

        /**
         * Returns whether the coordinates are relative to the current point.
         *
         * @return {@code true} for a lower-case SVG command
         */
        public boolean relative() {
            return relative;
        }

        /**
         * Formats the segment as SVG path data, for example {@code M -50,-20} or {@code a 50,11.111 0 0 0 100,0}.
         *
         * @return the command letter followed by the arguments
         */
        String svg() {
            char letter = relative ? Character.toLowerCase(op.letter) : op.letter;
            if (op == Op.CLOSE) {
                return String.valueOf(letter);
            }
            StringBuilder sb = new StringBuilder().append(letter);
            for (int i = 0; i < args.length; i++) {
                sb.append(separator(i)).append(num(args[i]));
            }
            return sb.toString();
        }

        /** Coordinates of a pair are joined by a comma; an arc's rotation and flags stand alone. */
        private char separator(int i) {
            if (op == Op.ARC) {
                return i == 1 || i == 6 ? ',' : ' ';
            }
            return i % 2 == 0 ? ' ' : ',';
        }
    }
}
