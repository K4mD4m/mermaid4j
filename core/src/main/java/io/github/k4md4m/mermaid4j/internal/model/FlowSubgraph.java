// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.List;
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
 */
public record FlowSubgraph(String id, String title, List<String> members, Optional<Direction> direction) {

    /** Validates the subgraph and makes the member list immutable. */
    public FlowSubgraph {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(direction, "direction");
        if (id.isEmpty()) {
            throw new IllegalArgumentException("id must not be empty");
        }
        members = List.copyOf(members);
    }
}
