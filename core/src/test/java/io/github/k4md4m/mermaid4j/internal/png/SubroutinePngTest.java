// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class SubroutinePngTest {

    @Test
    void subroutineInsideIsFilledAndNotShadowed() throws IOException {
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(
                Mermaid.renderPng("flowchart LR\n  A[[Subroutine node with a long label]]")));
        int y = img.getHeight() / 2;
        int x = 0;
        while (x < img.getWidth() && lum(img.getRGB(x, y)) >= 200) {
            x++;
        }
        // x is the outer bar; the inner bar follows about 8 px later, then the body
        int probe = x + 8 + 3;
        assertTrue(lum(img.getRGB(probe, y)) >= 254);
    }

    private static int lum(int argb) {
        int r = argb >> 16 & 255;
        int g = argb >> 8 & 255;
        int b = argb & 255;
        return (int) Math.round(0.299 * r + 0.587 * g + 0.114 * b);
    }
}
