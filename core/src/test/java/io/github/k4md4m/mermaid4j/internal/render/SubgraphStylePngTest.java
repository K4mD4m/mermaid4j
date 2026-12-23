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
}
