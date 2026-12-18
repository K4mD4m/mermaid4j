// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChannelRouterTest {

    private static ChannelRouter.Segment seg(int edge, double in, double out) {
        return new ChannelRouter.Segment(edge, in, out);
    }

    private static ChannelRouter.Channel channel(ChannelRouter.Plan plan, int edge) {
        return plan.channels().stream().filter(c -> c.edge() == edge).findFirst().orElseThrow();
    }

    /** Ports of {@code A & B --> C & D} with 152 wide nodes. */
    private static List<ChannelRouter.Segment> twoByTwo() {
        return List.of(seg(0, 66, 66), seg(1, 110, 258), seg(2, 258, 110), seg(3, 302, 302));
    }

    @Test
    void splitsTheLaterOfTwoOppositeEdgesIntoThreeSlots() {
        ChannelRouter.Plan plan = ChannelRouter.route(twoByTwo());
        assertEquals(3, plan.slots());
        ChannelRouter.Channel earlier = channel(plan, 1);
        assertEquals(1, earlier.slot());
        assertFalse(earlier.isSplit());
        ChannelRouter.Channel later = channel(plan, 2);
        assertEquals(0, later.slot());
        assertEquals(2, later.lastSlot());
        assertEquals(184, later.split(), 1e-9);
    }

    @Test
    void splitsTheEdgeThatComesLaterInTheInput() {
        ChannelRouter.Plan plan = ChannelRouter.route(
                List.of(seg(0, 66, 66), seg(1, 258, 110), seg(2, 110, 258), seg(3, 302, 302)));
        assertFalse(channel(plan, 1).isSplit());
        assertEquals(1, channel(plan, 1).slot());
        assertTrue(channel(plan, 2).isSplit());
        assertEquals(0, channel(plan, 2).slot());
        assertEquals(2, channel(plan, 2).lastSlot());
    }

    @Test
    void givesStraightEdgesNoSlot() {
        ChannelRouter.Plan plan = ChannelRouter.route(twoByTwo());
        assertEquals(2, plan.channels().size());
        ChannelRouter.Plan none = ChannelRouter.route(List.of(seg(0, 66, 66), seg(1, 110, 110.0005)));
        assertEquals(0, none.slots());
        assertTrue(none.channels().isEmpty());
        assertEquals(0, ChannelRouter.route(List.of()).slots());
    }

    @Test
    void usesOneSlotForOneBendAndNoSplit() {
        ChannelRouter.Plan plan = ChannelRouter.route(List.of(seg(7, 66, 110), seg(8, 302, 302)));
        assertEquals(1, plan.slots());
        assertEquals(new ChannelRouter.Channel(7, 0, Double.NaN, 0).slot(), channel(plan, 7).slot());
        assertFalse(channel(plan, 7).isSplit());
    }

    @Test
    void sharesASlotBetweenEdgesThatDoNotOverlap() {
        ChannelRouter.Plan plan = ChannelRouter.route(List.of(seg(0, 66, 110), seg(1, 258, 302)));
        assertEquals(1, plan.slots());
        assertEquals(0, channel(plan, 0).slot());
        assertEquals(0, channel(plan, 1).slot());
    }

    @Test
    void orderedStaircaseFromTwoSourcesToThreeTargetsNeedsFourSlots() {
        // A & B --> C & D & E: A leaves at 151, 184, 217 and B at 343, 376, 409
        ChannelRouter.Plan plan = ChannelRouter.route(List.of(seg(0, 151, 66), seg(1, 184, 258),
                seg(2, 217, 450), seg(3, 343, 110), seg(4, 376, 302), seg(5, 409, 494)));
        assertEquals(4, plan.slots());
        assertEquals(6, plan.channels().size());
        assertTrue(plan.channels().stream().noneMatch(ChannelRouter.Channel::isSplit));
        int[] expected = {0, 3, 2, 1, 3, 0};
        for (int edge = 0; edge < expected.length; edge++) {
            assertEquals(expected[edge], channel(plan, edge).slot(), "edge " + edge);
        }
    }

    @Test
    void threeSourcesToTwoTargetsNeedsFourSlots() {
        ChannelRouter.Plan plan = ChannelRouter.route(List.of(seg(0, 66, 151), seg(1, 110, 343),
                seg(2, 258, 184), seg(3, 302, 376), seg(4, 450, 217), seg(5, 494, 409)));
        assertEquals(4, plan.slots());
        assertTrue(plan.channels().stream().noneMatch(ChannelRouter.Channel::isSplit));
    }

    @Test
    void fullBipartiteThreeByThreeNeedsFiveSlotsAndCutsThreeEdges() {
        List<ChannelRouter.Segment> segments = List.of(seg(0, 55, 55), seg(1, 88, 247), seg(2, 121, 439),
                seg(3, 247, 88), seg(4, 280, 280), seg(5, 313, 472), seg(6, 439, 121), seg(7, 472, 313),
                seg(8, 505, 505));
        ChannelRouter.Plan plan = ChannelRouter.route(segments);
        assertEquals(5, plan.slots());
        assertEquals(6, plan.channels().size());
        assertEquals(3, plan.channels().stream().filter(ChannelRouter.Channel::isSplit).count());
        for (ChannelRouter.Channel c : plan.channels()) {
            assertTrue(c.slot() >= 0 && c.slot() < 5 && c.lastSlot() >= 0 && c.lastSlot() < 5);
            assertEquals(c.isSplit(), c.slot() != c.lastSlot());
        }
    }

    @Test
    void routesNothingInAGapWithTooManyEdges() {
        List<ChannelRouter.Segment> many = new ArrayList<>();
        for (int i = 0; i <= ChannelRouter.MAX_SEGMENTS; i++) {
            many.add(seg(i, i * 50, i * 50 + 25));
        }
        ChannelRouter.Plan plan = ChannelRouter.route(many);
        assertEquals(0, plan.slots());
        assertTrue(plan.channels().isEmpty());
    }

    @Test
    void gapGrowsByTheEdgeSpacingPerSlot() {
        assertEquals(40, ChannelRouter.gap(0));
        assertEquals(40, ChannelRouter.gap(1));
        assertEquals(60, ChannelRouter.gap(2));
        assertEquals(80, ChannelRouter.gap(3));
        assertEquals(100, ChannelRouter.gap(4));
        assertEquals(120, ChannelRouter.gap(5));
        assertEquals(20, ChannelRouter.offset(0));
        assertEquals(60, ChannelRouter.offset(2));
    }
}
