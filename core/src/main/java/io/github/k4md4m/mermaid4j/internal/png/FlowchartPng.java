// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute;
import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.ClusterBox;
import io.github.k4md4m.mermaid4j.internal.layout.MediaBox;
import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.model.Stroke;
import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import io.github.k4md4m.mermaid4j.internal.render.BucketGeometry;
import io.github.k4md4m.mermaid4j.internal.render.ClusterPalette;
import io.github.k4md4m.mermaid4j.internal.render.FlowchartTheme;
import io.github.k4md4m.mermaid4j.internal.render.EdgeHops;
import io.github.k4md4m.mermaid4j.internal.render.LabelOffset;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline;
import io.github.k4md4m.mermaid4j.internal.render.ViewBox;
import io.github.k4md4m.mermaid4j.internal.render.WindowShapes;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.MarkdownRows;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Renders a laid-out flowchart as a PNG image. */
public final class FlowchartPng {

    /** Mermaid-cli renders at this width at most; wider diagrams are scaled down to it. */
    static final double MAX_WIDTH = 784;
    private static final int BODY_MARGIN = 8;
    private static final String PIXEL_LIMIT = "png pixels";
    // The frame of icons and images in every theme, and the stroke widths of the two looks.
    private static final Color NODE_FILL = Color.decode("#ffffff");
    private static final Color NO_FILL = new Color(0, 0, 0, 0);
    private static final Color NODE_STROKE = Color.decode("#28253D");
    private static final double NODE_STROKE_WIDTH = 2;
    private static final double CLUSTER_STROKE = 1;
    private static final double DEFAULT_STROKE_WIDTH = 1;
    private static final double LABEL_FONT_SIZE = 14;
    private static final double TITLE_FONT_SIZE = 18;
    /** Chrome draws SVG text about a quarter pixel below the integer baseline of the title. */
    private static final double TITLE_BASELINE_SHIFT = 0.25;
    private static final double NODE_WRAP_WIDTH = 120;
    private static final double EDGE_WRAP_WIDTH = 200;
    private static final double COLLAPSED_SEPARATOR_GAP = 8;
    private static final double COLLAPSED_INDICATOR_ROW = 20;
    private static final double COLLAPSED_RADIUS = 8;
    private static final double COLLAPSED_SEPARATOR_HALF = 32;
    private static final double COLLAPSED_DOT_RADIUS = 2.5;

    private FlowchartPng() {}

    /**
     * Renders a flowchart.
     *
     * @param chart the parsed flowchart
     * @param layout the layout of {@code chart}
     * @param maxPixels the largest allowed canvas, width times height in pixels
     * @return the PNG file
     * @throws LimitException if the canvas has more than {@code maxPixels} pixels
     */
    public static byte[] render(Flowchart chart, Layout layout, int maxPixels) {
        ViewBox box = ViewBox.of(chart, layout);
        int[] size = canvasSize(box);
        checkPixels(size, maxPixels);
        BufferedImage image = new BufferedImage(size[0], size[1], BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            // Painters that draw on a layer size it by this clip.
            g.setClip(0, 0, size[0], size[1]);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, size[0], size[1]);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            double scale = drawScale(box, size[0]);
            g.scale(scale, scale);
            g.translate(-box.x(), -box.y());
            DashBudget budget = new DashBudget();
            drawClusters(g, chart, layout, budget);
            drawClusterTitles(g, chart, layout);
            drawEdges(g, chart, layout, budget);
            drawNodes(g, chart, layout, budget);
            drawTitle(g, chart, layout);
        } finally {
            g.dispose();
        }
        return encode(image);
    }

    /**
     * Computes the canvas size in pixels. A diagram wider than 784 units is scaled down to that width;
     * each dimension is rounded up after truncating to 1/64 pixel, which is how the reference browser
     * snaps layout sizes.
     *
     * @param box the view box of the diagram
     * @return width and height in pixels, each at least 1
     */
    static int[] canvasSize(ViewBox box) {
        double scale = scale(box);
        return new int[] {pixels(box.width(), scale), pixels(box.height(), scale)};
    }

    /**
     * The scale of the drawing. The reference tool resizes the browser viewport to the clip width, so the
     * page's 8 px body margin makes the SVG render that much narrower than the screenshot, which keeps the
     * full canvas size.
     *
     * @param box the view box of the diagram
     * @param canvasWidth the canvas width in pixels
     * @return {@code (canvasWidth - 8) / box.width()}, or the plain scale for a canvas not wider than the margin
     */
    static double drawScale(ViewBox box, int canvasWidth) {
        return canvasWidth <= BODY_MARGIN ? scale(box) : (canvasWidth - BODY_MARGIN) / box.width();
    }

    private static double scale(ViewBox box) {
        return Math.min(1, MAX_WIDTH / box.width());
    }

    /** Subgraph boxes, outermost first so that a nested box lies on top of its parent. */
    private static void drawClusters(Graphics2D g, Flowchart chart, Layout layout, DashBudget budget) {
        Map<String, Integer> indices = ClusterPalette.indices(chart);
        Map<String, FlowSubgraph> subgraphs = subgraphs(chart);
        // The reference stylesheet shadows the boxes of the neo look only.
        ShapePainter.Shadow shadow = "classic".equals(chart.config().look()) || !theme(chart).shadows()
                ? ShapePainter.Shadow.NONE : ShapePainter.Shadow.NORMAL;
        // The model lists a nested subgraph before its parent.
        for (int i = layout.clusters().size() - 1; i >= 0; i--) {
            ClusterBox c = layout.clusters().get(i);
            ClusterPalette.Pair colors = clusterColors(chart, indices, c.id());
            PngStyle style = style(chart, subgraphs.get(c.id()));
            ShapeOutline box = new ShapeOutline(List.of(new ShapeOutline.Rect(c.x(), c.y(), c.width(), c.height(),
                    style.cornerRadius().orElse(0))));
            ShapePainter.paint(g, box, style, colors.fill(), colors.stroke(), CLUSTER_STROKE, shadow, false, budget);
        }
    }

    /** Subgraph titles, above every box so that a nested box never covers its parent's title. */
    private static void drawClusterTitles(Graphics2D g, Flowchart chart, Layout layout) {
        Map<String, FlowSubgraph> subgraphs = subgraphs(chart);
        for (int i = layout.clusters().size() - 1; i >= 0; i--) {
            ClusterBox c = layout.clusters().get(i);
            FlowSubgraph sub = subgraphs.get(c.id());
            if (sub == null) {
                continue;
            }
            TextPainter.paintBlock(g, titleRows(sub), LABEL_FONT_SIZE, rows(chart),
                    c.x() + c.width() / 2, c.y() + c.titleHeight() / 2, style(chart, sub).withColor(theme(chart).clusterTitle().color()));
        }
    }

    /** One row for a plain title, Markdown rows for a Markdown title. */
    private static List<List<MarkdownRows.Word>> titleRows(FlowSubgraph sub) {
        if (sub.titleType() == LabelType.MARKDOWN) {
            String text = LabelText.parse(sub.title()).plainText();
            return MarkdownRows.split(text, true, Double.MAX_VALUE, LABEL_FONT_SIZE);
        }
        return TextPainter.titleRow(sub.title());
    }

    private static PngStyle style(Flowchart chart, FlowSubgraph sub) {
        return sub == null ? PngStyle.NONE : PngStyle.resolve(chart.classDefs(), sub.classes(), sub.styles());
    }

    private static FlowchartTheme theme(Flowchart chart) {
        return FlowchartTheme.of(chart.config().theme());
    }

    private static ClusterPalette.Pair clusterColors(Flowchart chart, Map<String, Integer> indices, String id) {
        FlowchartTheme theme = theme(chart);
        return theme.clusterPalette()
                ? ClusterPalette.pair(indices.getOrDefault(id, 0))
                : new ClusterPalette.Pair(theme.clusterFill().color(), theme.clusterBorder().color());
    }

    private static Map<String, FlowSubgraph> subgraphs(Flowchart chart) {
        Map<String, FlowSubgraph> out = new HashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            out.putIfAbsent(sub.id(), sub);
        }
        return out;
    }

    private static TextPainter.Rows rows(Flowchart chart) {
        return chart.config().htmlLabels() ? TextPainter.Rows.html(LABEL_FONT_SIZE)
                : TextPainter.Rows.svg(LABEL_FONT_SIZE);
    }

    private static void drawTitle(Graphics2D g, Flowchart chart, Layout layout) {
        chart.title().ifPresent(title -> TextPainter.paintLine(g, title, TITLE_FONT_SIZE,
                layout.x() + layout.width() / 2, layout.y() - ViewBox.TITLE_OFFSET + TITLE_BASELINE_SHIFT));
    }

    /** Edge lines and markers, then the label backgrounds and the label text on top of them. */
    private static void drawEdges(Graphics2D g, Flowchart chart, Layout layout, DashBudget budget) {
        Map<Integer, List<EdgeHops.Hop>> hops = "dagre".equals(chart.config().layout())
                ? Map.of() : EdgeHops.find(layout.edges());
        int position = 0;
        FlowchartTheme theme = theme(chart);
        for (EdgeRoute route : layout.edges()) {
            FlowEdge edge = chart.edges().get(route.index());
            PngStyle style = PngStyle.resolve(chart.classDefs(), edge.classes(), edge.styles());
            if (theme.defaultStyle()) {
                style = style.withStroke(theme.line().color(),
                        edge.stroke() == Stroke.THICK ? EdgePainter.THICK_WIDTH : DEFAULT_STROKE_WIDTH);
            }
            EdgePainter.paint(g, chart, edge, route, style, hops.getOrDefault(position++, List.of()),
                    budget);
        }
        for (EdgeRoute route : layout.edges()) {
            if (!chart.edges().get(route.index()).label().isEmpty()) {
                EdgePainter.paintLabelBackground(g, route, chart.config().htmlLabels()
                        ? theme.labelBackground().color() : theme.svgLabelBackground());
            }
        }
        for (EdgeRoute route : layout.edges()) {
            FlowEdge edge = chart.edges().get(route.index());
            if (!edge.label().isEmpty()) {
                TextPainter.paintBlock(g, TextPainter.edgeRows(edge.label(), edge.labelType() == LabelType.MARKDOWN,
                        EDGE_WRAP_WIDTH, LABEL_FONT_SIZE, chart.config().htmlLabels()),
                        LABEL_FONT_SIZE, rows(chart), route.label().x(), route.label().y(),
                        PngStyle.resolve(chart.classDefs(), edge.classes(), edge.styles()).withColor(theme.text().color()));
            }
        }
    }

    private static void drawNodes(Graphics2D g, Flowchart chart, Layout layout, DashBudget budget) {
        Map<String, FlowSubgraph> subgraphs = subgraphs(chart);
        Map<String, Integer> indices = ClusterPalette.indices(chart);
        Map<String, FlowNode> nodes = new HashMap<>();
        for (FlowNode n : chart.nodes()) {
            nodes.putIfAbsent(n.id(), n);
        }
        FlowchartTheme theme = theme(chart);
        boolean themed = theme.defaultStyle();
        // The classic look of the theme stylesheet neither shadows nodes nor strokes any shape twice.
        boolean flat = themed && "classic".equals(chart.config().look());
        Color nodeFill = theme.nodeFill().color();
        Color nodeStroke = theme.nodeBorder().color();
        double nodeStrokeWidth = themed ? DEFAULT_STROKE_WIDTH : NODE_STROKE_WIDTH;
        for (NodeBox box : layout.nodes()) {
            AffineTransform saved = g.getTransform();
            FlowNode node = nodes.get(box.id());
            g.translate(box.cx(), box.cy());
            AffineTransform centred = g.getTransform();
            g.translate(0, mediaShift(node, box));
            // A box without a node is a collapsed subgraph.
            PngStyle style = node == null ? style(chart, subgraphs.get(box.id()))
                    : PngStyle.resolveNode(chart.classDefs(), node.classes(), node.styles());
            // The reference draws the text shape as a bare rect without frame, fill or shadow.
            FlowSubgraph collapsed = node == null ? subgraphs.get(box.id()) : null;
            if (collapsed != null && collapsed.collapsed()) {
                drawCollapsedGroup(g, box, style, clusterColors(chart, indices, box.id()), nodeStrokeWidth, budget);
            } else if (node != null && MediaBox.isMedia(node.shape())) {
                boolean icon = MediaPainter.isIcon(node.shape());
                ShapePainter.paint(g, outline(node, box), style, NODE_FILL,
                        icon ? MediaPainter.ICON_FRAME : NODE_STROKE, MediaPainter.FRAME_WIDTH, ShapePainter.Shadow.NONE,
                        false, budget);
                if (icon) {
                    MediaPainter.paintPlaceholder(g);
                }
            } else if (node == null || node.shape() != NodeShape.TEXT) {
                boolean filled = node == null || ShapeOutline.isFilled(node.shape());
                ShapePainter.Shadow shadow = node == null ? ShapePainter.Shadow.NORMAL
                        : ShapePainter.Shadow.of(node.shape());
                ShapeOutline outline = outline(node, box);
                if (node != null && (node.shape() == NodeShape.RECT || node.shape() == NodeShape.ROUND)) {
                    outline = withCornerRadius(outline, style);
                }
                ShapePainter.paint(g, outline, filled ? style : style.withoutFill(),
                        filled ? nodeFill : NO_FILL, nodeStroke,
                        nodeStrokeWidth, flat || !theme.shadows() ? ShapePainter.Shadow.NONE : shadow,
                        !flat && node != null && strokedTwice(node.shape()), budget);
                if (node != null && (node.shape() == NodeShape.BROWSER || node.shape() == NodeShape.CONSOLE)) {
                    drawWindowDetails(g, node.shape(), box, nodeStroke);
                }
                if (node != null && node.shape() == NodeShape.BUCKET) {
                    drawBucketRim(g, box, nodeStroke);
                }
            }
            g.setTransform(centred);
            drawNodeLabel(g, chart, subgraphs, node, box, style);
            g.setTransform(saved);
        }
    }

    /** The band details of a browser or console, in the theme border colour whatever the node style says. */
    private static void drawWindowDetails(Graphics2D g, NodeShape shape, NodeBox box, Color border) {
        double left = -box.width() / 2;
        double top = -box.height() / 2;
        g.setColor(border);
        if (shape == NodeShape.CONSOLE) {
            Font font = PngFont.bold((float) WindowShapes.PROMPT_SIZE);
            // The reference uses a monospace font: each character advances by 0.6 em.
            double x = left + WindowShapes.INSET;
            for (String c : new String[] {">", "_"}) {
                g.fill(font.createGlyphVector(g.getFontRenderContext(), c)
                        .getOutline((float) x, (float) (top + WindowShapes.PROMPT_BASELINE)));
                x += 0.6 * WindowShapes.PROMPT_SIZE;
            }
            return;
        }
        double band = WindowShapes.band(shape);
        g.setStroke(new BasicStroke(1f));
        g.draw(new Line2D.Double(left, top + band, left + box.width(), top + band));
        double r = WindowShapes.DOT_RADIUS;
        for (int i = 0; i < 3; i++) {
            double cx = left + WindowShapes.INSET + i * WindowShapes.DOT_PITCH;
            g.fill(new Ellipse2D.Double(cx - r, top + band / 2 - r, 2 * r, 2 * r));
        }
        g.setColor(new Color(border.getRed(), border.getGreen(), border.getBlue(),
                (int) Math.round(255 * WindowShapes.BAR_OPACITY)));
        g.draw(new RoundRectangle2D.Double(left + WindowShapes.BAR_LEFT, top + WindowShapes.BAR_TOP,
                box.width() - WindowShapes.BAR_MARGIN, WindowShapes.BAR_HEIGHT, 2 * WindowShapes.BAR_RADIUS,
                2 * WindowShapes.BAR_RADIUS));
    }

    /** The rim of a bucket, in the theme border colour whatever the node style says. */
    private static void drawBucketRim(Graphics2D g, NodeBox box, Color border) {
        g.setColor(border);
        g.setStroke(new BasicStroke(1f));
        g.draw(BucketGeometry.rim(box.width(), box.height()));
    }

    /** A collapsed group: rounded box, dashed separator below the title and three indicator dots. */
    private static void drawCollapsedGroup(Graphics2D g, NodeBox box, PngStyle style, ClusterPalette.Pair colors,
            double strokeWidth, DashBudget budget) {
        ShapeOutline rect = new ShapeOutline(List.of(new ShapeOutline.Rect(-box.width() / 2, -box.height() / 2,
                box.width(), box.height(), COLLAPSED_RADIUS)));
        ShapePainter.paint(g, rect, style, colors.fill(), colors.stroke(), strokeWidth,
                ShapePainter.Shadow.NONE, false, budget);
        double labelBottom = -(COLLAPSED_SEPARATOR_GAP + COLLAPSED_INDICATOR_ROW) / 2 + box.labelHeight() / 2;
        double separatorY = labelBottom + COLLAPSED_SEPARATOR_GAP;
        g.setColor(colors.stroke());
        g.setStroke(new BasicStroke((float) CLUSTER_STROKE, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f,
                new float[] {3f, 3f}, 0f));
        g.draw(new Line2D.Double(-COLLAPSED_SEPARATOR_HALF, separatorY, COLLAPSED_SEPARATOR_HALF, separatorY));
        double dotY = separatorY + COLLAPSED_INDICATOR_ROW / 2;
        for (int i = -1; i <= 1; i++) {
            g.fill(new Ellipse2D.Double(i * 10 - COLLAPSED_DOT_RADIUS, dotY - COLLAPSED_DOT_RADIUS,
                    2 * COLLAPSED_DOT_RADIUS, 2 * COLLAPSED_DOT_RADIUS));
        }
    }

    /** Draws the label of a node, in coordinates relative to the node centre. */
    private static void drawNodeLabel(Graphics2D g, Flowchart chart, Map<String, FlowSubgraph> subgraphs,
            FlowNode node, NodeBox box, PngStyle style) {
        // The layout gives a shape without text (and the hourglass) a label box of width 0.
        if (box.labelWidth() == 0) {
            return;
        }
        if (node == null) {
            FlowSubgraph sub = subgraphs.get(box.id());
            if (sub != null && sub.collapsed()) {
                // A collapsed group keeps room for its separator and indicator row below the title.
                TextPainter.paintBlock(g, TextPainter.plainRows(sub.title(), NODE_WRAP_WIDTH, LABEL_FONT_SIZE,
                        chart.config().htmlLabels()),
                        LABEL_FONT_SIZE, TextPainter.Rows.html(LABEL_FONT_SIZE), 0,
                        -(COLLAPSED_SEPARATOR_GAP + COLLAPSED_INDICATOR_ROW) / 2,
                        style.withColor(theme(chart).text().color()));
            }
            return;
        }
        double cx = 0;
        double cy = 0;
        if (!MediaBox.isMedia(node.shape())) {
            double[] p = LabelOffset.topLeft(node.shape(), box, chart.config().htmlLabels());
            cx = p[0] + box.labelWidth() / 2;
            cy = p[1] + box.labelHeight() / 2;
        }
        if (MediaBox.isMedia(node.shape())) {
            // Above or below the picture, flush with the edge of the outer box.
            boolean top = "t".equals(node.metadata().get("pos"));
            cy = (top ? -box.height() / 2 : box.height() / 2 - box.labelHeight()) + box.labelHeight() / 2;
            MediaPainter.paintLabelBackground(g, box.labelWidth(), box.labelHeight(), cy,
                    theme(chart).mediaLabelBackground());
        }
        TextPainter.paintBlock(g, TextPainter.edgeRows(node.label(), node.labelType() == LabelType.MARKDOWN,
                NODE_WRAP_WIDTH, LABEL_FONT_SIZE, chart.config().htmlLabels()),
                LABEL_FONT_SIZE, rows(chart), cx, cy, style.withColor(theme(chart).text().color()));
    }

    /** How far the picture of an icon or image node lies from the node centre; 0 for other nodes. */
    private static double mediaShift(FlowNode node, NodeBox box) {
        if (node == null || !MediaBox.isMedia(node.shape())) {
            return 0;
        }
        return ShapeOutline.mediaShift(box.labelHeight(), "t".equals(node.metadata().get("pos")));
    }

    /** The outline of a node; icons, images and collapsed subgraphs (no node) are drawn as plain boxes. */
    /**
     * Tells whether the reference strokes a shape twice. In the neo look every {@code path} gets the stroke, and
     * these shapes are two paths (fill and outline); the other shapes are a rect, polygon, circle or one path.
     */
    static boolean strokedTwice(NodeShape shape) {
        return switch (shape) {
            case STADIUM, ASYMMETRIC, BOLT, DOCUMENT, DELAY, CURVED_TRAPEZOID, DIVIDED_RECT, LINED_RECT, TRIANGLE,
                    WINDOW_PANE, FILLED_CIRCLE, NOTCHED_PENTAGON, FLIPPED_TRIANGLE, SLOPED_RECT, STACKED_DOCUMENT,
                    BOW_RECT, CROSSED_CIRCLE, TAGGED_DOCUMENT, TAGGED_RECT, FLAG, LINED_DOCUMENT, FRAMED_CIRCLE,
                    FORK, HOURGLASS -> true;
            default -> false;
        };
    }

    /** The outline of a box shape, with the corner radius of the style in place of its own if one is set. */
    private static ShapeOutline withCornerRadius(ShapeOutline outline, PngStyle style) {
        if (style.cornerRadius().isEmpty()) {
            return outline;
        }
        double radius = style.cornerRadius().getAsDouble();
        List<ShapeOutline.Part> parts = outline.parts().stream()
                .<ShapeOutline.Part>map(p -> p instanceof ShapeOutline.Rect r
                        ? new ShapeOutline.Rect(r.x(), r.y(), r.width(), r.height(), radius) : p)
                .toList();
        return new ShapeOutline(parts, outline.ink());
    }

    private static ShapeOutline outline(FlowNode node, NodeBox box) {
        if (node == null) {
            return ShapeOutline.of(NodeShape.RECT, box.width(), box.height());
        }
        if (MediaBox.isMedia(node.shape())) {
            double[] size = MediaBox.size(node.shape(), node.metadata());
            return new ShapeOutline(List.of(ShapeOutline.box(size[0], size[1])));
        }
        return ShapeOutline.drawn(node.shape(), box.width(), box.height());
    }

    private static int pixels(double value, double scale) {
        double snapped = Math.floor(value * scale * 64) / 64;
        return (int) Math.max(1, Math.ceil(snapped));
    }

    private static void checkPixels(int[] size, int maxPixels) {
        long total = (long) size[0] * size[1];
        if (total > maxPixels) {
            throw new LimitException(PIXEL_LIMIT, maxPixels, (int) Math.min(total, Integer.MAX_VALUE));
        }
    }

    private static byte[] encode(BufferedImage image) {
        ImageWriter writer = pngWriter();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // A memory cache keeps the encoder away from temporary files.
        try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(stream);
            writer.write(new IIOImage(image, null, null));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    /** Prefers the JDK's own writer so a third-party plugin on the class path cannot change the output. */
    private static ImageWriter pngWriter() {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("png");
        ImageWriter first = null;
        while (writers.hasNext()) {
            ImageWriter candidate = writers.next();
            if (candidate.getClass().getName().startsWith("com.sun.imageio.plugins.png.")) {
                if (first != null) {
                    first.dispose();
                }
                return candidate;
            }
            if (first == null) {
                first = candidate;
            } else {
                candidate.dispose();
            }
        }
        if (first == null) {
            throw new IllegalStateException("no PNG writer available");
        }
        return first;
    }
}
