// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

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
    // The reference SVG styles this background as half transparent, but its PNG shows it as a solid grey.
    private static final Color LABEL_BACKGROUND = new Color(204, 204, 204);
    private static final double LABEL_PADDING = 2;
    /** The width at which node labels wrap; the reference's background is never padded past it. */
    private static final double LABEL_WRAP_WIDTH = 120;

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
        g.setColor(Color.WHITE);
        g.fill(questionMark());
    }

    /**
     * The placeholder's question mark around the centre of the picture. It spans x -11.8 to 12.5 and y -16.6 to
     * 18.5, where the reference puts the glyph of its sans-serif font.
     */
    private static Shape questionMark() {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(-11.7, -6.4);
        p.curveTo(-11.4, -12.4, -6.7, -16.6, 0.3, -16.6);
        p.curveTo(8.1, -16.6, 12.5, -12.5, 12.5, -7.0);
        p.curveTo(12.5, -3.0, 10.6, -0.8, 7.9, 1.5);
        p.curveTo(4.5, 4.0, 1.9, 5.2, 1.9, 9.3);
        p.lineTo(-2.9, 9.3);
        p.curveTo(-2.9, 3.8, -0.3, 2.0, 3.0, -0.5);
        p.curveTo(5.9, -2.7, 7.8, -4.3, 7.8, -7.4);
        p.curveTo(7.8, -10.2, 4.8, -12.1, 0.4, -12.1);
        p.curveTo(-3.8, -12.1, -6.8, -10.1, -7.0, -6.4);
        p.closePath();
        p.append(new Rectangle2D.Double(-3.1, 13.5, 5.0, 5.0), false);
        return p;
    }

    /**
     * Draws the background of a label.
     *
     * @param g the graphics, translated to the node centre
     * @param width the label width
     * @param height the label height, which already includes the vertical padding
     * @param cy the vertical centre of the label
     */
    static void paintLabelBackground(Graphics2D g, double width, double height, double cy) {
        g.setColor(LABEL_BACKGROUND);
        double padded = Math.max(width, Math.min(width + 2 * LABEL_PADDING, LABEL_WRAP_WIDTH));
        g.fill(new Rectangle2D.Double(-padded / 2, cy - height / 2, padded, height));
    }
}
