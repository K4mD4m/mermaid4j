// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The node and edge attributes of a {@link DagreGraph} during the dagre layout. They are mutable
 * because each step of the layout adds its result to them.
 */
final class DagreAttributes {

    private DagreAttributes() {}

    /** Why the layout added a node; {@link #NONE} marks a node of the diagram. */
    enum Dummy {
        NONE,
        EDGE,
        EDGE_LABEL,
        EDGE_PROXY,
        BORDER,
        ROOT
    }

    /** A node: its size, its place in the layer matrix and the coordinates of its center. */
    static final class NodeData {
        double width;
        double height;
        int rank;
        int order;
        double x;
        double y;
        Dummy dummy = Dummy.NONE;
    }

    /** An edge: its ranking constraints, its label and its route. */
    static final class EdgeData {
        int minlen = 1;
        int weight = 1;
        double labelWidth;
        double labelHeight;
        /** The center of the label, empty until the layout has placed it. */
        Optional<Point> labelPosition = Optional.empty();
        final List<Point> points = new ArrayList<>();
        /** Whether the edge currently runs against its direction in the diagram. */
        boolean reversed;
        /** The name the edge had before it was reversed. */
        String forwardName = "";
    }
}
