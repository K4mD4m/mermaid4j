// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.ArrayList;
import java.util.List;

/** Path data of the wave-edged document shapes. */
final class WaveShapes {

    private WaveShapes() {
    }

    /**
     * Returns the path data of every path of a document shape.
     *
     * @param shape one of the four document shapes
     * @param width the outline bounding box width
     * @param height the outline bounding box height
     * @return one {@code d} attribute per path, the outline first
     */
    static List<String> paths(NodeShape shape, double width, double height) {
        List<String> result = new ArrayList<>();
        for (ShapeOutline.Part part : ShapeOutline.of(shape, width, height).parts()) {
            result.add(((ShapeOutline.Path) part).data());
        }
        return result;
    }
}
