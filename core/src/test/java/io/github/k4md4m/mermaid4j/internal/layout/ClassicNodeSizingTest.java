// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ClassicNodeSizingTest {

    @Test
    void blankLabelHasNoSize() {
        assertArrayEquals(new double[] {60, 30, 0, 0}, measure(NodeShape.RECT, " "), 0.001);
    }

    @Test
    void rectanglePadsTheMinimumLabelWidth() {
        assertArrayEquals(new double[] {180, 54, 120, 24}, measure(NodeShape.RECT, "Web app"), 0.001);
    }

    @Test
    void cylinderBoxIncludesBothCaps() {
        assertArrayEquals(new double[] {135, 77.9423, 120, 24}, measure(NodeShape.CYLINDER, "Local cache"), 0.001);
    }

    @Test
    void wrappedLabelAddsALine() {
        assertArrayEquals(new double[] {180, 78, 120, 48},
                measure(NodeShape.RECT, "Authentication service"), 0.001);
    }

    @Test
    void longWordWidensTheLabel() {
        // Twenty "m" of 1706/2048 em at 16 px.
        assertArrayEquals(new double[] {326.5625, 54, 266.5625, 24},
                measure(NodeShape.RECT, "m".repeat(20)), 0.001);
    }

    @ParameterizedTest
    @CsvSource({
        "ROUND, 150, 54",
        "DIAMOND, 174, 174",
        "STADIUM, 144.75, 39",
        "ASYMMETRIC, 144.75, 39",
        "HEXAGON, 154.5, 39",
        "SUBROUTINE, 151, 39",
        "PARALLELOGRAM, 174, 39",
        "PARALLELOGRAM_ALT, 174, 39",
        "TRAPEZOID, 174, 39",
        "INV_TRAPEZOID, 204, 54"
    })
    void outlineShapePadsTheLabel(NodeShape shape, double width, double height) {
        assertArrayEquals(new double[] {width, height, 120, 24}, measure(shape, "Some text"), 0.001);
    }

    @ParameterizedTest
    @CsvSource({
        "NOTCHED_RECT, 147, 39",
        "TEXT, 135, 39",
        "TRIANGLE, 159, 159",
        "FLIPPED_TRIANGLE, 159, 159",
        "SLOPED_RECT, 150, 81",
        "WINDOW_PANE, 160, 64",
        "LINED_RECT, 166, 54",
        "DIVIDED_RECT, 135, 46.8",
        "DATA_STORE, 180, 54"
    })
    void simpleShapePadsTheLabel(NodeShape shape, double width, double height) {
        assertArrayEquals(new double[] {width, height, 120, 24}, measure(shape, "x"), 0.01);
    }

    @Test
    void circleHasNoMinimumLabelWidth() {
        // "x" is 8 x 24 px: the diameter is the diagonal plus the padding.
        assertArrayEquals(new double[] {40.2982, 40.2982, 8, 24}, measure(NodeShape.CIRCLE, "x"), 0.01);
    }

    @Test
    void circleCountsAWrappedLabelAsTheWrappingWidth() {
        assertArrayEquals(new double[] {144.2440, 144.2440, 120, 48},
                measure(NodeShape.CIRCLE, "Authentication service"), 0.01);
    }

    @Test
    void sizesPersonWithTheClassicLabelHeight() {
        assertArrayEquals(new double[] {150, 113.685, 120, 24}, measure(NodeShape.PERSON, "Person"), 1e-6);
    }

    @Test
    void sizesBucketWithTheClassicLabelHeight() {
        assertArrayEquals(new double[] {150, 78, 120, 24}, measure(NodeShape.BUCKET, "Bucket"), 1e-6);
    }

    @ParameterizedTest
    @CsvSource({
        "DELAY, 155.6, 54",
        "CURVED_TRAPEZOID, 187.5, 54",
        "BOW_RECT, 155.9, 39",
        "H_CYLINDER, 142.6, 31.5",
        "TAGGED_RECT, 160.8, 54"
    })
    void sizesRoundedAndTaggedShapes(NodeShape shape, double width, double height) {
        assertArrayEquals(new double[] {width, height, 120, 24}, measure(shape, "Hello"), 0.2);
    }

    @Test
    void otherShapesKeepTheNeoSize() {
        assertArrayEquals(NodeSizing.measure(NodeShape.DOUBLE_CIRCLE, "Web app"),
                measure(NodeShape.DOUBLE_CIRCLE, "Web app"), 0.001);
    }

    private static double[] measure(NodeShape shape, String label) {
        return ClassicNodeSizing.measure(shape, label, Map.of());
    }

    @Test
    void markdownMarkersTakeNoRoom() {
        double[] a = ClassicNodeSizing.measure(NodeShape.RECT, "**bold *both* bold**", Map.of(), LabelType.MARKDOWN);
        double[] b = ClassicNodeSizing.measure(NodeShape.RECT, "__some__ *long* label **here** too", Map.of(), LabelType.MARKDOWN);
        assertEquals(54, a[1], 0.01);
        assertEquals(78, b[1], 0.01);
        assertEquals(ClassicNodeSizing.measure(NodeShape.RECT, "**same**", Map.of(), LabelType.MARKDOWN)[2], ClassicNodeSizing.measure(NodeShape.RECT, "same", Map.of(), LabelType.TEXT)[2], 0.01);
    }

    @Test
    void markdownKeepsUnderscoresInsideWords() {
        double[] markdown = ClassicNodeSizing.measure(NodeShape.RECT, "snake_case_name", Map.of(), LabelType.MARKDOWN);
        double[] plain = ClassicNodeSizing.measure(NodeShape.RECT, "snake_case_name", Map.of(), LabelType.TEXT);
        assertEquals(plain[2], markdown[2], 0.01);
    }
}
