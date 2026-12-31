// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static io.github.k4md4m.mermaid4j.internal.render.SvgWriter.num;
import static io.github.k4md4m.mermaid4j.internal.render.SvgWriter.styled;

import io.github.k4md4m.mermaid4j.internal.layout.MediaBox;
import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.List;

/**
 * Draws the outline of a node shape around the origin of the node group. The element type follows
 * Mermaid: {@code rect}, {@code circle}, {@code polygon} (with the same number of points), a single
 * {@code path} for cylinders, bangs and folders and a {@code g} for every other shape. Shapes with a more complicated
 * outline are simplified to boxes.
 */
final class NodeShapeSvg {

    private static final String CONTAINER = "basic label-container";
    private static final String OUTER_PATH = "basic label-container outer-path";

    private NodeShapeSvg() {
    }

    /** Writes the shape element for a box that the neo rules sized. */
    static void write(SvgWriter w, NodeShape shape, double width, double height, InlineStyle user, String border) {
        write(w, shape, width, height, user, border, false);
    }

    /**
     * Writes the shape element.
     *
     * @param w the writer, positioned inside the node group
     * @param shape the node shape
     * @param width the box width
     * @param height the box height
     * @param user the user styles of the node, written on each drawn element
     * @param border the node border colour of the theme, for window details and the bucket rim
     * @param classic whether the box was sized by the classic rules
     */
    static void write(SvgWriter w, NodeShape shape, double width, double height, InlineStyle user, String border,
            boolean classic) {
        String style = user.shape();
        List<ShapeOutline.Part> parts = ShapeOutline.drawn(shape, width, height, classic).parts();
        switch (shape) {
            case RECT, DATA_STORE, TEXT, ROUND -> rect(w, (ShapeOutline.Rect) parts.get(0), style);
            case DIAMOND, PARALLELOGRAM, PARALLELOGRAM_ALT, TRAPEZOID, INV_TRAPEZOID, HEXAGON, NOTCHED_RECT,
                    SUBROUTINE -> w.empty("polygon",
                    styled(style, "class", "label-container", "points", path(parts, 0).points()));
            case CYLINDER, LINED_CYLINDER, H_CYLINDER -> w.empty("path",
                    styled(style, "class", OUTER_PATH, "d", path(parts, 0).data()));
            case BANG, FOLDER, CLOUD -> w.empty("path",
                    styled(style, "class", CONTAINER, "d", path(parts, 0).data()));
            case CIRCLE -> w.empty("circle", styled(style, "class", CONTAINER, "r", num(circle(parts, 0))));
            case SMALL_CIRCLE -> w.empty("circle",
                    styled(style, "class", "state-start", "r", num(circle(parts, 0))));
            case PERSON -> person(w, parts, style);
            case BUCKET -> bucket(w, path(parts, 0), width, height, style, border);
            case DOUBLE_CIRCLE -> doubleCircle(w, circle(parts, 0), circle(parts, 1), style);
            case DOCUMENT, LINED_DOCUMENT, TAGGED_DOCUMENT, STACKED_DOCUMENT, FRAMED_CIRCLE, FILLED_CIRCLE,
                    CROSSED_CIRCLE, FORK, HOURGLASS, STACKED_RECT, TAGGED_RECT -> {
                w.start("g", "class", OUTER_PATH);
                for (int i = 0; i < parts.size(); i++) {
                    w.empty("path", styled(style, "d", path(parts, i).data()));
                }
                w.end();
            }
            case BRACE_LEFT, BRACE_RIGHT, BRACES -> {
                // Like Mermaid, an invisible box around the strokes gives the group its full size.
                w.start("g", "class", OUTER_PATH);
                w.empty("path", "d", ShapeOutline.box(width, height).data(), "style", "fill:none;stroke-opacity:0");
                String outline = user.outline();
                w.empty("path", "d", path(parts, 0).data(),
                        "style", outline.isEmpty() ? "fill:none" : "fill:none;" + outline);
                w.end();
            }
            case BROWSER, CONSOLE -> window(w, shape, (ShapeOutline.Rect) parts.get(0), style, border);
            default -> group(w, path(parts, 0), style);
        }
    }

    /**
     * Writes an icon or image node: the picture box, shifted away from the label, and for an image with an
     * {@code http} or {@code https} address the image element. Icon glyphs are not drawn.
     *
     * @param w the writer, positioned inside the node group
     * @param node the icon or image node
     * @param box the placed node
     * @param labelTop whether the label is above the picture
     * @param user the user styles of the node
     */
    static void writeMedia(SvgWriter w, FlowNode node, NodeBox box, boolean labelTop, InlineStyle user) {
        double[] size = MediaBox.size(node.shape(), node.metadata());
        double shift = ShapeOutline.mediaShift(box.labelHeight(), labelTop);
        w.start("g", "class", OUTER_PATH, "transform", "translate(0," + num(shift) + ")");
        w.empty("path", styled(user.shape(), "d", ShapeOutline.box(size[0], size[1]).data()));
        w.end();
        String img = node.metadata().getOrDefault("img", "");
        if (node.shape() == NodeShape.IMAGE_SQUARE && (img.startsWith("https://") || img.startsWith("http://"))
                && img.chars().allMatch(c -> c > ' ' && c != 0x7f)) {
            w.empty("image", "href", img, "width", num(size[0]), "height", num(size[1]), "preserveAspectRatio", "none",
                    "transform", "translate(" + num(-size[0] / 2) + "," + num(shift - size[1] / 2) + ")");
        }
    }

    /**
     * Returns whether the shape shows its text; Mermaid draws no label for these shapes.
     *
     * @param shape the node shape
     * @return {@code false} for the small, framed, filled and crossed circles, the fork and the bolt
     */
    static boolean hasLabel(NodeShape shape) {
        return switch (shape) {
            case SMALL_CIRCLE, FRAMED_CIRCLE, FILLED_CIRCLE, FORK, BOLT, CROSSED_CIRCLE -> false;
            default -> true;
        };
    }

    /**
     * Returns the text shown in the label of a shape.
     *
     * @param shape the node shape
     * @param text the label text
     * @return the text, empty for the hourglass
     */
    static String labelText(NodeShape shape, String text) {
        return shape == NodeShape.HOURGLASS ? "" : text;
    }

    private static void rect(SvgWriter w, ShapeOutline.Rect r, String style) {
        if (r.radius() > 0) {
            w.empty("rect", styled(style, "class", CONTAINER, "rx", num(r.radius()), "ry", num(r.radius()),
                    "x", num(r.x()), "y", num(r.y()), "width", num(r.width()), "height", num(r.height())));
        } else {
            w.empty("rect", styled(style, "class", CONTAINER, "x", num(r.x()), "y", num(r.y()),
                    "width", num(r.width()), "height", num(r.height())));
        }
    }

    /** The frame, which alone takes the user styles, with the window details in the border colour. */
    private static void window(SvgWriter w, NodeShape shape, ShapeOutline.Rect r, String style, String border) {
        w.start("g", "class", CONTAINER);
        w.empty("rect", styled(style, "x", num(r.x()), "y", num(r.y()), "width", num(r.width()),
                "height", num(r.height()), "rx", num(r.radius()), "ry", num(r.radius())));
        if (shape == NodeShape.CONSOLE) {
            w.start("text", "x", num(r.x() + WindowShapes.INSET), "y", num(r.y() + WindowShapes.PROMPT_BASELINE),
                    "class", "console-glyph", "style", "font-family:monospace;font-weight:bold;font-size:"
                            + num(WindowShapes.PROMPT_SIZE) + "px;fill:" + border).text(">_").end();
        } else {
            double band = WindowShapes.band(shape);
            String line = num(r.y() + band);
            w.empty("line", "x1", num(r.x()), "y1", line, "x2", num(r.x() + r.width()), "y2", line,
                    "style", "stroke:" + border + ";stroke-width:1px");
            for (int i = 0; i < 3; i++) {
                w.empty("circle", "cx", num(r.x() + WindowShapes.INSET + i * WindowShapes.DOT_PITCH),
                        "cy", num(r.y() + band / 2), "r", num(WindowShapes.DOT_RADIUS),
                        "style", "fill:" + border + ";stroke:none");
            }
            w.empty("rect", "class", "browser-address-bar", "x", num(r.x() + WindowShapes.BAR_LEFT),
                    "y", num(r.y() + WindowShapes.BAR_TOP), "width", num(r.width() - WindowShapes.BAR_MARGIN),
                    "height", num(WindowShapes.BAR_HEIGHT), "rx", num(WindowShapes.BAR_RADIUS),
                    "ry", num(WindowShapes.BAR_RADIUS), "style", "fill:none;stroke:" + border
                            + ";stroke-width:1px;opacity:" + num(WindowShapes.BAR_OPACITY));
        }
        w.end();
    }

    private static void person(SvgWriter w, List<ShapeOutline.Part> parts, String style) {
        ShapeOutline.Circle head = (ShapeOutline.Circle) parts.get(1);
        w.start("g", "class", CONTAINER);
        ShapeOutline.Rect body = (ShapeOutline.Rect) parts.get(0);
        w.empty("rect", styled(style, "x", num(body.x()), "y", num(body.y()), "width", num(body.width()),
                "height", num(body.height()), "rx", num(body.radius()), "ry", num(body.radius())));
        w.empty("circle", styled(style, "cx", "0", "cy", num(head.cy()), "r", num(head.radius())));
        w.end();
    }

    /** The body, which alone takes the user styles, with the rim in the border colour. */
    private static void bucket(SvgWriter w, ShapeOutline.Path body, double width, double height, String style,
            String border) {
        w.start("g", "class", CONTAINER);
        w.empty("path", styled(style, "d", body.data()));
        w.empty("ellipse", "cx", "0", "cy", num(BucketGeometry.rimY(width, height)), "rx", num(width / 2),
                "ry", num(BucketGeometry.rimRadius(width)), "style", "fill:none;stroke:" + border + ";stroke-width:1px");
        w.end();
    }

    private static void group(SvgWriter w, ShapeOutline.Path path, String style) {
        w.start("g", "class", OUTER_PATH);
        w.empty("path", styled(style, "d", path.data()));
        w.end();
    }

    private static void doubleCircle(SvgWriter w, double outer, double inner, String style) {
        w.start("g", "class", CONTAINER);
        w.empty("circle", styled(style, "class", "outer-circle", "r", num(outer)));
        w.empty("circle", styled(style, "class", "inner-circle", "r", num(inner)));
        w.end();
    }

    private static ShapeOutline.Path path(List<ShapeOutline.Part> parts, int index) {
        return (ShapeOutline.Path) parts.get(index);
    }

    private static double circle(List<ShapeOutline.Part> parts, int index) {
        return ((ShapeOutline.Circle) parts.get(index)).radius();
    }
}
