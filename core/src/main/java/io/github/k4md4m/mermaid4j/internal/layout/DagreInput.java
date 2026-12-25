// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.text.ClassicTextMetrics;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.MarkdownRows;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Builds the graph that the dagre layout runs on, in the order in which Mermaid builds it. */
final class DagreInput {

    private static final double FONT_SIZE = 16;
    private static final double EDGE_LABEL_WRAP = 200;

    private DagreInput() {
    }

    /**
     * Turns a flowchart into a compound multigraph; subgraphs become parent nodes.
     *
     * @param chart the parsed flowchart
     * @return the graph, or empty when the flowchart has a subgraph that is not crossed, is empty, is
     *         collapsed, has its own direction or contains itself, an edge that ends at a subgraph, or a
     *         self loop
     */
    static Optional<DagreGraph<NodeData, EdgeData>> of(Flowchart chart) {
        Set<String> subgraphIds = new HashSet<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (sub.members().isEmpty() || sub.collapsed() || sub.direction().isPresent()) {
                return Optional.empty();
            }
            subgraphIds.add(sub.id());
        }
        if (SubgraphBoundaries.crossed(chart).containsValue(false)) {
            return Optional.empty();
        }
        for (FlowEdge edge : chart.edges()) {
            if (edge.from().equals(edge.to()) || subgraphIds.contains(edge.from())
                    || subgraphIds.contains(edge.to())) {
                return Optional.empty();
            }
        }
        DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
        List<FlowSubgraph> reversed = new ArrayList<>(chart.subgraphs());
        Collections.reverse(reversed);
        for (FlowSubgraph sub : reversed) {
            graph.setNode(sub.id(), new NodeData());
        }
        boolean classic = "classic".equals(chart.config().look());
        for (FlowNode node : chart.nodes()) {
            if (!subgraphIds.contains(node.id())) {
                graph.setNode(node.id(), nodeData(node, classic, chart.config().htmlLabels()));
            }
        }
        if (!setParents(graph, reversed)) {
            return Optional.empty();
        }
        for (FlowEdge edge : chart.edges()) {
            graph.setEdge(edge.from(), edge.to(), edge.id(), edgeData(edge, classic, chart.config().htmlLabels()));
        }
        return Optional.of(graph);
    }

    /** Returns false when subgraphs with repeated ids have been merged into a cycle. */
    private static boolean setParents(DagreGraph<NodeData, EdgeData> graph, List<FlowSubgraph> subgraphs) {
        for (FlowSubgraph sub : subgraphs) {
            for (String member : sub.members()) {
                if (!graph.hasNode(member)) {
                    continue;
                }
                Optional<String> ancestor = Optional.of(sub.id());
                while (ancestor.isPresent()) {
                    if (ancestor.get().equals(member)) {
                        return false;
                    }
                    ancestor = graph.parent(ancestor.get());
                }
                graph.setParent(member, sub.id());
            }
        }
        return true;
    }

    private static NodeData nodeData(FlowNode node, boolean classic, boolean htmlLabels) {
        double[] size = classic
                ? ClassicNodeSizing.measure(node.shape(), node.label(), node.metadata())
                : NodeSizing.measure(node.shape(), node.label(), node.metadata(), htmlLabels);
        NodeData data = new NodeData();
        data.width = size[0];
        data.height = size[1];
        // Dagre gets the whole outline. The classic cylinder is measured as one, the other sizes are layout boxes.
        if (!(classic && node.shape() == NodeShape.CYLINDER)) {
            double[] over = NodeSizing.overflow(node.shape(), size[0], size[1]);
            data.width += 2 * over[0];
            data.height += 2 * over[1];
        }
        return data;
    }

    private static EdgeData edgeData(FlowEdge edge, boolean classic, boolean htmlLabels) {
        double[] size = classic ? classicLabelSize(edge) : NaiveLayout.rankLabelSize(edge, htmlLabels);
        if (classic && htmlLabels && size[0] > 0) {
            size[0] = NaiveLayout.htmlLabelWidth(edge, size[0], size[1],
                    ClassicTextMetrics.lineHeight(FONT_SIZE));
        }
        EdgeData data = new EdgeData();
        data.labelWidth = size[0];
        data.labelHeight = size[1];
        data.minlen = edge.length();
        return data;
    }

    private static double[] classicLabelSize(FlowEdge edge) {
        if (edge.label().isEmpty()) {
            return new double[] {0, 0};
        }
        List<String> lines = new ArrayList<>();
        if (edge.labelType() == LabelType.MARKDOWN) {
            String text = LabelText.parse(edge.label()).displayText();
            for (List<MarkdownRows.Word> row : MarkdownRows.split(text, true, EDGE_LABEL_WRAP, FONT_SIZE)) {
                StringBuilder line = new StringBuilder();
                row.forEach(word -> line.append(word.text()));
                lines.add(line.toString());
            }
        } else {
            String text = LabelText.parse(edge.label()).displayText();
            lines = ClassicTextMetrics.lines(text, EDGE_LABEL_WRAP, FONT_SIZE);
        }
        double width = 0;
        for (String line : lines) {
            width = Math.max(width, ClassicTextMetrics.width(line, FONT_SIZE));
        }
        return new double[] {width, lines.size() * ClassicTextMetrics.lineHeight(FONT_SIZE)};
    }
}
