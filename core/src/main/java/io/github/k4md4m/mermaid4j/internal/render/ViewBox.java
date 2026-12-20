// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.layout.Layout;
import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.HashSet;
import java.util.Set;

/**
 * The drawing area of a flowchart in diagram units: the laid-out content, grown to include the title,
 * plus the padding Mermaid adds on every side. SVG and PNG output share it so both have the same extent.
 *
 * @param x the left edge
 * @param y the top edge
 * @param width the width
 * @param height the height
 */
public record ViewBox(double x, double y, double width, double height) {

    /** Padding around the content, on every side. */
    static final double PADDING = 8;
    /** Distance from the top of the layout to the title baseline. */
    public static final double TITLE_OFFSET = 37;
    private static final double TITLE_FONT_SIZE = 18;
    private static final double TITLE_ASCENT = 17;

    private static final double EDGE_EPSILON = 1e-6;

    private static Set<String> diamondIds(Flowchart chart) {
        Set<String> ids = new HashSet<>();
        for (FlowNode node : chart.nodes()) {
            if (node.shape() == NodeShape.DIAMOND) {
                ids.add(node.id());
            }
        }
        return ids;
    }

    /**
     * Computes the view box of a laid-out flowchart.
     *
     * @param chart the parsed flowchart
     * @param layout the layout of {@code chart}
     * @return the padded view box
     */
    public static ViewBox of(Flowchart chart, Layout layout) {
        double x = layout.x();
        double y = layout.y();
        double right = x + layout.width();
        Set<String> diamonds = diamondIds(chart);
        for (NodeBox n : layout.nodes()) {
            if (diamonds.contains(n.id())) {
                // The outline is shifted right, so a diamond at an edge moves that edge of the drawing.
                if (Math.abs(n.cx() - n.width() / 2 - layout.x()) < EDGE_EPSILON) {
                    x += ShapeOutline.DIAMOND_SHIFT;
                }
                if (Math.abs(n.cx() + n.width() / 2 - (layout.x() + layout.width())) < EDGE_EPSILON) {
                    right += ShapeOutline.DIAMOND_SHIFT;
                }
            }
        }
        double bottom = y + layout.height();
        if (chart.title().isPresent()) {
            double tw = TextMeasurer.width(chart.title().get(), TITLE_FONT_SIZE);
            double center = x + layout.width() / 2;
            x = Math.min(x, center - tw / 2);
            right = Math.max(right, center + tw / 2);
            y = layout.y() - TITLE_OFFSET - TITLE_ASCENT;
        }
        return new ViewBox(x - PADDING, y - PADDING, (right - x) + 2 * PADDING, (bottom - y) + 2 * PADDING);
    }
}
