// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Places a chart with {@link CrossedLayers}, on the ranks of the caller as layers, so nodes sit under their neighbours.
 * An edge that skips a rank gets a lane through every rank it passes, so it runs around the nodes there. Its
 * label sits on that lane, in the gap reserved for it; in the rank below that gap the lane is as wide as the label.
 * Used for charts without subgraphs, and for reduced charts with such an edge.
 */
final class LongEdgeLayout {

    /** The most lane cells; the input is untrusted and the placement work grows with them. */
    static final int MAX_DUMMIES = 10_000;

    /**
     * An edge turned to run from the lower rank to the higher one.
     *
     * @param key the segment key of its first gap, when it skips a rank
     * @param labelWidth the cross-axis size of its label, 0 without one
     */
    private record Link(int edge, String upper, String lower, int span, boolean reversed, int key,
            double labelWidth) {
    }

    private final int cross;
    private final Map<String, double[]> sizes;
    /** The room kept free {before, after} a node, across the direction, by id. */
    private Map<String, double[]> room;
    private final List<Link> links;
    private final Map<String, Integer> rankOf;
    private final Map<Integer, Integer> longLinks = new LinkedHashMap<>();
    /** The links whose label this class places, by edge: the long ones and the short back edges. */
    private final Map<Integer, Integer> labelLinks = new HashMap<>();
    private final boolean labelled;
    /** Per link, the port offsets from the start of the upper and of the lower box, without their room. */
    private final double[][] offsets;
    /** The nodes whose ports use the whole side. */
    private final Set<String> crowded;
    private CrossedLayers.Result placed;

    private LongEdgeLayout(Flowchart chart, Map<String, double[]> sizes, Map<String, double[]> room,
            List<Link> links, Map<String, Integer> rankOf, boolean spread) {
        this.rankOf = rankOf;
        cross = crossAxis(chart);
        this.sizes = sizes;
        this.room = room;
        this.links = links;
        offsets = new double[links.size()][2];
        crowded = spread ? NaiveLayout.crowded(chart, id -> sizes.get(id)[cross]) : Set.of();
        Map<String, List<Integer>> bottoms = new HashMap<>();
        Map<String, List<Integer>> tops = new HashMap<>();
        for (int k = 0; k < links.size(); k++) {
            Link link = links.get(k);
            bottoms.computeIfAbsent(link.upper(), id -> new ArrayList<>()).add(k);
            tops.computeIfAbsent(link.lower(), id -> new ArrayList<>()).add(k);
            if (link.span() > 1) {
                longLinks.put(link.edge(), k);
            }
            if (link.labelWidth() > 0 && (link.span() > 1 || link.reversed())) {
                labelLinks.put(link.edge(), k);
            }
        }
        labelled = links.stream().anyMatch(link -> link.span() > 1 && link.labelWidth() > 0);
        // first with ports in edge order, then with each side sorted by where its edges go
        for (int pass = 0; pass < 2; pass++) {
            if (pass > 0) {
                bottoms.values().forEach(side -> side.sort(Comparator.comparingDouble(k -> neighbor(k, 0))));
                tops.values().forEach(side -> side.sort(Comparator.comparingDouble(k -> neighbor(k, 1))));
            }
            assign(bottoms, 0);
            assign(tops, 1);
            if (labelled) {
                this.room = withShortLabels(room);
            }
            place(chart);
        }
    }

    /**
     * The placement, or null when the chart has subgraphs or too many lane cells, or when the full chart has
     * subgraphs and a long edge is labelled; without a long edge, also null when {@code flat} is false or no
     * edge joins two ranks.
     *
     * @param chart the reduced chart, whose subgraph blocks are nodes
     * @param room the room kept free {before, after} a node across the direction, by id
     * @param flat whether the full chart has no subgraphs
     */
    static LongEdgeLayout of(Flowchart chart, int[] rank, Map<String, double[]> sizes, Map<String, double[]> room,
            boolean flat) {
        if (!chart.subgraphs().isEmpty()) {
            return null;
        }
        Map<String, Integer> rankOf = new HashMap<>();
        for (int i = 0; i < rank.length; i++) {
            rankOf.put(chart.nodes().get(i).id(), rank[i]);
        }
        List<Link> links = new ArrayList<>();
        int key = chart.edges().size();
        long dummies = 0;
        for (int i = 0; i < chart.edges().size(); i++) {
            FlowEdge e = chart.edges().get(i);
            Integer from = rankOf.get(e.from());
            Integer to = rankOf.get(e.to());
            if (from == null || to == null || e.from().equals(e.to())) {
                continue;
            }
            int span = Math.abs(to - from);
            boolean reversed = from > to;
            double label = NaiveLayout.rankLabelSize(e, chart.config().htmlLabels())[crossAxis(chart)];
            links.add(new Link(i, reversed ? e.to() : e.from(), reversed ? e.from() : e.to(), span, reversed, key,
                    label));
            if (span > 1) {
                dummies += span - 1;
                if (!flat && label > 0 || dummies > MAX_DUMMIES) {
                    return null;
                }
                key += span;
            }
        }
        // the ports beside the lanes of long edges are not spread
        return dummies == 0 && (!flat || links.isEmpty()) ? null
                : new LongEdgeLayout(chart, sizes, room, links, rankOf, dummies == 0);
    }

    /** The axis across the layout direction: 0 for x, 1 for y. */
    private static int crossAxis(Flowchart chart) {
        return chart.direction() == Direction.TB || chart.direction() == Direction.BT ? 0 : 1;
    }

    private void assign(Map<String, List<Integer>> sides, int end) {
        sides.forEach((id, side) -> {
            for (int k = 0; k < side.size(); k++) {
                offsets[side.get(k)][end] =
                        NaiveLayout.portOffset(sizes.get(id)[cross], k, side.size(), crowded.contains(id));
            }
        });
    }

    /**
     * The room widened so that the label of a short edge, which sits at its port on the lower node, keeps
     * clear of the lanes beside that node and of their labels.
     */
    private Map<String, double[]> withShortLabels(Map<String, double[]> given) {
        Map<String, double[]> wide = new HashMap<>(given);
        for (int k = 0; k < links.size(); k++) {
            Link link = links.get(k);
            if (link.span() == 1 && link.labelWidth() > 0) {
                double half = link.labelWidth() / 2;
                double size = sizes.get(link.lower())[cross];
                double[] old = wide.getOrDefault(link.lower(), new double[2]);
                wide.put(link.lower(), new double[] {Math.max(old[0], half - offsets[k][1]),
                    Math.max(old[1], half - (size - offsets[k][1]))});
            }
        }
        return wide;
    }

    private void place(Flowchart chart) {
        List<BrandesKoepf.Item> items = chart.nodes().stream()
                .map(n -> BrandesKoepf.Item.node(n.id(), room(n.id(), 0) + sizes.get(n.id())[cross] + room(n.id(), 1)))
                .toList();
        List<BrandesKoepf.Edge> edges = new ArrayList<>();
        for (int k = 0; k < links.size(); k++) {
            Link link = links.get(k);
            edges.add(new BrandesKoepf.Edge(link.upper(), link.lower(), room(link.upper(), 0) + offsets[k][0],
                    room(link.lower(), 0) + offsets[k][1]));
        }
        double[] labels = links.stream().mapToDouble(Link::labelWidth).toArray();
        placed = CrossedLayers.place(items, edges, labels, rankOf);
    }

    /** Where link {@code k} goes to from its upper (end 0) or lower (end 1) node. */
    private double neighbor(int k, int end) {
        Link link = links.get(k);
        String own = end == 0 ? link.upper() : link.lower();
        String other = end == 0 ? link.lower() : link.upper();
        if (link.span() > 1) {
            return placed.lines().get(k).get(placed.items().get(own).layer() + (end == 0 ? 1 : -1));
        }
        return boxStart(other) + sizes.get(other)[cross] / 2;
    }

    /** The room before (side 0) or after (side 1) a node. */
    private double room(String id, int side) {
        double[] free = room.get(id);
        return free == null ? 0 : free[side];
    }

    /** The placed cross-axis position of the start side of a node's box, which lies behind its room. */
    private double boxStart(String id) {
        return placed.items().get(id).start() + room(id, 0);
    }

    /** Moves the nodes to their cross-axis positions. */
    void spread(Flowchart chart, double[][] centers, double[][] nodeSizes) {
        for (int i = 0; i < centers.length; i++) {
            centers[i][cross] = boxStart(chart.nodes().get(i).id()) + nodeSizes[i][cross] / 2;
        }
    }

    /** A point {x, y} that keeps the outermost lane inside the drawing when it moves to the origin. */
    double[] leftmost() {
        double min = Double.MAX_VALUE;
        for (int k : longLinks.values()) {
            Link link = links.get(k);
            int top = placed.items().get(link.upper()).layer();
            for (Map.Entry<Integer, Double> line : placed.lines().get(k).entrySet()) {
                boolean atLabel = line.getKey() == top + 1 + CrossedLayers.labelGap(link.span());
                min = Math.min(min, line.getValue() - (atLabel ? link.labelWidth() / 2 : 0));
            }
        }
        return cross == 0 ? new double[] {min, Double.MAX_VALUE} : new double[] {Double.MAX_VALUE, min};
    }

    /** Whether an edge that skips a rank has a label. */
    boolean labelled() {
        return labelled;
    }

    /**
     * Where the label of an edge sits, on its lane or, for a short back edge beside such lanes, above its
     * port on the lower node; null when the label is placed as usual.
     *
     * @param labelRows per gap, the main-axis coordinate of its labels
     */
    Point label(int edge, double[] labelRows, Map<String, Double> ports, Map<String, double[]> boxes) {
        Integer k = labelled ? labelLinks.get(edge) : null;
        if (k == null) {
            return null;
        }
        Link link = links.get(k);
        int gap = placed.items().get(link.upper()).layer() + CrossedLayers.labelGap(link.span());
        // a short link here is a back edge, which starts at its lower node
        double at = link.span() > 1 ? lane(k, gap + 1, boxes) : ports.get(edge + ":from");
        return NaiveLayout.onAxes(at, labelRows[gap], cross == 0);
    }

    void overridePorts(Map<String, Double> ports, Map<String, double[]> boxes) {
        for (int k = 0; k < links.size(); k++) {
            Link link = links.get(k);
            ports.put(link.edge() + (link.reversed() ? ":to" : ":from"), boxes.get(link.upper())[cross] + offsets[k][0]);
            ports.put(link.edge() + (link.reversed() ? ":from" : ":to"), boxes.get(link.lower())[cross] + offsets[k][1]);
        }
    }

    /** Adds the parts of the long edges to the gaps they pass, from the upper rank to the lower one. */
    void addSegments(List<List<ChannelRouter.Segment>> byGap, Map<String, Double> ports,
            Map<String, double[]> boxes) {
        for (int k : longLinks.values()) {
            Link link = links.get(k);
            int top = placed.items().get(link.upper()).layer();
            double at = ports.get(link.edge() + (link.reversed() ? ":to" : ":from"));
            double last = ports.get(link.edge() + (link.reversed() ? ":from" : ":to"));
            for (int g = 0; g < link.span(); g++) {
                double next = g == link.span() - 1 ? last : lane(k, top + g + 1, boxes);
                byGap.get(top + g).add(new ChannelRouter.Segment(link.key() + g, at, next));
                at = next;
            }
        }
    }

    private double lane(int k, int layer, Map<String, double[]> boxes) {
        String upper = links.get(k).upper();
        return placed.lines().get(k).get(layer) + boxes.get(upper)[cross] - boxStart(upper);
    }

    /** The bend points of a long edge between its two ends, or null for any other edge. */
    List<Point> route(int edge, Point start, Point end, Map<Integer, NaiveLayout.Track> tracks,
            Map<String, double[]> boxes) {
        Integer k = longLinks.get(edge);
        if (k == null) {
            return null;
        }
        Link link = links.get(k);
        boolean vertical = cross == 0;
        Point upper = link.reversed() ? end : start;
        Point lower = link.reversed() ? start : end;
        int top = placed.items().get(link.upper()).layer();
        double at = vertical ? upper.x() : upper.y();
        List<Point> points = new ArrayList<>();
        points.add(upper);
        for (int g = 0; g < link.span(); g++) {
            double next = g < link.span() - 1 ? lane(k, top + g + 1, boxes) : vertical ? lower.x() : lower.y();
            if (Math.abs(at - next) > 0.5) {
                List<Point> jog = NaiveLayout.channelPath(NaiveLayout.onAxes(at, 0, vertical),
                        NaiveLayout.onAxes(next, 0, vertical), vertical, tracks.get(link.key() + g));
                points.addAll(jog.subList(1, jog.size() - 1));
                at = next;
            }
        }
        points.add(lower);
        if (link.reversed()) {
            Collections.reverse(points);
        }
        return points;
    }
}
