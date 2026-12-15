// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.parity;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import javax.imageio.ImageIO;

/**
 * Compares a rendered PNG with the reference PNG by structural similarity (SSIM).
 *
 * <p>Both images are composited over white and turned into luminance. Sizes may differ by the same
 * tolerance as the geometry level (2 px or 2%, whichever is larger); the smaller image is then padded
 * with white. SSIM is the mean over 8&times;8 windows moved in steps of 4 pixels.
 */
final class ImageComparator {

    /** Lowest mean SSIM that passes the image level. */
    static final double THRESHOLD = 0.97;

    private static final int WINDOW = 8;
    private static final int STEP = 4;
    private static final double C1 = Math.pow(0.01 * 255, 2);
    private static final double C2 = Math.pow(0.03 * 255, 2);

    private ImageComparator() {
    }

    /**
     * Compares two PNG images.
     *
     * @param expected reference PNG bytes
     * @param actual rendered PNG bytes
     * @return empty when the images match, otherwise the first difference found
     */
    static Optional<String> compare(byte[] expected, byte[] actual) {
        Optional<BufferedImage> want = decode(expected);
        if (want.isEmpty()) {
            return Optional.of("reference PNG cannot be decoded");
        }
        Optional<BufferedImage> got = decode(actual);
        if (got.isEmpty()) {
            return Optional.of("rendered PNG cannot be decoded");
        }
        return compare(want.get(), got.get());
    }

    /**
     * Compares two decoded images.
     *
     * @param want reference image
     * @param got rendered image
     * @return empty when the images match, otherwise the difference
     */
    static Optional<String> compare(BufferedImage want, BufferedImage got) {
        if (!sizeWithinTolerance(want.getWidth(), got.getWidth())
                || !sizeWithinTolerance(want.getHeight(), got.getHeight())) {
            return Optional.of(String.format(Locale.ROOT, "image size %dx%d, expected %dx%d",
                    got.getWidth(), got.getHeight(), want.getWidth(), want.getHeight()));
        }
        double ssim = ssim(want, got);
        if (ssim < THRESHOLD) {
            return Optional.of(String.format(Locale.ROOT, "image SSIM %.4f below %.2f", ssim, THRESHOLD));
        }
        return Optional.empty();
    }

    static boolean sizeWithinTolerance(int expected, int actual) {
        return Math.abs(expected - actual) <= Math.max(2.0, expected * 0.02);
    }

    /**
     * Mean structural similarity of two images, padded with white to the same size.
     *
     * @param a first image
     * @param b second image
     * @return SSIM between -1 and 1; 1 means identical
     */
    static double ssim(BufferedImage a, BufferedImage b) {
        int width = Math.max(a.getWidth(), b.getWidth());
        int height = Math.max(a.getHeight(), b.getHeight());
        double[] x = luminance(a, width, height);
        double[] y = luminance(b, width, height);
        int windowWidth = Math.min(WINDOW, width);
        int windowHeight = Math.min(WINDOW, height);
        double total = 0;
        int windows = 0;
        for (int top = 0; top + windowHeight <= height; top += STEP) {
            for (int left = 0; left + windowWidth <= width; left += STEP) {
                total += windowSsim(x, y, width, left, top, windowWidth, windowHeight);
                windows++;
            }
        }
        return windows == 0 ? 1.0 : total / windows;
    }

    private static double windowSsim(double[] x, double[] y, int stride, int left, int top, int w, int h) {
        int n = w * h;
        double sumX = 0;
        double sumY = 0;
        for (int row = top; row < top + h; row++) {
            for (int col = left; col < left + w; col++) {
                sumX += x[row * stride + col];
                sumY += y[row * stride + col];
            }
        }
        double meanX = sumX / n;
        double meanY = sumY / n;
        double varX = 0;
        double varY = 0;
        double cov = 0;
        for (int row = top; row < top + h; row++) {
            for (int col = left; col < left + w; col++) {
                double dx = x[row * stride + col] - meanX;
                double dy = y[row * stride + col] - meanY;
                varX += dx * dx;
                varY += dy * dy;
                cov += dx * dy;
            }
        }
        varX /= n - 1;
        varY /= n - 1;
        cov /= n - 1;
        return ((2 * meanX * meanY + C1) * (2 * cov + C2))
                / ((meanX * meanX + meanY * meanY + C1) * (varX + varY + C2));
    }

    /** Luminance (0 to 255) of the image composited over white, padded with white to the given size. */
    private static double[] luminance(BufferedImage image, int width, int height) {
        double[] out = new double[width * height];
        Arrays.fill(out, 255.0);
        for (int row = 0; row < image.getHeight(); row++) {
            for (int col = 0; col < image.getWidth(); col++) {
                int argb = image.getRGB(col, row);
                double alpha = ((argb >>> 24) & 0xff) / 255.0;
                double r = ((argb >> 16) & 0xff) * alpha + 255 * (1 - alpha);
                double g = ((argb >> 8) & 0xff) * alpha + 255 * (1 - alpha);
                double b = (argb & 0xff) * alpha + 255 * (1 - alpha);
                out[row * width + col] = 0.299 * r + 0.587 * g + 0.114 * b;
            }
        }
        return out;
    }

    private static Optional<BufferedImage> decode(byte[] png) {
        try {
            return Optional.ofNullable(ImageIO.read(new ByteArrayInputStream(png)));
        } catch (IOException e) {
            return Optional.empty();
        }
    }
}
