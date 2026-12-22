// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.BrandesKoepf.Alignment;
import io.github.k4md4m.mermaid4j.internal.layout.BrandesKoepf.Edge;
import io.github.k4md4m.mermaid4j.internal.layout.BrandesKoepf.Item;
import io.github.k4md4m.mermaid4j.internal.layout.BrandesKoepf.Placement;
import io.github.k4md4m.mermaid4j.internal.layout.BrandesKoepf.Spacings;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The expected positions of the docs-101 root graph and its variants are those of ELK (elkjs
 * 0.12.2). "d1" is the dummy of the edge from two to c2, "d2" of the edge from three to two.
 */
class BrandesKoepfTest {

    private static final Spacings SPACINGS = new Spacings(40, 20, 20);

    @Test
    void placesTheRootGraphOfDocs101() {
        Placement placement = docs101(244, 57.1333);

        assertPositions(placement, "one", 12, "three", 131.5, "two", 171.5, "d1", 276, "d2", 303.5);
    }

    @Test
    void shiftsTheFourAlignmentsToTheNarrowestOne() {
        Placement placement = docs101(244, 57.1333);

        assertAlignments(placement, "three", 131.5, 131.5, 131.5, 144.5);
        assertAlignments(placement, "one", 12, -1, 12, 12);
        // ELK has 276 for RIGHTUP; the value is an outer one and does not reach the result.
        assertAlignments(placement, "d1", 276, 267, 276, 289);
        assertAlignments(placement, "d2", 321, 288, 297, 310);
        assertAlignments(placement, "two", 176, 167, 14.13, 189);
    }

    @Test
    void movesTheTargetWithAWiderNeighbor() {
        // "one" is 24 wider. Its exit port at 55 and entry port at 188 are assumed, not from ELK.
        Placement placement = docs101(268, 55);

        assertAlignments(placement, "two", 200, 191, 12, 200);
        assertPositions(placement, "one", 12, "three", 155.5, "two", 195.5);
    }

    @Test
    void placesTheGraphWithoutTheEdgeFromThreeToTwo() {
        Placement placement = BrandesKoepf.place(
                List.of(
                        List.of(Item.node("three", 244.5)),
                        List.of(Item.node("one", 244), Item.dummy("d1")),
                        List.of(Item.node("two", 200))),
                List.of(
                        new Edge("three", "one", 55.5, 188),
                        new Edge("three", "d1", 144.5, 0),
                        new Edge("one", "two", 57.1333, 70),
                        new Edge("d1", "two", 0, 130)),
                SPACINGS);

        assertAlignments(placement, "two", 146, 146, 12, 12);
        assertPositions(placement, "one", 12, "three", 138, "two", 72.57);
    }

    @Test
    void placesAWiderTargetWithItsPorts() {
        Placement placement = BrandesKoepf.place(
                docs101Layers(244, 248),
                docs101Edges(57.1333, 67, 124, 181),
                SPACINGS);

        assertAlignments(placement, "two", 137.87, 137.87, 12, 165);
        assertPositions(placement, "two", 144.93);
    }

    @Test
    void keepsAnEdgeBetweenDummiesStraightWhenAnotherEdgeCrossesIt() {
        Placement placement = BrandesKoepf.place(
                List.of(
                        List.of(Item.dummy("d1"), Item.node("a", 100)),
                        List.of(Item.node("b", 100), Item.dummy("d2"))),
                List.of(new Edge("d1", "d2", 0, 0), new Edge("a", "b", 50, 50)),
                SPACINGS);

        for (Map<String, Double> x : placement.alignments().values()) {
            assertEquals(x.get("d1"), x.get("d2"), 1e-9, placement.alignments().toString());
        }
    }

    @Test
    void placesASingleItemAtTheMargin() {
        Placement placement = BrandesKoepf.place(
                List.of(List.of(Item.node("a", 100))), List.of(), SPACINGS);

        assertEquals(Map.of("a", 12.0), placement.positions());
    }

    @Test
    void placesNothingForAnEmptyGraph() {
        Placement placement = BrandesKoepf.place(List.of(), List.of(), SPACINGS);

        assertTrue(placement.positions().isEmpty());
    }

    @Test
    void rejectsAnEdgeThatDoesNotLeadToTheNextLayer() {
        List<List<Item>> layers = List.of(List.of(Item.node("a", 10)), List.of(Item.node("b", 10)));
        List<Edge> edges = List.of(new Edge("b", "a", 0, 0));

        assertThrows(IllegalArgumentException.class,
                () -> BrandesKoepf.place(layers, edges, SPACINGS));
    }

    @Test
    void rejectsADuplicateItem() {
        List<List<Item>> layers = List.of(List.of(Item.node("a", 10), Item.node("a", 10)));

        assertThrows(IllegalArgumentException.class,
                () -> BrandesKoepf.place(layers, List.of(), SPACINGS));
    }

    private static Placement docs101(double oneWidth, double oneExit) {
        return BrandesKoepf.place(
                docs101Layers(oneWidth, 200), docs101Edges(oneExit, 55, 100, 145), SPACINGS);
    }

    private static List<List<Item>> docs101Layers(double oneWidth, double twoWidth) {
        return List.of(
                List.of(Item.node("three", 244.5)),
                List.of(Item.node("one", oneWidth), Item.dummy("d1"), Item.dummy("d2")),
                List.of(Item.node("two", twoWidth)));
    }

    private static List<Edge> docs101Edges(double oneExit, double port1, double port2, double port3) {
        return List.of(
                new Edge("three", "one", 55.5, 188),
                new Edge("three", "d1", 144.5, 0),
                new Edge("three", "d2", 156.5, 0),
                new Edge("one", "two", oneExit, port1),
                new Edge("d1", "two", 0, port2),
                new Edge("d2", "two", 0, port3));
    }

    /** Checks pairs of an item id and its expected balanced position. */
    private static void assertPositions(Placement placement, Object... expected) {
        for (int i = 0; i < expected.length; i += 2) {
            String id = (String) expected[i];
            double x = ((Number) expected[i + 1]).doubleValue();
            assertEquals(x, placement.positions().get(id), 0.5,
                    id + " " + placement.alignments());
        }
    }

    /** Checks the position of an item in each alignment, in the order of {@link Alignment}. */
    private static void assertAlignments(Placement placement, String id, double... expected) {
        for (Alignment alignment : Alignment.values()) {
            assertEquals(expected[alignment.ordinal()], placement.alignments().get(alignment).get(id),
                    0.5, id + " in " + alignment);
        }
    }
}
