// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.SubgraphBlockLayout.Block;
import io.github.k4md4m.mermaid4j.internal.layout.SubgraphBlockLayout.Item;
import io.github.k4md4m.mermaid4j.internal.layout.SubgraphBlockLayout.Link;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SubgraphBlockLayoutTest {

    private static Item node(String id) {
        return new Item(id, 152, 45);
    }

    @Test
    void stacksChainWithLayerGapInTopBottom() {
        Block block = SubgraphBlockLayout.layout(List.of(node("b1"), node("b2")),
                List.of(new Link("b1", "b2")), "TB");
        assertEquals(69, block.centers().get("b2").y() - block.centers().get("b1").y(), 1e-9);
        assertEquals(block.centers().get("b1").x(), block.centers().get("b2").x(), 1e-9);
        assertEquals(114, block.height(), 1e-9);
        assertEquals(152, block.width(), 1e-9);
    }

    @Test
    void reversesChainInRightToLeft() {
        Block block = SubgraphBlockLayout.layout(List.of(node("i1"), node("f1")),
                List.of(new Link("i1", "f1")), "RL");
        assertEquals(176, block.centers().get("i1").x() - block.centers().get("f1").x(), 1e-9);
    }

    @Test
    void reversesChainInBottomTop() {
        Block block = SubgraphBlockLayout.layout(List.of(node("i2"), node("f2")),
                List.of(new Link("i2", "f2")), "BT");
        assertEquals(69, block.centers().get("i2").y() - block.centers().get("f2").y(), 1e-9);
    }

    @Test
    void centresNestedBlocksOfDifferentWidth() {
        Block block = SubgraphBlockLayout.layout(
                List.of(new Item("B1", 376, 117), new Item("B2", 200, 186)),
                List.of(new Link("B1", "B2")), "TB");
        Point b1 = block.centers().get("B1");
        Point b2 = block.centers().get("B2");
        assertEquals(b1.x(), b2.x(), 1e-9);
        assertEquals(24, (b2.y() - 93) - (b1.y() + 58.5), 1e-9);
    }

    @Test
    void separatesSiblingsOfOneLayerBy50() {
        Block block = SubgraphBlockLayout.layout(List.of(node("a"), node("b")), List.of(), "TB");
        assertEquals(202, block.centers().get("b").x() - block.centers().get("a").x(), 1e-9);
        assertEquals(block.centers().get("a").y(), block.centers().get("b").y(), 1e-9);
    }

    @Test
    void widensLayerGapWhenEdgeBends() {
        Block block = SubgraphBlockLayout.layout(List.of(node("a"), node("b"), node("c")),
                List.of(new Link("a", "b"), new Link("a", "c")), "TB");
        assertEquals(60 + 45, block.centers().get("b").y() - block.centers().get("a").y(), 1e-9);
    }

    @Test
    void labelledEdgeWidensLayerGap() {
        Block block = SubgraphBlockLayout.layout(
                List.of(new Item("a", 150, 45), new Item("b", 150, 45)),
                List.of(new Link("a", "b", 74)), "LR");
        double gap = (block.centers().get("b").x() - 75) - (block.centers().get("a").x() + 75);
        assertEquals(122, gap, 1e-9);
    }

    @Test
    void addsBentGapToLabelGap() {
        List<Item> items = List.of(node("a"), node("b"), node("c"));
        Block bent = SubgraphBlockLayout.layout(items,
                List.of(new Link("a", "b", 21), new Link("a", "c", 21)), "TB");
        Block straight = SubgraphBlockLayout.layout(items.subList(0, 2), List.of(new Link("a", "b", 21)), "TB");
        assertEquals(105 + 45, bent.centers().get("b").y() - bent.centers().get("a").y(), 1e-9);
        assertEquals(69 + 45, straight.centers().get("b").y() - straight.centers().get("a").y(), 1e-9);
    }

    @Test
    void centresMemberOnMiddleOfThreeNeighbours() {
        var items = List.of(node("a"), node("b"), node("c"), new Item("d", 152, 200));
        var links = List.of(new SubgraphBlockLayout.Link("a", "b"), new SubgraphBlockLayout.Link("a", "c"),
                new SubgraphBlockLayout.Link("a", "d"));
        var centers = SubgraphBlockLayout.layoutCrossed(items, links, List.of(), "LR").block().centers();
        assertEquals(centers.get("c").y(), centers.get("a").y(), 0.5);
    }

    @Test
    void movesEnteringLineTargetToEndOfItsLayer() {
        var links = List.of(new SubgraphBlockLayout.Link("a", "b"), new SubgraphBlockLayout.Link("a", "c"));
        var centers = SubgraphBlockLayout.layoutCrossed(List.of(node("a"), node("b"), node("c")), links,
                List.of(new SubgraphBlockLayout.Crossing("b", true)), "LR").block().centers();
        assertTrue(centers.get("b").y() > centers.get("c").y());
    }

    @Test
    void leavingLinePassesBeforePrecededMember() {
        var placed = SubgraphBlockLayout.layoutCrossed(List.of(node("a"), node("b")),
                List.of(new SubgraphBlockLayout.Link("a", "b")),
                List.of(new SubgraphBlockLayout.Crossing("a", false, List.of("b"))), "LR");
        assertTrue(placed.ports().get(0) < placed.block().centers().get("b").y());
    }

    @Test
    void loneMemberDoesNotBendAChain() {
        Block block = SubgraphBlockLayout.layout(List.of(node("a"), node("b"), node("c")),
                List.of(new Link("a", "b")), "LR");
        Point a = block.centers().get("a");
        Point b = block.centers().get("b");
        assertEquals(a.y(), b.y(), 1e-9);
        assertEquals(24 + 152, b.x() - a.x(), 1e-9);
        assertEquals(a.x(), block.centers().get("c").x(), 1e-9);
        assertEquals(45 + 50, block.centers().get("c").y() - a.y(), 1e-9);
        assertEquals(140, block.height(), 1e-9);
    }

    @Test
    void labelWidensOnlyItsOwnComponent() {
        Block block = SubgraphBlockLayout.layout(List.of(node("a"), node("b"), node("c"), node("d")),
                List.of(new Link("a", "b", 66), new Link("c", "d")), "TB");
        assertEquals(45 + 114, block.centers().get("b").y() - block.centers().get("a").y(), 1e-9);
        assertEquals(45 + 24, block.centers().get("d").y() - block.centers().get("c").y(), 1e-9);
        assertEquals(204, block.height(), 1e-9);
    }

    @Test
    void componentsStartAtTheFirstLayerInRightToLeft() {
        Block block = SubgraphBlockLayout.layout(List.of(node("a"), node("b"), node("c"), node("d"), node("e")),
                List.of(new Link("a", "b"), new Link("c", "d"), new Link("d", "e")), "RL");
        assertEquals(block.centers().get("a").x(), block.centers().get("c").x(), 1e-9);
        assertEquals(block.width() - 76, block.centers().get("a").x(), 1e-9);
        assertEquals(76, block.centers().get("e").x(), 1e-9);
    }

    @Test
    void connectedBlockIsUnchanged() {
        Block block = SubgraphBlockLayout.layout(List.of(node("a"), node("b"), node("c")),
                List.of(new Link("a", "c"), new Link("b", "c")), "TB");
        assertEquals(new Point(76, 22.5), block.centers().get("a"));
        assertEquals(new Point(278, 22.5), block.centers().get("b"));
        assertEquals(new Point(177, 127.5), block.centers().get("c"));
        assertEquals(354, block.width(), 1e-9);
        assertEquals(150, block.height(), 1e-9);
    }

    @Test
    void centresAChainWithAnEnteringEdge() {
        assertStraightChain(new SubgraphBlockLayout.Crossing("a", true), "LR");
        assertStraightChain(new SubgraphBlockLayout.Crossing("a", true), "TB");
    }

    @Test
    void centresAChainWithALeavingEdge() {
        assertStraightChain(new SubgraphBlockLayout.Crossing("c", false), "LR");
        assertStraightChain(new SubgraphBlockLayout.Crossing("c", false), "TB");
    }

    @Test
    void keepsASkipEdgeClearOfTheMemberItPasses() {
        assertClearOfMiddle(new Link("a", "c"));
        assertClearOfMiddle(new Link("c", "a"));
    }

    @Test
    void ranksCycleFromFirstMember() {
        var items = List.of(node("A"), node("B"), node("C"));
        assertOneColumn(SubgraphBlockLayout.layout(items,
                List.of(new Link("A", "B"), new Link("B", "A"), new Link("B", "C")), "TB"), "A", "B", "C");
        assertOneColumn(SubgraphBlockLayout.layout(List.of(node("A"), node("B"), node("C"), node("D")),
                List.of(new Link("A", "B"), new Link("B", "C"), new Link("C", "B"), new Link("C", "D")), "TB"),
                "A", "B", "C", "D");
        Block ring = SubgraphBlockLayout.layout(items,
                List.of(new Link("A", "B"), new Link("B", "C"), new Link("C", "A")), "TB");
        assertTrue(ring.centers().get("A").y() < ring.centers().get("B").y());
        assertTrue(ring.centers().get("B").y() < ring.centers().get("C").y());
    }

    @Test
    void ranksCycleFromFirstMemberWhenABorderIsCrossed() {
        var links = List.of(new Link("A", "B"), new Link("B", "A"), new Link("B", "C"));
        assertOneColumn(SubgraphBlockLayout.layoutCrossed(List.of(node("A"), node("B"), node("C")), links,
                List.of(), "TB").block(), "A", "B", "C");
    }

    @Test
    void ignoresSelfLoopAndTakesLongestPathAroundACycle() {
        var links = List.of(new Link("A", "A"), new Link("A", "C"), new Link("A", "B"), new Link("B", "C"),
                new Link("C", "A"));
        var centers = SubgraphBlockLayout.layout(List.of(node("A"), node("B"), node("C")), links, "TB").centers();
        assertTrue(centers.get("A").y() < centers.get("B").y());
        assertTrue(centers.get("B").y() < centers.get("C").y());
    }

    @Test
    void ranksLongCycleWithoutDeepRecursion() {
        List<Item> items = new ArrayList<>();
        List<Link> links = new ArrayList<>();
        for (int i = 0; i < 20_000; i++) {
            items.add(node("n" + i));
            links.add(new Link("n" + i, "n" + (i + 1) % 20_000));
        }
        var centers = SubgraphBlockLayout.layout(items, links, "TB").centers();
        assertTrue(centers.get("n0").y() < centers.get("n19999").y());
    }

    private static void assertOneColumn(Block block, String... ids) {
        for (int i = 1; i < ids.length; i++) {
            Point above = block.centers().get(ids[i - 1]);
            Point below = block.centers().get(ids[i]);
            assertEquals(above.x(), below.x(), 1e-9);
            assertEquals(69, below.y() - above.y(), 1e-9);
        }
    }

    private static void assertClearOfMiddle(Link skip) {
        var items = List.of(new Item("a", 160, 45), new Item("b", 60, 45), new Item("c", 160, 45));
        var centers = SubgraphBlockLayout.layoutCrossed(items,
                List.of(new Link("a", "b"), new Link("b", "c"), skip),
                List.of(new SubgraphBlockLayout.Crossing("a", true)), "TB").block().centers();
        assertTrue(centers.get("b").x() + 30 < centers.get("a").x());
        assertTrue(centers.get("b").x() + 30 < centers.get("c").x());
    }

    private static void assertStraightChain(SubgraphBlockLayout.Crossing crossing, String direction) {
        var items = List.of(new Item("a", 60, 40), new Item("b", 140, 90), new Item("c", 100, 60));
        var placed = SubgraphBlockLayout.layoutCrossed(items,
                List.of(new Link("a", "b"), new Link("b", "c")), List.of(crossing), direction);
        boolean horizontal = direction.equals("LR");
        double axis = horizontal ? 45 : 70;
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            Point at = placed.block().centers().get(item.id());
            assertEquals(axis, horizontal ? at.y() : at.x(), 1e-9);
            if (i > 0) {
                Item previous = items.get(i - 1);
                Point before = placed.block().centers().get(previous.id());
                double gap = horizontal ? at.x() - item.width() / 2 - (before.x() + previous.width() / 2)
                        : at.y() - item.height() / 2 - (before.y() + previous.height() / 2);
                assertEquals(24, gap, 1e-9);
            }
        }
        assertEquals(List.of(axis), placed.ports());
    }
}
