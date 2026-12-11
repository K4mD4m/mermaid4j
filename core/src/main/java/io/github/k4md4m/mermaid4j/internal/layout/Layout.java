// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.List;

/**
 * The result of laying out a flowchart.
 *
 * @param nodes the node boxes in node declaration order
 * @param edges the routes of the edges that could be placed, in edge order
 * @param clusters the subgraph boxes in the order of the flowchart's subgraph list
 * @param x the left edge of the content bounding box
 * @param y the top edge of the content bounding box
 * @param width the width of the content bounding box
 * @param height the height of the content bounding box
 */
public record Layout(List<NodeBox> nodes, List<EdgeRoute> edges, List<ClusterBox> clusters, double x, double y,
        double width, double height) {

    /** Makes the lists immutable. */
    public Layout {
        nodes = List.copyOf(nodes);
        edges = List.copyOf(edges);
        clusters = List.copyOf(clusters);
    }
}
