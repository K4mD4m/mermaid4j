// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.List;
import org.junit.jupiter.api.Test;

class PngStyleTest {

    @Test
    void parsesHexAndRgb() {
        assertEquals(new Color(255, 153, 255), PngStyle.parseColor("#f9f"));
        assertEquals(new Color(0x12, 0xAB, 0xEF), PngStyle.parseColor(" #12ABef "));
        assertEquals(new Color(1, 2, 3), PngStyle.parseColor("rgb(1, 2, 3)"));
        assertEquals(new Color(1, 2, 3), PngStyle.parseColor("rgb(1 2 3)"));
        assertEquals(new Color(255, 128, 0, 128), PngStyle.parseColor("rgba(255,128,0,0.5)"));
        assertEquals(new Color(0, 0, 255), PngStyle.parseColor("rgb(0%,0%,100%)"));
        assertEquals(new Color(0xFFA500), PngStyle.parseColor("Orange"));
        assertEquals(0, PngStyle.parseColor("none").getAlpha());
    }

    @Test
    void ignoresUnknownPropertiesAndBadValues() {
        PngStyle style = PngStyle.parse(List.of("animation: dash 1s", "fill:#12", "stroke:rgb(1,2)", "color:notacolor",
                "stroke-width:-3", "stroke-width:abc", "stroke-dasharray:0 0", "stroke-dasharray:a b", "fill",
                "opacity:0.5"));
        assertEquals(PngStyle.NONE, style);
        assertNull(PngStyle.parseColor("#ggg"));
        assertNull(PngStyle.parseColor("rgb(1,2,3"));
    }

    @Test
    void clampsWidthAndDashes() {
        assertEquals(20, PngStyle.parse(List.of("stroke-width:500px")).strokeWidth().orElseThrow());
        assertEquals(List.of(5f, 5f), PngStyle.parse(List.of("stroke-dasharray:5")).dashes().orElseThrow());
        assertEquals(List.of(1000f, 2f), PngStyle.parse(List.of("stroke-dasharray:99999 2")).dashes().orElseThrow());
        assertTrue(PngStyle.parse(List.of("stroke-dasharray:1 2 3 4 5 6 7 8 9 1 2 3 4 5 6 7 8")).dashes().isEmpty());
        assertTrue(PngStyle.parse(List.of("stroke-dasharray:none")).dashes().orElseThrow().isEmpty());
    }

    @Test
    void laterDeclarationWinsUnlessEarlierIsImportant() {
        assertEquals(Color.BLUE, PngStyle.parse(List.of("fill:red", "fill:blue")).fill().orElseThrow());
        assertEquals(Color.RED, PngStyle.parse(List.of("fill:red !important", "fill:blue")).fill().orElseThrow());
        assertEquals(Color.BLUE,
                PngStyle.parse(List.of("fill:red !important", "fill:blue!important")).fill().orElseThrow());
    }
}
