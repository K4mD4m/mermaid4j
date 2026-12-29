// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

class CloudGeometryTest {

    @Test
    void boxMatchesTheDrawnArcs() {
        assertArrayEquals(new double[] {158.79, 97.04}, CloudGeometry.box(127, 36), 0.05);
        assertArrayEquals(new double[] {173.77, 121.89}, CloudGeometry.box(135, 57), 0.05);
    }

    @Test
    void innerSizeIsRecoveredFromTheBox() {
        for (double[] label : new double[][] {{112, 21}, {120, 42}, {120, 420}}) {
            double[] inner = {label[0] + 15, label[1] + 15};
            double[] box = CloudGeometry.box(inner[0], inner[1]);
            assertArrayEquals(inner, CloudGeometry.inner(box[0], box[1]), 0.01);
        }
    }

    @Test
    void centreOffsetIsTheMiddleOfTheArcsBox() {
        double[] box = CloudGeometry.box(127, 36);
        assertArrayEquals(new double[] {3.16, 1.87}, CloudGeometry.centreOffset(box[0], box[1]), 0.01);
    }
}
