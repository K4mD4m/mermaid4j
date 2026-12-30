// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.FlowchartConfig;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The drawing area of a flowchart in diagram units: the laid-out content, grown to include the title,
 * plus the configured diagram padding on every side. SVG and PNG output share it so both have the same extent.
 *
 * @param x the left edge
 * @param y the top edge
 * @param width the width
 * @param height the height
 */
public record ViewBox(double x, double y, double width, double height) {

    /** Distance from the top of the layout to the title baseline. */
    public static final double TITLE_OFFSET = 37;
    private static final double TITLE_FONT_SIZE = 18;
    private static final double TITLE_ASCENT = 17;

    private static final double EDGE_EPSILON = 1e-6;

    /** How far the bang outline lies right of and below its box, as a fraction of the box size. */
    private static final double BANG_SHIFT = 0.02;

    private static final double[] NO_SHIFT = {0, 0};

    /** The offset of each node's outline from its centred box, by node id; nodes without one are left out. */
    private static Map<String, double[]> outlineShifts(Flowchart chart, List<NodeBox> nodes) {
        Map<String, NodeShape> shapes = new HashMap<>();
        for (FlowNode node : chart.nodes()) {
            shapes.put(node.id(), node.shape());
        }
        Map<String, double[]> shifts = new HashMap<>();
        for (NodeBox n : nodes) {
            NodeShape shape = shapes.get(n.id());
            if (shape == NodeShape.DIAMOND) {
                shifts.put(n.id(), new double[] {ShapeOutline.DIAMOND_SHIFT, 0});
            } else if (shape == NodeShape.BANG) {
                shifts.put(n.id(), new double[] {BANG_SHIFT * n.width(), BANG_SHIFT * n.height()});
            } else if (shape == NodeShape.CLOUD) {
                shifts.put(n.id(), CloudGeometry.centreOffset(n.width(), n.height()));
            } else if (shape == NodeShape.BUCKET) {
                shifts.put(n.id(), new double[] {0, BucketGeometry.drop(n.width())});
            }
        }
        return shifts;
    }

    /**
     * Returns one edge of the content. It moves only when a node with a shifted outline defines it; then it is the
     * outermost outline of all nodes, so that a centred node reaching as far is not cut.
     *
     * @param axis 0 for the horizontal edges, 1 for the vertical ones
     * @param side -1 for the left or top edge, 1 for the right or bottom edge
     */
    private static double edge(double layoutEdge, List<NodeBox> nodes, Map<String, double[]> shifts, int axis,
            int side) {
        boolean shifted = false;
        double outermost = -Double.MAX_VALUE;
        for (NodeBox n : nodes) {
            double boxEdge = axis == 0 ? n.cx() + side * n.width() / 2 : n.cy() + side * n.height() / 2;
            double[] shift = shifts.getOrDefault(n.id(), NO_SHIFT);
            outermost = Math.max(outermost, side * (boxEdge + shift[axis]));
            shifted |= shift[axis] != 0 && Math.abs(boxEdge - layoutEdge) < EDGE_EPSILON;
        }
        return shifted ? side * outermost : layoutEdge;
    }

    /**
     * Computes the view box of a laid-out flowchart.
     *
     * @param chart the parsed flowchart
     * @param layout the layout of {@code chart}
     * @return the padded view box
     */
    public static ViewBox of(Flowchart chart, Layout layout) {
        Map<String, double[]> shifts = outlineShifts(chart, layout.nodes());
        double x = edge(layout.x(), layout.nodes(), shifts, 0, -1);
        double right = edge(layout.x() + layout.width(), layout.nodes(), shifts, 0, 1);
        double y = edge(layout.y(), layout.nodes(), shifts, 1, -1);
        double bottom = edge(layout.y() + layout.height(), layout.nodes(), shifts, 1, 1);
        if (chart.title().isPresent()) {
            double tw = TextMeasurer.width(chart.title().get(), TITLE_FONT_SIZE);
            double center = x + layout.width() / 2;
            x = Math.min(x, center - tw / 2);
            right = Math.max(right, center + tw / 2);
            y = layout.y() - TITLE_OFFSET - TITLE_ASCENT;
        }
        double padding = chart.config().diagramPadding();
        // A negative padding can crop everything away, which Mermaid writes as an invalid view box.
        if (right - x + 2 * padding <= 0 || bottom - y + 2 * padding <= 0) {
            padding = FlowchartConfig.defaults().diagramPadding();
        }
        return new ViewBox(x - padding, y - padding, (right - x) + 2 * padding, (bottom - y) + 2 * padding);
    }
}
