// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.layout.EdgeRoute;
import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.ClusterBox;
import io.github.k4md4m.mermaid4j.internal.layout.MediaBox;
import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import io.github.k4md4m.mermaid4j.internal.render.ShapeOutline;
import io.github.k4md4m.mermaid4j.internal.render.ViewBox;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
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
    private static final String PIXEL_LIMIT = "png pixels";
    // Colours and widths of the reference stylesheet's neo look.
    private static final Color NODE_FILL = Color.decode("#ffffff");
    private static final Color NODE_STROKE = Color.decode("#28253D");
    private static final double NODE_STROKE_WIDTH = 2;
    private static final double CLUSTER_STROKE = 1;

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
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, size[0], size[1]);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            double scale = scale(box);
            g.scale(scale, scale);
            g.translate(-box.x(), -box.y());
            drawClusters(g, chart, layout);
            drawEdges(g, chart, layout);
            drawNodes(g, chart, layout);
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

    private static double scale(ViewBox box) {
        return Math.min(1, MAX_WIDTH / box.width());
    }

    /** Subgraph boxes, outermost first so that a nested box lies on top of its parent. */
    private static void drawClusters(Graphics2D g, Flowchart chart, Layout layout) {
        Map<String, Integer> indices = ClusterPalette.indices(chart);
        // The model lists a nested subgraph before its parent.
        for (int i = layout.clusters().size() - 1; i >= 0; i--) {
            ClusterBox c = layout.clusters().get(i);
            ClusterPalette.Pair colors = ClusterPalette.pair(indices.getOrDefault(c.id(), 0));
            ShapeOutline box = new ShapeOutline(List.of(new ShapeOutline.Rect(c.x(), c.y(), c.width(), c.height(), 0)));
            ShapePainter.paint(g, box, colors.fill(), colors.stroke(), CLUSTER_STROKE, false);
        }
    }

    /** Edge lines and markers, then the label backgrounds on top of them. */
    private static void drawEdges(Graphics2D g, Flowchart chart, Layout layout) {
        for (EdgeRoute route : layout.edges()) {
            EdgePainter.paint(g, chart, chart.edges().get(route.index()), route);
        }
        for (EdgeRoute route : layout.edges()) {
            if (!chart.edges().get(route.index()).label().isEmpty()) {
                EdgePainter.paintLabelBackground(g, route);
            }
        }
    }

    private static void drawNodes(Graphics2D g, Flowchart chart, Layout layout) {
        Map<String, FlowNode> nodes = new HashMap<>();
        for (FlowNode n : chart.nodes()) {
            nodes.putIfAbsent(n.id(), n);
        }
        for (NodeBox box : layout.nodes()) {
            AffineTransform saved = g.getTransform();
            FlowNode node = nodes.get(box.id());
            g.translate(box.cx(), box.cy() + mediaShift(node, box));
            ShapePainter.paint(g, outline(node, box), NODE_FILL, NODE_STROKE, NODE_STROKE_WIDTH, true);
            g.setTransform(saved);
        }
    }

    /** How far the picture of an icon or image node lies from the node centre; 0 for other nodes. */
    private static double mediaShift(FlowNode node, NodeBox box) {
        if (node == null || !MediaBox.isMedia(node.shape())) {
            return 0;
        }
        return ShapeOutline.mediaShift(box.labelHeight(), "t".equals(node.metadata().get("pos")));
    }

    /** The outline of a node; icons, images and collapsed subgraphs (no node) are drawn as plain boxes. */
    private static ShapeOutline outline(FlowNode node, NodeBox box) {
        if (node == null) {
            return ShapeOutline.of(NodeShape.RECT, box.width(), box.height());
        }
        if (MediaBox.isMedia(node.shape())) {
            double[] size = MediaBox.size(node.shape(), node.metadata());
            return new ShapeOutline(List.of(ShapeOutline.box(size[0], size[1])));
        }
        return ShapeOutline.of(node.shape(), box.width(), box.height());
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
