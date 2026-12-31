// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.List;
import org.junit.jupiter.api.Test;

class FlowchartThemeTest {

    private static void assertInk(String css, int rgb, FlowchartTheme.Ink ink) {
        assertEquals(css, ink.css());
        assertEquals(new Color(rgb), ink.color());
    }

    @Test
    void baseHasItsOwnColours() {
        FlowchartTheme base = FlowchartTheme.of("base");
        assertTrue(base.defaultStyle());
        assertInk("#fff4dd", 0xfff4dd, base.nodeFill());
        assertInk("hsl(40.588,60%,83.333%)", 0xeeddbb, base.nodeBorder());
        assertInk("#0b0b0b", 0x0b0b0b, base.line());
        assertInk("hsl(220.588,100%,98.333%)", 0xf6f9ff, base.clusterFill());
        assertInk("hsl(220.588,60%,88.333%)", 0xcfdbf3, base.clusterBorder());
        assertInk("rgb(8.5,5.75,0)", 0x090600, base.clusterTitle());
        assertInk("#333", 0x333333, base.text());
        assertInk("hsl(-79.412,100%,93.333%)", 0xf4ddff, base.labelBackground());
        assertEquals(new Color(0xf4, 0xdd, 0xff, 128), base.svgLabelBackground());
        assertEquals(new Color(0xf4ddff), base.mediaLabelBackground());
    }

    @Test
    void unknownNameGivesTheStandardColours() {
        FlowchartTheme standard = FlowchartTheme.of("redux-color");
        assertSame(standard, FlowchartTheme.of("no-such-theme"));
        assertSame(standard, FlowchartTheme.of("Dark"));
        assertFalse(standard.defaultStyle());
        assertEquals("#ffffff", standard.nodeFill().css());
        assertEquals("#28253D", standard.nodeBorder().css());
    }

    @Test
    void reduxHasTheStandardColoursWithoutSubgraphPalette() {
        FlowchartTheme redux = FlowchartTheme.of("redux");
        FlowchartTheme standard = FlowchartTheme.of("redux-color");
        assertFalse(redux.clusterPalette());
        assertTrue(standard.clusterPalette());
        assertInk("#F9F9FB", 0xf9f9fb, redux.clusterFill());
        assertInk("#BDBCCC", 0xbdbccc, redux.clusterBorder());
        assertEquals(standard.nodeFill(), redux.nodeFill());
        assertEquals(standard.nodeBorder(), redux.nodeBorder());
        assertEquals(standard.line(), redux.line());
        assertEquals(standard.text(), redux.text());
        assertFalse(redux.defaultStyle());
    }

    @Test
    void reduxDarkHasTheStylesheetColours() {
        FlowchartTheme dark = FlowchartTheme.of("redux-dark");
        assertFalse(dark.clusterPalette());
        assertFalse(dark.defaultStyle());
        assertFalse(dark.shadows());
        assertInk("#111113", 0x111113, dark.nodeFill());
        assertInk("#FFFFFF", 0xffffff, dark.nodeBorder());
        assertInk("#cccccc", 0xcccccc, dark.line());
        assertInk("#1E1A2E", 0x1e1a2e, dark.clusterFill());
        assertInk("#BDBCCC", 0xbdbccc, dark.clusterBorder());
        assertInk("rgb(223,224,224)", 0xdfe0e0, dark.clusterTitle());
        assertInk("#e0dfdf", 0xe0dfdf, dark.text());
        assertInk("#ccc", 0xcccccc, dark.diagramTitle());
        assertInk("hsl(180,1.587%,28.353%)", 0x474949, dark.labelBackground());
    }

    @Test
    void reduxDarkColorHasTheColoursOfReduxDark() {
        FlowchartTheme dark = FlowchartTheme.of("redux-dark");
        FlowchartTheme color = FlowchartTheme.of("redux-dark-color");
        assertEquals(dark.defaultStyle(), color.defaultStyle());
        assertEquals(dark.nodeFill(), color.nodeFill());
        assertEquals(dark.nodeBorder(), color.nodeBorder());
        assertEquals(dark.line(), color.line());
        assertEquals(dark.clusterFill(), color.clusterFill());
        assertEquals(dark.clusterBorder(), color.clusterBorder());
        assertEquals(dark.clusterTitle(), color.clusterTitle());
        assertEquals(dark.text(), color.text());
        assertEquals(dark.diagramTitle(), color.diagramTitle());
        assertEquals(dark.labelBackground(), color.labelBackground());
        assertEquals(dark.svgLabelBackground(), color.svgLabelBackground());
        assertEquals(dark.mediaLabelBackground(), color.mediaLabelBackground());
        assertFalse(color.shadows());
        assertFalse(color.clusterPalette());
        assertTrue(color.borderPalette());
        for (String name : List.of("default", "neutral", "forest", "dark", "base", "redux", "redux-dark",
                "redux-color")) {
            assertFalse(FlowchartTheme.of(name).borderPalette(), name);
        }
    }
}
