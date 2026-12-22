// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.text.ClassicTextMetrics;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Turns a finished dagre graph back into the layout that the renderer draws. */
final class DagreOutput {

    private static final double CLASSIC_FONT_SIZE = 16;
    private static final double FONT_SIZE = 14;
    private static final double LINE_HEIGHT = 21;

    private DagreOutput() {
    }

    /**
     * Maps a positioned graph to a layout.
     *
     * @param chart the parsed flowchart
     * @param graph the graph built from {@code chart}, with node centers, subgraph boxes and edge routes set
     * @return the layout, with bounds that have no margin
     */
    static Layout of(Flowchart chart, DagreGraph<NodeData, EdgeData> graph) {
        boolean classic = "classic".equals(chart.config().look());
        Set<String> subgraphIds = new HashSet<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            subgraphIds.add(sub.id());
        }
        List<NodeBox> nodes = new ArrayList<>();
        List<double[]> over = new ArrayList<>();
        for (FlowNode node : chart.nodes()) {
            if (!subgraphIds.contains(node.id())) {
                NodeBox box = nodeBox(node, graph.nodeAttributes(node.id()), classic, chart.config().htmlLabels());
                nodes.add(box);
                over.add(NodeSizing.overflow(node.shape(), box.width(), box.height()));
            }
        }
        return NaiveLayout.withBounds(nodes, over.toArray(double[][]::new), routes(chart, graph),
                clusters(chart, graph, classic));
    }

    private static NodeBox nodeBox(FlowNode node, NodeData data, boolean classic, boolean htmlLabels) {
        double[] size = classic
                ? ClassicNodeSizing.measure(node.shape(), node.label(), node.metadata())
                : NodeSizing.measure(node.shape(), node.label(), node.metadata(), htmlLabels);
        double height = data.height;
        // Only the classic cylinder is sized as its whole outline; the other sizes are already layout boxes.
        if (classic && node.shape() == NodeShape.CYLINDER) {
            height -= 2 * NodeSizing.overflow(node.shape(), data.width, data.height)[1];
        }
        return new NodeBox(node.id(), data.x, data.y, data.width, height, size[2], size[3]);
    }

    private static List<EdgeRoute> routes(Flowchart chart, DagreGraph<NodeData, EdgeData> graph) {
        List<EdgeRoute> routes = new ArrayList<>();
        for (int i = 0; i < chart.edges().size(); i++) {
            FlowEdge edge = chart.edges().get(i);
            EdgeData data = graph.edgeAttributes(new DagreGraph.Edge(edge.from(), edge.to(), edge.id()));
            boolean labelled = !edge.label().isEmpty();
            Point label = labelled ? data.labelPosition.orElseGet(() -> middle(data.points)) : middle(data.points);
            routes.add(new EdgeRoute(i, data.points, label, labelled ? data.labelWidth : 0,
                    labelled ? data.labelHeight : 0));
        }
        return routes;
    }

    /** Returns the point halfway along the route. */
    private static Point middle(List<Point> points) {
        double length = 0;
        for (int i = 1; i < points.size(); i++) {
            length += distance(points.get(i - 1), points.get(i));
        }
        double left = length / 2;
        for (int i = 1; i < points.size(); i++) {
            Point a = points.get(i - 1);
            Point b = points.get(i);
            double segment = distance(a, b);
            if (segment > 0 && left <= segment) {
                double t = left / segment;
                return new Point(a.x() + t * (b.x() - a.x()), a.y() + t * (b.y() - a.y()));
            }
            left -= segment;
        }
        return points.get(0);
    }

    private static double distance(Point a, Point b) {
        return Math.hypot(b.x() - a.x(), b.y() - a.y());
    }

    private static List<ClusterBox> clusters(Flowchart chart, DagreGraph<NodeData, EdgeData> graph,
            boolean classic) {
        List<ClusterBox> clusters = new ArrayList<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            NodeData data = graph.nodeAttributes(sub.id());
            String title = LabelText.parse(sub.title()).plainText();
            double titleWidth = classic
                    ? ClassicTextMetrics.width(title, CLASSIC_FONT_SIZE)
                    : TextMeasurer.width(title, FONT_SIZE);
            double titleHeight = classic ? ClassicTextMetrics.lineHeight(CLASSIC_FONT_SIZE) : LINE_HEIGHT;
            clusters.add(new ClusterBox(sub.id(), data.x - data.width / 2, data.y - data.height / 2, data.width,
                    data.height, titleWidth, titleHeight));
        }
        return clusters;
    }
}
