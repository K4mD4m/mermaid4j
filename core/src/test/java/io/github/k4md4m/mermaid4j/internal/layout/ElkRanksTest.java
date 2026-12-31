// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class ElkRanksTest {

    @Test
    void ranksReferenceChartsLikeMermaid() {
        assertRanks("A0 B2 C1 X1", "A X, X B, C B");
        assertRanks("A0 B2 C2 D3 X1", "A X, X B, A C, B D, C D");
        assertRanks("A0 B3 C2 X1 Y2", "A X, X Y, Y B, A C, C B");
        assertRanks("A0 B3 C2 E3 X1 Y2", "A X, X Y, Y B, C B, C E");
        assertRanks("A0 B2 C0 D1 X1", "A X, X B, C D, D B");
        assertRanks("A0 B2 C1 D2 X1", "A X, X B, A C, C D");
        // a labelled edge as one edge of length 2
        assertRanks("A0 B2 C1 D2", "A B 2, A C, C D");
        assertRanks("A0 B2 C1", "A B 2, C B");
    }

    @Test
    void keepsFreeNodeAwayFromCrowdedRank() {
        assertRanks("A0 B3 C1 P2 Q2 R2 X1 Y2", "A X, X Y, Y B, X P, X Q, X R, A C, C B");
        assertRanks("A0 B3 C2 P1 Q1 R1 X1 Y2", "A X, X Y, Y B, A P, A Q, A R, A C, C B");
        assertRanks("A0 B4 C2 X1 Y2 Z3", "A X, X Y, Y Z, Z B, A C, C B");
    }

    @Test
    void keepsFreeNodeOnItsEarliestRankWhenNodeCountsTie() {
        // ranks 1 and 2 both hold two nodes, C included
        assertRanks("A0 B3 C1 P2 X1 Y2", "A X, X Y, Y B, X P, A C, C B");
    }

    @Test
    void countsLabelPassedAsNodeOnItsRank() {
        // L is the label of the edge from A to P
        assertRanks("A0 B3 C2 L1 P2 X1 Y2", "A X, X Y, Y B, A C, C B, A L, L P");
    }

    @Test
    void balancesFreeNodesInDepthFirstOrder() {
        assertRanks("A0 B3 C2 D1 X1 Y2", "A X, X Y, Y B, A C, C B, A D, D B");
        assertRanks("A0 B3 C1 D2 X1 Y2", "A D, D B, A C, C B, A X, X Y, Y B");
        assertRanks("A0 B4 C2 D3 X1 Y2 Z3", "A X, X Y, Y Z, Z B, A C, C D, D B");
        assertRanks("A0 B4 C1 D3 X1 Y2 Z3", "A C, C D, D B, A X, X Y, Y Z, Z B");
    }

    @Test
    void ranksUnconnectedPartsFromZero() {
        assertRanks("A0 B1 C0 D1 E2", "A B, C D, D E");
    }

    @Test
    void countsNodesOfLargerPartsWhenBalancing() {
        String free = "U V, V W, W T, U F, F T";
        String larger = "A B, B P, B Q, B R, B S";
        String equal = "A B, B P, B Q, B R";
        assertRanks("F2 T3 U0 V1 W2", free);
        assertRanks("A0 B1 F1 P2 Q2 R2 S2 T3 U0 V1 W2", free + ", " + larger);
        assertRanks("A0 B1 F2 P2 Q2 R2 T3 U0 V1 W2", free + ", " + equal);
        assertRanks("A0 B1 F1 P2 Q2 R2 T3 U0 V1 W2", equal + ", " + free);
    }

    @Test
    void ranksIsolatedNodesAndEmptyGraph() {
        assertArrayEquals(new int[] {0, 1, 0}, ElkRanks.rank(3, List.of(new ElkRanks.Edge(0, 1, 1))));
        assertArrayEquals(new int[0], ElkRanks.rank(0, List.of()));
    }

    @Test
    void rejectsCycle() {
        List<ElkRanks.Edge> cycle = List.of(new ElkRanks.Edge(0, 1, 1), new ElkRanks.Edge(1, 0, 1));

        assertThrows(IllegalArgumentException.class, () -> ElkRanks.rank(2, cycle));
    }

    @Test
    void keepsLongestPathRanksWhenSimplexTakesTooMuchWork() {
        int size = 3000;
        Random random = new Random(1);
        List<ElkRanks.Edge> edges = new ArrayList<>();
        // edges only lead to higher numbers, so one pass in number order finds the longest paths
        int[] expected = new int[size];
        for (int to = 1; to < size; to++) {
            for (int i = 0; i < 2; i++) {
                int from = random.nextInt(to);
                edges.add(new ElkRanks.Edge(from, to, 1));
                expected[to] = Math.max(expected[to], expected[from] + 1);
            }
        }

        assertArrayEquals(expected, ElkRanks.rank(size, edges));
    }

    /**
     * Ranks edges written as "tail head [minlen]", numbering the nodes as they first appear, and
     * compares with the expected ranks written as names followed by ranks, in name order.
     */
    private static void assertRanks(String expected, String chart) {
        Map<String, Integer> numbers = new LinkedHashMap<>();
        List<ElkRanks.Edge> edges = new ArrayList<>();
        for (String edge : chart.split(", ")) {
            String[] parts = edge.split(" ");
            int from = numbers.computeIfAbsent(parts[0], name -> numbers.size());
            int to = numbers.computeIfAbsent(parts[1], name -> numbers.size());
            int minlen = parts.length > 2 ? Integer.parseInt(parts[2]) : 1;
            edges.add(new ElkRanks.Edge(from, to, minlen));
        }
        int[] ranks = ElkRanks.rank(numbers.size(), edges);
        List<String> found = new ArrayList<>();
        new TreeMap<>(numbers).forEach((name, number) -> found.add(name + ranks[number]));
        assertEquals(expected, String.join(" ", found), chart);
    }
}
