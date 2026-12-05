// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.Objects;

/**
 * A flowchart node.
 *
 * @param id the node identifier, never empty
 */
public record FlowNode(String id) {

    /** Validates the node. */
    public FlowNode {
        Objects.requireNonNull(id, "id");
        if (id.isEmpty()) {
            throw new IllegalArgumentException("id must not be empty");
        }
    }
}
