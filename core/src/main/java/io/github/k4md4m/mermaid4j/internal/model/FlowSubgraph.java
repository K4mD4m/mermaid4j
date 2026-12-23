// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A flowchart subgraph (cluster).
 *
 * @param id the subgraph identifier, never empty; generated as {@code subGraphN} when not given
 * @param title the title text shown on the cluster
 * @param members the ids of the direct members, nodes and nested subgraphs, in declaration order;
 *        a node that belongs to an earlier subgraph is not repeated here
 * @param direction the direction set inside the subgraph, if any
 * @param metadata the {@code id@{ key: value }} pairs routed to this subgraph, first declaration wins
 * @param titleType how the title was written
 * @param classes the class names applied with {@code class id name}, in order
 * @param styles the declarations of the {@code style id} statements, in order
 */
public record FlowSubgraph(String id, String title, List<String> members, Optional<Direction> direction,
        Map<String, String> metadata, LabelType titleType, List<String> classes, List<String> styles) {

    /**
     * Creates a subgraph without own styles.
     *
     * @param id the subgraph identifier
     * @param title the title text
     * @param members the direct member ids
     * @param direction the direction set inside the subgraph, if any
     * @param metadata the routed metadata pairs
     * @param titleType how the title was written
     * @param classes the applied class names
     */
    public FlowSubgraph(String id, String title, List<String> members, Optional<Direction> direction,
            Map<String, String> metadata, LabelType titleType, List<String> classes) {
        this(id, title, members, direction, metadata, titleType, classes, List.of());
    }

    /**
     * Creates a subgraph without classes.
     *
     * @param id the subgraph identifier
     * @param title the title text
     * @param members the direct member ids
     * @param direction the direction set inside the subgraph, if any
     * @param metadata the routed metadata pairs
     * @param titleType how the title was written
     */
    public FlowSubgraph(String id, String title, List<String> members, Optional<Direction> direction,
            Map<String, String> metadata, LabelType titleType) {
        this(id, title, members, direction, metadata, titleType, List.of());
    }

    /**
     * Creates a subgraph without metadata.
     *
     * @param id the subgraph identifier
     * @param title the title text
     * @param members the direct member ids
     * @param direction the direction set inside the subgraph, if any
     */
    public FlowSubgraph(String id, String title, List<String> members, Optional<Direction> direction) {
        this(id, title, members, direction, Map.of());
    }

    /**
     * Creates a subgraph with a title of type {@link LabelType#TEXT}.
     *
     * @param id the subgraph identifier
     * @param title the title text
     * @param members the direct member ids
     * @param direction the direction set inside the subgraph, if any
     * @param metadata the routed metadata pairs
     */
    public FlowSubgraph(String id, String title, List<String> members, Optional<Direction> direction,
            Map<String, String> metadata) {
        this(id, title, members, direction, metadata, LabelType.TEXT);
    }

    /** Validates the subgraph and makes the member list immutable. */
    public FlowSubgraph {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(titleType, "titleType");
        if (id.isEmpty()) {
            throw new IllegalArgumentException("id must not be empty");
        }
        members = List.copyOf(members);
        metadata = Map.copyOf(metadata);
        classes = List.copyOf(classes);
        styles = List.copyOf(styles);
    }

    /**
     * Returns whether the metadata asks for the subgraph to be collapsed ({@code view: collapsed}).
     *
     * @return whether {@code view} is {@code collapsed}
     */
    public boolean collapsed() {
        return "collapsed".equals(metadata.get("view"));
    }
}
