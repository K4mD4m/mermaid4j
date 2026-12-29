// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.Objects;

/**
 * The configuration read from the front matter {@code config:} block and the init directives.
 *
 * @param look the look, such as {@code neo} or {@code classic}
 * @param layout the layout algorithm name, such as {@code elk} or {@code dagre}
 * @param theme the theme name; an explicit {@code default} differs from setting none
 * @param htmlLabels whether labels are rendered as HTML
 * @param nodeSpacing the distance between nodes of one rank; only the dagre layout uses it
 * @param rankSpacing the distance between ranks; only the dagre layout uses it
 * @param curve the curve of edges that name none, such as {@code basis} or {@code linear}; only the dagre
 *     layout uses it
 * @param diagramPadding the space around the diagram inside the view box; negative values crop it
 */
public record FlowchartConfig(String look, String layout, String theme, boolean htmlLabels, int nodeSpacing,
        int rankSpacing, String curve, double diagramPadding) {

    private static final int DEFAULT_SPACING = 50;
    private static final String DEFAULT_CURVE = "basis";
    private static final double DEFAULT_DIAGRAM_PADDING = 8;

    /** Validates the configuration. */
    public FlowchartConfig {
        Objects.requireNonNull(look, "look");
        Objects.requireNonNull(layout, "layout");
        Objects.requireNonNull(theme, "theme");
        Objects.requireNonNull(curve, "curve");
    }

    /**
     * Creates a configuration with the default diagram padding.
     *
     * @param look the look
     * @param layout the layout algorithm name
     * @param theme the theme name
     * @param htmlLabels whether labels are rendered as HTML
     * @param nodeSpacing the distance between nodes of one rank
     * @param rankSpacing the distance between ranks
     * @param curve the curve of edges that name none
     */
    public FlowchartConfig(String look, String layout, String theme, boolean htmlLabels, int nodeSpacing,
            int rankSpacing, String curve) {
        this(look, layout, theme, htmlLabels, nodeSpacing, rankSpacing, curve, DEFAULT_DIAGRAM_PADDING);
    }

    /**
     * Creates a configuration with the default curve.
     *
     * @param look the look
     * @param layout the layout algorithm name
     * @param theme the theme name
     * @param htmlLabels whether labels are rendered as HTML
     * @param nodeSpacing the distance between nodes of one rank
     * @param rankSpacing the distance between ranks
     */
    public FlowchartConfig(String look, String layout, String theme, boolean htmlLabels, int nodeSpacing,
            int rankSpacing) {
        this(look, layout, theme, htmlLabels, nodeSpacing, rankSpacing, DEFAULT_CURVE);
    }

    /**
     * Creates a configuration with the default spacings.
     *
     * @param look the look
     * @param layout the layout algorithm name
     * @param theme the theme name
     * @param htmlLabels whether labels are rendered as HTML
     */
    public FlowchartConfig(String look, String layout, String theme, boolean htmlLabels) {
        this(look, layout, theme, htmlLabels, DEFAULT_SPACING, DEFAULT_SPACING);
    }

    /**
     * Returns the defaults used when the source sets nothing.
     *
     * @return look {@code neo}, layout {@code elk}, theme {@code redux-color}, HTML labels on,
     *     node and rank spacing 50, curve {@code basis}, diagram
     *     padding 8
     */
    public static FlowchartConfig defaults() {
        return new FlowchartConfig("neo", "elk", "redux-color", true);
    }
}
