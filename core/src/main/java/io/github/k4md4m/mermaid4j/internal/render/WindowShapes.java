// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;

/**
 * The measures of the browser and console shapes: a rounded frame with a band of window details above the
 * label. Layout, SVG and PNG output share them. All offsets are from the left and the top of the frame.
 */
public final class WindowShapes {

    /** Offset of the console prompt and of the first browser dot from the left edge. */
    public static final double INSET = 12;
    /** Baseline of the console prompt below the top edge. */
    public static final double PROMPT_BASELINE = 16;
    /** Font size of the console prompt. */
    public static final double PROMPT_SIZE = 14;
    /** Radius of the three browser dots. */
    public static final double DOT_RADIUS = 2.5;
    /** Distance between the centres of two browser dots. */
    public static final double DOT_PITCH = 9;
    /** Left edge of the browser address bar. */
    public static final double BAR_LEFT = 44;
    /** Top edge of the browser address bar. */
    public static final double BAR_TOP = 4;
    /** How much narrower than the frame the address bar is. */
    public static final double BAR_MARGIN = 56;
    /** Height of the address bar. */
    public static final double BAR_HEIGHT = 10;
    /** Corner radius of the address bar. */
    public static final double BAR_RADIUS = 3;
    /** Opacity of the address bar outline. */
    public static final double BAR_OPACITY = 0.6;

    private WindowShapes() {
    }

    /**
     * Returns the height of the band above the label.
     *
     * @param shape {@link NodeShape#BROWSER} or {@link NodeShape#CONSOLE}
     * @return the band height
     */
    public static double band(NodeShape shape) {
        return shape == NodeShape.BROWSER ? 18 : 20;
    }
}
