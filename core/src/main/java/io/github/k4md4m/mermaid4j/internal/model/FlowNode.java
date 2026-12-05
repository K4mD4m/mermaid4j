// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.Objects;

/**
 * A flowchart node.
 *
 * @param id the node identifier, never empty
 * @param shape the node shape
 * @param label the label text; equals the id for a node declared without text
 */
public record FlowNode(String id, NodeShape shape, String label) {

    /** Validates the node. */
    public FlowNode {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(shape, "shape");
        Objects.requireNonNull(label, "label");
        if (id.isEmpty()) {
            throw new IllegalArgumentException("id must not be empty");
        }
    }

    /**
     * Creates a plain rectangular node labelled with its id.
     *
     * @param id the node identifier
     */
    public FlowNode(String id) {
        this(id, NodeShape.RECT, id);
    }
}
