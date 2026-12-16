// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import io.github.k4md4m.mermaid4j.internal.render.ViewBox;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Renders a laid-out flowchart as a PNG image. */
public final class FlowchartPng {

    /** Mermaid-cli renders at this width at most; wider diagrams are scaled down to it. */
    static final double MAX_WIDTH = 784;
    private static final String PIXEL_LIMIT = "png pixels";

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
        double scale = Math.min(1, MAX_WIDTH / box.width());
        return new int[] {pixels(box.width(), scale), pixels(box.height(), scale)};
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
