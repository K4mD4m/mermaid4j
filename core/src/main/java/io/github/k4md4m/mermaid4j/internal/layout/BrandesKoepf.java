// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The cross-axis coordinates of one layered graph after Brandes and Köpf, "Fast and Simple
 * Horizontal Coordinate Assignment" (2001), with ports as alignment points and balanced as ELK does.
 *
 * <p>Four alignments are built. The first half of a name is the direction across the layers: RIGHT
 * goes from the first layer to the last and aligns with predecessors, LEFT goes the other way and
 * aligns with successors. The second half is the direction within a layer: DOWN packs the items
 * toward the start, UP toward the end. The balanced position of an item is the mean of the two
 * middle values of its four positions.
 *
 * <p>The compaction is simpler than in the paper: blocks are not grouped into classes that are
 * shifted together. Instead, a block whose first item has edges back to blocks already placed moves
 * away from the packing side until such an edge is straight (the median of them, if there are
 * several). Edges at the far end of a block do not bound it.
 */
final class BrandesKoepf {

    /** The position of the leftmost item, the padding of an ELK graph. */
    private static final double MARGIN = 12;

    /**
     * A node, or a dummy where a long edge passes a layer. The edge runs at the left side of a dummy, or at
     * the middle of one that is widened to the edge's label.
     */
    record Item(String id, double width, boolean dummy) {
        static Item node(String id, double width) {
            return new Item(id, width, false);
        }

        static Item dummy(String id) {
            return new Item(id, 1, true);
        }
    }

    /** An edge to an item of the next layer; offsets run from the left side of each item. */
    record Edge(String from, String to, double fromOffset, double toOffset) {}

    /** The least gaps between neighbors in a layer. */
    record Spacings(double nodeNode, double nodeDummy, double dummyDummy) {}

    /** The four alignments. */
    enum Alignment {
        LEFTUP(false, true),
        RIGHTUP(true, true),
        LEFTDOWN(false, false),
        RIGHTDOWN(true, false);

        private final boolean forward;
        private final boolean up;

        Alignment(boolean forward, boolean up) {
            this.forward = forward;
            this.up = up;
        }
    }

    /**
     * The left side of every item: the balanced result, and the four alignments it is taken from,
     * after they have been shifted to the narrowest one.
     */
    record Placement(Map<String, Double> positions, Map<Alignment, Map<String, Double>> alignments) {}

    /** An edge seen from one of its items: the other item and both port offsets. */
    private record Link(int other, double ownOffset, double otherOffset, int edge) {}

    private final Spacings spacings;
    private final List<Item> items = new ArrayList<>();
    private final int[][] layers;
    private final List<List<Link>> predecessors = new ArrayList<>();
    private final List<List<Link>> successors = new ArrayList<>();
    // The edges that cross an edge between two dummies and so must not be aligned.
    private final boolean[] conflicts;

    private BrandesKoepf(List<List<Item>> input, List<Edge> edges, Spacings spacings) {
        this.spacings = spacings;
        layers = new int[input.size()][];
        conflicts = new boolean[edges.size()];
        Map<String, Integer> indices = new HashMap<>();
        List<Integer> layerOf = new ArrayList<>();
        for (int i = 0; i < layers.length; i++) {
            layers[i] = new int[input.get(i).size()];
            for (int j = 0; j < layers[i].length; j++) {
                Item item = input.get(i).get(j);
                if (indices.put(item.id(), items.size()) != null) {
                    throw new IllegalArgumentException("duplicate item: " + item.id());
                }
                layers[i][j] = items.size();
                items.add(item);
                layerOf.add(i);
                predecessors.add(new ArrayList<>());
                successors.add(new ArrayList<>());
            }
        }
        for (int e = 0; e < edges.size(); e++) {
            Edge edge = edges.get(e);
            Integer from = indices.get(edge.from());
            Integer to = indices.get(edge.to());
            if (from == null || to == null || layerOf.get(to) != layerOf.get(from) + 1) {
                throw new IllegalArgumentException("not an edge between adjacent layers: " + edge);
            }
            successors.get(from).add(new Link(to, edge.fromOffset(), edge.toOffset(), e));
            predecessors.get(to).add(new Link(from, edge.toOffset(), edge.fromOffset(), e));
        }
    }

    /**
     * Places the items of the layers, each listed in its order.
     *
     * @throws IllegalArgumentException if an id occurs twice or an edge does not lead from an item
     *     to one of the next layer
     */
    static Placement place(List<List<Item>> layers, List<Edge> edges, Spacings spacings) {
        BrandesKoepf graph = new BrandesKoepf(layers, edges, spacings);
        graph.markConflicts();
        Alignment[] all = Alignment.values();
        double[][] x = new double[all.length][];
        double[] widths = new double[all.length];
        for (Alignment alignment : all) {
            x[alignment.ordinal()] = graph.align(alignment);
            widths[alignment.ordinal()] = graph.moveToMargin(x[alignment.ordinal()]);
        }
        double narrowest = Arrays.stream(widths).min().orElseThrow();
        Map<Alignment, Map<String, Double>> alignments = new EnumMap<>(Alignment.class);
        for (Alignment alignment : all) {
            // An UP alignment meets the narrowest one at the right side, a DOWN one at the left.
            if (alignment.up) {
                for (int v = 0; v < graph.items.size(); v++) {
                    x[alignment.ordinal()][v] += narrowest - widths[alignment.ordinal()];
                }
            }
            alignments.put(alignment, graph.byId(x[alignment.ordinal()]));
        }
        double[] balanced = new double[graph.items.size()];
        for (int v = 0; v < balanced.length; v++) {
            double[] values = {x[0][v], x[1][v], x[2][v], x[3][v]};
            Arrays.sort(values);
            balanced[v] = (values[1] + values[2]) / 2;
        }
        graph.moveToMargin(balanced);
        return new Placement(graph.byId(balanced), Collections.unmodifiableMap(alignments));
    }

    /** Moves the leftmost item to the margin and returns the width of the drawing. */
    private double moveToMargin(double[] x) {
        double left = Arrays.stream(x).min().orElse(0);
        double right = MARGIN;
        for (int v = 0; v < x.length; v++) {
            x[v] += MARGIN - left;
            right = Math.max(right, x[v] + items.get(v).width());
        }
        return right - MARGIN;
    }

    private Map<String, Double> byId(double[] x) {
        Map<String, Double> result = new LinkedHashMap<>();
        for (int v = 0; v < x.length; v++) {
            result.put(items.get(v).id(), x[v]);
        }
        return Collections.unmodifiableMap(result);
    }

    /** Marks the conflicts of type 1 in one pass over each pair of layers, as in the paper. */
    private void markConflicts() {
        int[] position = positions(layers);
        for (int i = 1; i < layers.length; i++) {
            int[] layer = layers[i];
            int low = 0;
            int next = 0;
            for (int j = 0; j < layer.length; j++) {
                int inner = innerPredecessor(layer[j]);
                if (inner < 0 && j < layer.length - 1) {
                    continue;
                }
                int high = inner < 0 ? layers[i - 1].length - 1 : position[inner];
                for (; next <= j; next++) {
                    for (Link link : predecessors.get(layer[next])) {
                        if (position[link.other()] < low || position[link.other()] > high) {
                            conflicts[link.edge()] = true;
                        }
                    }
                }
                low = high;
            }
        }
    }

    /** Returns the dummy from which an edge leads to this dummy, or -1. */
    private int innerPredecessor(int v) {
        if (items.get(v).dummy()) {
            for (Link link : predecessors.get(v)) {
                if (items.get(link.other()).dummy()) {
                    return link.other();
                }
            }
        }
        return -1;
    }

    private int[] positions(int[][] order) {
        int[] position = new int[items.size()];
        for (int[] layer : order) {
            for (int j = 0; j < layer.length; j++) {
                position[layer[j]] = j;
            }
        }
        return position;
    }

    /**
     * Returns the left sides of one alignment. All four run the same code: the layers are taken in
     * the order of the sweep, and UP works on the mirror image.
     */
    private double[] align(Alignment alignment) {
        int[][] order = new int[layers.length][];
        for (int i = 0; i < order.length; i++) {
            int[] layer = layers[alignment.forward ? i : order.length - 1 - i];
            order[i] = new int[layer.length];
            for (int j = 0; j < layer.length; j++) {
                order[i][j] = layer[alignment.up ? layer.length - 1 - j : j];
            }
        }
        List<List<Link>> back = backLinks(alignment, positions(order));
        double[] x = compact(order, back);
        if (alignment.up) {
            for (int v = 0; v < x.length; v++) {
                x[v] = -(x[v] + items.get(v).width());
            }
        }
        return x;
    }

    /** Returns for each item its edges to the layer before it in the sweep, from left to right. */
    private List<List<Link>> backLinks(Alignment alignment, int[] position) {
        List<List<Link>> back = new ArrayList<>(items.size());
        Comparator<Link> leftToRight = Comparator.<Link>comparingInt(link -> position[link.other()])
                .thenComparingDouble(Link::otherOffset);
        for (int v = 0; v < items.size(); v++) {
            List<Link> links = new ArrayList<>();
            for (Link link : (alignment.forward ? predecessors : successors).get(v)) {
                if (alignment.up) {
                    links.add(new Link(
                            link.other(),
                            items.get(v).width() - link.ownOffset(),
                            items.get(link.other()).width() - link.otherOffset(),
                            link.edge()));
                } else {
                    links.add(link);
                }
            }
            links.sort(leftToRight);
            back.add(links);
        }
        return back;
    }

    /**
     * The blocks of one alignment: the first item of the block of each item, the offset of the item
     * within its block, the items of each block and the neighbor to the left of each item, or -1.
     */
    private record Blocks(int[] root, double[] inner, List<List<Integer>> members, int[] beside) {}

    /** The vertical alignment: joins each item with a median neighbor into blocks. */
    private Blocks blocks(int[][] order, List<List<Link>> back) {
        int n = items.size();
        int[] root = new int[n];
        Arrays.setAll(root, v -> v);
        double[] inner = new double[n];
        int[] position = positions(order);
        for (int i = 1; i < order.length; i++) {
            int reached = -1;
            for (int v : order[i]) {
                List<Link> links = back.get(v);
                int degree = links.size();
                for (int m = (degree - 1) / 2; degree > 0 && m <= degree / 2; m++) {
                    Link link = links.get(m);
                    int u = link.other();
                    if (root[v] == v && !conflicts[link.edge()] && reached < position[u]) {
                        root[v] = root[u];
                        inner[v] = inner[u] + link.otherOffset() - link.ownOffset();
                        reached = position[u];
                    }
                }
            }
        }
        double[] least = new double[n];
        List<List<Integer>> members = new ArrayList<>(n);
        for (int v = 0; v < n; v++) {
            members.add(new ArrayList<>());
        }
        int[] beside = new int[n];
        for (int[] layer : order) {
            for (int j = 0; j < layer.length; j++) {
                int v = layer[j];
                members.get(root[v]).add(v);
                least[root[v]] = Math.min(least[root[v]], inner[v]);
                beside[v] = j > 0 ? layer[j - 1] : -1;
            }
        }
        // Offsets are counted from the leftmost item of the block.
        for (int v = 0; v < n; v++) {
            inner[v] -= least[root[v]];
        }
        return new Blocks(root, inner, members, beside);
    }

    /** Aligns the items into blocks and packs the blocks to the left. */
    private double[] compact(int[][] order, List<List<Link>> back) {
        Blocks blocks = blocks(order, back);
        int[] root = blocks.root();
        double[] blockX = new double[items.size()];
        boolean[] placed = new boolean[items.size()];
        int[] checked = new int[items.size()];
        // A block waits for the blocks to its left; an explicit stack, as the chain may be long.
        Deque<Integer> waiting = new ArrayDeque<>();
        for (int[] layer : order) {
            for (int v : layer) {
                waiting.push(root[v]);
                while (!waiting.isEmpty()) {
                    int block = waiting.peek();
                    List<Integer> own = blocks.members().get(block);
                    int first = -1;
                    while (!placed[block] && first < 0 && checked[block] < own.size()) {
                        int left = blocks.beside()[own.get(checked[block])];
                        if (left >= 0 && !placed[root[left]]) {
                            first = root[left];
                        } else {
                            checked[block]++;
                        }
                    }
                    if (first >= 0) {
                        waiting.push(first);
                    } else if (!placed[waiting.pop()]) {
                        blockX[block] = position(block, back.get(block), blocks, blockX, placed);
                        placed[block] = true;
                    }
                }
            }
        }
        double[] x = new double[items.size()];
        Arrays.setAll(x, v -> blockX[root[v]] + blocks.inner()[v]);
        return x;
    }

    /**
     * Returns the position of a block: next to the blocks on its left, or further right where an
     * edge back from its first item becomes straight.
     */
    private double position(
            int block, List<Link> back, Blocks blocks, double[] blockX, boolean[] placed) {
        int[] root = blocks.root();
        double[] inner = blocks.inner();
        double packed = 0;
        for (int member : blocks.members().get(block)) {
            int left = blocks.beside()[member];
            if (left >= 0) {
                double end = blockX[root[left]] + inner[left] + items.get(left).width();
                packed = Math.max(packed, end + gap(left, member) - inner[member]);
            }
        }
        List<Double> straight = new ArrayList<>();
        for (Link link : back) {
            int u = link.other();
            if (placed[root[u]]) {
                double port = blockX[root[u]] + inner[u] + link.otherOffset();
                straight.add(port - link.ownOffset() - inner[block]);
            }
        }
        return Math.max(packed, median(straight));
    }

    /** Returns the median of the values, or negative infinity if there are none. */
    private static double median(List<Double> values) {
        if (values.isEmpty()) {
            return Double.NEGATIVE_INFINITY;
        }
        Collections.sort(values);
        return (values.get((values.size() - 1) / 2) + values.get(values.size() / 2)) / 2;
    }

    private double gap(int left, int right) {
        boolean a = items.get(left).dummy();
        boolean b = items.get(right).dummy();
        if (a && b) {
            return spacings.dummyDummy();
        }
        return a || b ? spacings.nodeDummy() : spacings.nodeNode();
    }
}
