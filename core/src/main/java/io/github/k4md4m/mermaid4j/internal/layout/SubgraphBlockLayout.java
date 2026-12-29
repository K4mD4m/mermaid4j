// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lays out the members of a self-contained subgraph as one block.
 *
 * <p>Members are ranked by longest path. Layers are separated by 24, or by 60 when an edge between two
 * layers bends; a label between them adds its extent and another 24. Members of one layer are separated
 * by 50 and centred on the cross axis. {@code RL} and {@code BT} reverse the layer order. In a block without
 * crossing edges, parts that no edge connects are laid out on their own, side by side and 50 apart across
 * the layer axis. Positions are relative to the top-left corner of the block.
 */
final class SubgraphBlockLayout {

    private static final double LAYER_GAP = 24;
    private static final double BENT_LAYER_GAP = 60;
    private static final double SAME_LAYER_GAP = 50;
    /** Room kept on both sides of a border port dummy, and its distance to the members of a layer. */
    private static final double PORT_MARGIN = 12;

    private SubgraphBlockLayout() {
    }

    /**
     * A member of the block.
     *
     * @param id the member id
     * @param width the member width
     * @param height the member height
     */
    record Item(String id, double width, double height) {
    }

    /**
     * An edge between two members.
     *
     * @param from the source id
     * @param to the target id
     * @param labelSize extent of the edge label along the layer axis, 0 without a label
     */
    record Link(String from, String to, double labelSize) {

        /**
         * Creates an unlabelled edge.
         *
         * @param from the source id
         * @param to the target id
         */
        Link(String from, String to) {
            this(from, to, 0);
        }
    }

    /**
     * The placed block.
     *
     * @param centers center of every member, by id
     * @param width the block width
     * @param height the block height
     */
    record Block(Map<String, Point> centers, double width, double height) {
    }

    /**
     * Places the members.
     *
     * @param items the members in declaration order
     * @param links the edges between members; unknown ids are ignored
     * @param direction {@code TB}, {@code BT}, {@code LR} or {@code RL}
     * @return the placed block
     */
    static Block layout(List<Item> items, List<Link> links, String direction) {
        boolean horizontal = direction.equals("LR") || direction.equals("RL");
        boolean reversed = direction.equals("RL") || direction.equals("BT");
        Map<String, Integer> rank = ranks(items, links);
        Map<String, Double> mainCenter = new HashMap<>();
        Map<String, Double> crossCenter = new HashMap<>();
        double main = 0;
        double cross = 0;
        boolean first = true;
        for (List<Item> component : components(items, links)) {
            double offset = first ? 0 : cross + SAME_LAYER_GAP;
            first = false;
            Map<String, Integer> componentRank = new HashMap<>();
            for (Item item : component) {
                componentRank.put(item.id(), rank.get(item.id()));
            }
            double[] size = placeComponent(component, links, componentRank, horizontal, offset,
                    mainCenter, crossCenter);
            main = Math.max(main, size[0]);
            cross = offset + size[1];
        }
        Map<String, Point> centers = new LinkedHashMap<>();
        for (Item item : items) {
            double m = reversed ? main - mainCenter.get(item.id()) : mainCenter.get(item.id());
            double c = crossCenter.get(item.id());
            centers.put(item.id(), horizontal ? new Point(m, c) : new Point(c, m));
        }
        return horizontal ? new Block(centers, main, cross) : new Block(centers, cross, main);
    }

    /** Splits the members into the parts that the links connect, each and all in declaration order. */
    private static List<List<Item>> components(List<Item> items, List<Link> links) {
        Map<String, List<String>> near = new HashMap<>();
        for (Item item : items) {
            near.put(item.id(), new ArrayList<>());
        }
        for (Link link : links) {
            if (near.containsKey(link.from()) && near.containsKey(link.to())) {
                near.get(link.from()).add(link.to());
                near.get(link.to()).add(link.from());
            }
        }
        Map<String, Integer> component = new HashMap<>();
        List<List<Item>> result = new ArrayList<>();
        for (Item item : items) {
            if (!component.containsKey(item.id())) {
                Deque<String> pending = new ArrayDeque<>(List.of(item.id()));
                component.put(item.id(), result.size());
                while (!pending.isEmpty()) {
                    for (String next : near.get(pending.pop())) {
                        if (component.putIfAbsent(next, result.size()) == null) {
                            pending.push(next);
                        }
                    }
                }
                result.add(new ArrayList<>());
            }
            result.get(component.get(item.id())).add(item);
        }
        return result;
    }

    /**
     * Places the layers of one connected part, starting at the first layer, with its cross axis from
     * {@code offset}, and returns its extent along the layer axis and across it.
     */
    private static double[] placeComponent(List<Item> items, List<Link> links, Map<String, Integer> rank,
            boolean horizontal, double offset, Map<String, Double> mainCenter, Map<String, Double> crossCenter) {
        int layers = 0;
        for (int r : rank.values()) {
            layers = Math.max(layers, r + 1);
        }
        List<List<Item>> byLayer = new ArrayList<>();
        for (int i = 0; i < layers; i++) {
            byLayer.add(new ArrayList<>());
        }
        for (Item item : items) {
            byLayer.get(rank.get(item.id())).add(item);
        }
        double[] layerSize = new double[layers];
        double[] layerExtent = new double[layers];
        double cross = 0;
        for (int i = 0; i < layers; i++) {
            double extent = 0;
            for (Item item : byLayer.get(i)) {
                layerSize[i] = Math.max(layerSize[i], horizontal ? item.width() : item.height());
                extent += (horizontal ? item.height() : item.width()) + SAME_LAYER_GAP;
            }
            layerExtent[i] = Math.max(0, extent - SAME_LAYER_GAP);
            cross = Math.max(cross, layerExtent[i]);
        }
        for (int i = 0; i < layers; i++) {
            double pos = offset + (cross - layerExtent[i]) / 2;
            for (Item item : byLayer.get(i)) {
                double size = horizontal ? item.height() : item.width();
                crossCenter.put(item.id(), pos + size / 2);
                pos += size + SAME_LAYER_GAP;
            }
        }
        double[] layerCenter = new double[layers];
        double main = placeLayers(layerSize, layerCenter, links, rank, crossCenter);
        for (Item item : items) {
            mainCenter.put(item.id(), layerCenter[rank.get(item.id())]);
        }
        return new double[] {main, cross};
    }

    /**
     * An edge that joins a member to a node outside the block.
     *
     * @param member the member the edge ends on
     * @param entering whether the edge comes in (towards the first layer) rather than leaves
     * @param precedes members the line of the edge has on its right because of the edge declaration order
     */
    record Crossing(String member, boolean entering, List<String> precedes) {

        /**
         * Creates a crossing whose declaration order puts no member on its right.
         *
         * @param member the member the edge ends on
         * @param entering whether the edge comes in
         */
        Crossing(String member, boolean entering) {
            this(member, entering, List.of());
        }
    }

    /**
     * A block with border port dummies.
     *
     * @param block the placed members; its size also covers the margin around every port dummy
     * @param ports cross-axis position of the border port dummy of each crossing, in the order given
     */
    record CrossedBlock(Block block, List<Double> ports) {
    }

    /**
     * Places the members of a block whose border is crossed by edges.
     *
     * <p>A crossing edge has a port dummy in a layer of zero thickness before the first real layer (entering)
     * or after the last (leaving), and a 1 px long-edge dummy in every layer it passes. Dummies stand in the
     * order of the crossings, 12 right of the members of their layer; the line of a leaving edge passes left
     * of a member (13 px from it) that has a leaving edge declared later or that the crossing precedes. Members
     * that an entering line leads to stand after the other members of their layer. A member with several
     * neighbours on one side is centred on the middle one, or between the two middle ones; the other members
     * keep their place. In a chain, with one member in every layer, no edge that skips a layer and no long-edge
     * dummy, all members share the axis of the largest one. When a member with an entering line is one of two successors of its predecessor, the
     * line runs straight into it and the predecessor is straight with its other successor.
     *
     * @param items the members in declaration order
     * @param links the edges between members
     * @param crossings the crossing edges in declaration order; unknown members are ignored
     * @param direction {@code TB}, {@code BT}, {@code LR} or {@code RL}
     * @return the placed block and the port positions
     */
    static CrossedBlock layoutCrossed(List<Item> items, List<Link> links, List<Crossing> crossings,
            String direction) {
        boolean horizontal = direction.equals("LR") || direction.equals("RL");
        boolean reversed = direction.equals("RL") || direction.equals("BT");
        Map<String, Integer> rank = ranks(items, links);
        int layers = 0;
        for (int r : rank.values()) {
            layers = Math.max(layers, r + 1);
        }
        List<Crossing> known = new ArrayList<>();
        for (Crossing c : crossings) {
            if (rank.containsKey(c.member())) {
                known.add(c);
            }
        }
        Map<String, Double> size = new HashMap<>();
        double[] layerSize = new double[layers];
        for (Item item : items) {
            size.put(item.id(), horizontal ? item.height() : item.width());
            int layer = rank.get(item.id());
            layerSize[layer] = Math.max(layerSize[layer], horizontal ? item.width() : item.height());
        }
        List<Item> ordered = new ArrayList<>(items);
        // entering lines run after the members they pass, so their targets come last to avoid crossings
        ordered.sort(Comparator.comparing(item -> rank.get(item.id()) > 0
                && known.stream().anyMatch(c -> c.entering() && c.member().equals(item.id()))));
        // dummies[k] holds the dummy ids of crossing k, in layer order
        List<List<String>> dummies = new ArrayList<>();
        List<Link> all = new ArrayList<>(links);
        Map<String, Integer> allRank = new HashMap<>(rank);
        for (int k = 0; k < known.size(); k++) {
            dummies.add(chain(k, known.get(k), rank, layers, all, allRank, size));
        }
        Map<String, Double> center = pack(ordered, dummies, known, rank, size, layers);
        centre(ordered, links, dummies, known, rank, center, size, layers);
        if (items.size() == layers && dummies.stream().allMatch(List::isEmpty) && joinsAdjacentLayers(links, rank)) {
            straighten(items, center, size);
        }
        List<Double> ports = new ArrayList<>();
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (Item item : items) {
            min = Math.min(min, center.get(item.id()) - size.get(item.id()) / 2);
            max = Math.max(max, center.get(item.id()) + size.get(item.id()) / 2);
        }
        for (int k = 0; k < known.size(); k++) {
            double d = dummies.get(k).isEmpty() ? center.get(known.get(k).member()) : center.get(dummies.get(k).get(0));
            ports.add(d);
            if (!dummies.get(k).isEmpty()) {
                min = Math.min(min, d - PORT_MARGIN);
                max = Math.max(max, d + PORT_MARGIN);
            }
        }
        double[] layerCenter = new double[layers];
        double main = placeLayers(layerSize, layerCenter, all, allRank, center);
        Map<String, Point> centers = new LinkedHashMap<>();
        for (Item item : items) {
            double m = layerCenter[rank.get(item.id())];
            double c = center.get(item.id()) - min;
            centers.put(item.id(), horizontal ? new Point(reversed ? main - m : m, c) : new Point(c, reversed ? main - m : m));
        }
        List<Double> shifted = new ArrayList<>();
        for (double p : ports) {
            shifted.add(p - min);
        }
        double cross = max - min;
        return new CrossedBlock(horizontal ? new Block(centers, main, cross) : new Block(centers, cross, main), shifted);
    }

    /** Whether no edge between members skips a layer: such an edge needs its members off one axis. */
    private static boolean joinsAdjacentLayers(List<Link> links, Map<String, Integer> rank) {
        for (Link link : links) {
            Integer a = rank.get(link.from());
            Integer b = rank.get(link.to());
            if (a != null && b != null && Math.abs(a - b) > 1) {
                return false;
            }
        }
        return true;
    }

    /** Puts the members of a chain, one per layer, on the axis of the largest one, so that no edge bends. */
    private static void straighten(List<Item> items, Map<String, Double> center, Map<String, Double> size) {
        String largest = null;
        for (Item item : items) {
            if (largest == null || size.get(item.id()) > size.get(largest)) {
                largest = item.id();
            }
        }
        double axis = center.getOrDefault(largest, 0.0);
        center.replaceAll((id, old) -> axis);
    }

    /** Creates the long-edge dummies of one crossing and links them into the chain. */
    private static List<String> chain(int k, Crossing crossing, Map<String, Integer> rank, int layers,
            List<Link> all, Map<String, Integer> allRank, Map<String, Double> size) {
        int at = rank.get(crossing.member());
        int from = crossing.entering() ? 0 : at + 1;
        int to = crossing.entering() ? at - 1 : layers - 1;
        List<String> ids = new ArrayList<>();
        String previous = crossing.entering() ? null : crossing.member();
        for (int layer = from; layer <= to; layer++) {
            String id = "\u0000port" + k + "_" + layer;
            ids.add(id);
            size.put(id, 1.0);
            allRank.put(id, layer);
            if (previous != null) {
                all.add(new Link(previous, id));
            }
            previous = id;
        }
        if (crossing.entering() && previous != null) {
            all.add(new Link(previous, crossing.member()));
        }
        return ids;
    }

    /** Packs every layer from the left: members 50 apart, then one line per edge among them. */
    private static Map<String, Double> pack(List<Item> items, List<List<String>> dummies, List<Crossing> known,
            Map<String, Integer> rank, Map<String, Double> size, int layers) {
        Map<String, Double> center = new HashMap<>();
        double[] right = new double[layers];
        boolean[] used = new boolean[layers];
        for (Item item : items) {
            int layer = rank.get(item.id());
            double w = size.get(item.id());
            double left = used[layer] ? right[layer] + SAME_LAYER_GAP : 0;
            used[layer] = true;
            center.put(item.id(), left + w / 2);
            right[layer] = left + w;
        }
        double line = Double.NEGATIVE_INFINITY;
        for (int k = 0; k < known.size(); k++) {
            if (!dummies.get(k).isEmpty()) {
                line = place(k, line, items, dummies.get(k), known, rank, center, size);
            }
        }
        return center;
    }

    /** Places the line of crossing k right of the previous one and returns its position. */
    private static double place(int k, double previous, List<Item> items, List<String> ids, List<Crossing> known,
            Map<String, Integer> rank, Map<String, Double> center, Map<String, Double> size) {
        double d = previous == Double.NEGATIVE_INFINITY ? previous : previous + PORT_MARGIN + 1;
        double free = Double.POSITIVE_INFINITY;
        // per passed layer, the members from the first one that the line has on its right
        List<List<Item>> rightSide = new ArrayList<>();
        for (String id : ids) {
            List<Item> after = new ArrayList<>();
            for (Item item : items) {
                if (rank.get(item.id()) != layerOf(id)) {
                    continue;
                }
                if (!after.isEmpty() || exitsLater(item.id(), k, known)
                        || known.get(k).precedes().contains(item.id())) {
                    after.add(item);
                } else {
                    d = Math.max(d, center.get(item.id()) + size.get(item.id()) / 2 + PORT_MARGIN);
                }
            }
            if (!after.isEmpty()) {
                String first = after.get(0).id();
                free = Math.min(free, center.get(first) - size.get(first) / 2 - PORT_MARGIN - 1);
                rightSide.add(after);
            }
        }
        if (d == Double.NEGATIVE_INFINITY) {
            d = free;
        }
        for (List<Item> after : rightSide) {
            String first = after.get(0).id();
            double shift = Math.max(0, d + PORT_MARGIN + 1 - (center.get(first) - size.get(first) / 2));
            for (Item item : after) {
                center.merge(item.id(), shift, Double::sum);
            }
        }
        for (String id : ids) {
            center.put(id, d);
        }
        return d;
    }

    private static boolean exitsLater(String member, int k, List<Crossing> known) {
        if (known.get(k).entering()) {
            return false;
        }
        for (Crossing c : known.subList(k + 1, known.size())) {
            if (!c.entering() && c.member().equals(member)) {
                return true;
            }
        }
        return false;
    }

    private static int layerOf(String dummy) {
        return Integer.parseInt(dummy.substring(dummy.indexOf('_') + 1));
    }

    /**
     * Centres every member with several neighbours on one side on the middle of them: first by its
     * predecessors from the first layer down, then by its successors from the last layer up. Overlaps in a layer
     * are resolved by moving members right.
     */
    private static void centre(List<Item> items, List<Link> links, List<List<String>> dummies,
            List<Crossing> known, Map<String, Integer> rank, Map<String, Double> center,
            Map<String, Double> size, int layers) {
        Map<String, List<String>> before = new HashMap<>();
        Map<String, List<String>> after = new HashMap<>();
        for (Item item : items) {
            before.put(item.id(), new ArrayList<>());
            after.put(item.id(), new ArrayList<>());
        }
        for (Link link : links) {
            if (before.containsKey(link.to()) && after.containsKey(link.from())
                    && rank.get(link.from()) + 1 == rank.get(link.to())) {
                before.get(link.to()).add(link.from());
                after.get(link.from()).add(link.to());
            }
        }
        for (int k = 0; k < known.size(); k++) {
            List<String> ids = dummies.get(k);
            if (ids.isEmpty()) {
                continue;
            }
            String member = known.get(k).member();
            if (known.get(k).entering()) {
                before.get(member).add(ids.get(ids.size() - 1));
            } else {
                after.get(member).add(ids.get(0));
            }
        }
        Map<Integer, String> straight = straightEntries(items, dummies, known, before, after);
        for (int layer = 0; layer < layers; layer++) {
            align(items, before, rank, center, size, layer);
        }
        for (int layer = layers - 1; layer >= 0; layer--) {
            align(items, after, rank, center, size, layer);
        }
        for (Map.Entry<Integer, String> entry : straight.entrySet()) {
            int k = entry.getKey();
            String member = known.get(k).member();
            String source = entry.getValue();
            // the source has two ports on this side, the upper one straight to its other successor
            String other = after.get(source).get(0);
            double moved = center.get(other) + portOffset(size.get(source));
            double line = center.get(member) + portOffset(size.get(member));
            if (!fits(source, moved, line, items, rank, center, size)) {
                continue;
            }
            center.put(source, moved);
            for (String id : dummies.get(k)) {
                center.put(id, line);
            }
        }
    }

    /**
     * Finds the entering lines that run straight into their member: the member has one other predecessor, which
     * has one other successor, a member that stands before the first one. The edge between the two members then no
     * longer takes part in alignment.
     */
    private static Map<Integer, String> straightEntries(List<Item> items, List<List<String>> dummies, List<Crossing> known,
            Map<String, List<String>> before, Map<String, List<String>> after) {
        Map<Integer, String> straight = new LinkedHashMap<>();
        for (int k = 0; k < known.size(); k++) {
            String member = known.get(k).member();
            List<String> near = before.get(member);
            if (!known.get(k).entering() || dummies.get(k).isEmpty() || near.size() != 2) {
                continue;
            }
            for (String source : List.copyOf(near)) {
                if (after.containsKey(source) && after.get(source).size() == 2 && !straight.containsValue(source)
                        && otherStandsBefore(member, after.get(source), items)) {
                    near.remove(source);
                    after.get(source).remove(member);
                    straight.put(k, source);
                    break;
                }
            }
        }
        return straight;
    }

    private static boolean otherStandsBefore(String member, List<String> successors, List<Item> items) {
        for (Item item : items) {
            if (item.id().equals(member)) {
                return false;
            }
            if (successors.contains(item.id())) {
                return true;
            }
        }
        return false;
    }

    /** Whether the moved source keeps its distance to the members of its layer and stays before the line. */
    private static boolean fits(String source, double moved, double line, List<Item> items,
            Map<String, Integer> rank, Map<String, Double> center, Map<String, Double> size) {
        double half = size.get(source) / 2;
        boolean passed = false;
        for (Item item : items) {
            if (item.id().equals(source)) {
                passed = true;
            } else if (rank.get(item.id()).equals(rank.get(source))) {
                double other = size.get(item.id()) / 2;
                double gap = passed ? center.get(item.id()) - other - (moved + half)
                        : moved - half - (center.get(item.id()) + other);
                if (gap < SAME_LAYER_GAP) {
                    return false;
                }
            }
        }
        return line >= moved + half + PORT_MARGIN;
    }

    /** Distance from the middle of a side to either of the two ports on it, which keep 10 px to the corners. */
    private static double portOffset(double side) {
        return (side - 20) / 6;
    }

    private static void align(List<Item> items, Map<String, List<String>> neighbours, Map<String, Integer> rank,
            Map<String, Double> center, Map<String, Double> size, int layer) {
        double edge = Double.NEGATIVE_INFINITY;
        for (Item item : items) {
            if (rank.get(item.id()) != layer) {
                continue;
            }
            List<String> near = neighbours.get(item.id());
            double c = center.get(item.id());
            if (near.size() > 1) {
                List<Double> at = new ArrayList<>();
                for (String id : near) {
                    at.add(center.get(id));
                }
                Collections.sort(at);
                c = (at.get((at.size() - 1) / 2) + at.get(at.size() / 2)) / 2;
            }
            center.put(item.id(), Math.max(c, edge + SAME_LAYER_GAP + size.get(item.id()) / 2));
            edge = center.get(item.id()) + size.get(item.id()) / 2;
        }
    }

    private static double placeLayers(double[] size, double[] center, List<Link> links,
            Map<String, Integer> rank, Map<String, Double> crossCenter) {
        double pos = 0;
        for (int i = 0; i < size.length; i++) {
            if (i > 0) {
                double gap = bends(i - 1, links, rank, crossCenter) ? BENT_LAYER_GAP : LAYER_GAP;
                double label = labelExtent(i - 1, links, rank);
                pos += label > 0 ? gap + LAYER_GAP + label : gap;
            }
            center[i] = pos + size[i] / 2;
            pos += size[i];
        }
        return pos;
    }

    private static double labelExtent(int upper, List<Link> links, Map<String, Integer> rank) {
        double extent = 0;
        for (Link link : links) {
            Integer a = rank.get(link.from());
            Integer b = rank.get(link.to());
            if (a != null && b != null && Math.min(a, b) == upper && Math.abs(a - b) == 1) {
                extent = Math.max(extent, link.labelSize());
            }
        }
        return extent;
    }

    private static boolean bends(int upper, List<Link> links, Map<String, Integer> rank,
            Map<String, Double> crossCenter) {
        for (Link link : links) {
            Integer a = rank.get(link.from());
            Integer b = rank.get(link.to());
            if (a == null || b == null || Math.min(a, b) != upper || Math.abs(a - b) != 1) {
                continue;
            }
            if (Math.abs(crossCenter.get(link.from()) - crossCenter.get(link.to())) > 0.5) {
                return true;
            }
        }
        return false;
    }

    /**
     * Longest path from a source. As for charts without subgraphs, a depth-first search along the edges, with
     * members and edges in declaration order, finds the edges that run back; they do not count.
     */
    private static Map<String, Integer> ranks(List<Item> items, List<Link> links) {
        Map<String, List<String>> out = new HashMap<>();
        for (Item item : items) {
            out.put(item.id(), new ArrayList<>());
        }
        for (Link link : links) {
            if (out.containsKey(link.from()) && out.containsKey(link.to()) && !link.from().equals(link.to())) {
                out.get(link.from()).add(link.to());
            }
        }
        Map<String, Integer> rank = new HashMap<>();
        for (String id : forwardOrder(items, out)) {
            int next = rank.computeIfAbsent(id, key -> 0) + 1;
            for (String to : out.get(id)) {
                rank.merge(to, next, Math::max);
            }
        }
        return rank;
    }

    /**
     * Removes the edges that run back from {@code out} and returns the members so that every remaining edge
     * leads forward.
     */
    private static Iterable<String> forwardOrder(List<Item> items, Map<String, List<String>> out) {
        Deque<String> order = new ArrayDeque<>();
        Deque<String> path = new ArrayDeque<>();
        // the edges still to follow of every member reached; onPath tells which of them are on the path
        Map<String, Iterator<String>> open = new HashMap<>();
        Set<String> onPath = new HashSet<>();
        for (Item item : items) {
            if (open.containsKey(item.id())) {
                continue;
            }
            String enter = item.id();
            while (enter != null || !path.isEmpty()) {
                if (enter != null) {
                    path.push(enter);
                    onPath.add(enter);
                    open.put(enter, out.get(enter).iterator());
                    enter = null;
                }
                Iterator<String> edges = open.get(path.peek());
                if (!edges.hasNext()) {
                    onPath.remove(path.peek());
                    order.push(path.pop());
                    continue;
                }
                String to = edges.next();
                if (onPath.contains(to)) {
                    edges.remove();
                } else if (!open.containsKey(to)) {
                    enter = to;
                }
            }
        }
        return order;
    }
}
