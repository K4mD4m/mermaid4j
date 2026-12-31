// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.BrandesKoepf.Edge;
import io.github.k4md4m.mermaid4j.internal.layout.BrandesKoepf.Item;
import io.github.k4md4m.mermaid4j.internal.layout.CrossedLayers.Result;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The expected positions of the docs-101 root graph and its variant are those of ELK. */
class CrossedLayersTest {

    private static final List<Item> DOCS_101 =
            List.of(Item.node("three", 244.5), Item.node("two", 200), Item.node("one", 244));

    @Test
    void placesTheRootGraphOfDocs101() {
        Result result = CrossedLayers.place(DOCS_101, List.of(
                new Edge("three", "one", 55.5, 188),
                new Edge("one", "two", 57.1333, 55),
                new Edge("three", "two", 156.5, 145),
                new Edge("three", "two", 144.5, 100)));

        assertSpot(result, "three", 0, 131.5);
        assertSpot(result, "one", 1, 12);
        assertSpot(result, "two", 2, 171.5);
        assertTrue(result.lines().get(0).isEmpty());
        assertTrue(result.lines().get(1).isEmpty());
        assertEquals(303.5, result.lines().get(2).get(1), 0.5);
        assertEquals(276, result.lines().get(3).get(1), 0.5);
    }

    @Test
    void placesTheGraphWithoutTheEdgeFromThreeToTwo() {
        Result result = CrossedLayers.place(DOCS_101, List.of(
                new Edge("three", "one", 55.5, 188),
                new Edge("one", "two", 57.1333, 70),
                new Edge("three", "two", 144.5, 130)));

        assertSpot(result, "two", 2, 72.57);
        assertSpot(result, "three", 0, 138);
    }

    @Test
    void layersByTheLongestPathAndGivesALineForEveryPassedLayer() {
        Result result = CrossedLayers.place(
                List.of(Item.node("a", 100), Item.node("b", 100), Item.node("c", 100), Item.node("d", 100)),
                List.of(
                        new Edge("a", "d", 80, 80),
                        new Edge("a", "b", 20, 50),
                        new Edge("b", "c", 50, 50),
                        new Edge("c", "d", 50, 20)));

        assertEquals(3, result.items().get("d").layer());
        assertEquals(List.of(1, 2), List.copyOf(result.lines().get(0).keySet()));
    }

    @Test
    void keepsRoomForTheLabelOfALongEdge() {
        List<Item> items = List.of(Item.node("a", 100), Item.node("b", 100), Item.node("c", 100));
        List<Edge> edges = List.of(new Edge("a", "b", 50, 50), new Edge("b", "c", 50, 50), new Edge("a", "c", 80, 80));

        Result result = CrossedLayers.place(items, edges, new double[] {0, 0, 60});

        double middle = result.lines().get(2).get(1);
        assertEquals(result.items().get("b").start() + 100 + 20 + 30, middle, 0.5);
    }

    @Test
    void putsAnItemNoEdgeReachesAfterTheOthersOfItsGivenLayer() {
        List<Item> items = List.of(
                Item.node("late", 100), Item.node("a", 100), Item.node("x", 100), Item.node("b", 100));

        Result result = CrossedLayers.place(items,
                List.of(new Edge("a", "x", 50, 50), new Edge("x", "b", 50, 30), new Edge("late", "b", 50, 70)),
                new double[3], Map.of("late", 1, "a", 0, "x", 1, "b", 2));

        assertEquals(1, result.items().get("late").layer());
        assertTrue(result.items().get("x").start() < result.items().get("late").start(),
                result.items().toString());
    }

    @Test
    void ordersALayerByThePortsBeforeItThenByEdgeOrder() {
        List<Item> items = List.of(
                Item.node("a", 100), Item.node("late", 50), Item.node("tie", 50), Item.node("early", 50));

        Result result = CrossedLayers.place(items, List.of(
                new Edge("a", "late", 80, 25),
                new Edge("a", "early", 20, 25),
                new Edge("a", "tie", 20, 25)));

        Map<String, CrossedLayers.Spot> spots = result.items();
        assertTrue(spots.get("early").start() < spots.get("tie").start(), spots.toString());
        assertTrue(spots.get("tie").start() < spots.get("late").start(), spots.toString());
    }

    @Test
    void placesAVeryLongChain() {
        List<Item> items = new ArrayList<>();
        List<Edge> edges = new ArrayList<>();
        for (int i = 0; i < 20_000; i++) {
            items.add(Item.node("n" + i, 10));
            if (i > 0) {
                edges.add(new Edge("n" + (i - 1), "n" + i, 5, 5));
            }
        }

        assertEquals(19_999, CrossedLayers.place(items, edges).items().get("n19999").layer());
    }

    @Test
    void rejectsACycle() {
        List<Item> items = List.of(Item.node("a", 10), Item.node("b", 10), Item.node("c", 10));
        List<Edge> edges = List.of(
                new Edge("a", "b", 5, 5), new Edge("b", "c", 5, 5), new Edge("c", "b", 5, 5));

        assertThrows(IllegalArgumentException.class, () -> CrossedLayers.place(items, edges));
    }

    @Test
    void rejectsAnUnknownItemAndADuplicate() {
        List<Item> one = List.of(Item.node("a", 10));
        List<Item> twice = List.of(Item.node("a", 10), Item.node("a", 10));

        assertThrows(IllegalArgumentException.class,
                () -> CrossedLayers.place(one, List.of(new Edge("a", "b", 5, 5))));
        assertThrows(IllegalArgumentException.class, () -> CrossedLayers.place(twice, List.of()));
    }

    private static void assertSpot(Result result, String id, int layer, double start) {
        assertEquals(layer, result.items().get(id).layer(), id);
        assertEquals(start, result.items().get(id).start(), 0.5, id);
    }
}
