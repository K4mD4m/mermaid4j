// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lays out the members of a self-contained subgraph as one block.
 *
 * <p>Members are ranked by longest path. Layers are separated by 24, or by 60 when an edge between two
 * layers bends; members of one layer are separated by 50 and centred on the cross axis. {@code RL} and
 * {@code BT} reverse the layer order. Positions are relative to the top-left corner of the block.
 */
final class SubgraphBlockLayout {

    private static final double LAYER_GAP = 24;
    private static final double BENT_LAYER_GAP = 60;
    private static final double SAME_LAYER_GAP = 50;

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
        Map<String, Double> crossCenter = new HashMap<>();
        for (int i = 0; i < layers; i++) {
            double pos = (cross - layerExtent[i]) / 2;
            for (Item item : byLayer.get(i)) {
                double size = horizontal ? item.height() : item.width();
                crossCenter.put(item.id(), pos + size / 2);
                pos += size + SAME_LAYER_GAP;
            }
        }
        double[] layerCenter = new double[layers];
        double main = placeLayers(layerSize, layerCenter, links, rank, crossCenter);
        Map<String, Point> centers = new LinkedHashMap<>();
        for (Item item : items) {
            int layer = rank.get(item.id());
            double m = reversed ? main - layerCenter[layer] : layerCenter[layer];
            double c = crossCenter.get(item.id());
            centers.put(item.id(), horizontal ? new Point(m, c) : new Point(c, m));
        }
        return horizontal ? new Block(centers, main, cross) : new Block(centers, cross, main);
    }

    private static double placeLayers(double[] size, double[] center, List<Link> links,
            Map<String, Integer> rank, Map<String, Double> crossCenter) {
        double pos = 0;
        for (int i = 0; i < size.length; i++) {
            if (i > 0) {
                double gap = bends(i - 1, links, rank, crossCenter) ? BENT_LAYER_GAP : LAYER_GAP;
                double label = labelExtent(i - 1, links, rank);
                pos += label > 0 ? Math.max(gap, 2 * LAYER_GAP + label) : gap;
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

    private static Map<String, Integer> ranks(List<Item> items, List<Link> links) {
        Map<String, List<String>> incoming = new HashMap<>();
        for (Item item : items) {
            incoming.put(item.id(), new ArrayList<>());
        }
        for (Link link : links) {
            if (incoming.containsKey(link.from()) && incoming.containsKey(link.to())
                    && !link.from().equals(link.to())) {
                incoming.get(link.to()).add(link.from());
            }
        }
        Map<String, Integer> rank = new HashMap<>();
        Map<String, Boolean> active = new HashMap<>();
        for (Item item : items) {
            rankOf(item.id(), incoming, rank, active);
        }
        return rank;
    }

    /** Longest path from a source; an edge closing a cycle is ignored. */
    private static int rankOf(String id, Map<String, List<String>> incoming, Map<String, Integer> rank,
            Map<String, Boolean> active) {
        Integer known = rank.get(id);
        if (known != null) {
            return known;
        }
        active.put(id, true);
        int best = 0;
        for (String from : incoming.get(id)) {
            if (!active.containsKey(from)) {
                best = Math.max(best, rankOf(from, incoming, rank, active) + 1);
            }
        }
        active.remove(id);
        rank.put(id, best);
        return best;
    }
}
