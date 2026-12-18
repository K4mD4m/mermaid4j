// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.text.MarkdownRows;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * Paints the parts of icon and image nodes that are not plain outlines: the frame colours, the placeholder for
 * an icon that is not registered, and the background behind the label. No picture is ever fetched.
 */
final class MediaPainter {

    /** The frame of an icon is white, so it is invisible on the white page; an image keeps the node stroke. */
    static final Color ICON_FRAME = Color.WHITE;
    /** Fill of the placeholder square of an unregistered icon. */
    static final Color PLACEHOLDER = Color.decode("#087ebf");
    /** Frame width of an icon or image. */
    static final double FRAME_WIDTH = 1.3;

    private static final double PLACEHOLDER_SIZE = 60;
    private static final double PLACEHOLDER_FONT = 50.8;
    private static final Color LABEL_BACKGROUND = new Color(204, 204, 204, 128);
    private static final double LABEL_PADDING = 2;
    /** Moves the question mark down so that its baseline lies 18.5 px below the centre, as in the reference. */
    private static final double GLYPH_SHIFT = 2.5;
    /** The reference starts the glyph 14.1 px left of the centre; the bundled font centres it by advance. */
    private static final double GLYPH_LEFT = -3;
    private static final PngStyle WHITE_TEXT = PngStyle.parse(List.of("color:#ffffff"));

    private MediaPainter() {
    }

    /**
     * Returns whether the shape is drawn with the white icon frame.
     *
     * @param shape the node shape
     * @return {@code true} for the icon shapes
     */
    static boolean isIcon(NodeShape shape) {
        return shape != NodeShape.IMAGE_SQUARE;
    }

    /**
     * Draws the placeholder of an icon around the origin: a blue square with a white question mark.
     *
     * @param g the graphics, translated to the centre of the picture
     */
    static void paintPlaceholder(Graphics2D g) {
        g.setColor(PLACEHOLDER);
        g.fill(new Rectangle2D.Double(-PLACEHOLDER_SIZE / 2, -PLACEHOLDER_SIZE / 2, PLACEHOLDER_SIZE,
                PLACEHOLDER_SIZE));
        TextPainter.paintBlock(g, List.of(List.of(new MarkdownRows.Word("?", false, false))), PLACEHOLDER_FONT,
                TextPainter.Rows.svg(PLACEHOLDER_FONT), GLYPH_LEFT, GLYPH_SHIFT, WHITE_TEXT);
    }

    /**
     * Draws the translucent background of a label.
     *
     * @param g the graphics, translated to the node centre
     * @param width the label width
     * @param height the label height
     * @param cy the vertical centre of the label
     */
    static void paintLabelBackground(Graphics2D g, double width, double height, double cy) {
        g.setColor(LABEL_BACKGROUND);
        g.fill(new Rectangle2D.Double(-width / 2 - LABEL_PADDING, cy - height / 2 - LABEL_PADDING,
                width + 2 * LABEL_PADDING, height + 2 * LABEL_PADDING));
    }
}
