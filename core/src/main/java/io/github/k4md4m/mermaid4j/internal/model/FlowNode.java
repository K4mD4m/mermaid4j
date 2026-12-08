// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.List;
import java.util.Objects;

/**
 * A flowchart node.
 *
 * @param id the node identifier, never empty
 * @param shape the node shape
 * @param label the label text; equals the id for a node declared without text
 * @param classes the class names applied with {@code :::} or {@code class}, in order
 * @param styles the inline style declarations from {@code style} statements, in order
 */
public record FlowNode(String id, NodeShape shape, String label, List<String> classes,
        List<String> styles) {

    /** Validates the node. */
    public FlowNode {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(shape, "shape");
        Objects.requireNonNull(label, "label");
        classes = List.copyOf(classes);
        styles = List.copyOf(styles);
        if (id.isEmpty()) {
            throw new IllegalArgumentException("id must not be empty");
        }
    }

    /**
     * Creates an unstyled node.
     *
     * @param id the node identifier
     * @param shape the node shape
     * @param label the label text
     */
    public FlowNode(String id, NodeShape shape, String label) {
        this(id, shape, label, List.of(), List.of());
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
