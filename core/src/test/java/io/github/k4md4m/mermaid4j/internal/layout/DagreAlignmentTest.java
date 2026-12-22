// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.DagreAlignment.Alignment;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAlignment.Conflict;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.Dummy;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.EdgeData;
import io.github.k4md4m.mermaid4j.internal.layout.DagreAttributes.NodeData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DagreAlignmentTest {

    // A flowchart with three subgraphs; border sides (bl, br) get their rank appended to the id.
    private static final List<String> RANKS = List.of(
            "blC btC brC",
            "blC UI brC",
            "blC d12 d21 d10 brC",
            "blC d13 d22 d11 brC blS btS brS",
            "blC Cache d23 brC blS API brS",
            "blC bbC d24 brC blS d14 d16 brS",
            "blS d25 d15 d17 brS",
            "blS Auth Orders brS",
            "blS bbS d18 brS",
            "d19",
            "blT btT d20 brT",
            "blT DB brT",
            "blT bbT brT");

    private final DagreGraph<NodeData, EdgeData> graph = new DagreGraph<>();
    private final List<List<String>> layers = new ArrayList<>();
    private final Map<String, List<String>> sides = new LinkedHashMap<>();

    DagreAlignmentTest() {
        for (int rank = 0; rank < RANKS.size(); rank++) {
            List<String> layer = new ArrayList<>();
            for (String name : RANKS.get(rank).split(" ")) {
                boolean side = name.startsWith("bl") || name.startsWith("br");
                String id = side ? name + rank : name;
                NodeData data = new NodeData();
                data.order = layer.size();
                if (side || name.startsWith("bt") || name.startsWith("bb")) {
                    data.dummy = Dummy.BORDER;
                } else if (name.startsWith("d")) {
                    data.dummy = Dummy.EDGE;
                }
                graph.setNode(id, data);
                layer.add(id);
                if (side) {
                    sides.computeIfAbsent(name, key -> new ArrayList<>()).add(id);
                }
            }
            layers.add(layer);
        }
        sides.values().forEach(this::path);
        path("UI d10 d11 API");
        path("UI d12 d13 Cache");
        path("UI d21 d22 d23 d24 d25 Auth");
        path("API d14 d15 Auth");
        path("API d16 d17 Orders d18 d19 d20 DB");
    }

    @Test
    void findsSegmentCrossingSubgraphSideAsType1() {
        assertEquals(
                Set.of(new Conflict("API", "d11")),
                DagreAlignment.findType1Conflicts(graph, layers));
    }

    @Test
    void findsInnerSegmentCrossingSubgraphSideAsType2() {
        assertEquals(
                Set.of(new Conflict("d24", "d25")),
                DagreAlignment.findType2Conflicts(graph, layers));
    }

    @Test
    void alignsTowardsUpperLeftNeighbors() {
        Set<Set<String>> blocks = blocks(alignments().get("ul"));

        assertContains(blocks, "UI d12 d13 Cache");
        assertContains(blocks, "d21 d22 d23 d24");
        assertContains(blocks, "API d14 d15");
        assertContains(blocks, "d16 d17 Orders d18 d19 d20 DB");
        assertContains(blocks, "d25 Auth");
    }

    @Test
    void alignsTowardsLowerRightNeighbors() {
        Alignment alignment = alignments().get("dr");
        Set<Set<String>> blocks = blocks(alignment);

        assertContains(blocks, "DB d20 d19 d18 Orders d17 d16 API");
        assertContains(blocks, "Auth d15 d14");
        assertContains(blocks, "d24 d23 d22 d21 UI");
        assertEquals("DB", alignment.root().get("API"));
        assertEquals("d20", alignment.align().get("DB"));
        assertEquals("DB", alignment.align().get("API"));
    }

    @Test
    void keepsEverySubgraphSideInOneBlock() {
        Map<String, Alignment> alignments = alignments();

        assertEquals(List.of("ul", "ur", "dl", "dr"), List.copyOf(alignments.keySet()));
        for (Alignment alignment : alignments.values()) {
            Set<Set<String>> blocks = blocks(alignment);
            for (List<String> side : sides.values()) {
                assertTrue(blocks.contains(Set.copyOf(side)), side::toString);
            }
        }
    }

    private void path(String ids) {
        path(List.of(ids.split(" ")));
    }

    private void path(List<String> ids) {
        for (int i = 1; i < ids.size(); i++) {
            graph.setEdge(ids.get(i - 1), ids.get(i), "", new EdgeData());
        }
    }

    private Map<String, Alignment> alignments() {
        Set<Conflict> conflicts =
                new LinkedHashSet<>(DagreAlignment.findType1Conflicts(graph, layers));
        conflicts.addAll(DagreAlignment.findType2Conflicts(graph, layers));
        return DagreAlignment.alignments(graph, layers, conflicts);
    }

    private static Set<Set<String>> blocks(Alignment alignment) {
        Map<String, Set<String>> blocks = new LinkedHashMap<>();
        alignment.root().forEach((id, root) ->
                blocks.computeIfAbsent(root, key -> new LinkedHashSet<>()).add(id));
        return Set.copyOf(blocks.values());
    }

    private static void assertContains(Set<Set<String>> blocks, String ids) {
        assertTrue(blocks.contains(Set.of(ids.split(" "))), () -> ids + " not in " + blocks);
    }
}
