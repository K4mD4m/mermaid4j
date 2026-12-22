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
 */
public record FlowchartConfig(String look, String layout, String theme, boolean htmlLabels) {

    /** Validates the configuration. */
    public FlowchartConfig {
        Objects.requireNonNull(look, "look");
        Objects.requireNonNull(layout, "layout");
        Objects.requireNonNull(theme, "theme");
    }

    /**
     * Returns the defaults used when the source sets nothing.
     *
     * @return look {@code neo}, layout {@code elk}, theme {@code redux-color}, HTML labels on
     */
    public static FlowchartConfig defaults() {
        return new FlowchartConfig("neo", "elk", "redux-color", true);
    }
}
