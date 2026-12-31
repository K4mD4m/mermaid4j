// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A flowchart node.
 *
 * @param id the node identifier, never empty
 * @param shape the node shape
 * @param label the label text; equals the id for a node declared without text
 * @param classes the class names applied with {@code :::} or {@code class}, in order
 * @param styles the inline style declarations from {@code style} statements, in order
 * @param link the link or callback from a {@code click} statement, if any
 * @param tooltip the tooltip from a {@code click} statement, if any
 * @param metadata the {@code icon}, {@code img}, {@code form}, {@code pos}, {@code w}, {@code h} and
 *     {@code constraint} values from {@code @{ ... }} metadata
 * @param labelType how the label was written
 * @param domNumber the number that ends the node's id in Mermaid's SVG: the count of node mentions and
 *     declarations before the one that created the node
 */
public record FlowNode(String id, NodeShape shape, String label, List<String> classes,
        List<String> styles, Optional<NodeLink> link, Optional<String> tooltip,
        Map<String, String> metadata, LabelType labelType, int domNumber) {

    /** Validates the node. */
    public FlowNode {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(shape, "shape");
        Objects.requireNonNull(label, "label");
        classes = List.copyOf(classes);
        styles = List.copyOf(styles);
        Objects.requireNonNull(link, "link");
        Objects.requireNonNull(tooltip, "tooltip");
        metadata = Map.copyOf(metadata);
        Objects.requireNonNull(labelType, "labelType");
        if (id.isEmpty()) {
            throw new IllegalArgumentException("id must not be empty");
        }
    }

    /**
     * Creates a node with the SVG id number 0.
     *
     * @param id the node identifier
     * @param shape the node shape
     * @param label the label text
     * @param classes the class names
     * @param styles the inline styles
     * @param link the link or callback, if any
     * @param tooltip the tooltip, if any
     * @param metadata the metadata values
     * @param labelType how the label was written
     */
    public FlowNode(String id, NodeShape shape, String label, List<String> classes,
            List<String> styles, Optional<NodeLink> link, Optional<String> tooltip,
            Map<String, String> metadata, LabelType labelType) {
        this(id, shape, label, classes, styles, link, tooltip, metadata, labelType, 0);
    }

    /**
     * Creates a node with a label of type {@link LabelType#TEXT}.
     *
     * @param id the node identifier
     * @param shape the node shape
     * @param label the label text
     * @param classes the class names
     * @param styles the inline styles
     * @param link the link or callback, if any
     * @param tooltip the tooltip, if any
     * @param metadata the metadata values
     */
    public FlowNode(String id, NodeShape shape, String label, List<String> classes,
            List<String> styles, Optional<NodeLink> link, Optional<String> tooltip,
            Map<String, String> metadata) {
        this(id, shape, label, classes, styles, link, tooltip, metadata, LabelType.TEXT);
    }

    /**
     * Creates a node without metadata.
     *
     * @param id the node identifier
     * @param shape the node shape
     * @param label the label text
     * @param classes the class names
     * @param styles the inline styles
     * @param link the link or callback, if any
     * @param tooltip the tooltip, if any
     */
    public FlowNode(String id, NodeShape shape, String label, List<String> classes,
            List<String> styles, Optional<NodeLink> link, Optional<String> tooltip) {
        this(id, shape, label, classes, styles, link, tooltip, Map.of());
    }

    /**
     * Creates a node without a link or tooltip.
     *
     * @param id the node identifier
     * @param shape the node shape
     * @param label the label text
     * @param classes the class names
     * @param styles the inline styles
     */
    public FlowNode(String id, NodeShape shape, String label, List<String> classes,
            List<String> styles) {
        this(id, shape, label, classes, styles, Optional.empty(), Optional.empty());
    }

    /**
     * Returns a copy with the given link and tooltip.
     *
     * @param newLink the link or callback, if any
     * @param newTooltip the tooltip, if any
     * @return the updated node
     */
    public FlowNode withClick(Optional<NodeLink> newLink, Optional<String> newTooltip) {
        return new FlowNode(id, shape, label, classes, styles, newLink, newTooltip, metadata,
                labelType, domNumber);
    }

    /**
     * Returns a copy with the given SVG id number.
     *
     * @param newNumber the number that ends the node's id in the SVG
     * @return the updated node
     */
    public FlowNode withDomNumber(int newNumber) {
        return new FlowNode(id, shape, label, classes, styles, link, tooltip, metadata, labelType,
                newNumber);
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
