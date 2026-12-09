// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * An immutable flowchart.
 *
 * @param direction the layout direction
 * @param title the title from the front matter, if any
 * @param config the front matter configuration, defaults when absent
 * @param nodes the nodes in declaration order
 * @param edges the edges in declaration order
 * @param subgraphs the subgraphs in the order they end, so a nested one precedes its parent
 * @param classDefs the {@code classDef} declarations by class name, in declaration order
 */
public record Flowchart(Direction direction, Optional<String> title, FlowchartConfig config,
        List<FlowNode> nodes, List<FlowEdge> edges, List<FlowSubgraph> subgraphs, Map<String, ClassDef> classDefs) {

    /** Validates the chart and makes the node list immutable. */
    public Flowchart {
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(config, "config");
        nodes = List.copyOf(nodes);
        edges = List.copyOf(edges);
        subgraphs = List.copyOf(subgraphs);
        classDefs = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(classDefs));
    }
}
