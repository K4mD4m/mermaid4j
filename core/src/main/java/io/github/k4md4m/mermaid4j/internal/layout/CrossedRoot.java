// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.FlowNode;
import io.github.k4md4m.mermaid4j.internal.model.FlowSubgraph;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The root level of a chart with crossed subgraphs and a subgraph feedback edge or an edge ending at a subgraph:
 * the frames are layered and placed across the layers by {@link CrossedLayers}, and the edges that end at a
 * subgraph, run against the layers or skip one are routed here.
 *
 * <p>Only a chart whose root level consists of frames is taken. The caller drops the result when
 * {@link #fits} is false.
 */
final class CrossedRoot {

    /** Larger charts keep the grid layout; the dummies of long edges grow with frames times edges. */
    private static final int MAX_FRAMES = 100;
    private static final int MAX_EDGES = 500;
    /** Room between the last port on a frame side and the port of an edge leaving the subgraph itself. */
    private static final double EXIT_STEP = 12;
    private static final double PORT_MARGIN = 10;
    /** The least distance between two ports, and between a straight long edge and a frame. */
    private static final double CLEARANCE = 8;

    /** The longest stretch two edges may run on one line. */
    private static final double SHARED_STRETCH = 10;

    /** One end of an edge in layer direction: its frame, and whether it is the subgraph itself. */
    private record End(String frame, boolean whole, String key) {
    }

    /** An edge between two frames in layer direction. */
    private record Link(int edge, End up, End down, boolean reversed) {
    }

    private final Flowchart chart;
    private final Map<String, SubgraphBlocks.Block> blocks;
    private final boolean vertical;
    private final int sign;
    private final Map<Integer, Link> links = new HashMap<>();
    /** The cross-axis distance of every edge end from the start of its frame, by {@code <edge>:from|to}. */
    private final Map<String, Double> offsets = new HashMap<>();
    private final Map<Integer, Map<Integer, Double>> lines = new HashMap<>();
    private Map<String, CrossedLayers.Spot> spots;

    private CrossedRoot(Flowchart chart, Map<String, SubgraphBlocks.Block> blocks) {
        this.chart = chart;
        this.blocks = blocks;
        this.vertical = chart.direction() == Direction.TB || chart.direction() == Direction.BT;
        this.sign = chart.direction() == Direction.BT || chart.direction() == Direction.RL ? -1 : 1;
    }

    /** Whether the chart has crossed subgraphs and an edge the grid layout cannot frame them with. */
    static boolean applies(Flowchart chart) {
        if (!SubgraphBoundaries.crossed(chart).containsValue(true)) {
            return false;
        }
        for (boolean feedback : SubgraphFeedbackEdges.find(chart)) {
            if (feedback) {
                return true;
            }
        }
        Set<String> subgraphs = new HashSet<>();
        chart.subgraphs().forEach(s -> subgraphs.add(s.id()));
        return chart.edges().stream().anyMatch(e -> subgraphs.contains(e.from()) || subgraphs.contains(e.to()));
    }

    /**
     * Places the root level.
     *
     * @param full the chart with all nodes
     * @param reduced the chart with one node for every block
     * @param blocks all blocks by subgraph id
     * @param frames the crossed frames of {@link CrossedFrames#forRoot}
     * @return the placement, or null when the chart does not fit
     */
    static CrossedRoot of(Flowchart full, Flowchart reduced, Map<String, SubgraphBlocks.Block> blocks,
            CrossedFrames frames) {
        if (reduced.nodes().size() > MAX_FRAMES || full.edges().size() > MAX_EDGES
                || !reduced.nodes().stream().allMatch(n -> blocks.containsKey(n.id()))) {
            return null;
        }
        CrossedRoot root = new CrossedRoot(full, blocks);
        return root.link(frames) && root.exits() && root.placeFrames(reduced.nodes()) ? root : null;
    }

    /** Turns the edges between frames into links and takes the port of every end inside a frame. */
    private boolean link(CrossedFrames frames) {
        Map<String, String> owner = new HashMap<>();
        blocks.forEach((id, block) -> block.rects().keySet().forEach(member -> owner.put(member, id)));
        for (FlowSubgraph sub : chart.subgraphs()) {
            if (!owner.containsKey(sub.id())) {
                return false;
            }
        }
        boolean[] feedback = SubgraphFeedbackEdges.find(chart);
        for (int i = 0; i < chart.edges().size(); i++) {
            FlowEdge e = chart.edges().get(i);
            String from = owner.get(e.from());
            String to = owner.get(e.to());
            if (from == null || to == null) {
                return false;
            }
            if (from.equals(to)) {
                if (e.from().equals(from) || e.to().equals(to)) {
                    return false;
                }
                continue;
            }
            End source = new End(from, e.from().equals(from), i + ":from");
            End target = new End(to, e.to().equals(to), i + ":to");
            for (End end : List.of(source, target)) {
                CrossedFrames.Line line = frames.lines().get(end.key());
                if (!end.whole() && line == null) {
                    return false;
                }
                if (!end.whole()) {
                    offsets.put(end.key(), line.cross());
                }
            }
            links.put(i, feedback[i] ? new Link(i, target, source, true) : new Link(i, source, target, false));
        }
        return true;
    }

    /**
     * Sets the port of an edge leaving a subgraph itself: next to the last port of the members, or, on a side
     * without ports, before the leftmost member of the last layer. ELK's rule for the second case is not known;
     * in docs-101 it is 1.1 px further right.
     */
    private boolean exits() {
        Set<String> used = new HashSet<>();
        for (Link link : links.values()) {
            End end = link.up();
            if (!end.whole()) {
                continue;
            }
            if (!used.add(end.frame())) {
                return false;
            }
            double last = -1;
            for (Link other : links.values()) {
                if (!other.up().whole() && other.up().frame().equals(end.frame())) {
                    last = Math.max(last, offsets.get(other.up().key()));
                }
            }
            double port = last >= 0 ? last + EXIT_STEP : beforeLastLayer(end.frame()) - EXIT_STEP;
            if (port <= 0 || port >= size(end.frame())) {
                return false;
            }
            offsets.put(end.key(), port);
        }
        return true;
    }

    private double beforeLastLayer(String frame) {
        Map<String, double[]> rects = blocks.get(frame).rects();
        int main = vertical ? 1 : 0;
        double deepest = -Double.MAX_VALUE;
        for (FlowNode node : chart.nodes()) {
            if (rects.containsKey(node.id())) {
                deepest = Math.max(deepest, span(rects.get(node.id()))[0]);
            }
        }
        double first = Double.MAX_VALUE;
        for (FlowNode node : chart.nodes()) {
            double[] r = rects.get(node.id());
            if (r != null && span(r)[1] > deepest) {
                first = Math.min(first, r[1 - main] - rects.get(frame)[1 - main]);
            }
        }
        return first;
    }

    private double size(String frame) {
        return blocks.get(frame).rects().get(frame)[vertical ? 2 : 3];
    }

    /**
     * Places the frames twice: the ports of the edges entering a subgraph itself are spread along its side in
     * the order of the lines they come from, which the first placement gives.
     */
    private boolean placeFrames(List<FlowNode> frames) {
        Map<String, List<Link>> entries = new HashMap<>();
        for (int i = 0; i < chart.edges().size(); i++) {
            Link link = links.get(i);
            if (link != null && link.down().whole()) {
                entries.computeIfAbsent(link.down().frame(), k -> new ArrayList<>()).add(link);
            }
        }
        spread(entries);
        if (!place(frames)) {
            return false;
        }
        Map<Integer, Double> from = new HashMap<>();
        entries.values().forEach(list -> list.forEach(l -> from.put(l.edge(), lineBefore(l))));
        entries.values().forEach(list -> list.sort(Comparator.comparing(l -> from.get(l.edge()))));
        spread(entries);
        for (Link link : links.values()) {
            for (Link other : entries.getOrDefault(link.down().frame(), List.of())) {
                if (!link.down().whole()
                        && Math.abs(offsets.get(link.down().key()) - offsets.get(other.down().key())) < CLEARANCE) {
                    return false;
                }
            }
        }
        return place(frames);
    }

    private void spread(Map<String, List<Link>> entries) {
        entries.forEach((frame, list) -> {
            for (int k = 0; k < list.size(); k++) {
                offsets.put(list.get(k).down().key(),
                        PORT_MARGIN + (size(frame) - 2 * PORT_MARGIN) * (k + 1) / (list.size() + 1));
            }
        });
    }

    /** Where the edge runs in the layer before its lower end. */
    private double lineBefore(Link link) {
        int previous = spots.get(link.down().frame()).layer() - 1;
        Double line = lines.get(link.edge()).get(previous);
        return line != null ? line : spots.get(link.up().frame()).start() + offsets.get(link.up().key());
    }

    private boolean place(List<FlowNode> frames) {
        List<BrandesKoepf.Item> items = new ArrayList<>();
        for (FlowNode frame : frames) {
            items.add(BrandesKoepf.Item.node(frame.id(), size(frame.id())));
        }
        List<Link> ordered = new ArrayList<>();
        List<BrandesKoepf.Edge> edges = new ArrayList<>();
        for (int i = 0; i < chart.edges().size(); i++) {
            Link link = links.get(i);
            if (link != null) {
                ordered.add(link);
                edges.add(new BrandesKoepf.Edge(link.up().frame(), link.down().frame(),
                        offsets.get(link.up().key()), offsets.get(link.down().key())));
            }
        }
        CrossedLayers.Result result;
        try {
            result = CrossedLayers.place(items, edges);
        } catch (IllegalArgumentException cycle) {
            return false;
        }
        spots = result.items();
        for (int k = 0; k < ordered.size(); k++) {
            lines.put(ordered.get(k).edge(), result.lines().get(k));
        }
        return true;
    }

    /** The layer of every node of the reduced chart. */
    int[] ranks(Flowchart reduced) {
        return reduced.nodes().stream().mapToInt(n -> spots.get(n.id()).layer()).toArray();
    }

    /** Moves the frames to their positions across the layers. */
    void spread(Flowchart reduced, double[][] centers, double[][] sizes) {
        int cross = vertical ? 0 : 1;
        for (int i = 0; i < centers.length; i++) {
            centers[i][cross] = spots.get(reduced.nodes().get(i).id()).start() + sizes[i][cross] / 2;
        }
    }

    /** Sets the ports of the edge ends on a subgraph itself. */
    void overridePorts(Map<String, Double> ports, Map<String, double[]> boxes) {
        for (Link link : links.values()) {
            for (End end : List.of(link.up(), link.down())) {
                if (end.whole()) {
                    ports.put(end.key(), boxes.get(end.frame())[vertical ? 0 : 1] + offsets.get(end.key()));
                }
            }
        }
    }

    /**
     * Routes an edge that ends at a subgraph, runs against the layers or skips one, from its upper end down,
     * changing lines in the middle of a gap.
     *
     * @param a the start of the edge
     * @param b the end of the edge
     * @return the points, or null for any other edge
     */
    List<Point> route(int edge, Point a, Point b, Map<String, double[]> boxes) {
        Link link = links.get(edge);
        if (link == null) {
            return null;
        }
        int upper = spots.get(link.up().frame()).layer();
        int lower = spots.get(link.down().frame()).layer();
        if (!link.reversed() && !link.up().whole() && !link.down().whole() && lower == upper + 1) {
            return null;
        }
        int cross = vertical ? 0 : 1;
        double[] from = along(link.reversed() ? b : a);
        double[] to = along(link.reversed() ? a : b);
        double[] upFrame = boxes.get(link.up().frame());
        double[] downFrame = boxes.get(link.down().frame());
        List<double[]> path = new ArrayList<>();
        path.add(from);
        double line = from[0];
        if (!link.up().whole()) {
            line = upFrame[cross] + offsets.get(link.up().key());
            bend(path, from[0], line, (from[1] + span(upFrame)[1]) / 2);
        }
        double gapStart = band(upper, boxes)[1];
        boolean straight = clear(line, upper, lower, boxes);
        double shift = upFrame[cross] - spots.get(link.up().frame()).start();
        for (int layer = upper + 1; layer < lower; layer++) {
            double[] band = band(layer, boxes);
            if (!straight) {
                double next = lines.get(edge).get(layer) + shift;
                bend(path, line, next, (gapStart + band[0]) / 2);
                line = next;
            }
            gapStart = band[1];
        }
        double gapEnd = link.down().whole() ? to[1] : span(downFrame)[0];
        double last = link.down().whole() ? to[0] : downFrame[cross] + offsets.get(link.down().key());
        bend(path, line, last, (gapStart + gapEnd) / 2);
        bend(path, last, to[0], (gapEnd + to[1]) / 2);
        path.add(to);
        List<Point> points = new ArrayList<>();
        for (double[] p : path) {
            points.add(vertical ? new Point(p[0], sign * p[1]) : new Point(sign * p[1], p[0]));
        }
        if (link.reversed()) {
            Collections.reverse(points);
        }
        return points;
    }

    /** {cross, main} of a point, main growing with the layers. */
    private double[] along(Point p) {
        return vertical ? new double[] {p.x(), sign * p.y()} : new double[] {p.y(), sign * p.x()};
    }

    /** {start, end} of a rectangle along the layer axis, growing with the layers. */
    private double[] span(double[] rect) {
        int main = vertical ? 1 : 0;
        double start = sign > 0 ? rect[main] : -rect[main] - rect[main + 2];
        return new double[] {start, start + rect[main + 2]};
    }

    private double[] band(int layer, Map<String, double[]> boxes) {
        double[] band = {Double.MAX_VALUE, -Double.MAX_VALUE};
        spots.forEach((frame, spot) -> {
            if (spot.layer() == layer) {
                double[] span = span(boxes.get(frame));
                band[0] = Math.min(band[0], span[0]);
                band[1] = Math.max(band[1], span[1]);
            }
        });
        return band;
    }

    /** Whether a line passes every frame of the layers between two others. */
    private boolean clear(double line, int upper, int lower, Map<String, double[]> boxes) {
        int cross = vertical ? 0 : 1;
        return spots.entrySet().stream()
                .filter(s -> s.getValue().layer() > upper && s.getValue().layer() < lower)
                .map(s -> boxes.get(s.getKey()))
                .allMatch(r -> line < r[cross] - CLEARANCE || line > r[cross] + r[cross + 2] + CLEARANCE);
    }

    private static void bend(List<double[]> path, double from, double to, double at) {
        if (Math.abs(from - to) > 0.5) {
            path.add(new double[] {from, at});
            path.add(new double[] {to, at});
        }
    }

    /**
     * Whether no edge runs through a node or through a frame it does not belong to, no two edges cover each
     * other, and no label covers a node, another label or, for an edge between frames, a frame.
     */
    boolean fits(Layout layout) {
        List<double[]> nodes = new ArrayList<>();
        Set<String> subgraphs = new HashSet<>();
        chart.subgraphs().forEach(s -> subgraphs.add(s.id()));
        Map<String, double[]> frames = new HashMap<>();
        for (ClusterBox c : layout.clusters()) {
            if (spots.containsKey(c.id())) {
                frames.put(c.id(), new double[] {c.x(), c.y(), c.width(), c.height()});
            }
        }
        Map<String, double[]> byId = new HashMap<>();
        for (NodeBox n : layout.nodes()) {
            if (!subgraphs.contains(n.id())) {
                double[] r = {n.cx() - n.width() / 2, n.cy() - n.height() / 2, n.width(), n.height()};
                nodes.add(r);
                byId.put(n.id(), r);
            }
        }
        if (covered(layout.edges())) {
            return false;
        }
        List<double[]> labels = new ArrayList<>();
        for (EdgeRoute route : layout.edges()) {
            Link link = links.get(route.index());
            for (int i = 1; i < route.points().size(); i++) {
                Point p = route.points().get(i - 1);
                Point q = route.points().get(i);
                double[] segment = {Math.min(p.x(), q.x()), Math.min(p.y(), q.y()),
                        Math.abs(p.x() - q.x()), Math.abs(p.y() - q.y())};
                if (nodes.stream().anyMatch(n -> overlap(segment, n))) {
                    return false;
                }
                for (Map.Entry<String, double[]> frame : frames.entrySet()) {
                    boolean own = link == null || frame.getKey().equals(link.up().frame())
                            || frame.getKey().equals(link.down().frame());
                    if (!own && overlap(segment, frame.getValue())) {
                        return false;
                    }
                }
            }
            if (route.labelWidth() > 0) {
                double[] label = {route.label().x() - route.labelWidth() / 2,
                        route.label().y() - route.labelHeight() / 2, route.labelWidth(), route.labelHeight()};
                if (nodes.stream().anyMatch(n -> overlap(label, n))
                        || labels.stream().anyMatch(other -> overlap(label, other))
                        || link != null && frames.values().stream().anyMatch(f -> overlap(label, f))) {
                    return false;
                }
                labels.add(label);
            }
        }
        return true;
    }

    /**
     * Whether two edges run on one line for more than {@value #SHARED_STRETCH} px. Edges that leave or enter at
     * one point may, unless one of them is reversed.
     */
    private boolean covered(List<EdgeRoute> routes) {
        for (int i = 0; i < routes.size(); i++) {
            for (int j = 0; j < i; j++) {
                EdgeRoute a = routes.get(i);
                EdgeRoute b = routes.get(j);
                if (shared(a.points(), b.points()) > SHARED_STRETCH && !mayMerge(a, b)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean mayMerge(EdgeRoute a, EdgeRoute b) {
        for (EdgeRoute route : List.of(a, b)) {
            Link link = links.get(route.index());
            if (link != null && link.reversed()) {
                return false;
            }
        }
        return near(a.points().get(0), b.points().get(0))
                || near(a.points().get(a.points().size() - 1), b.points().get(b.points().size() - 1));
    }

    private static boolean near(Point a, Point b) {
        return Math.abs(a.x() - b.x()) < 1 && Math.abs(a.y() - b.y()) < 1;
    }

    /** The total length on which segments of two orthogonal routes lie less than 1 px apart. */
    private static double shared(List<Point> a, List<Point> b) {
        double total = 0;
        for (int i = 1; i < a.size(); i++) {
            for (int j = 1; j < b.size(); j++) {
                Point p = a.get(i - 1);
                Point q = a.get(i);
                Point r = b.get(j - 1);
                Point t = b.get(j);
                if (Math.abs(p.x() - q.x()) < 0.5 && Math.abs(r.x() - t.x()) < 0.5 && Math.abs(p.x() - r.x()) < 1) {
                    total += common(p.y(), q.y(), r.y(), t.y());
                } else if (Math.abs(p.y() - q.y()) < 0.5 && Math.abs(r.y() - t.y()) < 0.5
                        && Math.abs(p.y() - r.y()) < 1) {
                    total += common(p.x(), q.x(), r.x(), t.x());
                }
            }
        }
        return total;
    }

    /** The length two intervals, each given by its ends in any order, have in common. */
    private static double common(double a, double b, double c, double d) {
        return Math.max(0, Math.min(Math.max(a, b), Math.max(c, d)) - Math.max(Math.min(a, b), Math.min(c, d)));
    }

    /** Whether the interiors of two rectangles meet; a rectangle may be a line. Touching does not count. */
    private static boolean overlap(double[] a, double[] b) {
        double slack = 0.5;
        return a[0] + a[2] > b[0] + slack && a[0] < b[0] + b[2] - slack
                && a[1] + a[3] > b[1] + slack && a[1] < b[1] + b[3] - slack;
    }
}
