// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.NaiveLayout;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import io.github.k4md4m.mermaid4j.internal.parse.ParseException;
import io.github.k4md4m.mermaid4j.internal.render.FlowchartSvg;
import java.util.Objects;

/**
 * Entry point for rendering Mermaid diagrams.
 *
 * <p>Flowcharts are supported. Nodes are placed on a simple grid, so the picture follows Mermaid's
 * structure but not yet its exact positions.
 */
public final class Mermaid {

    private Mermaid() {
    }

    /**
     * Renders a Mermaid diagram definition to an SVG document.
     *
     * @param definition the diagram source in Mermaid syntax
     * @return the rendered SVG document
     * @throws NullPointerException if {@code definition} is {@code null}
     * @throws MermaidSyntaxException if the definition is malformed or exceeds an input limit
     */
    public static String render(String definition) {
        Objects.requireNonNull(definition, "definition");
        Flowchart chart;
        try {
            chart = FlowchartParser.parse(definition);
        } catch (ParseException e) {
            throw new MermaidSyntaxException(e.getMessage(), e);
        }
        Layout layout = NaiveLayout.layout(chart);
        return FlowchartSvg.render(chart, layout);
    }
}
