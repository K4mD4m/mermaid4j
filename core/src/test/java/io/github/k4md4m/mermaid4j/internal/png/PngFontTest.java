// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import org.junit.jupiter.api.Test;

class PngFontTest {

    private static final FontRenderContext CONTEXT = new FontRenderContext(new AffineTransform(), true, true);

    @Test
    void loadsRecursiveRegular() {
        Font font = PngFont.regular(14f);
        assertTrue(font.getFontName().startsWith("Recursive"), font.getFontName());
        assertEquals(14f, font.getSize2D());
        assertTrue(font.canDisplay('A'));
    }

    @Test
    void loadsRecursiveBold() {
        assertTrue(PngFont.bold(14f).getFontName().contains("Bold"));
    }

    @Test
    void advancesMatchTextMeasurer() {
        Font font = PngFont.regular(14f);
        for (char c = 0x20; c <= 0x7E; c++) {
            String s = String.valueOf(c);
            double advance = font.createGlyphVector(CONTEXT, s).getGlyphMetrics(0).getAdvanceX();
            assertEquals(TextMeasurer.width(s, 14), Math.round(advance), "advance of '" + c + "'");
        }
    }
}
