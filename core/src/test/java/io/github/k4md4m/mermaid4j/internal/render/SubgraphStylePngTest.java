// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.Mermaid;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class SubgraphStylePngTest {

    @Test
    void paintsStyledSubgraph() throws IOException {
        byte[] png = Mermaid.renderPng("flowchart TD\nsubgraph s\nA\nend\nstyle s fill:#f00,stroke:#0f0");
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        assertTrue(Arrays.stream(pixels).anyMatch(p -> p == 0xffff0000), "no #ff0000 pixel");
    }

    @Test
    void stylesCollapsedSubgraph() throws IOException {
        assertStyledCollapsedBox("style S fill:#ff0000,stroke:#00ff00,color:#0000ff");
    }

    @Test
    void stylesCollapsedSubgraphThroughItsClass() throws IOException {
        assertStyledCollapsedBox("classDef c fill:#ff0000,stroke:#00ff00,color:#0000ff\nclass S c");
    }

    private static void assertStyledCollapsedBox(String statements) throws IOException {
        byte[] png = Mermaid.renderPng("flowchart TD\nsubgraph S\nA[x]\nend\nS@{ view: collapsed }\n" + statements);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        int[] pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        assertTrue(Arrays.stream(pixels).anyMatch(p -> p == 0xffff0000), "no red fill");
        assertTrue(Arrays.stream(pixels).anyMatch(p -> p == 0xff00ff00), "no green border");
        // Glyph edges are smoothed, so the title is found by its hue rather than by the exact colour.
        assertTrue(Arrays.stream(pixels).anyMatch(p -> (p & 0xff) > 0xc0 && (p >> 16 & 0xff) < 0x60
                && (p >> 8 & 0xff) < 0x60), "title is not blue");
        // The border is green, so only the separator and the dots can still have the cluster stroke colour.
        int stroke = ClusterPalette.pair(0).stroke().getRGB();
        assertTrue(Arrays.stream(pixels).anyMatch(p -> p == stroke), "separator and dots changed colour");
    }
}
