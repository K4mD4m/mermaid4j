// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.layout.SubgraphBlockLayout.Block;
import io.github.k4md4m.mermaid4j.internal.layout.SubgraphBlockLayout.Item;
import io.github.k4md4m.mermaid4j.internal.layout.SubgraphBlockLayout.Link;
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
}
