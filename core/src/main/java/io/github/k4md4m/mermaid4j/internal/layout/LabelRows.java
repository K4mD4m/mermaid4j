// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import io.github.k4md4m.mermaid4j.internal.model.Direction;
import io.github.k4md4m.mermaid4j.internal.model.FlowEdge;
import io.github.k4md4m.mermaid4j.internal.model.Flowchart;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gives the labels of edges between the same two nodes their own places across the layout direction, as
 * Mermaid's ELK layout does with its inline labels. A row holds all edges that join one node to the rank above
 * it, when at least two labelled ones among them share their other node too. Each edge of a row is led from its
 * port to its place and back; an edge without a label gets a place of no width.
 */
final class LabelRows {

    private static final double LABEL_SPACING = 20;
    /** How far a label stays from the lower node; edges move to and from their places within this depth. */
    private static final double SPACING = 40;

    /**
     * An edge of a row.
     *
     * @param upward whether it runs from the lower rank to the upper one
     * @param label the size of its label
     */
    private record Member(int edge, boolean upward, double[] label) {
    }

    private record Row(String lower, int upperRank, List<Member> members) {

        double width(int cross) {
            double width = LABEL_SPACING * (members.size() - 1);
            for (Member member : members) {
                width += member.label()[cross];
            }
            return width;
        }
    }

    /** The way of one edge through its place in a row, and where its label sits. */
    record Lane(boolean upward, boolean vertical, double place, double upperJog, double lowerJog, Point label) {

        /** The bend points from {@code start} to {@code end}, the ports of the edge. */
        List<Point> route(Point start, Point end) {
            Point upper = upward ? end : start;
            Point lower = upward ? start : end;
            List<Point> points = new ArrayList<>();
            points.add(upper);
            double at = vertical ? upper.x() : upper.y();
            if (Math.abs(at - place) > 0.5) {
                points.add(NaiveLayout.onAxes(at, upperJog, vertical));
                points.add(NaiveLayout.onAxes(place, upperJog, vertical));
            }
            at = vertical ? lower.x() : lower.y();
            if (Math.abs(at - place) > 0.5) {
                points.add(NaiveLayout.onAxes(place, lowerJog, vertical));
                points.add(NaiveLayout.onAxes(at, lowerJog, vertical));
            }
            points.add(lower);
            if (upward) {
                Collections.reverse(points);
            }
            return points;
        }
    }

    private final Direction direction;
    private final List<Row> rows;
    /** The largest main-axis label size among the labelled edges of each gap, by the rank above it. */
    private final Map<Integer, Double> gapLabels;

    private LabelRows(Direction direction, List<Row> rows, Map<Integer, Double> gapLabels) {
        this.direction = direction;
        this.rows = rows;
        this.gapLabels = gapLabels;
    }

    /**
     * The rows of a chart.
     *
     * @param chart the full chart; edges with an end that is not placed join no row
     * @param index the placed nodes, by id
     * @param rank the rank of every placed node
     */
    static LabelRows of(Flowchart chart, Map<String, Integer> index, int[] rank) {
        Map<String, List<Member>> byLower = new LinkedHashMap<>();
        Set<String> parallel = new HashSet<>();
        Set<List<String>> labelled = new HashSet<>();
        Map<Integer, Double> gapLabels = new HashMap<>();
        int main = vertical(chart.direction()) ? 1 : 0;
        for (int i = 0; i < chart.edges().size(); i++) {
            FlowEdge e = chart.edges().get(i);
            Integer from = index.get(e.from());
            Integer to = index.get(e.to());
            if (from == null || to == null || Math.abs(rank[to] - rank[from]) != 1) {
                continue;
            }
            boolean upward = rank[from] > rank[to];
            String lower = upward ? e.from() : e.to();
            String upper = upward ? e.to() : e.from();
            double[] label = NaiveLayout.rankLabelSize(e, chart.config().htmlLabels());
            byLower.computeIfAbsent(lower, id -> new ArrayList<>()).add(new Member(i, upward, label));
            if (!e.label().isEmpty()) {
                gapLabels.merge(rank[index.get(lower)] - 1, label[main], Math::max);
            }
            if (!e.label().isEmpty() && !labelled.add(List.of(upper, lower))) {
                parallel.add(lower);
            }
        }
        List<Row> rows = new ArrayList<>();
        byLower.forEach((lower, members) -> {
            if (parallel.contains(lower)) {
                rows.add(new Row(lower, rank[index.get(lower)] - 1, members));
            }
        });
        return new LabelRows(chart.direction(), rows, gapLabels);
    }

    /**
     * Widens the room of each row's lower node so that the row, centred on it, keeps clear of its neighbours.
     *
     * @param room the room to keep free {before, after} a node across the direction, by id
     */
    void reserve(Map<String, double[]> room, Map<String, double[]> sizes) {
        int cross = vertical() ? 0 : 1;
        for (Row row : rows) {
            double pad = Math.max(0, (row.width(cross) - sizes.get(row.lower())[cross]) / 2);
            double[] old = room.getOrDefault(row.lower(), new double[2]);
            room.put(row.lower(), new double[] {Math.max(old[0], pad), Math.max(old[1], pad)});
        }
    }

    /**
     * The lanes of all edges in rows, by edge index.
     *
     * @param ports the cross-axis coordinate of each edge end, keyed {@code <edge>:from} or {@code <edge>:to}
     * @param boxes the placed rectangles {x, y, width, height} by id
     * @param rankEnds per rank, the main-axis coordinate where its nodes end towards the next rank
     */
    Map<Integer, Lane> lanes(Map<String, Double> ports, Map<String, double[]> boxes, double[] rankEnds) {
        int cross = vertical() ? 0 : 1;
        int main = 1 - cross;
        boolean reversed = direction == Direction.BT || direction == Direction.RL;
        int sign = reversed ? -1 : 1;
        Map<Integer, Lane> lanes = new HashMap<>();
        for (Row row : rows) {
            List<Member> members = new ArrayList<>(row.members());
            // the sort is stable, so edges with one port keep their order
            members.sort(Comparator.comparingDouble(m -> ports.get(m.edge() + (m.upward() ? ":from" : ":to"))));
            int n = members.size();
            double[] places = new double[n];
            double[] upper = new double[n];
            double[] lower = new double[n];
            double[] box = boxes.get(row.lower());
            double at = box[cross] + (box[cross + 2] - row.width(cross)) / 2;
            for (int k = 0; k < n; k++) {
                Member m = members.get(k);
                places[k] = at + m.label()[cross] / 2;
                at += m.label()[cross] + LABEL_SPACING;
                upper[k] = ports.get(m.edge() + (m.upward() ? ":to" : ":from"));
                lower[k] = ports.get(m.edge() + (m.upward() ? ":from" : ":to"));
            }
            double[] upperDepths = depths(places, upper);
            double[] lowerDepths = depths(places, lower);
            double start = reversed ? box[main] + box[main + 2] : box[main];
            // the labels of a gap share one centre line, set by the largest of them
            double centre = start - sign * (SPACING + gapLabels.getOrDefault(row.upperRank(), 0.0) / 2);
            for (int k = 0; k < n; k++) {
                Member m = members.get(k);
                Point label = NaiveLayout.onAxes(places[k], centre, vertical());
                lanes.put(m.edge(), new Lane(m.upward(), vertical(), places[k],
                        rankEnds[row.upperRank()] + sign * upperDepths[k], start - sign * lowerDepths[k], label));
            }
        }
        return lanes;
    }

    private boolean vertical() {
        return vertical(direction);
    }

    private static boolean vertical(Direction direction) {
        return direction == Direction.TB || direction == Direction.BT;
    }

    /**
     * How deep in the gap each edge of a row moves between its port and its place, so that these jogs neither
     * overlap nor cross: among the edges that move one way, the outermost stays closest to the node.
     */
    static double[] depths(double[] places, double[] ports) {
        int before = 0;
        int after = 0;
        for (int k = 0; k < places.length; k++) {
            if (places[k] < ports[k] - 0.5) {
                before++;
            } else if (places[k] > ports[k] + 0.5) {
                after++;
            }
        }
        double[] depths = new double[places.length];
        int first = 0;
        int last = after;
        for (int k = 0; k < places.length; k++) {
            if (places[k] < ports[k] - 0.5) {
                depths[k] = SPACING * ++first / (before + 1);
            } else if (places[k] > ports[k] + 0.5) {
                depths[k] = SPACING * last-- / (after + 1);
            }
        }
        return depths;
    }
}
