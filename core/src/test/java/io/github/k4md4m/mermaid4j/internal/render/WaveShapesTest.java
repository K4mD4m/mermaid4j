// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class WaveShapesTest {

    private static final Pattern POINT = Pattern.compile("(-?[0-9.]+),(-?[0-9.]+)");

    @Test
    void outlineFillsTheBoundingBoxOfEveryDocumentShape() {
        assertFills(NodeShape.DOCUMENT, 152, 67.5);
        assertFills(NodeShape.LINED_DOCUMENT, 167.2, 67.5);
        assertFills(NodeShape.TAGGED_DOCUMENT, 165, 63.75);
        assertFills(NodeShape.STACKED_DOCUMENT, 172, 127.25);
    }

    private static void assertFills(NodeShape shape, double width, double height) {
        List<String> paths = WaveShapes.paths(shape, width, height);
        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (String d : paths) {
            Matcher m = POINT.matcher(d);
            while (m.find()) {
                double x = Double.parseDouble(m.group(1));
                double y = Double.parseDouble(m.group(2));
                box[0] = Math.min(box[0], x);
                box[1] = Math.min(box[1], y);
                box[2] = Math.max(box[2], x);
                box[3] = Math.max(box[3], y);
            }
        }
        assertEquals(width, box[2] - box[0], 0.05, shape.name());
        assertEquals(height, box[3] - box[1], 0.05, shape.name());
        assertEquals(0, (box[0] + box[2]) / 2, 0.05, shape.name());
        assertEquals(0, (box[1] + box[3]) / 2, 0.05, shape.name());
    }
}
