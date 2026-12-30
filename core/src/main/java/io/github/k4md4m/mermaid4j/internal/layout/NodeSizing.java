// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.render.BucketGeometry;
import io.github.k4md4m.mermaid4j.internal.render.CloudGeometry;
import io.github.k4md4m.mermaid4j.internal.render.PersonGeometry;
import io.github.k4md4m.mermaid4j.internal.render.WindowShapes;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.MarkdownRows;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Computes the size of a node box and of its label from the label text, following Mermaid's padding. */
final class NodeSizing {

    private static final double FONT_SIZE = 14;
    private static final double WRAP_WIDTH = 120;
    private static final double MIN_LABEL_WIDTH = 120;
    /** The label box of an icon or image is 4 px taller than its text lines. */
    private static final double MEDIA_LABEL_EXTRA = 4;
    private static final double CIRCLE_PADDING = 16;
    private static final double DOUBLE_CIRCLE_GAP = 12;
    private static final int STADIUM_ARC_POINTS = 50;

    private NodeSizing() {
    }

    /**
     * Measures a node.
     *
     * @param shape the node shape
     * @param label the label source text
     * @return {width, height, labelWidth, labelHeight}; the label size is 0 for shapes without text
     */
    static double[] measure(NodeShape shape, String label) {
        return measure(shape, label, Map.of());
    }

    /**
     * Measures a node, using its metadata for icon and image nodes.
     *
     * @param shape the node shape
     * @param label the label source text
     * @param metadata the node metadata ({@code w} and {@code h} size icons and images)
     * @return {width, height, labelWidth, labelHeight}; the label size is 0 for shapes without text
     */
    static double[] measure(NodeShape shape, String label, Map<String, String> metadata) {
        return measure(shape, label, metadata, true);
    }

    /**
     * Measures a node. With {@code htmlLabels} off Mermaid sizes the label from its SVG text box instead of
     * from the line count times the line height.
     *
     * @param shape the node shape
     * @param label the label source text
     * @param metadata the node metadata ({@code w} and {@code h} size icons and images)
     * @param htmlLabels whether labels are HTML ({@code true}) or SVG text ({@code false})
     * @return {width, height, labelWidth, labelHeight}; the label size is 0 for shapes without text
     */
    static double[] measure(NodeShape shape, String label, Map<String, String> metadata, boolean htmlLabels) {
        return measure(shape, label, metadata, htmlLabels, LabelType.TEXT);
    }

    /**
     * Measures a node whose label was written as {@code labelType}; Markdown markers take no room.
     *
     * @param shape the node shape
     * @param label the label source text
     * @param metadata the node metadata ({@code w} and {@code h} size icons and images)
     * @param htmlLabels whether labels are HTML ({@code true}) or SVG text ({@code false})
     * @param labelType how the label was written
     * @return {width, height, labelWidth, labelHeight}; the label size is 0 for shapes without text
     */
    static double[] measure(NodeShape shape, String label, Map<String, String> metadata, boolean htmlLabels,
            LabelType labelType) {
        if (MediaBox.isMedia(shape)) {
            return media(shape, label, metadata, labelType);
        }
        double[] fixed = fixedSize(shape);
        if (fixed != null) {
            return fixed;
        }
        String text = displayText(label, labelType);
        List<String> lines = TextMeasurer.lines(text, WRAP_WIDTH, FONT_SIZE);
        boolean blank = isBlankLabel(text);
        double lh = blank ? 0 : htmlLabels
                ? lines.size() * TextMeasurer.lineHeight(FONT_SIZE)
                : TextMeasurer.svgTextHeight(lines.size(), FONT_SIZE);
        double lw = blank ? 0 : Math.max(widest(lines), MIN_LABEL_WIDTH);
        double circleWidth = blank ? 0 : textWidth(text, lines);
        return switch (shape) {
            case ROUND -> new double[] {lw + 30, lh + 30, lw, lh};
            case DIAMOND -> new double[] {lw + lh + 30, lw + lh + 30, lw, lh};
            case PARALLELOGRAM, PARALLELOGRAM_ALT, TRAPEZOID -> leaning(lw, lh, 30, 15);
            case INV_TRAPEZOID -> leaning(lw, lh, 60, 30);
            case HEXAGON -> hexagon(lw, lh);
            case SUBROUTINE -> new double[] {lw + 44, lh + 12, lw, lh};
            case NOTCHED_RECT -> new double[] {lw + 56, lh + 48, lw, lh};
            case TEXT -> new double[] {lw + 15, lh + 15, lw, lh};
            case ASYMMETRIC -> new double[] {lw + 42 + (lh + 24) / 4, lh + 24, lw, lh};
            case WINDOW_PANE -> new double[] {lw + 42, lh + 34, lw, lh};
            case SLOPED_RECT -> new double[] {lw + 32, (lh + 24) * 1.5, lw, lh};
            case LINED_RECT -> new double[] {lw + 40, lh + 24, lw, lh};
            // The strip above the dividing line adds a fifth of the padded height.
            case DIVIDED_RECT -> new double[] {lw + 16, 1.2 * (lh + 16), lw, lh};
            // Two sheets 10 px apart around the padded label.
            case STACKED_RECT -> new double[] {lw + 32 + 20, lh + 24 + 20, lw, lh};
            // The tag is a fifth of the height and widens the box by as much.
            case TAGGED_RECT -> new double[] {lw + 32 + 0.2 * (lh + 24), lh + 24, lw, lh};
            case TRIANGLE, FLIPPED_TRIANGLE -> triangle(lw, lh);
            case CYLINDER -> cylinder(lw, lh, 24, 24);
            case LINED_CYLINDER -> cylinder(lw, lh, 32, 48);
            case H_CYLINDER -> tiltedCylinder(lw, lh);
            case DOCUMENT -> new double[] {Math.max(lw + 32, 14), 1.5 * (lh + 24), lw, lh};
            case LINED_DOCUMENT -> new double[] {1.1 * (lw + 32), 1.5 * (lh + 24), lw, lh};
            case TAGGED_DOCUMENT -> new double[] {1.1 * (lw + 30), 1.25 * (lh + 30), lw, lh};
            case STACKED_DOCUMENT -> new double[] {lw + 32 + 20, 1.375 * (lh + 36) + 20, lw, lh};
            case FLAG -> new double[] {lw + 32, 1.5 * (lh + 20), lw, lh};
            case DATA_STORE -> new double[] {lw + 60, lh + 30, lw, lh};
            case DELAY -> delay(lw, lh);
            case CURVED_TRAPEZOID -> curvedTrapezoid(lw, lh);
            case BOW_RECT -> bowRect(lw, lh);
            case BRACE_LEFT -> braceLeft(lw, lh);
            case BRACE_RIGHT -> braces(lw, lh, 2);
            case BRACES -> braces(lw, lh, 2.5);
            case CIRCLE -> circle(circleWidth, lh, 0);
            case DOUBLE_CIRCLE -> circle(circleWidth, lh, DOUBLE_CIRCLE_GAP);
            case STADIUM -> stadium(lw, lh);
            case BANG -> bang(lw, lh);
            case FOLDER -> folder(lw, lh);
            case CLOUD -> cloud(lw, lh);
            case PERSON -> person(lw, lh);
            case BUCKET -> bucket(lw, lh);
            case BROWSER, CONSOLE -> new double[] {Math.max(lw + 30, 90), lh + 30 + WindowShapes.band(shape), lw, lh};
            default -> new double[] {lw + 32, lh + 24, lw, lh};
        };
    }

    /** The label text as shown: for Markdown labels without the emphasis markers, rows joined by a newline. */
    static String displayText(String label, LabelType labelType) {
        String text = LabelText.parse(label).displayText();
        if (labelType != LabelType.MARKDOWN) {
            return text;
        }
        List<String> rows = new ArrayList<>();
        for (List<MarkdownRows.Word> row : MarkdownRows.split(text, true, Double.MAX_VALUE, FONT_SIZE)) {
            StringBuilder line = new StringBuilder();
            row.forEach(word -> line.append(word.text()));
            rows.add(line.toString());
        }
        return String.join("\n", rows);
    }

    /**
     * Whether a label gets no box at all, as in Mermaid. A non-breaking space counts as text; a label with line
     * breaks keeps its lines.
     */
    static boolean isBlankLabel(String displayText) {
        return displayText.isBlank() && displayText.indexOf('\n') < 0;
    }

    /**
     * Icons and images: the label sits above or below the picture with an 8 px gap, the outer box is as wide as
     * the wider of the two, and the label has no minimum width.
     */
    private static double[] media(NodeShape shape, String label, Map<String, String> metadata,
            LabelType labelType) {
        double[] box = MediaBox.size(shape, metadata);
        String text = displayText(label, labelType);
        List<String> lines = TextMeasurer.lines(text, WRAP_WIDTH, FONT_SIZE);
        double lw = textWidth(text, lines);
        double lh = lines.size() * TextMeasurer.lineHeight(FONT_SIZE) + MEDIA_LABEL_EXTRA;
        return new double[] {Math.max(box[0], lw), box[1] + lh + MediaBox.LABEL_GAP, lw, lh};
    }

    /** Wrapped text fills its wrapping width; otherwise, explicit breaks included, the widest line counts. */
    private static double textWidth(String text, List<String> lines) {
        boolean wrapped = lines.size() > TextMeasurer.lines(text, Double.MAX_VALUE, FONT_SIZE).size();
        return wrapped ? WRAP_WIDTH : widest(lines);
    }

    private static double widest(List<String> lines) {
        double widest = 0;
        for (String line : lines) {
            widest = Math.max(widest, TextMeasurer.width(line, FONT_SIZE));
        }
        return widest;
    }

    // Document shapes: the layout box is the bounding box of the drawn outline, which includes the wave. Mermaid
    // pads the label by 16/12 (doc, lin-doc, docs: 16/36 vertically) or 15 (tag-doc), then adds the wave amplitude
    // (an eighth or a quarter of the padded height) below the box; WaveShapes inverts these formulas.

    /** Cap radius of a cylinder whose capped dimension (the width of an upright one) is {@code span}. */
    private static double capRadius(double span) {
        return span / 2 / (2.5 + span / 50);
    }

    /** Parallelogram and trapezoids: the slanted sides add the box height to the width of the bounding box. */
    private static double[] leaning(double lw, double lh, double padX, double padY) {
        double h = lh + padY;
        return new double[] {lw + padX + h, h, lw, lh};
    }

    /** Hexagon: the points sit a 3.5th of the height inside the box on both sides. */
    private static double[] hexagon(double lw, double lh) {
        double h = lh + 70;
        return new double[] {lw + 32 + 2 * h / 3.5, h, lw, lh};
    }

    /**
     * Cylinders: the vertical radius follows from the width ({@code ry = rx / (2.5 + w / 50)}); the two caps add
     * three radii to the height.
     */
    private static double[] cylinder(double lw, double lh, double padX, double padY) {
        double w = lw + padX;
        double ry = w / 2 / (2.5 + w / 50);
        return new double[] {w, lh + padY + 3 * ry, lw, lh};
    }

    /** Horizontal cylinder: the caps are on the sides, so they add three horizontal radii to the width. */
    private static double[] tiltedCylinder(double lw, double lh) {
        double h = lh + 12;
        double rx = h / 2 / (2.5 + h / 50);
        return new double[] {lw + 12 + 3 * rx, h, lw, lh};
    }

    /** Cap clearance: how far a half circle of radius {@code h / 2} must sit from the label corners. */
    private static double capClearance(double h, double lh) {
        double r = h / 2;
        return r - Math.sqrt(Math.max(0, r * r - lh * lh / 4));
    }

    /** Delay: a rectangle with a half-round right end; the label keeps clear of the cap. */
    private static double[] delay(double lw, double lh) {
        double h = lh + 24;
        return new double[] {lw + 2 * capClearance(h, lh) + 32, h, lw, lh};
    }

    /** Display: pointed left side, round right side; at least a quarter wider than the padded label. */
    private static double[] curvedTrapezoid(double lw, double lh) {
        double h = lh + 24;
        double side = Math.max(h / 4, capClearance(h, lh));
        double w = Math.max(lw + 32 + 2 * side, (lw + 32) * 1.25);
        return new double[] {w, h, lw, lh};
    }

    /** Stored data: the concave arcs of height h/2 by rx add one sagitta (= rx) to the padded width. */
    private static double[] bowRect(double lw, double lh) {
        double h = lh + 12;
        double rx = h / 2 / (2.5 + h / 50);
        return new double[] {lw + 32 + rx, h, lw, lh};
    }

    /** Curly braces: padding 36 by 24; the brace radius is a tenth of the height (at least 5) and widens the box. */
    private static double[] braces(double lw, double lh, double radiusFactor) {
        double h = lh + 24;
        double r = Math.max(5, h / 10);
        return new double[] {lw + 36 + radiusFactor * r, h + 2 * r, lw, lh};
    }

    /**
     * Left brace: padding 18 by 12, half that of the other braces. The invisible outline Mermaid draws around it
     * reaches a tenth of the padded width to the left, or two radii where the brace itself reaches further.
     */
    private static double[] braceLeft(double lw, double lh) {
        double w = lw + 18;
        double h = lh + 12;
        double r = Math.max(5, h / 10);
        return new double[] {Math.max(1.1 * w, w + 2 * r), h + 2 * r, lw, lh};
    }

    /** Triangles are as tall as they are wide: the label width plus 30, plus the label height. */
    private static double[] triangle(double lw, double lh) {
        double s = lw + 30 + lh;
        return new double[] {s, s, lw, lh};
    }

    /**
     * Circles are sized from half the diagonal of the label box (no minimum width) plus 16 px; a double circle adds
     * the gap of its outer ring (12 px) to that radius.
     */
    private static double[] circle(double width, double lh, double extra) {
        double d = 2 * (Math.hypot(width, lh) / 2 + CIRCLE_PADDING + extra);
        return new double[] {d, d, width, lh};
    }

    /** Stadium: padding 40 by 24, wide enough for the end caps to clear the label and at least 1.5 times as wide as tall. */
    private static double[] stadium(double lw, double lh) {
        double h = lh + 24;
        double inscribed = h * Math.cos(Math.PI / (2 * (STADIUM_ARC_POINTS - 1)));
        double capWidth = Math.sqrt(Math.max(0, inscribed * inscribed - lh * lh));
        double w = Math.max(lw + h / 4 + 40, Math.max(1.5 * h + (h - inscribed), lw + 40 + h - capWidth));
        return new double[] {w, h, lw, lh};
    }

    /** Bang: the path spans 75 by 60 more than the label; its tips reach a quarter beyond that in each direction. */
    private static double[] bang(double lw, double lh) {
        return new double[] {1.25 * (lw + 75), 1.25 * (lh + 60), lw, lh};
    }

    /** Cloud: the box that bounds the ten arcs drawn around the label padded by 15 px. */
    private static double[] cloud(double lw, double lh) {
        double[] box = CloudGeometry.boxOfLabel(lw, lh);
        return new double[] {box[0], box[1], lw, lh};
    }

    /** Person: the padded label as the body, under the head. */
    private static double[] person(double lw, double lh) {
        double[] box = PersonGeometry.boxOfLabel(lw, lh);
        return new double[] {box[0], box[1], lw, lh};
    }

    /** Bucket: the padded label between the rim and the curved base. */
    private static double[] bucket(double lw, double lh) {
        double[] box = BucketGeometry.boxOfLabel(lw, lh);
        return new double[] {box[0], box[1], lw, lh};
    }

    /** Folder: the padded label, at least 90 wide, under a tab of 0.16 times its height kept between 8 and 14. */
    private static double[] folder(double lw, double lh) {
        double body = lh + 30;
        double tab = Math.max(8, Math.min(14, 0.16 * body));
        return new double[] {Math.max(lw + 30, 90), body + tab, lw, lh};
    }

    /**
     * The measured size turned for the direction of the flow: the fork and join bar lies across it, so it
     * stands upright in a flow that runs sideways. Every other shape keeps its size.
     */
    static double[] acrossFlow(NodeShape shape, double[] size, Direction flow) {
        boolean sideways = flow == Direction.LR || flow == Direction.RL;
        return shape == NodeShape.FORK && sideways ? new double[] {size[1], size[0], size[2], size[3]} : size;
    }

    /** Shapes that ignore their label: {width, height, 0, 0}, or {@code null} for the others. */
    private static double[] fixedSize(NodeShape shape) {
        return switch (shape) {
            case SMALL_CIRCLE -> new double[] {14, 14, 0, 0};
            case FRAMED_CIRCLE, FILLED_CIRCLE -> new double[] {CirclePathBox.width(14), 14, 0, 0};
            case FORK -> new double[] {70, 10, 0, 0};
            case BOLT -> new double[] {35, 70, 0, 0};
            case CROSSED_CIRCLE -> new double[] {CirclePathBox.width(60), 60, 0, 0};
            case HOURGLASS -> new double[] {30, 30, 0, 0};
            default -> null;
        };
    }
}
