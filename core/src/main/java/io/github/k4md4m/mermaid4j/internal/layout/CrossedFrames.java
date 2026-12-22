// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns crossed subgraphs into blocks of the outer layout, as ELK does: the interior is laid
 * out by {@link SubgraphBlocks#crossedInterior} and the block is the frame plus a margin on every side along
 * the layer axis that has a port.
 *
 * <p>Nothing is framed, and the whole chart is left to the outer layout, when an edge is a subgraph feedback
 * edge, or a crossed subgraph is a member of another subgraph, contains a self-contained one, declares a
 * direction of its own that differs from the chart, or has a title too wide for its frame.
 *
 * @param blocks the padded blocks by subgraph id
 * @param edges the edges of the outer layout: ends inside a block moved to the block, edges within one
 *     block dropped
 * @param offsets for every entry of {@code edges}, the cross-axis distance of the port from the block center
 *     at the source and at the target end; 0 where the end was not moved
 */
record CrossedFrames(Map<String, SubgraphBlocks.Block> blocks, List<FlowEdge> edges, List<double[]> offsets) {

    /** Room ELK keeps outside a frame side that has a port. */
    private static final double PORT_BORDER = 10;
    /** How much wider than its title a frame has to be. */
    private static final double TITLE_MARGIN = 8;
    private static final double TITLE_FONT_SIZE = 14;

    /**
     * Frames the crossed subgraphs of a chart.
     *
     * @param chart the flowchart, without collapsed subgraphs
     * @param sizes {width, height, ...} of every node, by id
     * @return the blocks and the outer edges; no blocks and the chart's edges where nothing is framed
     */
    static CrossedFrames of(Flowchart chart, Map<String, double[]> sizes) {
        Map<String, Boolean> crossed = SubgraphBoundaries.crossed(chart);
        if (!supported(chart, crossed)) {
            return unchanged(chart);
        }
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        Map<String, SubgraphBlocks.Block> blocks = new LinkedHashMap<>();
        Map<String, String> owner = new HashMap<>();
        Map<String, Map<Integer, Point>> ports = new HashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (!crossed.get(sub.id())) {
                continue;
            }
            SubgraphBlocks.CrossedBlock interior = SubgraphBlocks.crossedInterior(chart, sub, sizes);
            if (titleWidth(sub) + TITLE_MARGIN > interior.block().rects().get(sub.id())[2]) {
                return unchanged(chart);
            }
            blocks.put(sub.id(), padded(interior, vertical));
            ports.put(sub.id(), interior.ports());
            for (String id : interior.block().rects().keySet()) {
                owner.put(id, sub.id());
            }
        }
        if (blocks.isEmpty()) {
            return unchanged(chart);
        }
        List<FlowEdge> edges = new ArrayList<>();
        List<double[]> offsets = new ArrayList<>();
        for (int i = 0; i < chart.edges().size(); i++) {
            FlowEdge e = chart.edges().get(i);
            String from = owner.getOrDefault(e.from(), e.from());
            String to = owner.getOrDefault(e.to(), e.to());
            if (from.equals(to) && owner.containsKey(e.from())) {
                continue;
            }
            edges.add(new FlowEdge(e.id(), from, to, e.stroke(), e.startHead(), e.endHead(), e.length(), e.label(),
                    e.metadata(), e.labelType(), e.classes()));
            offsets.add(new double[] {offset(i, from, blocks, ports, vertical),
                    offset(i, to, blocks, ports, vertical)});
        }
        return new CrossedFrames(blocks, edges, offsets);
    }

    private static CrossedFrames unchanged(Flowchart chart) {
        List<double[]> offsets = new ArrayList<>();
        for (int i = 0; i < chart.edges().size(); i++) {
            offsets.add(new double[2]);
        }
        return new CrossedFrames(Map.of(), chart.edges(), offsets);
    }

    private static boolean supported(Flowchart chart, Map<String, Boolean> crossed) {
        for (boolean feedback : SubgraphFeedbackEdges.find(chart)) {
            if (feedback) {
                return false;
            }
        }
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (!crossed.get(sub.id())) {
                continue;
            }
            if (isMember(sub.id(), chart)) {
                return false;
            }
            if (sub.direction().isPresent() && sub.direction().get() != chart.direction()) {
                return false;
            }
            for (String member : sub.members()) {
                if (!crossed.getOrDefault(member, true)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isMember(String id, Flowchart chart) {
        for (FlowSubgraph parent : chart.subgraphs()) {
            if (parent.members().contains(id)) {
                return true;
            }
        }
        return false;
    }

    private static double titleWidth(FlowSubgraph sub) {
        return TextMeasurer.width(LabelText.parse(sub.title()).plainText(), TITLE_FONT_SIZE);
    }

    /** The interior with the port margins added; the frame and its members move inside the larger box. */
    private static SubgraphBlocks.Block padded(SubgraphBlocks.CrossedBlock interior, boolean vertical) {
        double low = 0;
        double high = 0;
        for (Point port : interior.ports().values()) {
            if ((vertical ? port.y() : port.x()) == 0) {
                low = PORT_BORDER;
            } else {
                high = PORT_BORDER;
            }
        }
        double dx = vertical ? 0 : low;
        double dy = vertical ? low : 0;
        Map<String, double[]> rects = new LinkedHashMap<>();
        for (Map.Entry<String, double[]> e : interior.block().rects().entrySet()) {
            double[] r = e.getValue();
            rects.put(e.getKey(), new double[] {r[0] + dx, r[1] + dy, r[2], r[3]});
        }
        double extra = low + high;
        return new SubgraphBlocks.Block(interior.block().width() + (vertical ? 0 : extra),
                interior.block().height() + (vertical ? extra : 0), rects);
    }

    private static double offset(int edge, String end, Map<String, SubgraphBlocks.Block> blocks,
            Map<String, Map<Integer, Point>> ports, boolean vertical) {
        Point port = ports.getOrDefault(end, Map.of()).get(edge);
        if (port == null) {
            return 0;
        }
        SubgraphBlocks.Block block = blocks.get(end);
        return vertical ? port.x() - block.width() / 2 : port.y() - block.height() / 2;
    }
}
