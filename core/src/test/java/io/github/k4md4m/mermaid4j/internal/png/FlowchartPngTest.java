// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.render.ViewBox;
import org.junit.jupiter.api.Test;

class FlowchartPngTest {

    static {
        System.setProperty("java.awt.headless", "true");
    }

    @Test
    void canvasSizeKeepsNarrowDiagrams() {
        assertArrayEquals(new int[] {168, 115}, FlowchartPng.canvasSize(new ViewBox(4, -50, 168, 115)));
    }

    @Test
    void canvasSizeRoundsUpFractions() {
        assertArrayEquals(new int[] {193, 82}, FlowchartPng.canvasSize(new ViewBox(4, 4, 192.466, 82)));
    }

    @Test
    void canvasSizeScalesWideDiagramsTo784() {
        int[] size = FlowchartPng.canvasSize(new ViewBox(0, 0, 1568, 400));
        assertEquals(784, size[0]);
        assertEquals(200, size[1]);
    }

    @Test
    void canvasSizeTruncatesToSixtyFourthsBeforeRounding() {
        // 100.001 is 6400.064 sixty-fourths, which truncates to exactly 100.
        assertEquals(100, FlowchartPng.canvasSize(new ViewBox(0, 0, 100.001, 10))[0]);
        assertEquals(101, FlowchartPng.canvasSize(new ViewBox(0, 0, 100.02, 10))[0]);
    }

    @Test
    void canvasSizeIsAtLeastOnePixel() {
        assertArrayEquals(new int[] {1, 1}, FlowchartPng.canvasSize(new ViewBox(0, 0, 0, 0.001)));
    }
}
