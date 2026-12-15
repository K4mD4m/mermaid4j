// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.parity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImageComparatorTest {

    private static BufferedImage box(int width, int height, int boxLeft, int type) {
        BufferedImage image = new BufferedImage(width, height, type);
        Graphics2D g = image.createGraphics();
        if (type == BufferedImage.TYPE_INT_RGB) {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);
        }
        g.setColor(new Color(0x28253D));
        g.drawRect(boxLeft, 10, 40, 20);
        g.fillRect(boxLeft + 15, 15, 10, 10);
        g.dispose();
        return image;
    }

    private static byte[] png(BufferedImage image) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void identicalImagesPass() {
        BufferedImage image = box(100, 50, 20, BufferedImage.TYPE_INT_RGB);
        assertEquals(1.0, ImageComparator.ssim(image, image), 1e-9);
        assertEquals(Optional.empty(), ImageComparator.compare(png(image), png(image)));
    }

    @Test
    void transparentBackgroundCountsAsWhite() {
        BufferedImage opaque = box(100, 50, 20, BufferedImage.TYPE_INT_RGB);
        BufferedImage transparent = box(100, 50, 20, BufferedImage.TYPE_INT_ARGB);
        assertTrue(ImageComparator.ssim(opaque, transparent) > 0.99);
    }

    @Test
    void movedShapeFails() {
        Optional<String> difference = ImageComparator.compare(
                png(box(100, 50, 20, BufferedImage.TYPE_INT_RGB)), png(box(100, 50, 50, BufferedImage.TYPE_INT_RGB)));
        assertTrue(difference.isPresent());
        assertTrue(difference.get().startsWith("image SSIM "), difference.get());
    }

    @Test
    void sizeWithinToleranceIsPaddedAndOutsideFails() {
        BufferedImage expected = box(100, 50, 20, BufferedImage.TYPE_INT_RGB);
        assertEquals(Optional.empty(),
                ImageComparator.compare(png(expected), png(box(101, 51, 20, BufferedImage.TYPE_INT_RGB))));
        assertEquals(Optional.of("image size 120x50, expected 100x50"),
                ImageComparator.compare(png(expected), png(box(120, 50, 20, BufferedImage.TYPE_INT_RGB))));
    }

    @Test
    void undecodableRenderedPngFails() {
        byte[] expected = png(box(100, 50, 20, BufferedImage.TYPE_INT_RGB));
        assertEquals(Optional.of("rendered PNG cannot be decoded"), ImageComparator.compare(expected, new byte[] {1, 2}));
        assertFalse(ImageComparator.sizeWithinTolerance(100, 103));
        assertTrue(ImageComparator.sizeWithinTolerance(300, 306));
    }
}
