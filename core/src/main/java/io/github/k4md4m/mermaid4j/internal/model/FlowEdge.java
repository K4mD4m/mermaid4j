// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.model;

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
 */
public record FlowEdge(String id, String from, String to, Stroke stroke, ArrowHead startHead,
        ArrowHead endHead, int length, String label) {

    /** Validates the edge. */
    public FlowEdge {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(stroke, "stroke");
        Objects.requireNonNull(startHead, "startHead");
        Objects.requireNonNull(endHead, "endHead");
        Objects.requireNonNull(label, "label");
        if (length < 1 || length > 10) {
            throw new IllegalArgumentException("length must be between 1 and 10");
        }
    }
}
