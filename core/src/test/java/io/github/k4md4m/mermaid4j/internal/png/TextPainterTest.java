// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class TextPainterTest {

    @Test
    void glyphPositionsMatchTextMeasurer() {
        String text = "This is the text!";
        double[] starts = TextMeasurer.glyphStarts(text, 14);
        assertEquals(text.length() + 1, starts.length);
        assertEquals(112, TextMeasurer.width(text, 14));
        assertEquals(112, starts[text.length()]);
        for (int i = 1; i < starts.length; i++) {
            assertTrue(starts[i] > starts[i - 1], "glyph " + i + " lies right of glyph " + (i - 1));
        }
        // The start of a glyph is the width up to and including it, less its own advance.
        for (int i = 1; i <= text.length(); i++) {
            double expected = TextMeasurer.width(text.substring(0, i), 14)
                    - TextMeasurer.width(text.substring(i - 1, i), 14);
            assertEquals(expected, starts[i - 1], 0.0001, "start of glyph " + (i - 1));
        }
    }

    @Test
    void paintsInkInTheTextColour() {
        BufferedImage image = new BufferedImage(120, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 120, 40);
        TextPainter.paintBlock(g, "Hello", false, 120, 14, TextPainter.Rows.html(14), 60, 20);
        g.dispose();
        int darkest = 255;
        for (int y = 0; y < 40; y++) {
            for (int x = 0; x < 120; x++) {
                darkest = Math.min(darkest, image.getRGB(x, y) & 0xFF);
            }
        }
        assertTrue(darkest < 0x70, "text is drawn, darkest blue channel " + darkest);
    }
}
