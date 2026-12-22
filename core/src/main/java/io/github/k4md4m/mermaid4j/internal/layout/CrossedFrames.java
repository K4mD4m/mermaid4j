// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns crossed subgraphs into blocks of the outer layout, as ELK does: the interior is laid
 * out by {@link SubgraphBlocks#crossedInterior} and the block is the frame plus a margin on every side along
 * the layer axis that has a port.
 *
 * <p>A subgraph feedback edge between members of two crossed subgraphs goes to the outer layout reversed and is
 * routed back in its own direction.
 *
 * <p>Nothing is framed, and the whole chart is left to the outer layout, when there is any other subgraph
 * feedback edge, a feedback edge would share its port line with another edge between the same frames, or a crossed subgraph is a member of another subgraph, contains a self-contained one, declares
 * a direction of its own that differs from the chart, or has a title too wide for its frame.
 *
 * @param blocks the padded blocks by subgraph id
 * @param edges the edges of the outer layout: ends inside a block moved to the block, edges within one
 *     block dropped, feedback edges between blocks reversed
 * @param offsets for every entry of {@code edges}, the cross-axis distance of the port from the block center
 *     at the source and at the target end; 0 where the end was not moved
 * @param lines the border port of each edge end inside a block, keyed {@code <edge>:from} or {@code <edge>:to}
 *     by the index of the edge in the chart
 */
record CrossedFrames(Map<String, SubgraphBlocks.Block> blocks, List<FlowEdge> edges, List<double[]> offsets,
        Map<String, Line> lines) {

    /**
     * The line on which an edge crosses a frame.
     *
     * @param block the id of the crossed subgraph
     * @param cross the cross-axis distance of the line from the start of the frame
     */
    record Line(String block, double cross) {
    }

    /** Room ELK keeps outside a frame side that has a port. */
    private static final double PORT_BORDER = 10;
    /** How much wider than its title a frame has to be. */
    private static final double TITLE_MARGIN = 8;
    private static final double TITLE_FONT_SIZE = 14;
    /** How far from its layer an edge inside a crossed frame bends, if the gap allows. */
    private static final double BEND = 30;

    /**
     * Frames the crossed subgraphs of a chart.
     *
     * @param chart the flowchart, without collapsed subgraphs
     * @param sizes {width, height, ...} of every node, by id
     * @return the blocks and the outer edges; no blocks and the chart's edges where nothing is framed
     */
    static CrossedFrames of(Flowchart chart, Map<String, double[]> sizes) {
        return frame(chart, sizes, false);
    }

    /**
     * Frames the crossed subgraphs for {@link CrossedRoot}, which also takes a subgraph feedback edge that does
     * not join two frames; otherwise like {@link #of}.
     */
    static CrossedFrames forRoot(Flowchart chart, Map<String, double[]> sizes) {
        return frame(chart, sizes, true);
    }

    private static CrossedFrames frame(Flowchart chart, Map<String, double[]> sizes, boolean anyFeedback) {
        Map<String, Boolean> crossed = SubgraphBoundaries.crossed(chart);
        if (!supported(chart, crossed, anyFeedback)) {
            return unchanged(chart);
        }
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        Map<String, double[]> drawn = drawnSizes(chart, sizes);
        Map<String, SubgraphBlocks.Block> blocks = new LinkedHashMap<>();
        Map<String, String> owner = new HashMap<>();
        Map<String, Map<Integer, Point>> ports = new HashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (!crossed.get(sub.id())) {
                continue;
            }
            SubgraphBlocks.CrossedBlock interior = SubgraphBlocks.crossedInterior(chart, sub, drawn);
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
        Map<String, Line> lines = new HashMap<>();
        boolean[] feedback = SubgraphFeedbackEdges.find(chart);
        for (int i = 0; i < chart.edges().size(); i++) {
            FlowEdge e = chart.edges().get(i);
            String from = owner.getOrDefault(e.from(), e.from());
            String to = owner.getOrDefault(e.to(), e.to());
            if (from.equals(to) && owner.containsKey(e.from())) {
                continue;
            }
            addLine(lines, i + ":from", i, from, ports, vertical);
            addLine(lines, i + ":to", i, to, ports, vertical);
            double[] offset = {offset(i, from, blocks, ports, vertical), offset(i, to, blocks, ports, vertical)};
            if (feedback[i]) {
                String source = from;
                from = to;
                to = source;
                offset = new double[] {offset[1], offset[0]};
            }
            edges.add(new FlowEdge(e.id(), from, to, e.stroke(), e.startHead(), e.endHead(), e.length(), e.label(),
                    e.metadata(), e.labelType(), e.classes(), e.styles()));
            offsets.add(offset);
        }
        if (sharesLine(feedback, lines)) {
            return unchanged(chart);
        }
        return new CrossedFrames(blocks, edges, offsets, lines);
    }

    /**
     * Whether a feedback edge would run on the port line of another edge between the same two frames, so that
     * the two edges and their labels would cover each other.
     */
    private static boolean sharesLine(boolean[] feedback, Map<String, Line> lines) {
        for (int i = 0; i < feedback.length; i++) {
            for (int j = 0; feedback[i] && j < feedback.length; j++) {
                Line out = lines.get(i + ":from");
                Line in = lines.get(i + ":to");
                Line from = lines.get(j + ":from");
                Line to = lines.get(j + ":to");
                if (i != j && out != null && in != null && from != null && to != null
                        && Set.of(out.block(), in.block()).equals(Set.of(from.block(), to.block()))
                        && (same(out, from) || same(out, to) || same(in, from) || same(in, to))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean same(Line a, Line b) {
        return a.block().equals(b.block()) && Math.abs(a.cross() - b.cross()) <= 0.5;
    }

    /** The sizes of the nodes as drawn, which ELK sees: cylinder caps reach past the layout box. */
    private static Map<String, double[]> drawnSizes(Flowchart chart, Map<String, double[]> sizes) {
        Map<String, double[]> drawn = new HashMap<>(sizes);
        for (FlowNode node : chart.nodes()) {
            double[] size = sizes.get(node.id());
            double[] over = NodeSizing.overflow(node.shape(), size[0], size[1]);
            drawn.put(node.id(), new double[] {size[0] + 2 * over[0], size[1] + 2 * over[1]});
        }
        return drawn;
    }

    private static CrossedFrames unchanged(Flowchart chart) {
        List<double[]> offsets = new ArrayList<>();
        for (int i = 0; i < chart.edges().size(); i++) {
            offsets.add(new double[2]);
        }
        return new CrossedFrames(Map.of(), chart.edges(), offsets, Map.of());
    }

    private static void addLine(Map<String, Line> lines, String key, int edge, String end,
            Map<String, Map<Integer, Point>> ports, boolean vertical) {
        Point port = ports.getOrDefault(end, Map.of()).get(edge);
        if (port != null) {
            lines.put(key, new Line(end, vertical ? port.x() : port.y()));
        }
    }

    /**
     * Routes an edge that crosses a frame or lies inside one, as ELK does: it changes to the line of the border
     * port in the gap next to its member, runs straight to 10 px outside the frame, and changes between two
     * different lines in the gap between the frames, {@value #BEND} px after the first one or in the middle of a
     * narrower gap. An edge against the chart direction is routed from its target and reversed.
     *
     * @param edge the index of the edge in the chart
     * @param chart the flowchart the frames were made from
     * @param a the start of the edge
     * @param b the end of the edge
     * @param boxes the placed node, subgraph and frame rectangles {x, y, width, height} by id
     * @return the points, or null for an edge that is not concerned, or runs against the chart direction
     *     without crossing two frames
     */
    List<Point> route(int edge, Flowchart chart, Point a, Point b, Map<String, double[]> boxes) {
        FlowEdge e = chart.edges().get(edge);
        Line out = lines.get(edge + ":from");
        Line in = lines.get(edge + ":to");
        String around = out == null && in == null ? blockAround(e) : null;
        if (out == null && in == null && around == null) {
            return null;
        }
        boolean vertical = isVertical(chart);
        int sign = sign(chart);
        // u grows in the direction of the chart, v is the cross-axis coordinate
        double ua = sign * (vertical ? a.y() : a.x());
        double ub = sign * (vertical ? b.y() : b.x());
        double va = vertical ? a.x() : a.y();
        double vb = vertical ? b.x() : b.y();
        boolean back = ub < ua;
        if (back && (out == null || in == null)) {
            return null;
        }
        double[] start = back ? new double[] {vb, ub} : new double[] {va, ua};
        double[] end = back ? new double[] {va, ua} : new double[] {vb, ub};
        List<double[]> path = new ArrayList<>();
        path.add(start);
        if (around != null) {
            if (Math.abs(va - vb) <= 0.5) {
                return null;
            }
            bend(path, va, vb, leaveAt(chart, around, e.from(), boxes, vertical ? 1 : 0, sign, ub));
        } else if (!(back ? across(path, chart, e.to(), e.from(), in, out, start, end, boxes)
                : across(path, chart, e.from(), e.to(), out, in, start, end, boxes))) {
            return null;
        }
        path.add(end);
        List<Point> points = new ArrayList<>();
        for (double[] p : path) {
            points.add(vertical ? new Point(p[0], sign * p[1]) : new Point(sign * p[1], p[0]));
        }
        if (back) {
            Collections.reverse(points);
        }
        return points;
    }

    /**
     * The box from which the label of a routed edge keeps its distance: at an end inside a frame, the frame
     * widened along the layer axis by the port margin; otherwise {@code box}.
     *
     * @param key {@code <edge>:from} or {@code <edge>:to}
     */
    double[] labelBox(String key, double[] box, Map<String, double[]> boxes, boolean vertical) {
        Line line = lines.get(key);
        if (line == null) {
            return box;
        }
        double[] grown = boxes.get(line.block()).clone();
        int main = vertical ? 1 : 0;
        grown[main] -= PORT_BORDER;
        grown[main + 2] += 2 * PORT_BORDER;
        return grown;
    }

    /**
     * Adds the bends of an edge that crosses one or two frames, from {@code a} to {@code b}, both {v, u}, the
     * ends on the nodes {@code source} and {@code target}. Returns false when the frames do not follow each other
     * in the chart direction.
     */
    private boolean across(List<double[]> path, Flowchart chart, String source, String target, Line out, Line in,
            double[] a, double[] b, Map<String, double[]> boxes) {
        int main = isVertical(chart) ? 1 : 0;
        int sign = sign(chart);
        double line = a[0];
        double gapStart = a[1];
        if (out != null) {
            double[] frame = boxes.get(out.block());
            line = frame[1 - main] + out.cross();
            gapStart = span(frame, main, sign)[1];
            double exit = gapStart + PORT_BORDER;
            bend(path, a[0], line, leaveAt(chart, out.block(), source, boxes, main, sign, exit));
            path.add(new double[] {line, exit});
        }
        double last = b[0];
        double gapEnd = b[1];
        if (in != null) {
            double[] frame = boxes.get(in.block());
            last = frame[1 - main] + in.cross();
            gapEnd = span(frame, main, sign)[0];
        }
        if (gapEnd < gapStart) {
            return false;
        }
        bend(path, line, last, Math.min((gapStart + gapEnd) / 2, gapStart + BEND));
        if (in != null) {
            double entry = gapEnd - PORT_BORDER;
            path.add(new double[] {last, entry});
            bend(path, last, b[0], enterAt(chart, in.block(), target, boxes, main, sign, entry));
        }
        return true;
    }

    private static boolean isVertical(Flowchart chart) {
        return chart.direction() == Direction.TB || chart.direction() == Direction.BT;
    }

    private static int sign(Flowchart chart) {
        return chart.direction() == Direction.BT || chart.direction() == Direction.RL ? -1 : 1;
    }

    private String blockAround(FlowEdge e) {
        for (Map.Entry<String, SubgraphBlocks.Block> block : blocks.entrySet()) {
            Map<String, double[]> rects = block.getValue().rects();
            if (!e.from().equals(e.to()) && rects.containsKey(e.from()) && rects.containsKey(e.to())) {
                return block.getKey();
            }
        }
        return null;
    }

    private static void bend(List<double[]> path, double from, double to, double at) {
        if (Math.abs(from - to) > 0.5) {
            path.add(new double[] {from, at});
            path.add(new double[] {to, at});
        }
    }

    /** {start, end} of a rectangle along u. */
    private static double[] span(double[] rect, int main, int sign) {
        double start = sign > 0 ? rect[main] : -rect[main] - rect[main + 2];
        return new double[] {start, start + rect[main + 2]};
    }

    /** Where an edge bends after the layer of {@code member}, before the next layer or {@code limit}. */
    private double leaveAt(Flowchart chart, String block, String member, Map<String, double[]> boxes, int main,
            int sign, double limit) {
        double[] own = span(boxes.get(member), main, sign);
        double end = own[1];
        double next = limit;
        for (FlowNode node : chart.nodes()) {
            if (blocks.get(block).rects().containsKey(node.id())) {
                double[] other = span(boxes.get(node.id()), main, sign);
                if (other[0] < own[1] && other[1] > own[0]) {
                    end = Math.max(end, other[1]);
                } else if (other[0] >= own[1]) {
                    next = Math.min(next, other[0]);
                }
            }
        }
        return end + Math.min(BEND, (next - end) / 2);
    }

    /** Where an edge bends before the layer of {@code member}, after the previous layer or {@code limit}. */
    private double enterAt(Flowchart chart, String block, String member, Map<String, double[]> boxes, int main,
            int sign, double limit) {
        double[] own = span(boxes.get(member), main, sign);
        double start = own[0];
        double previous = limit;
        for (FlowNode node : chart.nodes()) {
            if (blocks.get(block).rects().containsKey(node.id())) {
                double[] other = span(boxes.get(node.id()), main, sign);
                if (other[0] < own[1] && other[1] > own[0]) {
                    start = Math.min(start, other[0]);
                } else if (other[1] <= own[0]) {
                    previous = Math.max(previous, other[1]);
                }
            }
        }
        return start - Math.min(BEND, (start - previous) / 2);
    }

    private static boolean supported(Flowchart chart, Map<String, Boolean> crossed, boolean anyFeedback) {
        boolean[] feedback = SubgraphFeedbackEdges.find(chart);
        for (int i = 0; i < feedback.length; i++) {
            if (!anyFeedback && feedback[i] && !joinsFrames(chart.edges().get(i), chart, crossed)) {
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

    /** Whether the ends of the edge are direct members of two different crossed subgraphs. */
    private static boolean joinsFrames(FlowEdge e, Flowchart chart, Map<String, Boolean> crossed) {
        String from = null;
        String to = null;
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (crossed.get(sub.id())) {
                from = sub.members().contains(e.from()) ? sub.id() : from;
                to = sub.members().contains(e.to()) ? sub.id() : to;
            }
        }
        return from != null && to != null && !from.equals(to);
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
