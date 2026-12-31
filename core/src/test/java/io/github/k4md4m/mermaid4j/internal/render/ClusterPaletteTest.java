// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.parse.FlowchartParser;
import java.awt.Color;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ClusterPaletteTest {

    @Test
    void firstAndLastPairsMatchTheReferenceStylesheet() {
        assertEquals(new Color(0xFDF4FF), ClusterPalette.pair(0).fill());
        assertEquals(new Color(0xE879F9), ClusterPalette.pair(0).stroke());
        assertEquals(new Color(0xFFF1F2), ClusterPalette.pair(11).fill());
        assertEquals(new Color(0xFB7185), ClusterPalette.pair(11).stroke());
    }

    @Test
    void paletteRepeatsAfterTwelve() {
        assertEquals(ClusterPalette.pair(1), ClusterPalette.pair(13));
        assertEquals(ClusterPalette.pair(0), ClusterPalette.pair(12));
    }

    @Test
    void strokeRulesColourTwelveBordersAndNoBoxFill() {
        String css = ClusterPalette.strokeStyleRules("x");
        for (int i = 0; i < 12; i++) {
            assertTrue(css.contains("#x [data-color-id=\"color-" + i + "\"].cluster rect,"), css);
        }
        assertFalse(css.contains("color-12"), css);
        assertTrue(css.contains("color-0\"].node .collapsed-group{stroke:#E879F9;}"), css);
        assertTrue(css.contains("color-11\"].node .collapsed-group{stroke:#FB7185;}"), css);
        assertTrue(css.contains("color-0\"].node .collapsed-indicator{fill:#E879F9;}"), css);
        assertTrue(css.contains("color-11\"].node .collapsed-separator{stroke:#FB7185;}"), css);
        assertEquals(12, css.split("fill:", -1).length - 1, css);
        assertEquals(12, css.split("collapsed-indicator\\{fill:", -1).length - 1, css);
    }

    @Test
    void numbersSubgraphsInDeclarationOrderParentFirst() {
        Map<String, Integer> indices = ClusterPalette.indices(FlowchartParser.parse("""
                flowchart LR
                  subgraph TOP
                    subgraph B1
                      i1 --> f1
                    end
                    subgraph B2
                      i2 --> f2
                    end
                  end
                  subgraph NEXT
                    x
                  end
                """));
        assertEquals(Map.of("TOP", 0, "B1", 1, "B2", 2, "NEXT", 3), indices);
    }
}
