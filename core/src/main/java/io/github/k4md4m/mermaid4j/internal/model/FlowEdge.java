// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A flowchart edge.
 *
 * @param id the edge id, {@code L_<from>_<to>_<n>} as in Mermaid
 * @param from the source node id
 * @param to the target node id
 * @param stroke the line style
 * @param startHead the marker at the source end
 * @param endHead the marker at the target end
 * @param length the rank length, at least 1 and at most 10
 * @param label the label text, empty if none
 * @param metadata the user-defined edge metadata ({@code e1@{ animate: true }}), empty if none
 * @param labelType how the label was written
 * @param classes the class names applied with {@code class e1 name}, in order
 * @param styles the CSS declarations from {@code linkStyle}: the default ones, then the edge's own
 */
public record FlowEdge(String id, String from, String to, Stroke stroke, ArrowHead startHead,
        ArrowHead endHead, int length, String label, Map<String, String> metadata,
        LabelType labelType, List<String> classes, List<String> styles) {

    /**
     * Creates an edge without styles.
     *
     * @param id the edge id
     * @param from the source node id
     * @param to the target node id
     * @param stroke the line style
     * @param startHead the marker at the source end
     * @param endHead the marker at the target end
     * @param length the rank length
     * @param label the label text
     * @param metadata the edge metadata
     * @param labelType how the label was written
     * @param classes the applied class names
     */
    public FlowEdge(String id, String from, String to, Stroke stroke, ArrowHead startHead,
            ArrowHead endHead, int length, String label, Map<String, String> metadata,
            LabelType labelType, List<String> classes) {
        this(id, from, to, stroke, startHead, endHead, length, label, metadata, labelType, classes, List.of());
    }

    /**
     * Creates an edge without classes.
     *
     * @param id the edge id
     * @param from the source node id
     * @param to the target node id
     * @param stroke the line style
     * @param startHead the marker at the source end
     * @param endHead the marker at the target end
     * @param length the rank length
     * @param label the label text
     * @param metadata the edge metadata
     * @param labelType how the label was written
     */
    public FlowEdge(String id, String from, String to, Stroke stroke, ArrowHead startHead,
            ArrowHead endHead, int length, String label, Map<String, String> metadata,
            LabelType labelType) {
        this(id, from, to, stroke, startHead, endHead, length, label, metadata, labelType, List.of());
    }

    /**
     * Creates an edge without metadata.
     *
     * @param id the edge id
     * @param from the source node id
     * @param to the target node id
     * @param stroke the line style
     * @param startHead the marker at the source end
     * @param endHead the marker at the target end
     * @param length the rank length
     * @param label the label text
     */
    public FlowEdge(String id, String from, String to, Stroke stroke, ArrowHead startHead,
            ArrowHead endHead, int length, String label) {
        this(id, from, to, stroke, startHead, endHead, length, label, Map.of(), LabelType.TEXT);
    }

    /** Validates the edge. */
    public FlowEdge {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(stroke, "stroke");
        Objects.requireNonNull(startHead, "startHead");
        Objects.requireNonNull(endHead, "endHead");
        Objects.requireNonNull(label, "label");
        metadata = Map.copyOf(metadata);
        classes = List.copyOf(classes);
        styles = List.copyOf(styles);
        Objects.requireNonNull(labelType, "labelType");
        if (length < 1 || length > 10) {
            throw new IllegalArgumentException("length must be between 1 and 10");
        }
    }

    /**
     * Returns whether the edge is animated: {@code animate: true}, an {@code animation} value in the
     * metadata, or an applied class whose style declares {@code animation}.
     *
     * @param classDefs the class definitions of the diagram
     * @return whether the edge is animated
     */
    public boolean animated(Map<String, ClassDef> classDefs) {
        if ("true".equals(metadata.get("animate")) || metadata.containsKey("animation")) {
            return true;
        }
        for (String name : classes) {
            ClassDef def = classDefs.get(name);
            if (def != null) {
                for (String style : def.styles()) {
                    if (style.strip().startsWith("animation")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
