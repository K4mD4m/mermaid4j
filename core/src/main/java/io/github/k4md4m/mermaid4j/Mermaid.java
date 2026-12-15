// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.NaiveLayout;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import io.github.k4md4m.mermaid4j.internal.parse.ParseLimits;
import io.github.k4md4m.mermaid4j.internal.parse.ParseException;
import io.github.k4md4m.mermaid4j.internal.render.FlowchartSvg;
import java.util.Objects;

/**
 * Entry point for rendering Mermaid diagrams.
 *
 * <p>Only flowcharts are supported: a definition starts with {@code flowchart} or {@code graph}
 * followed by a direction. Nodes are placed on a simple grid, so the picture follows Mermaid's
 * structure but not yet its exact positions.
 *
 * <p>The methods are stateless and perform no I/O, so they are safe to call from several threads at
 * the same time.
 */
public final class Mermaid {

    private Mermaid() {
    }

    /**
     * Renders a Mermaid diagram definition to an SVG document using the default input limits.
     * The definition must be a flowchart; see {@link RenderOptions#defaults()} for the limits.
     *
     * @param definition the diagram source in Mermaid syntax
     * @return the rendered SVG document, never {@code null}
     * @throws NullPointerException if {@code definition} is {@code null}
     * @throws MermaidLimitException if the definition exceeds a default input limit
     * @throws MermaidSyntaxException if the definition is malformed
     */
    public static String render(String definition) {
        return render(definition, RenderOptions.defaults());
    }

    /**
     * Renders a Mermaid diagram definition to an SVG document. The limits of {@code options} are
     * checked while parsing, before layout.
     *
     * @param definition the diagram source in Mermaid syntax
     * @param options the render options, including the input limits
     * @return the rendered SVG document, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws MermaidLimitException if the definition exceeds an input limit
     * @throws MermaidSyntaxException if the definition is malformed
     */
    public static String render(String definition, RenderOptions options) {
        Objects.requireNonNull(definition, "definition");
        Objects.requireNonNull(options, "options");
        ParseLimits limits = new ParseLimits(options.maxTextSize(), options.maxEdges(),
                options.maxNodes(), options.maxSubgraphDepth());
        Flowchart chart;
        try {
            chart = FlowchartParser.parse(definition, limits);
        } catch (LimitException e) {
            throw new MermaidLimitException(e.limit(), e.max(), e.found(), e);
        } catch (ParseException e) {
            throw new MermaidSyntaxException(e.getMessage(), e);
        }
        Layout layout = NaiveLayout.layout(chart);
        return FlowchartSvg.render(chart, layout);
    }
}
