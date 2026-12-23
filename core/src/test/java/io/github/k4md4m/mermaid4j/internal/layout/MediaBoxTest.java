// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MediaBoxTest {

    @Test
    void sizesIconWithoutFormAsTheBareIcon() {
        assertSize(48, 48, NodeShape.ICON, Map.of());
        assertSize(60, 60, NodeShape.ICON, Map.of("h", "60"));
    }

    @Test
    void sizesCircleIconByItsDiameter() {
        assertSize(107.88, 107.88, NodeShape.ICON_CIRCLE, Map.of());
    }

    @Test
    void padsSquareAndRoundedIcons() {
        assertSize(63, 63, NodeShape.ICON_SQUARE, Map.of());
        assertSize(63, 63, NodeShape.ICON_ROUNDED, Map.of());
    }

    @Test
    void sizesImageByWidthAndHeight() {
        assertSize(48, 48, NodeShape.IMAGE_SQUARE, Map.of());
        assertSize(100, 60, NodeShape.IMAGE_SQUARE, Map.of("w", "100", "h", "60"));
    }

    private static void assertSize(double width, double height, NodeShape shape, Map<String, String> metadata) {
        assertArrayEquals(new double[] {width, height}, MediaBox.size(shape, metadata), 0.01);
    }
}
