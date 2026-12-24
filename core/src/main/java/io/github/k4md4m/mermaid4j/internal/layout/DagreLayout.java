// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.FlowchartConfig;
import io.github.k4md4m.mermaid4j.internal.parse.LimitException;
import java.util.Optional;

/**
 * The dagre layout of a flowchart, with the steps in the order of {@code runLayout} in
 * {@code dagre/layout.js} of dagre-d3-es 7.0.14 and the settings that Mermaid gives it.
 */
final class DagreLayout {

    private static final double MARGIN = 8;

    private DagreLayout() {}

    /**
     * Lays out a flowchart.
     *
     * @param chart the parsed flowchart
     * @return the layout, or empty when the flowchart has no nodes or is one that {@link DagreInput}
     *     does not take
     * @throws LimitException if the chart needs more than {@link DagreLayering#MAX_DUMMY_NODES}
     *     dummy nodes or {@link DagreNetworkSimplex#MAX_WORK} for its ranking
     */
    static Optional<Layout> of(Flowchart chart) {
        if (chart.nodes().isEmpty()) {
            return Optional.empty();
        }
        return DagreInput.of(chart).map(graph -> {
            position(graph, chart.direction(), chart.config());
            return DagreOutput.of(chart, graph);
        });
    }

    private static void position(
            DagreGraph<NodeData, EdgeData> graph, Direction direction, FlowchartConfig config) {
        DagreLayering.Layering layering = DagreLayering.run(graph, config.rankSpacing());
        DagreCoordinates.adjust(graph, direction);
        DagreExtents.positionY(graph, layering.ranksep());
        DagreCompaction.positionX(graph, layering.borders(), config.nodeSpacing());
        DagreExtents.removeBorderNodes(graph, layering.borders());
        DagreNormalize.undo(graph, layering.chains());
        DagreCoordinates.undo(graph, direction);
        DagreCoordinates.translateGraph(graph, MARGIN, MARGIN);
        DagreCoordinates.assignNodeIntersects(graph);
        DagreAcyclic.undo(graph);
    }
}
