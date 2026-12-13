// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.Map;

/** Size of the icon or image part of an icon or image node, taken from the {@code w} and {@code h} metadata. */
public final class MediaBox {

    /** Gap between the icon or image and its label. */
    public static final double LABEL_GAP = 8;

    private static final double DEFAULT_SIZE = 48;
    private static final double ICON_PADDING = 15;
    private static final double MAX_SIZE = 10_000;

    private MediaBox() {
    }

    /**
     * Returns whether the shape is an icon or image shape.
     *
     * @param shape the node shape
     * @return {@code true} for the icon shapes and the image shape
     */
    public static boolean isMedia(NodeShape shape) {
        return switch (shape) {
            case ICON, ICON_SQUARE, ICON_CIRCLE, ICON_ROUNDED, IMAGE_SQUARE -> true;
            default -> false;
        };
    }

    /**
     * Computes the size of the icon or image itself, without its label. An icon is a square of the larger of
     * {@code h} and {@code w} (48 by default) plus 15; an image is {@code w} by {@code h}, square if {@code w}
     * is missing. The image file is never read.
     *
     * @param shape an icon or image shape
     * @param metadata the node metadata
     * @return {width, height}
     */
    public static double[] size(NodeShape shape, Map<String, String> metadata) {
        double w = value(metadata, "w");
        double h = value(metadata, "h");
        if (shape == NodeShape.IMAGE_SQUARE) {
            double height = Double.isNaN(h) ? (Double.isNaN(w) ? DEFAULT_SIZE : w) : h;
            return new double[] {Double.isNaN(w) ? height : w, height};
        }
        double icon = Math.max(Double.isNaN(h) ? DEFAULT_SIZE : h, Double.isNaN(w) ? DEFAULT_SIZE : w);
        return new double[] {icon + ICON_PADDING, icon + ICON_PADDING};
    }

    private static double value(Map<String, String> metadata, String key) {
        String raw = metadata.get(key);
        if (raw == null) {
            return Double.NaN;
        }
        try {
            double v = Double.parseDouble(raw.strip());
            return v > 0 && v <= MAX_SIZE ? v : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
