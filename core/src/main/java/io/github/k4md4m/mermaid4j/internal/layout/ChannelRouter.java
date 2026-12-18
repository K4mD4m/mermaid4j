// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Assigns the edges between two adjacent ranks to parallel tracks ("slots") in the gap between the ranks,
 * the way the orthogonal edge router of Mermaid's ELK layout does. The class is direction neutral: the cross
 * axis is x for top-down and y for left-right layouts, and a slot is a position along the main axis.
 *
 * <p>Every edge is one horizontal segment from the cross coordinate where it leaves the source rank to the
 * one where it enters the target rank. Segments that start and end at the same coordinate are straight and
 * take no slot. For every pair of the others the router decides which one lies closer to the source rank,
 * from the vertical stubs that would overlap (critical conflicts) and from the crossings an order would
 * cause. A pair that would need opposite orders at both ends is resolved by cutting one segment in two
 * and joining the pieces by a vertical stub in a free column; the pieces are then ordered before, between
 * and after the segment that caused the cut. The slot of a segment is the longest chain of segments that
 * must lie before it.
 *
 * <p>Open approximation: ELK picks the segment to cut and breaks equal-cost cycles with a random number
 * generator that is shared with the crossing minimisation. This class cuts the segment that comes later in
 * the input (the later edge) and, among equal costs, keeps the earlier edge closer to the source.
 */
final class ChannelRouter {

    /** Distance from a node to the first slot and between two slots. */
    static final double SPACING = 20;

    /** Beyond this many non-straight segments in one gap nothing is routed, to keep the work bounded. */
    static final int MAX_SEGMENTS = 200;

    private static final double MIN_GAP = 40;
    private static final double EPS = 0.001;
    private static final double CONFLICT_THRESHOLD = 10;
    private static final double CRITICAL_FACTOR = 0.2;
    private static final int CROSSING_COST = 16;
    private static final int CRITICAL_WEIGHT = 1 << 20;
    private static final int NONE = -1;

    private ChannelRouter() {
    }

    /**
     * An edge of one gap.
     *
     * @param edge the identifier the caller uses for the edge
     * @param in the cross coordinate where the edge leaves the source rank
     * @param out the cross coordinate where the edge enters the target rank
     */
    record Segment(int edge, double in, double out) {
    }

    /**
     * The track of one routed edge.
     *
     * @param edge the identifier of the edge
     * @param slot the slot of the piece that starts at the source, counted from the source rank
     * @param split the cross coordinate of the vertical stub when the edge is cut in two, otherwise NaN
     * @param lastSlot the slot of the piece that ends at the target; equal to {@code slot} when not cut
     */
    record Channel(int edge, int slot, double split, int lastSlot) {

        /** Whether the edge changes its slot half way. */
        boolean isSplit() {
            return !Double.isNaN(split);
        }
    }

    /**
     * The result for one gap.
     *
     * @param channels one entry per non-straight edge, in input order
     * @param slots the number of slots the gap needs
     */
    record Plan(List<Channel> channels, int slots) {

        /** Makes the list immutable. */
        Plan {
            channels = List.copyOf(channels);
        }
    }

    /**
     * The height of a gap that holds the given number of slots: the distance to the first and from the last
     * slot, and the distance between slots, at least the plain spacing between ranks.
     *
     * @param slots the number of slots
     * @return the gap between the end of one rank and the start of the next
     */
    static double gap(int slots) {
        return Math.max(MIN_GAP, SPACING + Math.max(slots - 1, 0) * SPACING + SPACING);
    }

    /**
     * The distance of a slot from the end of the source rank.
     *
     * @param slot the slot number
     * @return the offset along the main axis
     */
    static double offset(int slot) {
        return SPACING + slot * SPACING;
    }

    /**
     * Routes the edges of one gap.
     *
     * @param input the edges of the gap in model order
     * @return the slots; empty when there is nothing to route or the gap has too many edges
     */
    static Plan route(List<Segment> input) {
        List<Piece> pieces = new ArrayList<>();
        for (int k = 0; k < input.size(); k++) {
            Segment s = input.get(k);
            if (Math.abs(s.in() - s.out()) >= EPS) {
                pieces.add(new Piece(k, s.in(), s.out()));
            }
        }
        if (pieces.isEmpty() || pieces.size() > MAX_SEGMENTS) {
            return new Plan(List.of(), 0);
        }
        double critical = criticalThreshold(input);
        double[] ports = ports(input);
        Deps first = dependencies(pieces, critical);
        List<int[]> cuts = chooseCuts(pieces, first, ports, critical);
        Map<Integer, double[]> columns = new HashMap<>();
        int[] firstOf = new int[pieces.size()];
        int[] lastOf = new int[pieces.size()];
        Deps deps = first;
        if (cuts.isEmpty()) {
            for (int i = 0; i < pieces.size(); i++) {
                firstOf[i] = i;
                lastOf[i] = i;
            }
        } else {
            List<Piece> all = cut(pieces, cuts, ports, critical, columns, firstOf, lastOf);
            deps = dependencies(all, critical);
            for (int[] cut : cuts) {
                int s = firstOf[cut[0]];
                int p = lastOf[cut[0]];
                int cause = firstOf[cut[1]];
                deps.force(s, p);
                deps.force(s, cause);
                deps.force(cause, p);
            }
        }
        int[] slot = slots(deps);
        int count = 0;
        List<Channel> channels = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            int owner = pieces.get(i).owner;
            double[] column = columns.get(i);
            double split = column == null ? Double.NaN : column[0];
            channels.add(new Channel(input.get(owner).edge(), slot[firstOf[i]], split, slot[lastOf[i]]));
            count = Math.max(count, Math.max(slot[firstOf[i]], slot[lastOf[i]]) + 1);
        }
        return new Plan(channels, count);
    }

    /** One horizontal piece: a whole edge or half of a cut edge. */
    private record Piece(int owner, double in, double out) {

        double start() {
            return Math.min(in, out);
        }

        double end() {
            return Math.max(in, out);
        }
    }

    /** Dependencies between pieces: {@code weight[a][b] >= 0} means a lies closer to the source than b. */
    private static final class Deps {
        final int[][] weight;

        Deps(int n) {
            weight = new int[n][n];
            for (int[] row : weight) {
                Arrays.fill(row, NONE);
            }
        }

        boolean critical(int a, int b) {
            return weight[a][b] >= CRITICAL_WEIGHT;
        }

        void force(int before, int after) {
            weight[before][after] = CRITICAL_WEIGHT;
            weight[after][before] = NONE;
        }
    }

    /** One fifth of the smallest distance between two neighbouring distinct ports of one side. */
    private static double criticalThreshold(List<Segment> input) {
        double[] in = new double[input.size()];
        double[] out = new double[input.size()];
        for (int i = 0; i < in.length; i++) {
            in[i] = input.get(i).in();
            out[i] = input.get(i).out();
        }
        double best = Math.min(smallestStep(in), smallestStep(out));
        return best == Double.MAX_VALUE ? 0 : CRITICAL_FACTOR * best;
    }

    private static double smallestStep(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        double best = Double.MAX_VALUE;
        for (int i = 1; i < sorted.length; i++) {
            double d = sorted[i] - sorted[i - 1];
            if (d >= EPS) {
                best = Math.min(best, d);
            }
        }
        return best;
    }

    /** All distinct port coordinates of the gap, ascending. */
    private static double[] ports(List<Segment> input) {
        double[] all = new double[2 * input.size()];
        for (int i = 0; i < input.size(); i++) {
            all[2 * i] = input.get(i).in();
            all[2 * i + 1] = input.get(i).out();
        }
        Arrays.sort(all);
        double[] distinct = new double[all.length];
        int n = 0;
        for (double v : all) {
            if (n == 0 || v - distinct[n - 1] >= EPS) {
                distinct[n++] = v;
            }
        }
        return Arrays.copyOf(distinct, n);
    }

    private static Deps dependencies(List<Piece> pieces, double critical) {
        int n = pieces.size();
        Deps deps = new Deps(n);
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                Piece a = pieces.get(i);
                Piece b = pieces.get(j);
                boolean abCritical = Math.abs(a.out() - b.in()) < critical + EPS;
                boolean baCritical = Math.abs(b.out() - a.in()) < critical + EPS;
                if (abCritical || baCritical) {
                    // the forbidden order is replaced by the opposite critical dependency
                    if (abCritical) {
                        deps.weight[j][i] = CRITICAL_WEIGHT;
                    }
                    if (baCritical) {
                        deps.weight[i][j] = CRITICAL_WEIGHT;
                    }
                    continue;
                }
                int ab = cost(a, b);
                int ba = cost(b, a);
                if (ab < ba) {
                    deps.weight[i][j] = ba - ab;
                } else if (ba < ab) {
                    deps.weight[j][i] = ab - ba;
                } else if (ab != 0) {
                    deps.weight[i][j] = 0;
                    deps.weight[j][i] = 0;
                }
            }
        }
        return deps;
    }

    /** The cost of putting {@code first} closer to the source rank than {@code second}. */
    private static int cost(Piece first, Piece second) {
        int cost = Math.abs(first.out() - second.in()) < CONFLICT_THRESHOLD ? 1 : 0;
        if (first.out() > second.start() && first.out() < second.end()) {
            cost += CROSSING_COST;
        }
        if (second.in() > first.start() && second.in() < first.end()) {
            cost += CROSSING_COST;
        }
        return cost;
    }

    /**
     * Finds the pairs whose critical dependencies form a cycle and picks the later segment of each as the
     * one to cut. Returns {victim, cause} index pairs; a segment is used by at most one cut.
     */
    private static List<int[]> chooseCuts(List<Piece> pieces, Deps deps, double[] ports, double critical) {
        List<int[]> cuts = new ArrayList<>();
        boolean[] used = new boolean[pieces.size()];
        for (int j = 0; j < pieces.size(); j++) {
            for (int i = 0; i < j; i++) {
                if (deps.critical(i, j) && deps.critical(j, i) && !used[i] && !used[j]
                        && !Double.isNaN(bestColumn(pieces, j, ports, critical))) {
                    used[i] = true;
                    used[j] = true;
                    cuts.add(new int[] {j, i});
                }
            }
        }
        return cuts;
    }

    /** Replaces every cut segment by its two pieces; fills the index of the first and last piece of every segment. */
    private static List<Piece> cut(List<Piece> pieces, List<int[]> cuts, double[] ports, double critical,
            Map<Integer, double[]> columns, int[] firstOf, int[] lastOf) {
        boolean[] cutAt = new boolean[pieces.size()];
        for (int[] c : cuts) {
            cutAt[c[0]] = true;
        }
        List<Piece> all = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
            firstOf[i] = all.size();
            if (cutAt[i]) {
                double column = bestColumn(pieces, i, ports, critical);
                columns.put(i, new double[] {column});
                all.add(new Piece(p.owner, p.in, column));
                lastOf[i] = all.size();
                all.add(new Piece(p.owner, column, p.out));
            } else {
                lastOf[i] = all.size();
                all.add(p);
            }
        }
        return all;
    }

    /**
     * The centre of the best free area on the span of a segment, or NaN when there is none. A free area lies
     * between two neighbouring ports, is at least twice the critical threshold wide and shrinks by that
     * threshold on both sides; the best one is crossed by the fewest other segments, then the widest.
     */
    private static double bestColumn(List<Piece> pieces, int victim, double[] ports, double critical) {
        Piece v = pieces.get(victim);
        double best = Double.NaN;
        int bestCrossings = Integer.MAX_VALUE;
        double bestWidth = -1;
        for (int k = 0; k + 1 < ports.length; k++) {
            double lo = ports[k];
            double hi = ports[k + 1];
            if (lo < v.start() - EPS || hi > v.end() + EPS || hi - lo < 2 * critical - EPS) {
                continue;
            }
            int crossings = 0;
            for (int i = 0; i < pieces.size(); i++) {
                if (i != victim && pieces.get(i).start() <= lo + EPS && pieces.get(i).end() >= hi - EPS) {
                    crossings++;
                }
            }
            double width = hi - lo - 2 * critical;
            if (crossings < bestCrossings || crossings == bestCrossings && width > bestWidth + EPS) {
                best = (lo + hi) / 2;
                bestCrossings = crossings;
                bestWidth = width;
            }
        }
        return best;
    }

    /**
     * Orders the pieces with a greedy feedback arc set (reversing the cheapest dependencies that point backwards,
     * dropping those of weight zero) and returns the longest chain before each piece.
     */
    private static int[] slots(Deps deps) {
        int n = deps.weight.length;
        int[] order = order(deps.weight);
        int[] pos = new int[n];
        for (int p = 0; p < n; p++) {
            pos[order[p]] = p;
        }
        boolean[][] after = new boolean[n][n];
        for (int a = 0; a < n; a++) {
            for (int b = 0; b < n; b++) {
                int w = deps.weight[a][b];
                if (w == NONE) {
                    continue;
                }
                if (pos[a] < pos[b]) {
                    after[a][b] = true;
                } else if (w != 0) {
                    after[b][a] = true;
                }
            }
        }
        int[] slot = new int[n];
        for (int p = 0; p < n; p++) {
            int v = order[p];
            for (int u = 0; u < n; u++) {
                if (after[u][v]) {
                    slot[v] = Math.max(slot[v], slot[u] + 1);
                }
            }
        }
        return slot;
    }

    /**
     * Linear order that keeps as much dependency weight as possible pointing forwards: pieces without outgoing
     * weight go to the end in the order they are found, pieces without incoming weight to the start, and when
     * neither exists the piece with the largest outgoing minus incoming weight goes to the start. Ties are
     * decided by the lowest index (ELK uses its random generator).
     */
    private static int[] order(int[][] weight) {
        int n = weight.length;
        long[] outWeight = new long[n];
        long[] inWeight = new long[n];
        for (int a = 0; a < n; a++) {
            for (int b = 0; b < n; b++) {
                if (weight[a][b] != NONE) {
                    outWeight[a] += weight[a][b];
                    inWeight[b] += weight[a][b];
                }
            }
        }
        ArrayDeque<Integer> sinks = new java.util.ArrayDeque<>();
        ArrayDeque<Integer> sources = new java.util.ArrayDeque<>();
        for (int v = 0; v < n; v++) {
            if (outWeight[v] == 0) {
                sinks.add(v);
            } else if (inWeight[v] == 0) {
                sources.add(v);
            }
        }
        boolean[] gone = new boolean[n];
        int[] order = new int[n];
        int head = 0;
        int tail = n - 1;
        int left = n;
        while (left > 0) {
            int pick = -1;
            boolean toTail = false;
            if (!sinks.isEmpty()) {
                pick = sinks.poll();
                toTail = true;
            } else if (!sources.isEmpty()) {
                pick = sources.poll();
            } else {
                for (int v = 0; v < n; v++) {
                    if (!gone[v] && (pick < 0 || outWeight[v] - inWeight[v] > outWeight[pick] - inWeight[pick])) {
                        pick = v;
                    }
                }
            }
            if (gone[pick]) {
                continue;
            }
            gone[pick] = true;
            left--;
            order[toTail ? tail-- : head++] = pick;
            for (int u = 0; u < n; u++) {
                if (gone[u]) {
                    continue;
                }
                if (weight[u][pick] != NONE) {
                    outWeight[u] -= weight[u][pick];
                    if (outWeight[u] <= 0 && inWeight[u] > 0) {
                        sinks.add(u);
                    }
                }
                if (weight[pick][u] != NONE) {
                    inWeight[u] -= weight[pick][u];
                    if (inWeight[u] <= 0 && outWeight[u] > 0) {
                        sources.add(u);
                    }
                }
            }
        }
        return order;
    }
}
