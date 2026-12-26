// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import org.junit.jupiter.api.Test;

class LabelRowsTest {

    private static Layout layout(String direction, String second) {
        return NaiveLayout.layout(FlowchartParser.parse("flowchart " + direction + "\n  A -->|x| B\n  A -->|"
                + second + "| B"));
    }

    private static double main(EdgeRoute route, boolean vertical) {
        return vertical ? route.label().y() : route.label().x();
    }

    @Test
    void centresShortLabelBesideLongLabel() {
        Layout lr = layout("LR", "\"longer text\"");
        assertEquals(main(lr.edges().get(0), false), main(lr.edges().get(1), false), 0.5);
        // the reference centre 239.6 is measured from the viewBox origin, which lies 8 px before the layout's
        assertEquals(239.6, main(lr.edges().get(0), false) - lr.x() + 8, 2);
        Layout td = layout("TD", "\"two<br>lines\"");
        assertEquals(main(td.edges().get(0), true), main(td.edges().get(1), true), 0.5);
    }

    @Test
    void centresLabelsInReversedDirections() {
        Layout rl = layout("RL", "\"longer text\"");
        assertEquals(main(rl.edges().get(0), false), main(rl.edges().get(1), false), 0.5);
        Layout bt = layout("BT", "\"two<br>lines\"");
        assertEquals(main(bt.edges().get(0), true), main(bt.edges().get(1), true), 0.5);
    }

    @Test
    void keepsLabelsOfMultiRankEdgeOutOfGapSize() {
        Layout l = NaiveLayout.layout(FlowchartParser.parse(
                "flowchart LR\n  A -->|x| B\n  A -->|y| B\n  B --> C\n  A -->|\"far away label\"| C"));
        assertEquals(l.edges().get(0).label().x(), l.edges().get(1).label().x(), 0.5);
        double lowerStart = l.nodes().stream().filter(n -> n.id().equals("B")).findFirst().orElseThrow().cx() - 76;
        assertEquals(lowerStart - 40 - l.edges().get(0).labelWidth() / 2, l.edges().get(0).label().x(), 0.5);
    }
}
