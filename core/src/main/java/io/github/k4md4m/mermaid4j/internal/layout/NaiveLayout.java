// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.ArrowHead;
import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.text.LabelText;
import io.github.k4md4m.mermaid4j.internal.text.MarkdownRows;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * The layout of a flowchart. A chart that asks for the dagre layout gets it, when {@link DagreLayout} takes it.
 * Any other chart gets a simple grid layout: nodes are ranked by the longest path along the edges, each rank is one row
 * (or column) of nodes, and edges are straight lines between box borders. It does not try to
 * reduce crossings or to keep subgraph members together.
 */
public final class NaiveLayout {

    private static final double SPACING = 40;
    private static final double ORIGIN = 12;
    /** How far before the origin content may start by rounding alone. */
    private static final double ORIGIN_EPSILON = 1e-6;
    private static final double CLUSTER_PADDING = 8;
    private static final int CENTER_PASSES = 10;
    private static final double LINE_HEIGHT = 21;
    private static final double FONT_SIZE = 14;
    private static final double EDGE_LABEL_WRAP = 200;
    private static final double SVG_LABEL_PADDING = 4;
    /** The free space between the line of a self-loop and the node, or the loop or label inside it. */
    private static final double LOOP_OFFSET = 20;
    private static final double LOOP_LABEL_GAP = 4;
    /** The part of a node side, both ends together, that the ends of its self-loops stay out of. */
    private static final double LOOP_MARGINS = 24;
    private static final double PORT_MARGIN = 10;
    /** Mermaid leaves a side with fewer arrowheads alone, however close they are. */
    private static final int FEWEST_ARROWHEADS_TO_SPREAD = 3;
    private static final double NODE_WRAP = 120;
    private static final double COLLAPSED_MIN_WIDTH = 80;
    private static final double COLLAPSED_SEPARATOR_GAP = 8;
    private static final double COLLAPSED_INDICATOR_ROW = 20;

    private NaiveLayout() {
    }

    /**
     * Tells whether {@link #layout} sizes the nodes of a flowchart by the classic rules: the chart asks for the
     * classic look and the dagre layout takes it.
     *
     * @param source the parsed flowchart
     * @return whether the node boxes follow the classic look
     */
    public static boolean classicSized(Flowchart source) {
        return "classic".equals(source.config().look()) && "dagre".equals(source.config().layout())
                && !source.nodes().isEmpty() && DagreInput.of(source).isPresent();
    }

    /**
     * Lays out a flowchart.
     *
     * @param source the parsed flowchart
     * @return the placed nodes, edges and subgraphs; the content starts at 12, 12
     */
    public static Layout layout(Flowchart source) {
        if ("dagre".equals(source.config().layout())) {
            Optional<Layout> dagre = DagreLayout.of(source);
            if (dagre.isPresent()) {
                return dagre.get();
            }
        }
        Set<String> collapsedIds = new HashSet<>();
        Flowchart full = collapse(source, collapsedIds);
        Map<String, double[]> sizeById = new HashMap<>();
        Map<String, FlowSubgraph> parents = parents(full);
        for (FlowNode node : full.nodes()) {
            sizeById.put(node.id(), collapsedIds.contains(node.id()) ? collapsedSize(node.label())
                    : NodeSizing.acrossFlow(node.shape(), NodeSizing.measure(node.shape(), node.label(),
                            node.metadata(), source.config().htmlLabels(), node.labelType()), flowAround(node.id(), parents, full)));
        }
        Map<String, SubgraphBlocks.Block> blocks = SubgraphBlocks.build(full, sizeById);
        CrossedFrames frames = CrossedFrames.of(full, sizeById);
        if (frames.blocks().isEmpty() && CrossedRoot.applies(full)) {
            Layout rooted = rooted(full, sizeById, blocks);
            if (rooted != null) {
                return fromOrigin(OutlineEnds.apply(rooted, full));
            }
        }
        blocks.putAll(frames.blocks());
        Flowchart chart = reduce(full, blocks, sizeById, frames.edges());
        return fromOrigin(OutlineEnds.apply(arrange(full, chart, sizeById, blocks, frames, null), full));
    }

    /**
     * The layout moved so that it does not start before the origin. The nodes and frames are placed at the origin
     * before the edges are routed, so an edge label or a self-loop can reach past it. An axis that starts at or
     * after the origin stays as it is.
     */
    private static Layout fromOrigin(Layout layout) {
        double dx = layout.x() < ORIGIN - ORIGIN_EPSILON ? ORIGIN - layout.x() : 0;
        double dy = layout.y() < ORIGIN - ORIGIN_EPSILON ? ORIGIN - layout.y() : 0;
        if (dx == 0 && dy == 0) {
            return layout;
        }
        List<NodeBox> nodes = new ArrayList<>();
        for (NodeBox n : layout.nodes()) {
            nodes.add(new NodeBox(n.id(), n.cx() + dx, n.cy() + dy, n.width(), n.height(), n.labelWidth(),
                    n.labelHeight()));
        }
        List<EdgeRoute> routes = new ArrayList<>();
        for (EdgeRoute r : layout.edges()) {
            List<Point> points = new ArrayList<>();
            for (Point p : r.points()) {
                points.add(new Point(p.x() + dx, p.y() + dy));
            }
            Point label = new Point(r.label().x() + dx, r.label().y() + dy);
            routes.add(new EdgeRoute(r.index(), points, label, r.labelWidth(), r.labelHeight()));
        }
        List<ClusterBox> clusters = new ArrayList<>();
        for (ClusterBox c : layout.clusters()) {
            clusters.add(new ClusterBox(c.id(), c.x() + dx, c.y() + dy, c.width(), c.height(), c.titleWidth(),
                    c.titleHeight()));
        }
        return new Layout(nodes, routes, clusters, layout.x() + dx, layout.y() + dy, layout.width(),
                layout.height());
    }

    private static Map<String, FlowSubgraph> parents(Flowchart chart) {
        Map<String, FlowSubgraph> parents = new HashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            for (String member : sub.members()) {
                parents.putIfAbsent(member, sub);
            }
        }
        return parents;
    }

    /**
     * The direction Mermaid draws a node for: that of its nearest subgraph with a direction of its own, else the
     * chart's. It holds even where the layout cannot follow the direction of the subgraph.
     */
    private static Direction flowAround(String id, Map<String, FlowSubgraph> parents, Flowchart chart) {
        // subgraphs with repeated ids can contain each other
        Set<String> seen = new HashSet<>();
        for (FlowSubgraph sub = parents.get(id); sub != null && seen.add(sub.id()); sub = parents.get(sub.id())) {
            if (sub.direction().isPresent()) {
                return sub.direction().get();
            }
        }
        return chart.direction();
    }

    /** The layout with the root level placed by {@link CrossedRoot}, or null when the chart does not fit it. */
    private static Layout rooted(Flowchart full, Map<String, double[]> sizes,
            Map<String, SubgraphBlocks.Block> selfContained) {
        CrossedFrames frames = CrossedFrames.forRoot(full, sizes);
        if (frames.blocks().isEmpty()) {
            return null;
        }
        Map<String, SubgraphBlocks.Block> blocks = new LinkedHashMap<>(selfContained);
        blocks.putAll(frames.blocks());
        Map<String, double[]> sizeById = new HashMap<>(sizes);
        Flowchart chart = reduce(full, blocks, sizeById, frames.edges());
        CrossedRoot root = CrossedRoot.of(full, chart, blocks, frames);
        if (root == null) {
            return null;
        }
        Layout layout = arrange(full, chart, sizeById, blocks, frames, root);
        return root.fits(layout) ? layout : null;
    }

    private static Layout arrange(Flowchart full, Flowchart chart, Map<String, double[]> sizeById,
            Map<String, SubgraphBlocks.Block> blocks, CrossedFrames frames, CrossedRoot root) {
        List<FlowNode> nodes = chart.nodes();
        int n = nodes.size();
        Map<String, Integer> index = new HashMap<>();
        double[][] sizes = new double[n][];
        for (int i = 0; i < n; i++) {
            index.put(nodes.get(i).id(), i);
            sizes[i] = sizeById.get(nodes.get(i).id());
        }
        int[] rank = root == null ? ranks(chart, index) : root.ranks(chart);
        // a CrossedRoot places only blocks, so it reserves nothing for loops
        Map<String, double[]> room = root == null ? loopRoom(full, index.keySet()) : Map.of();
        LabelRows rows = LabelRows.of(full, root == null ? index : Map.of(), rank);
        rows.reserve(room, sizeById);
        LongEdgeLayout lanes = root == null ? LongEdgeLayout.of(chart, rank, sizeById, room,
                full.subgraphs().isEmpty()) : null;
        double[] gaps = labelGaps(chart, index, rank);
        // how far before the next rank the labels of each gap sit
        double[] depth = Arrays.stream(gaps).map(gap -> gap / 2).toArray();
        boolean[] open = new boolean[gaps.length];
        for (int r = 0; r < gaps.length; r++) {
            // the edges of a CrossedRoot are not sorted into channels
            open[r] = root == null && gaps[r] == SPACING;
        }
        Map<String, double[]> byId =
                placeAll(chart, index, rank, sizes, room, blocks, gaps, frames.offsets(), root, lanes);
        Channels channels = channels(full, index, rank, open, ports(full, byId, lanes), byId, lanes);
        boolean widened = false;
        for (int r = 0; r < gaps.length; r++) {
            if (channels.slots()[r] == 0) {
                continue;
            }
            double needed = ChannelRouter.gap(channels.slots()[r]);
            // in a gap with a label the slots stay above the label, so their room is added to it
            double wide = open[r] ? Math.max(gaps[r], needed) : gaps[r] + needed - SPACING;
            if (wide > gaps[r]) {
                gaps[r] = wide;
                widened = true;
            }
        }
        if (widened) {
            // cross-axis positions and slots do not depend on the gaps; only the rank ends move
            byId = placeAll(chart, index, rank, sizes, room, blocks, gaps, frames.offsets(), root, lanes);
            channels = channels(full, index, rank, open, ports(full, byId, lanes), byId, lanes);
        }
        List<NodeBox> boxes = new ArrayList<>();
        for (FlowNode node : full.nodes()) {
            double[] r = byId.get(node.id());
            double[] s = sizeById.get(node.id());
            boxes.add(new NodeBox(node.id(), r[0] + r[2] / 2, r[1] + r[3] / 2, s[0], s[1], s[2], s[3]));
        }
        // edges are routed on the frames of the layout, which are pulled in only afterwards
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        boolean reversed = chart.direction() == Direction.BT || chart.direction() == Direction.RL;
        double[] ends = rankEnds(index, rank, byId, vertical ? 1 : 0, reversed, gaps.length);
        double[] labelRows = new double[gaps.length];
        for (int r = 0; r < gaps.length; r++) {
            labelRows[r] = ends[r] + (reversed ? -1 : 1) * (gaps[r] - depth[r]);
        }
        List<EdgeRoute> routes = routes(full, byId, blocks, frames, channels, root, lanes, rows, ends, labelRows);
        List<ClusterBox> clusterBoxes = new ArrayList<>();
        for (FlowSubgraph sub : full.subgraphs()) {
            double[] r = byId.get(sub.id());
            double titleWidth = TextMeasurer.width(LabelText.parse(sub.title()).plainText(), FONT_SIZE);
            if (frames.blocks().containsKey(sub.id())) {
                r = pulledIn(full, sub, byId, routes, titleWidth);
            }
            clusterBoxes.add(new ClusterBox(sub.id(), r[0], r[1], r[2], r[3], titleWidth, LINE_HEIGHT));
        }
        return withBounds(boxes, routes, clusterBoxes);
    }

    /**
     * The frame of a crossed subgraph pulled in to its members, the edges between them and the ends of the edges
     * attached to the subgraph itself. The lines of the edges that cross the frame do not hold it open.
     */
    private static double[] pulledIn(Flowchart chart, FlowSubgraph sub, Map<String, double[]> boxes,
            List<EdgeRoute> routes, double titleWidth) {
        List<double[]> members = new ArrayList<>();
        for (String member : sub.members()) {
            double[] r = boxes.get(member);
            members.add(new double[] {center(r, 0), center(r, 1), r[2], r[3]});
        }
        List<Point> points = new ArrayList<>();
        for (EdgeRoute route : routes) {
            FlowEdge e = chart.edges().get(route.index());
            if (sub.members().contains(e.from()) && sub.members().contains(e.to())) {
                points.addAll(route.points());
            } else if (e.from().equals(sub.id())) {
                points.add(route.points().get(0));
            } else if (e.to().equals(sub.id())) {
                points.add(route.points().get(route.points().size() - 1));
            }
        }
        return GroupFrames.pullIn(boxes.get(sub.id()), members, points, titleWidth + CLUSTER_PADDING);
    }

    /** How many self-loops each node has, by id; nodes without one are absent. */
    private static Map<String, Integer> loopCounts(Flowchart chart) {
        Map<String, Integer> counts = new HashMap<>();
        for (FlowEdge e : chart.edges()) {
            if (e.from().equals(e.to())) {
                counts.merge(e.from(), 1, Integer::sum);
            }
        }
        return counts;
    }

    /**
     * The room to keep free {before, after} each placed node, across the direction. Self-loops take room
     * before their node, labels included. Loops of subgraph members get none: the frames are not laid out
     * around them.
     */
    private static Map<String, double[]> loopRoom(Flowchart chart, Set<String> placed) {
        Set<String> members = new HashSet<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            members.addAll(sub.members());
        }
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        Map<String, double[]> room = new HashMap<>();
        for (FlowEdge e : chart.edges()) {
            if (e.from().equals(e.to()) && placed.contains(e.from()) && !members.contains(e.from())) {
                double[] free = room.computeIfAbsent(e.from(), id -> new double[2]);
                free[0] = loopReach(free[0], rankLabelSize(e, chart.config().htmlLabels())[vertical ? 0 : 1]);
            }
        }
        return room;
    }

    /**
     * How far a self-loop and its label reach from the node side.
     *
     * @param inner how far the loops it goes around reach
     * @param label the size of its label across the direction, 0 without a label
     */
    private static double loopReach(double inner, double label) {
        return inner + LOOP_OFFSET + (label > 0 ? LOOP_LABEL_GAP + label : 0);
    }

    /** Places the nodes with the given gaps, then the subgraphs and blocks, and moves the content to the origin. */
    private static Map<String, double[]> placeAll(Flowchart chart, Map<String, Integer> index, int[] rank,
            double[][] sizes, Map<String, double[]> room, Map<String, SubgraphBlocks.Block> blocks, double[] gaps,
            List<double[]> offsets, CrossedRoot root, LongEdgeLayout lanes) {
        List<FlowNode> nodes = chart.nodes();
        double[][] centers = place(chart, index, rank, sizes, room, gaps);
        if (lanes != null) {
            lanes.spread(chart, centers, sizes);
        } else if (root == null) {
            centerLoneNodes(chart, index, rank, centers, offsets);
        } else {
            root.spread(chart, centers, sizes);
        }
        Map<String, double[]> rects = new HashMap<>();
        List<double[]> clusterRects = clusters(chart, index, centers, sizes, rects);
        if (lanes != null) {
            clusterRects.add(lanes.leftmost());
        }
        double[] shift = shift(centers, sizes, reachBefore(chart, room), clusterRects);

        Map<String, double[]> byId = new HashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            double[] r = rects.get(sub.id());
            byId.put(sub.id(), new double[] {r[0] + shift[0], r[1] + shift[1], r[2], r[3]});
        }
        for (int i = 0; i < nodes.size(); i++) {
            double cx = centers[i][0] + shift[0];
            double cy = centers[i][1] + shift[1];
            byId.put(nodes.get(i).id(), new double[] {cx - sizes[i][0] / 2, cy - sizes[i][1] / 2, sizes[i][0], sizes[i][1]});
        }
        for (Map.Entry<String, SubgraphBlocks.Block> block : blocks.entrySet()) {
            double[] origin = byId.get(block.getKey());
            for (Map.Entry<String, double[]> e : block.getValue().rects().entrySet()) {
                double[] r = e.getValue();
                byId.put(e.getKey(), new double[] {origin[0] + r[0], origin[1] + r[1], r[2], r[3]});
            }
        }
        return byId;
    }

    /**
     * Replaces every block by one rectangle node of the frame size and drops what it contains; the node takes
     * the id of the subgraph, so edges that end at the subgraph still find it.
     */
    private static Flowchart reduce(Flowchart chart, Map<String, SubgraphBlocks.Block> blocks,
            Map<String, double[]> sizeById, List<FlowEdge> edges) {
        if (blocks.isEmpty()) {
            return chart;
        }
        Set<String> hidden = new HashSet<>();
        for (SubgraphBlocks.Block block : blocks.values()) {
            hidden.addAll(block.rects().keySet());
        }
        List<FlowNode> nodes = new ArrayList<>();
        for (FlowNode node : chart.nodes()) {
            if (!hidden.contains(node.id())) {
                nodes.add(node);
            }
        }
        List<FlowSubgraph> kept = new ArrayList<>();
        List<FlowNode> blockNodes = new ArrayList<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (blocks.containsKey(sub.id())) {
                // Mermaid's flowDb.getData emits subgraph nodes from the last declared to the first.
                blockNodes.add(0, new FlowNode(sub.id(), NodeShape.RECT, sub.title()));
                SubgraphBlocks.Block block = blocks.get(sub.id());
                sizeById.put(sub.id(), new double[] {block.width(), block.height(), 0, 0});
            } else if (!hidden.contains(sub.id())) {
                kept.add(sub);
            }
        }
        nodes.addAll(blockNodes);
        return new Flowchart(chart.direction(), chart.title(), chart.config(), nodes, edges, kept,
                chart.classDefs());
    }

    /**
     * Replaces every collapsed subgraph by a single rectangle node with the subgraph title, and drops its
     * members and the subgraphs nested in it. Edges are kept: those with a dropped end are skipped later.
     * The ids of the collapsed subgraphs are added to {@code collapsedIds}.
     */
    private static Flowchart collapse(Flowchart chart, Set<String> collapsedIds) {
        Map<String, FlowSubgraph> subs = new HashMap<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            subs.put(sub.id(), sub);
        }
        Set<String> hidden = new HashSet<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (sub.collapsed()) {
                collapsedIds.add(sub.id());
                hide(sub, subs, hidden);
            }
        }
        if (collapsedIds.isEmpty()) {
            return chart;
        }
        List<FlowNode> nodes = new ArrayList<>();
        Set<String> placed = new HashSet<>();
        for (FlowNode node : chart.nodes()) {
            if (collapsedIds.contains(node.id()) && !hidden.contains(node.id())) {
                nodes.add(collapsedNode(subs.get(node.id())));
                placed.add(node.id());
            } else if (!hidden.contains(node.id())) {
                nodes.add(node);
            }
        }
        for (String id : collapsedIds) {
            if (!hidden.contains(id) && !placed.contains(id)) {
                nodes.add(collapsedNode(subs.get(id)));
            }
        }
        List<FlowSubgraph> kept = new ArrayList<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (!collapsedIds.contains(sub.id()) && !hidden.contains(sub.id())) {
                kept.add(sub);
            }
        }
        return new Flowchart(chart.direction(), chart.title(), chart.config(), nodes, chart.edges(), kept,
                chart.classDefs());
    }

    /** Marks all members of a collapsed subgraph, at any depth, as hidden. */
    private static void hide(FlowSubgraph sub, Map<String, FlowSubgraph> subs, Set<String> hidden) {
        for (String member : sub.members()) {
            if (hidden.add(member) && subs.containsKey(member)) {
                hide(subs.get(member), subs, hidden);
            }
        }
    }

    private static FlowNode collapsedNode(FlowSubgraph sub) {
        return new FlowNode(sub.id(), NodeShape.RECT, sub.title());
    }

    /**
     * Size of a collapsed group, from Mermaid's {@code collapsedGroup} shape: the title plus the separator gap
     * and the indicator row, padded by 8 on every side, and at least 80 wide.
     *
     * @return {width, height, labelWidth, labelHeight}
     */
    private static double[] collapsedSize(String title) {
        List<String> lines = TextMeasurer.lines(LabelText.parse(title).plainText(), NODE_WRAP, FONT_SIZE);
        double lw = 0;
        for (String line : lines) {
            lw = Math.max(lw, TextMeasurer.width(line, FONT_SIZE));
        }
        if (lines.size() > TextMeasurer.lines(LabelText.parse(title).plainText(), Double.MAX_VALUE, FONT_SIZE).size()) {
            lw = Math.max(lw, NODE_WRAP);
        }
        double lh = lines.size() * LINE_HEIGHT;
        return new double[] {Math.max(lw + 2 * CLUSTER_PADDING, COLLAPSED_MIN_WIDTH),
            lh + COLLAPSED_SEPARATOR_GAP + COLLAPSED_INDICATOR_ROW + 2 * CLUSTER_PADDING, lw, lh};
    }

    /** Assigns each node the length of the longest path that reaches it; edges closing a cycle are ignored. */
    private static int[] ranks(Flowchart chart, Map<String, Integer> index) {
        int n = chart.nodes().size();
        List<int[]> edges = new ArrayList<>();
        for (FlowEdge e : chart.edges()) {
            Integer from = index.get(e.from());
            Integer to = index.get(e.to());
            if (from != null && to != null) {
                edges.add(new int[] {from, to});
            }
        }
        List<List<Integer>> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(new ArrayList<>());
        }
        for (int k = 0; k < edges.size(); k++) {
            out.get(edges.get(k)[0]).add(k);
        }
        boolean[] back = new boolean[edges.size()];
        int[] order = depthFirst(n, edges, out, back);
        int[] rank = new int[n];
        for (int p = n - 1; p >= 0; p--) {
            int u = order[p];
            for (int k : out.get(u)) {
                if (!back[k]) {
                    int v = edges.get(k)[1];
                    rank[v] = Math.max(rank[v], rank[u] + 1);
                }
            }
        }
        return rank;
    }

    /** Iterative depth-first search; returns the nodes in post-order and marks the back edges. */
    private static int[] depthFirst(int n, List<int[]> edges, List<List<Integer>> out, boolean[] back) {
        int[] state = new int[n];
        int[] next = new int[n];
        int[] post = new int[n];
        int count = 0;
        int[] stack = new int[n];
        for (int root = 0; root < n; root++) {
            if (state[root] != 0) {
                continue;
            }
            int top = 0;
            stack[top++] = root;
            state[root] = 1;
            while (top > 0) {
                int u = stack[top - 1];
                if (next[u] < out.get(u).size()) {
                    int k = out.get(u).get(next[u]++);
                    int v = edges.get(k)[1];
                    if (state[v] == 1) {
                        back[k] = true;
                    } else if (state[v] == 0) {
                        state[v] = 1;
                        stack[top++] = v;
                    }
                } else {
                    state[u] = 2;
                    post[count++] = u;
                    top--;
                }
            }
        }
        // post holds post-order; the caller walks it backwards to get a topological order
        return post;
    }

    /**
     * Returns the gap after each rank. Mermaid puts every labelled edge into a label rank between its
     * two node ranks, so such a gap is the spacing, the widest label along the main axis, and the
     * spacing again; a gap without labels stays at the spacing. A multi-rank edge puts its label in
     * the middle gap.
     */
    private static double[] labelGaps(Flowchart chart, Map<String, Integer> index, int[] rank) {
        int ranks = 0;
        for (int r : rank) {
            ranks = Math.max(ranks, r + 1);
        }
        double[] gaps = new double[Math.max(ranks, 1)];
        Arrays.fill(gaps, SPACING);
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        double[] label = new double[ranks];
        for (FlowEdge e : chart.edges()) {
            Integer from = index.get(e.from());
            Integer to = index.get(e.to());
            if (from == null || to == null || e.label().isEmpty()) {
                continue;
            }
            int lo = Math.min(rank[from], rank[to]);
            int hi = Math.max(rank[from], rank[to]);
            if (hi == lo) {
                continue;
            }
            double[] size = rankLabelSize(e, chart.config().htmlLabels());
            int gap = lo + CrossedLayers.labelGap(hi - lo);
            label[gap] = Math.max(label[gap], size[vertical ? 1 : 0]);
        }
        for (int r = 0; r < ranks; r++) {
            if (label[r] > 0) {
                gaps[r] = SPACING + label[r] + SPACING;
            }
        }
        return gaps;
    }

    /**
     * The routing of the edges between adjacent ranks.
     *
     * @param slots per gap, the number of slots; 0 when nothing is routed there
     * @param tracks the track of every routed edge, by edge index
     */
    private record Channels(int[] slots, Map<Integer, Track> tracks) {
    }

    /**
     * Where an edge runs in its gap: the channel and the main-axis coordinate of the end of the source rank.
     *
     * @param channel the slots and the optional cut
     * @param origin the end of the source rank along the main axis
     * @param sign 1 when the main axis grows from source to target, otherwise -1
     */
    record Track(ChannelRouter.Channel channel, double origin, int sign) {

        /** The first slot of a gap, for an edge that got no channel. */
        static Track first(int edge, double origin, int sign) {
            return new Track(new ChannelRouter.Channel(edge, 0, Double.NaN, 0), origin, sign);
        }

        double at(int slot) {
            return origin + sign * ChannelRouter.offset(slot);
        }
    }

    /**
     * Routes the unlabelled edges between adjacent ranks, and the parts of the edges placed by
     * {@link LongEdgeLayout}, gap by gap. Other edges that skip ranks, run backwards, loop, end in a subgraph
     * or lie in a gap that holds a label keep a single jog behind the source box. Beside labelled lanes the
     * edges between adjacent ranks are routed in gaps with labels too, above the labels.
     */
    private static Channels channels(Flowchart chart, Map<String, Integer> index, int[] rank, boolean[] open,
            Map<String, Double> ports, Map<String, double[]> boxes, LongEdgeLayout lanes) {
        List<List<ChannelRouter.Segment>> byGap = new ArrayList<>();
        for (int r = 0; r < open.length; r++) {
            byGap.add(new ArrayList<>());
        }
        boolean labelledLanes = lanes != null && lanes.labelled();
        for (int i = 0; i < chart.edges().size(); i++) {
            FlowEdge edge = chart.edges().get(i);
            Integer from = index.get(edge.from());
            Integer to = index.get(edge.to());
            Double fp = ports.get(i + ":from");
            Double tp = ports.get(i + ":to");
            if (from != null && to != null && rank[to] == rank[from] + 1
                    && (labelledLanes || open[rank[from]] && edge.label().isEmpty()) && fp != null && tp != null) {
                byGap.get(rank[from]).add(new ChannelRouter.Segment(i, fp, tp));
            }
        }
        if (lanes != null) {
            lanes.addSegments(byGap, ports, boxes);
        }
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        boolean reversed = chart.direction() == Direction.BT || chart.direction() == Direction.RL;
        double[] origin = rankEnds(index, rank, boxes, vertical ? 1 : 0, reversed, open.length);
        int[] slots = new int[open.length];
        Map<Integer, Track> tracks = new HashMap<>();
        for (int r = 0; r < open.length; r++) {
            ChannelRouter.Plan plan = ChannelRouter.route(byGap.get(r));
            slots[r] = plan.slots();
            for (ChannelRouter.Channel channel : plan.channels()) {
                tracks.put(channel.edge(), new Track(channel, origin[r], reversed ? -1 : 1));
            }
            // a part of a long edge that got no channel still bends in the gap, never diagonally
            for (ChannelRouter.Segment s : byGap.get(r)) {
                if (s.edge() >= chart.edges().size()) {
                    tracks.putIfAbsent(s.edge(), Track.first(s.edge(), origin[r], reversed ? -1 : 1));
                }
            }
        }
        // beside long edges a rank can reach past the source box, so short edges jog from the rank end too
        for (int i = 0; lanes != null && i < chart.edges().size(); i++) {
            Integer from = index.get(chart.edges().get(i).from());
            Integer to = index.get(chart.edges().get(i).to());
            if (from != null && to != null && Math.abs(rank[to] - rank[from]) == 1) {
                int gap = Math.min(rank[from], rank[to]);
                tracks.putIfAbsent(i, Track.first(i, origin[gap], reversed ? -1 : 1));
            }
        }
        return new Channels(slots, tracks);
    }

    /** Per rank, the main-axis coordinate where its nodes end towards the next rank. */
    private static double[] rankEnds(Map<String, Integer> index, int[] rank,
            Map<String, double[]> boxes, int main, boolean reversed, int ranks) {
        double[] ends = new double[ranks];
        Arrays.fill(ends, reversed ? Double.MAX_VALUE : -Double.MAX_VALUE);
        for (Map.Entry<String, Integer> node : index.entrySet()) {
            double[] box = boxes.get(node.getKey());
            int r = rank[node.getValue()];
            ends[r] = reversed ? Math.min(ends[r], box[main]) : Math.max(ends[r], box[main] + box[main + 2]);
        }
        return ends;
    }

    /**
     * Moves a node that is alone in its rank to the mean cross-axis position of its neighbours, as ELK does,
     * instead of leaving it in the middle of the widest rank. An edge that ends inside a block counts from its
     * port, given by {@code offsets}, not from the block center. With ports the neighbours depend on each
     * other's moves, so the pass repeats until the nodes settle.
     */
    private static void centerLoneNodes(Flowchart chart, Map<String, Integer> index, int[] rank,
            double[][] centers, List<double[]> offsets) {
        int passes = offsets.stream().anyMatch(o -> o[0] != 0 || o[1] != 0) ? CENTER_PASSES : 1;
        boolean moved = true;
        for (int pass = 0; pass < passes && moved; pass++) {
            moved = centerPass(chart, index, rank, centers, offsets);
        }
    }

    /** One pass over the lone nodes; returns whether any of them moved. */
    private static boolean centerPass(Flowchart chart, Map<String, Integer> index, int[] rank,
            double[][] centers, List<double[]> offsets) {
        boolean moved = false;
        int cross = chart.direction() == Direction.TB || chart.direction() == Direction.BT ? 0 : 1;
        int[] count = new int[centers.length + 1];
        for (int r : rank) {
            count[r]++;
        }
        for (int i = 0; i < centers.length; i++) {
            if (count[rank[i]] != 1) {
                continue;
            }
            double sum = 0;
            int neighbours = 0;
            for (int k = 0; k < chart.edges().size(); k++) {
                FlowEdge e = chart.edges().get(k);
                Integer from = index.get(e.from());
                Integer to = index.get(e.to());
                if (from == null || to == null || from.equals(to) || (from != i && to != i)) {
                    continue;
                }
                int own = from == i ? 0 : 1;
                sum += centers[from == i ? to : from][cross] + offsets.get(k)[1 - own] - offsets.get(k)[own];
                neighbours++;
            }
            if (neighbours > 0) {
                moved |= Math.abs(centers[i][cross] - sum / neighbours) > 0.01;
                centers[i][cross] = sum / neighbours;
            }
        }
        return moved;
    }

    /**
     * Places the nodes on a grid, one rank per row (top-bottom) or column (left-right). The room of a node
     * widens its place in the rank.
     */
    private static double[][] place(Flowchart chart, Map<String, Integer> index, int[] rank, double[][] sizes,
            Map<String, double[]> room, double[] gaps) {
        int n = sizes.length;
        int[] in = new int[n];
        int[] out = new int[n];
        for (FlowEdge e : chart.edges()) {
            Integer from = index.get(e.from());
            Integer to = index.get(e.to());
            if (from != null && to != null && !from.equals(to)) {
                out[from]++;
                in[to]++;
            }
        }
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        int ranks = 0;
        for (int r : rank) {
            ranks = Math.max(ranks, r + 1);
        }
        double[] bandSize = new double[ranks];
        double[] bandSpan = new double[ranks];
        double[] before = new double[n];
        double[] after = new double[n];
        for (int i = 0; i < n; i++) {
            double[] free = room.getOrDefault(chart.nodes().get(i).id(), new double[2]);
            before[i] = free[0];
            after[i] = free[1];
            double main = sizes[i][vertical ? 1 : 0];
            double cross = sizes[i][vertical ? 0 : 1] + before[i] + after[i];
            bandSize[rank[i]] = Math.max(bandSize[rank[i]], main);
            bandSpan[rank[i]] += (bandSpan[rank[i]] > 0 ? SPACING : 0) + cross;
        }
        double widest = 0;
        double total = 0;
        double[] bandStart = new double[ranks];
        for (int r = 0; r < ranks; r++) {
            widest = Math.max(widest, bandSpan[r]);
            bandStart[r] = total;
            total += bandSize[r] + (r + 1 < ranks ? gaps[r] : 0);
        }
        double[] cursor = new double[ranks];
        double[][] centers = new double[n][];
        boolean reversed = chart.direction() == Direction.BT || chart.direction() == Direction.RL;
        for (int i = 0; i < n; i++) {
            int r = rank[i];
            double cross = sizes[i][vertical ? 0 : 1];
            double start = (widest - bandSpan[r]) / 2 + cursor[r];
            cursor[r] += before[i] + cross + after[i] + SPACING;
            // ELK offsets a node along the layer axis by out / (in + out), so sources hug the band start
            double ratio = in[i] + out[i] == 0 ? 0.5 : (double) out[i] / (in[i] + out[i]);
            double main = bandStart[r] + (bandSize[r] - sizes[i][vertical ? 1 : 0]) * ratio
                    + sizes[i][vertical ? 1 : 0] / 2;
            main = reversed ? total - main : main;
            double across = start + before[i] + cross / 2;
            centers[i] = vertical ? new double[] {across, main} : new double[] {main, across};
        }
        return centers;
    }

    /** Computes subgraph rectangles {x, y, width, height, titleWidth} in the order of the subgraph list. */
    private static List<double[]> clusters(Flowchart chart, Map<String, Integer> index, double[][] centers,
            double[][] sizes, Map<String, double[]> rects) {
        List<double[]> result = new ArrayList<>();
        for (FlowSubgraph sub : chart.subgraphs()) {
            double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
            for (String member : sub.members()) {
                Integer i = index.get(member);
                double[] r = i != null
                        ? new double[] {centers[i][0] - sizes[i][0] / 2, centers[i][1] - sizes[i][1] / 2, sizes[i][0], sizes[i][1]}
                        : rects.get(member);
                if (r != null) {
                    box[0] = Math.min(box[0], r[0]);
                    box[1] = Math.min(box[1], r[1]);
                    box[2] = Math.max(box[2], r[0] + r[2]);
                    box[3] = Math.max(box[3], r[1] + r[3]);
                }
            }
            if (box[0] == Double.MAX_VALUE) {
                box = new double[] {0, 0, 0, 0};
            }
            double titleWidth = TextMeasurer.width(LabelText.parse(sub.title()).plainText(), FONT_SIZE);
            double width = Math.max(box[2] - box[0] + 2 * CLUSTER_PADDING, titleWidth + 2 * CLUSTER_PADDING);
            double x = (box[0] + box[2]) / 2 - width / 2;
            double y = box[1] - CLUSTER_PADDING - LINE_HEIGHT;
            double height = box[3] - box[1] + 2 * CLUSTER_PADDING + LINE_HEIGHT;
            double[] rect = {x, y, width, height, titleWidth};
            rects.put(sub.id(), rect);
            result.add(rect);
        }
        return result;
    }

    /** Per node, how far its room reaches before its box: {horizontal, vertical}. */
    private static double[][] reachBefore(Flowchart chart, Map<String, double[]> room) {
        int cross = chart.direction() == Direction.TB || chart.direction() == Direction.BT ? 0 : 1;
        double[][] reach = new double[chart.nodes().size()][2];
        for (int i = 0; i < reach.length; i++) {
            reach[i][cross] = room.getOrDefault(chart.nodes().get(i).id(), new double[2])[0];
        }
        return reach;
    }

    /** Returns the translation that moves the top-left of the content to the origin. */
    private static double[] shift(double[][] centers, double[][] sizes, double[][] reach, List<double[]> clusters) {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        for (int i = 0; i < centers.length; i++) {
            minX = Math.min(minX, centers[i][0] - sizes[i][0] / 2 - reach[i][0]);
            minY = Math.min(minY, centers[i][1] - sizes[i][1] / 2 - reach[i][1]);
        }
        for (double[] c : clusters) {
            minX = Math.min(minX, c[0]);
            minY = Math.min(minY, c[1]);
        }
        if (minX == Double.MAX_VALUE) {
            return new double[] {0, 0};
        }
        return new double[] {ORIGIN - minX, ORIGIN - minY};
    }

    private static List<EdgeRoute> routes(Flowchart chart, Map<String, double[]> boxes,
            Map<String, SubgraphBlocks.Block> blocks, CrossedFrames frames, Channels channels, CrossedRoot root,
            LongEdgeLayout lanes, LabelRows rows, double[] rankEnds, double[] labelRows) {
        Map<String, Double> ports = ports(chart, boxes, lanes);
        if (root != null) {
            root.overridePorts(ports, boxes);
        }
        Map<Integer, LabelRows.Lane> labelLanes = rows.lanes(ports, boxes, rankEnds);
        Map<String, NodeShape> shapes = new HashMap<>();
        for (FlowNode node : chart.nodes()) {
            shapes.put(node.id(), node.shape());
        }
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        List<EdgeRoute> routes = new ArrayList<>();
        List<Integer> atPort = new ArrayList<>();
        Map<String, Integer> loops = loopCounts(chart);
        Map<String, Integer> drawnLoops = new HashMap<>();
        Map<String, Double> loopReaches = new HashMap<>();
        for (int i = 0; i < chart.edges().size(); i++) {
            FlowEdge edge = chart.edges().get(i);
            double[] from = boxes.get(edge.from());
            double[] to = boxes.get(edge.to());
            if (from == null || to == null) {
                continue;
            }
            List<Point> points;
            boolean ported = false;
            boolean framed = false;
            LabelRows.Lane lane = labelLanes.get(i);
            double[] label = rankLabelSize(edge, chart.config().htmlLabels());
            Point beside = null;
            if (edge.from().equals(edge.to())) {
                int inside = drawnLoops.merge(edge.from(), 1, Integer::sum) - 1;
                double inner = loopReaches.getOrDefault(edge.from(), 0.0);
                double across = label[vertical ? 0 : 1];
                points = loop(from, vertical, inside, loops.get(edge.from()), inner + LOOP_OFFSET);
                loopReaches.put(edge.from(), loopReach(inner, across));
                if (across > 0) {
                    // Mermaid ends the label just before the line of its loop
                    double near = from[vertical ? 0 : 1];
                    beside = onAxes(near - inner - LOOP_OFFSET - LOOP_LABEL_GAP - across / 2,
                            center(from, vertical ? 1 : 0), vertical);
                }
            } else {
                Double fp = ports.get(i + ":from");
                Double tp = ports.get(i + ":to");
                ported = fp != null || tp != null;
                points = ported
                        ? ported(from, to, fp, tp, vertical, shapes.get(edge.from()), shapes.get(edge.to()),
                                channels.tracks().get(i))
                        : straight(from, to);
                List<Point> crossing = null;
                if (ported && lane == null) {
                    Point start = points.get(0);
                    Point end = points.get(points.size() - 1);
                    crossing = root == null ? null : root.route(i, start, end, boxes);
                    if (crossing == null) {
                        crossing = frames.route(i, chart, start, end, boxes);
                    }
                    if (crossing == null && lanes != null) {
                        crossing = lanes.route(i, start, end, channels.tracks(), boxes);
                    }
                }
                if (crossing != null) {
                    points = crossing;
                    framed = true;
                }
                if (lane != null) {
                    points = lane.route(points.get(0), points.get(points.size() - 1));
                }
            }
            Point a = points.get(0);
            Point b = points.get(points.size() - 1);
            Point mid = new Point((a.x() + b.x()) / 2, (a.y() + b.y()) / 2);
            if (ported) {
                // Mermaid centres the label across the gap on the main axis, at the target end's cross coordinate.
                mid = vertical ? new Point(b.x(), mid.y()) : new Point(mid.x(), b.y());
            }
            Point onLane = lanes == null ? null : lanes.label(i, labelRows, ports, boxes);
            if (onLane != null) {
                mid = onRoute(points, vertical, onLane);
            } else if (ported && lane == null && !edge.label().isEmpty() && !insideBlock(edge, blocks)) {
                double[] source = framed ? frames.labelBox(i + ":from", from, boxes, vertical) : from;
                double[] target = framed ? frames.labelBox(i + ":to", to, boxes, vertical) : to;
                mid = labelNearTarget(source, target, vertical, mid, label);
                if (!framed) {
                    atPort.add(routes.size());
                }
            }
            if (framed && !edge.label().isEmpty()) {
                mid = onRoute(points, vertical, mid);
            }
            if (lane != null) {
                mid = lane.label();
            }
            if (beside != null) {
                mid = beside;
            } else if (!vertical && !edge.label().isEmpty()) {
                // Mermaid's ELK layout of horizontal flows places the label box 0.5 px above the edge line.
                mid = new Point(mid.x(), mid.y() - 0.5);
            }
            routes.add(new EdgeRoute(i, points, mid, label[0], label[1]));
        }
        List<double[]> nodes = chart.nodes().stream().map(node -> boxes.get(node.id())).toList();
        return SharedTargetLabels.spread(routes, atPort, nodes, vertical);
    }

    /** Whether both ends of the edge lie in one block, whose layer gap holds the label exactly. */
    private static boolean insideBlock(FlowEdge edge, Map<String, SubgraphBlocks.Block> blocks) {
        for (SubgraphBlocks.Block block : blocks.values()) {
            if (block.rects().containsKey(edge.from()) && block.rects().containsKey(edge.to())) {
                return true;
            }
        }
        return false;
    }

    /** Moves a label position along the cross axis onto the part of the route that passes its main coordinate. */
    private static Point onRoute(List<Point> points, boolean vertical, Point mid) {
        double at = vertical ? mid.y() : mid.x();
        for (int i = 1; i < points.size(); i++) {
            Point p = points.get(i - 1);
            Point q = points.get(i);
            double from = vertical ? p.y() : p.x();
            double to = vertical ? q.y() : q.x();
            if (from != to && at >= Math.min(from, to) && at <= Math.max(from, to)) {
                return onAxes(vertical ? p.x() : p.y(), at, vertical);
            }
        }
        return mid;
    }

    /**
     * Keeps the label one spacing away from the target rank. In a gap that is exactly as tall as the label plus
     * both spacings this is the middle of the gap; in a wider gap Mermaid leaves the extra room before the label.
     */
    private static Point labelNearTarget(double[] from, double[] to, boolean vertical, Point mid, double[] label) {
        int main = vertical ? 1 : 0;
        boolean forward = center(to, main) > center(from, main);
        double edge = forward ? to[main] : to[main] + to[main + 2];
        double half = label[vertical ? 1 : 0] / 2;
        double pos = forward ? edge - SPACING - half : edge + SPACING + half;
        return vertical ? new Point(mid.x(), pos) : new Point(pos, mid.y());
    }

    /**
     * Spreads the edges that leave or enter the same side of a node evenly along that side, like Mermaid's ports;
     * on a {@link #crowded} node they use the whole side.
     * Returns the cross-axis coordinate of each edge end, keyed {@code <edge>:from} or {@code <edge>:to}; edges
     * between nodes of the same rank and self-loops get no entry.
     */
    private static Map<String, Double> ports(Flowchart chart, Map<String, double[]> boxes, LongEdgeLayout lanes) {
        boolean vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        int main = vertical ? 1 : 0;
        int cross = 1 - main;
        Map<String, List<double[]>> sides = new HashMap<>();
        for (int i = 0; i < chart.edges().size(); i++) {
            FlowEdge edge = chart.edges().get(i);
            double[] from = boxes.get(edge.from());
            double[] to = boxes.get(edge.to());
            if (from == null || to == null || edge.from().equals(edge.to())) {
                continue;
            }
            double delta = to[main] + to[main + 2] / 2 - from[main] - from[main + 2] / 2;
            if (Math.abs(delta) < 1e-6) {
                continue;
            }
            String sign = delta > 0 ? "+" : "-";
            String other = delta > 0 ? "-" : "+";
            sides.computeIfAbsent(edge.from() + sign, k -> new ArrayList<>())
                    .add(new double[] {i, 0, to[cross] + to[cross + 2] / 2});
            sides.computeIfAbsent(edge.to() + other, k -> new ArrayList<>())
                    .add(new double[] {i, 1, from[cross] + from[cross + 2] / 2});
        }
        Set<String> crowded = crowded(chart, id -> boxes.get(id)[cross + 2]);
        Map<String, Double> ports = new HashMap<>();
        for (Map.Entry<String, List<double[]>> side : sides.entrySet()) {
            List<double[]> ends = side.getValue();
            ends.sort((x, y) -> Double.compare(x[2], y[2]));
            String id = side.getKey().substring(0, side.getKey().length() - 1);
            double[] box = boxes.get(id);
            int n = ends.size();
            for (int k = 0; k < n; k++) {
                double pos = box[cross] + portOffset(box[cross + 2], k, n, crowded.contains(id));
                ports.put((int) ends.get(k)[0] + (ends.get(k)[1] == 0 ? ":from" : ":to"), pos);
            }
        }
        if (lanes != null) {
            lanes.overridePorts(ports, boxes);
        }
        return ports;
    }

    /**
     * The distance of port {@code k} of {@code n} from the start of a node side. A crowded node gives its outer
     * ports the corners of the side; a single port stays in the middle either way.
     */
    static double portOffset(double side, int k, int n, boolean crowded) {
        double room = side - 2 * PORT_MARGIN;
        return PORT_MARGIN + (crowded && n > 1 ? room * k / (n - 1) : room * (k + 1) / (n + 1));
    }

    /**
     * The nodes whose arrowheads would overlap, as Mermaid picks them: the edges into a node, or those out of
     * it, carry at least three markers and their ports would be closer than the widest of those. Every edge end
     * takes a port, with a marker or without.
     *
     * @param side the length of the node side the edges meet, by node id
     */
    static Set<String> crowded(Flowchart chart, ToDoubleFunction<String> side) {
        Map<String, Ends> entering = new HashMap<>();
        Map<String, Ends> leaving = new HashMap<>();
        for (FlowEdge edge : chart.edges()) {
            if (edge.from().equals(edge.to())) {
                continue;
            }
            // the looks and animations without marker margins draw smaller markers
            boolean margin = "neo".equals(chart.config().look()) && !edge.animated(chart.classDefs());
            entering.computeIfAbsent(edge.to(), id -> new Ends()).add(markerExtent(edge.endHead(), false, margin));
            leaving.computeIfAbsent(edge.from(), id -> new Ends()).add(markerExtent(edge.startHead(), true, margin));
        }
        Set<String> crowded = new HashSet<>();
        for (FlowNode node : chart.nodes()) {
            for (Ends ends : Arrays.asList(entering.get(node.id()), leaving.get(node.id()))) {
                if (ends != null && ends.arrowheads >= FEWEST_ARROWHEADS_TO_SPREAD
                        && (side.applyAsDouble(node.id()) - 2 * PORT_MARGIN) / (ends.ports + 1) < ends.extent) {
                    crowded.add(node.id());
                }
            }
        }
        return crowded;
    }

    /** The edge ends on one side of a node. */
    private static final class Ends {

        private int ports;
        private int arrowheads;
        /** The widest marker among the arrowheads. */
        private double extent;

        private void add(double marker) {
            ports++;
            if (marker > 0) {
                arrowheads++;
                extent = Math.max(extent, marker);
            }
        }
    }

    /**
     * How far a marker reaches across its edge, 0 for none. The neo look draws its markers with a margin, and
     * there the one at the start of a path has a scale of its own.
     */
    private static double markerExtent(ArrowHead head, boolean start, boolean margin) {
        return switch (head) {
            case NONE -> 0;
            case POINT -> !margin ? 8 : start ? 14 : 12.8;
            case CIRCLE -> margin ? 14 : 11;
            case CROSS -> margin ? 12 : 11;
        };
    }

    /**
     * A straight edge whose ends sit at the given cross-axis ports; a null port falls back to the box border.
     * Diamond ends are on the outline already here; {@link OutlineEnds#apply} moves the other shapes on the
     * finished layout.
     */
    private static List<Point> ported(double[] from, double[] to, Double fp, Double tp, boolean vertical,
            NodeShape fromShape, NodeShape toShape, Track track) {
        int main = vertical ? 1 : 0;
        boolean forward = to[main] + to[main + 2] / 2 > from[main] + from[main + 2] / 2;
        double fm = forward ? from[main] + from[main + 2] : from[main];
        double tm = forward ? to[main] : to[main] + to[main + 2];
        if (fromShape == NodeShape.DIAMOND && fp != null) {
            fm = OutlineEnds.main(fromShape, from, main, fp, forward);
        }
        if (toShape == NodeShape.DIAMOND && tp != null) {
            tm = OutlineEnds.main(toShape, to, main, tp, !forward);
        }
        Point a = fp == null ? null : vertical ? new Point(fp, fm) : new Point(fm, fp);
        Point b = tp == null ? null : vertical ? new Point(tp, tm) : new Point(tm, tp);
        if (a == null) {
            a = border(from, b.x() - center(from, 0), b.y() - center(from, 1));
        }
        if (b == null) {
            b = border(to, a.x() - center(to, 0), a.y() - center(to, 1));
        }
        double aCross = vertical ? a.x() : a.y();
        double bCross = vertical ? b.x() : b.y();
        if (Math.abs(aCross - bCross) <= 0.5) {
            return List.of(a, b);
        }
        // ELK routes orthogonally: leave straight, change the cross coordinate in a channel, arrive straight.
        if (track != null) {
            return channelPath(a, b, vertical, track);
        }
        double edge = forward ? from[main] + from[main + 2] : from[main];
        double bm = vertical ? b.y() : b.x();
        double jog = ChannelRouter.offset(0);
        double m = forward ? Math.min(edge + jog, bm) : Math.max(edge - jog, bm);
        return vertical
                ? List.of(a, new Point(a.x(), m), new Point(b.x(), m), b)
                : List.of(a, new Point(m, a.y()), new Point(m, b.y()), b);
    }

    /** The bend points of an edge in its channel: along the first slot, optionally across a cut, along the last. */
    static List<Point> channelPath(Point a, Point b, boolean vertical, Track track) {
        ChannelRouter.Channel channel = track.channel();
        double aCross = vertical ? a.x() : a.y();
        double bCross = vertical ? b.x() : b.y();
        double first = track.at(channel.slot());
        double last = track.at(channel.lastSlot());
        List<Point> points = new ArrayList<>();
        points.add(a);
        points.add(onAxes(aCross, first, vertical));
        if (channel.isSplit()) {
            points.add(onAxes(channel.split(), first, vertical));
            points.add(onAxes(channel.split(), last, vertical));
        }
        points.add(onAxes(bCross, last, vertical));
        points.add(b);
        return points;
    }

    static Point onAxes(double cross, double main, boolean vertical) {
        return vertical ? new Point(cross, main) : new Point(main, cross);
    }

    private static double center(double[] box, int axis) {
        return box[axis] + box[axis + 2] / 2;
    }

    /**
     * The extent an edge label takes in a rank gap. An SVG label sits on a background rectangle that is
     * 4 px wider than the text.
     */
    static double[] rankLabelSize(FlowEdge edge, boolean htmlLabels) {
        double[] size = labelSize(edge);
        if (!htmlLabels && size[0] > 0) {
            size[0] += SVG_LABEL_PADDING;
        }
        if (htmlLabels && size[0] > 0) {
            size[0] = htmlLabelWidth(edge, size[0], size[1], LINE_HEIGHT);
        }
        return size;
    }

    /** An HTML edge label that wraps fills its wrapping width, as Mermaid sizes its box. */
    static double htmlLabelWidth(FlowEdge edge, double widest, double height, double lineHeight) {
        String text = LabelText.parse(edge.label()).displayText();
        int unwrapped = edge.labelType() == LabelType.MARKDOWN
                ? MarkdownRows.split(text, true, Double.MAX_VALUE, FONT_SIZE).size()
                : TextMeasurer.lines(text, Double.MAX_VALUE, FONT_SIZE).size();
        return height > unwrapped * lineHeight ? Math.max(widest, EDGE_LABEL_WRAP) : widest;
    }

    private static double[] labelSize(FlowEdge edge) {
        if (edge.label().isEmpty()) {
            return new double[] {0, 0};
        }
        double width = 0;
        List<String> lines = new ArrayList<>();
        if (edge.labelType() == LabelType.MARKDOWN) {
            String text = LabelText.parse(edge.label()).displayText();
            for (List<MarkdownRows.Word> row : MarkdownRows.split(text, true, EDGE_LABEL_WRAP, FONT_SIZE)) {
                StringBuilder line = new StringBuilder();
                row.forEach(word -> line.append(word.text()));
                lines.add(line.toString());
            }
        } else {
            lines = TextMeasurer.lines(LabelText.parse(edge.label()).displayText(), EDGE_LABEL_WRAP, FONT_SIZE);
        }
        for (String line : lines) {
            width = Math.max(width, TextMeasurer.width(line, FONT_SIZE));
        }
        return new double[] {width, lines.size() * LINE_HEIGHT};
    }

    private static List<Point> straight(double[] from, double[] to) {
        double fx = from[0] + from[2] / 2;
        double fy = from[1] + from[3] / 2;
        double tx = to[0] + to[2] / 2;
        double ty = to[1] + to[3] / 2;
        return List.of(border(from, tx - fx, ty - fy), border(to, fx - tx, fy - ty));
    }

    /** The point where a ray from the center of the box in the given direction leaves the box. */
    private static Point border(double[] box, double dx, double dy) {
        double cx = box[0] + box[2] / 2;
        double cy = box[1] + box[3] / 2;
        if (dx == 0 && dy == 0) {
            return new Point(cx + box[2] / 2, cy);
        }
        double sx = dx == 0 ? Double.POSITIVE_INFINITY : box[2] / 2 / Math.abs(dx);
        double sy = dy == 0 ? Double.POSITIVE_INFINITY : box[3] / 2 / Math.abs(dy);
        double s = Math.min(sx, sy);
        return new Point(cx + dx * s, cy + dy * s);
    }

    /**
     * A self-loop on the left side of the box when the chart runs top-bottom, on the top side when it runs
     * left-right, as Mermaid draws it. The ends of all loops of the node are spread evenly over the side, and
     * each loop goes around the ones declared before it and their labels.
     *
     * @param inside how many loops of the node this one goes around
     * @param count how many loops the node has
     * @param reach how far the line of this loop lies from the node side
     */
    private static List<Point> loop(double[] box, boolean vertical, int inside, int count, double reach) {
        int cross = vertical ? 0 : 1;
        int main = 1 - cross;
        double side = box[main + 2];
        // a side too short for the margins is used in full
        double span = side > LOOP_MARGINS ? side - LOOP_MARGINS : side;
        double half = (inside + 0.5) * span / (2 * count + 1);
        double near = box[cross];
        double far = near - reach;
        double first = center(box, main) - half;
        double second = center(box, main) + half;
        return List.of(onAxes(near, first, vertical), onAxes(far, first, vertical),
                onAxes(far, second, vertical), onAxes(near, second, vertical));
    }

    static Layout withBounds(List<NodeBox> nodes, List<EdgeRoute> routes, List<ClusterBox> clusters) {
        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (NodeBox b : nodes) {
            grow(box, b.cx() - b.width() / 2, b.cy() - b.height() / 2, b.width(), b.height());
        }
        for (ClusterBox c : clusters) {
            grow(box, c.x(), c.y(), c.width(), c.height());
        }
        for (EdgeRoute r : routes) {
            for (Point p : r.points()) {
                grow(box, p.x(), p.y(), 0, 0);
            }
            if (r.labelWidth() > 0) {
                grow(box, r.label().x() - r.labelWidth() / 2, r.label().y() - r.labelHeight() / 2, r.labelWidth(),
                        r.labelHeight());
            }
        }
        if (box[0] == Double.MAX_VALUE) {
            box = new double[] {ORIGIN, ORIGIN, ORIGIN, ORIGIN};
        }
        return new Layout(nodes, routes, clusters, box[0], box[1], box[2] - box[0], box[3] - box[1]);
    }

    private static void grow(double[] box, double x, double y, double width, double height) {
        box[0] = Math.min(box[0], x);
        box[1] = Math.min(box[1], y);
        box[2] = Math.max(box[2], x + width);
        box[3] = Math.max(box[3], y + height);
    }
}
