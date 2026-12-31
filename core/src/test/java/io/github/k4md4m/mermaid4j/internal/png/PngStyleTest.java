// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.model.ClassDef;
import java.awt.Color;
import java.util.List;
import java.util.Map;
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
    void parsesEveryCssColourName() {
        assertEquals(new Color(0xADD8E6), PngStyle.parseColor("lightblue"));
        assertEquals(new Color(0x663399), PngStyle.parseColor("RebeccaPurple"));
        assertEquals(new Color(0x9ACD32), PngStyle.parseColor("yellowgreen"));
        assertEquals(0, PngStyle.parseColor("transparent").getAlpha());
        assertNull(PngStyle.parseColor("lightblurple"));
    }

    @Test
    void readsHexAlpha() {
        assertEquals(new Color(255, 0, 0, 136), PngStyle.parseColor("#f008"));
        assertEquals(new Color(255, 0, 0, 128), PngStyle.parseColor("#ff000080"));
        assertNull(PngStyle.parseColor("#ff000"));
        assertNull(PngStyle.parseColor("#ff00008"));
    }

    @Test
    void onlyNodesStartWithTheDefaultAndNodeClasses() {
        Map<String, ClassDef> defs = Map.of(
                "default", new ClassDef("default", List.of("fill:red", "stroke:red"), List.of()),
                "node", new ClassDef("node", List.of("stroke:blue"), List.of()));
        PngStyle node = PngStyle.resolveNode(defs, List.of(), List.of());
        assertEquals(Color.RED, node.fill().orElseThrow());
        assertEquals(Color.BLUE, node.stroke().orElseThrow());
        assertEquals(PngStyle.NONE, PngStyle.resolve(defs, List.of(), List.of()));
    }

    @Test
    void ignoresUnknownPropertiesAndBadValues() {
        PngStyle style = PngStyle.parse(List.of("animation: dash 1s", "fill:#12", "stroke:rgb(1,2)", "color:notacolor",
                "stroke-width:-3", "stroke-width:abc", "stroke-dasharray:0 0", "stroke-dasharray:a b", "fill"));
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
    void dashPatternBelowHalfAPixelIsSolid() {
        for (String tiny : List.of("0.001", "0.0001 0.0001", "0 0.001")) {
            assertTrue(PngStyle.parse(List.of("stroke-dasharray:" + tiny)).dashes().orElseThrow().isEmpty(), tiny);
        }
        assertEquals(List.of(0.5f, 0.5f),
                PngStyle.parse(List.of("stroke-dasharray:0.5")).dashes().orElseThrow());
        assertEquals(List.of(5f, 5f), PngStyle.parse(List.of("stroke-dasharray:5")).dashes().orElseThrow());
    }

    @Test
    void laterNodeDeclarationWinsOverImportant() {
        Map<String, ClassDef> defs = Map.of("k", new ClassDef("k", List.of("fill:red !important"), List.of()));
        PngStyle node = PngStyle.resolveNode(defs, List.of("k"), List.of("fill:blue"));
        assertEquals(Color.BLUE, node.fill().orElseThrow());
        assertEquals(Color.RED, PngStyle.resolve(defs, List.of("k"), List.of("fill:blue")).fill().orElseThrow());
    }

    @Test
    void laterDeclarationWinsUnlessEarlierIsImportant() {
        assertEquals(Color.BLUE, PngStyle.parse(List.of("fill:red", "fill:blue")).fill().orElseThrow());
        assertEquals(Color.RED, PngStyle.parse(List.of("fill:red !important", "fill:blue")).fill().orElseThrow());
        assertEquals(Color.BLUE,
                PngStyle.parse(List.of("fill:red !important", "fill:blue!important")).fill().orElseThrow());
    }

    @Test
    void readsClampsAndIgnoresOpacities() {
        PngStyle style = PngStyle.parse(List.of("opacity:0.3", "stroke-opacity:.5"));
        assertEquals(0.3, style.opacity().orElseThrow());
        assertEquals(0.5, style.strokeOpacity().orElseThrow());
        assertEquals(1, PngStyle.parse(List.of("opacity:7")).opacity().orElseThrow());
        assertEquals(0, PngStyle.parse(List.of("stroke-opacity:-2")).strokeOpacity().orElseThrow());
        for (String bad : List.of("half", "%", "50%%", "50 %", "", "-", "1e-1", "NaN")) {
            assertTrue(PngStyle.parse(List.of("opacity:" + bad)).opacity().isEmpty(), bad);
        }
    }

    @Test
    void readsPointWidthsAndPercentOpacities() {
        assertEquals(4, PngStyle.parse(List.of("stroke-width:3pt")).strokeWidth().orElseThrow());
        assertEquals(4, PngStyle.parse(List.of("stroke-width:3PT !important")).strokeWidth().orElseThrow());
        assertEquals(20, PngStyle.parse(List.of("stroke-width:18pt")).strokeWidth().orElseThrow());
        assertEquals(0.5, PngStyle.parse(List.of("opacity:50%")).opacity().orElseThrow());
        assertEquals(0.5, PngStyle.parse(List.of("fill-opacity:50%")).fillOpacity().orElseThrow());
        assertEquals(0.5, PngStyle.parse(List.of("stroke-opacity:50%")).strokeOpacity().orElseThrow());
        assertEquals(1, PngStyle.parse(List.of("opacity:700%")).opacity().orElseThrow());
        assertEquals(0, PngStyle.parse(List.of("opacity:-5%")).opacity().orElseThrow());
        for (String bad : List.of("pt", "-3pt", "3ptpx", "3em")) {
            assertTrue(PngStyle.parse(List.of("stroke-width:" + bad)).strokeWidth().isEmpty(), bad);
        }
        assertTrue(PngStyle.parse(List.of("stroke-dasharray:5pt")).dashes().isEmpty());
    }

    @Test
    void readsFillOpacity() {
        assertEquals(0.2, PngStyle.parse(List.of("fill-opacity:0.2")).fillOpacity().orElseThrow());
        assertEquals(1, PngStyle.parse(List.of("fill-opacity:7")).fillOpacity().orElseThrow());
        assertEquals(0, PngStyle.parse(List.of("fill-opacity:-1")).fillOpacity().orElseThrow());
        assertTrue(PngStyle.parse(List.of("fill-opacity:0.5px")).fillOpacity().isEmpty());
        PngStyle kept = PngStyle.parse(List.of("fill-opacity:0.2")).withColor(Color.RED).withStroke(Color.RED, 1);
        assertEquals(0.2, kept.fillOpacity().orElseThrow());
    }

    @Test
    void readsFontWeightStyleAndDecoration() {
        PngStyle style = PngStyle.parse(List.of("font-weight:600", "font-style:OBLIQUE", "text-decoration:underline"));
        assertTrue(style.bold() && style.italic() && style.underline() && !style.lineThrough());
        PngStyle kept = style.withColor(Color.RED).withStroke(Color.RED, 1);
        assertTrue(kept.bold() && kept.italic() && kept.underline());
        PngStyle struck = PngStyle.parse(List.of("font-weight:500", "text-decoration:line-through", "font-style:x"));
        assertTrue(!struck.bold() && !struck.italic() && !struck.underline() && struck.lineThrough());
        PngStyle reset = PngStyle.parse(List.of("font-weight:bold", "font-weight:lighter",
                "text-decoration:underline", "text-decoration:none"));
        assertTrue(!reset.bold() && !reset.underline());
        assertTrue(PngStyle.parse(List.of("font-weight:bolder", "font-weight:heavy")).bold());
    }

    @Test
    void readsCornerRadius() {
        for (String good : List.of("rx:20", "rx:20px", "rx:20PX", "RX: 20 !important", "ry:20")) {
            assertEquals(20, PngStyle.parse(List.of(good)).cornerRadius().orElseThrow(), good);
        }
        assertEquals(0, PngStyle.parse(List.of("rx:0")).cornerRadius().orElseThrow());
        assertEquals(2.5, PngStyle.parse(List.of("rx:2.5")).cornerRadius().orElseThrow());
        for (String bad : List.of("rx:-3", "rx:3pt", "rx:3em", "rx:50%", "rx:px", "rx:1e3", "ry:auto", "rx:3 px")) {
            assertTrue(PngStyle.parse(List.of(bad)).cornerRadius().isEmpty(), bad);
        }
    }

    @Test
    void cornerRadiusPrefersRxAndKeepsImportantValues() {
        assertEquals(3, PngStyle.parse(List.of("ry:9", "rx:3")).cornerRadius().orElseThrow());
        assertEquals(3, PngStyle.parse(List.of("rx:3 !important", "rx:9")).cornerRadius().orElseThrow());
        assertEquals(9, PngStyle.resolveNode(Map.of(), List.of(), List.of("rx:3 !important", "rx:9"))
                .cornerRadius().orElseThrow());
        PngStyle kept = PngStyle.parse(List.of("rx:3")).withColor(Color.RED).withStroke(Color.RED, 1).withoutFill();
        assertEquals(3, kept.cornerRadius().orElseThrow());
    }
}
