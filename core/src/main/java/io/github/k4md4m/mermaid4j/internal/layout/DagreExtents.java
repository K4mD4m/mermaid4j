// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import java.util.List;
import java.util.Map;

/**
 * The coordinates along the rank axis and the subgraph boxes of the dagre layout, following
 * {@code positionY} of {@code dagre/position/index.js} and {@code removeBorderNodes} of
 * {@code dagre/layout.js} of dagre-d3-es 7.0.14. The ranks of the graph run from 0 downwards.
 */
final class DagreExtents {

    private DagreExtents() {}

    /**
     * Sets the y of every node but the subgraphs with children: all nodes of a rank are centered in
     * a layer as high as the highest of them, and the layers are {@code rankSep} apart. A rank
     * without nodes is a layer of height zero.
     */
    static void positionY(DagreGraph<NodeData, EdgeData> graph, double rankSep) {
        List<NodeData> nodes = graph.nodeIds().stream()
                .filter(id -> graph.children(id).isEmpty())
                .map(graph::nodeAttributes)
                .toList();
        int ranks = nodes.stream().mapToInt(node -> node.rank + 1).max().orElse(0);
        double[] heights = new double[ranks];
        for (NodeData node : nodes) {
            heights[node.rank] = Math.max(heights[node.rank], node.height);
        }
        double[] centers = new double[ranks];
        double top = 0;
        for (int rank = 0; rank < ranks; rank++) {
            centers[rank] = top + heights[rank] / 2;
            top += heights[rank] + rankSep;
        }
        for (NodeData node : nodes) {
            node.y = centers[node.rank];
        }
    }

    /**
     * Sets the box of every subgraph from its border nodes, which must have their coordinates, and
     * then removes all border nodes.
     *
     * @param borders the left and right border nodes of each subgraph with children; the box spans
     *     from the last left one to the last right one
     */
    static void removeBorderNodes(
            DagreGraph<NodeData, EdgeData> graph, Map<String, DagreNormalize.Borders> borders) {
        borders.forEach((id, sides) -> {
            NodeData subgraph = graph.nodeAttributes(id);
            NodeData top = graph.nodeAttributes(subgraph.borderTop.orElseThrow());
            NodeData bottom = graph.nodeAttributes(subgraph.borderBottom.orElseThrow());
            NodeData left = graph.nodeAttributes(last(sides.left()));
            NodeData right = graph.nodeAttributes(last(sides.right()));
            subgraph.width = Math.abs(right.x - left.x);
            subgraph.height = Math.abs(bottom.y - top.y);
            subgraph.x = left.x + subgraph.width / 2;
            subgraph.y = top.y + subgraph.height / 2;
        });
        for (String id : graph.nodeIds()) {
            if (graph.nodeAttributes(id).dummy == Dummy.BORDER) {
                graph.removeNode(id);
            }
        }
    }

    private static String last(List<String> ids) {
        return ids.get(ids.size() - 1);
    }
}
