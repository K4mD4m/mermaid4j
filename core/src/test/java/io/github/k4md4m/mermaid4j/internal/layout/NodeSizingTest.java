// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.k4md4m.mermaid4j.internal.model.LabelType;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import io.github.k4md4m.mermaid4j.internal.render.CloudGeometry;
import io.github.k4md4m.mermaid4j.internal.text.TextMeasurer;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NodeSizingTest {

    private static final String LABEL = "This is the text in the box";

    @Test
    void blankLabelHasNoSize() {
        assertArrayEquals(new double[] {32, 24, 0, 0}, NodeSizing.measure(NodeShape.RECT, " "), 0.01);
        assertArrayEquals(new double[] {30, 30, 0, 0}, NodeSizing.measure(NodeShape.ROUND, " "), 0.01);
        assertArrayEquals(new double[] {30, 30, 0, 0}, NodeSizing.measure(NodeShape.DIAMOND, " "), 0.01);
        assertArrayEquals(new double[] {32, 32, 0, 0}, NodeSizing.measure(NodeShape.CIRCLE, " "), 0.01);
        assertArrayEquals(new double[] {24, 36.081, 0, 0}, NodeSizing.measure(NodeShape.CYLINDER, " "), 0.01);
        assertArrayEquals(new double[] {32, 24, 0, 0},
                NodeSizing.measure(NodeShape.RECT, " ", Map.of(), false), 0.01);
    }

    @Test
    void nonBreakingSpaceKeepsTheLabelSize() {
        assertArrayEquals(new double[] {152, 45, 120, 21}, NodeSizing.measure(NodeShape.RECT, "#nbsp;"), 0.01);
    }

    @Test
    void parallelogramWidthIncludesTheSlantedSides() {
        double[] m = NodeSizing.measure(NodeShape.PARALLELOGRAM, LABEL);
        assertEquals(207, m[0], 0.01);
        assertEquals(57, m[1], 0.01);
    }

    @Test
    void hexagonUsesTheNeoPaddings() {
        double[] m = NodeSizing.measure(NodeShape.HEXAGON, LABEL);
        assertEquals(216, m[0], 0.01);
        assertEquals(112, m[1], 0.01);
    }

    @Test
    void subroutineAddsTheFrameBars() {
        double[] m = NodeSizing.measure(NodeShape.SUBROUTINE, LABEL);
        assertEquals(164, m[0], 0.01);
        assertEquals(54, m[1], 0.01);
    }

    @Test
    void notchedRectangleGrowsByTheCardPadding() {
        double[] m = NodeSizing.measure(NodeShape.NOTCHED_RECT, LABEL);
        assertEquals(176, m[0], 0.01);
        assertEquals(90, m[1], 0.01);
    }

    @Test
    void straightPathShapesFollowMermaidPaddings() {
        assertSize(NodeShape.TEXT, 135, 57);
        assertSize(NodeShape.ASYMMETRIC, 178.5, 66);
        assertSize(NodeShape.WINDOW_PANE, 162, 76);
        assertSize(NodeShape.SLOPED_RECT, 152, 99);
        assertSize(NodeShape.TRIANGLE, 192, 192);
        assertSize(NodeShape.FLIPPED_TRIANGLE, 192, 192);
    }

    @Test
    void cylindersAddThreeCapRadiiToTheHeight() {
        double[] m = NodeSizing.measure(NodeShape.CYLINDER, "Database");
        assertEquals(144, m[0], 0.01);
        assertEquals(21 + 24 + 3 * 72 / (2.5 + 144 / 50.0), m[1], 0.01);
        double[] lined = NodeSizing.measure(NodeShape.LINED_CYLINDER, "Disk storage");
        assertEquals(152, lined[0], 0.01);
        assertEquals(110.155, lined[1], 0.01);
    }

    @Test
    void horizontalCylinderGrowsByThreeCapRadii() {
        double[] m = NodeSizing.measure(NodeShape.H_CYLINDER, "Direct access storage");
        assertEquals(154.626, m[0], 0.01);
        assertEquals(54, m[1], 0.01);
    }

    @Test
    void documentShapesUseTheBoundingBoxOfTheirOutline() {
        double[] doc = NodeSizing.measure(NodeShape.DOCUMENT, "Document");
        assertEquals(152, doc[0], 0.01);
        assertEquals(67.5, doc[1], 0.01);
        assertEquals(167.2, NodeSizing.measure(NodeShape.LINED_DOCUMENT, "Lined document")[0], 0.01);
        double[] tag = NodeSizing.measure(NodeShape.TAGGED_DOCUMENT, "Tagged document");
        assertEquals(165, tag[0], 0.01);
        assertEquals(63.75, tag[1], 0.01);
        double[] docs = NodeSizing.measure(NodeShape.STACKED_DOCUMENT, "Multiple documents");
        assertEquals(172, docs[0], 0.01);
        assertEquals(127.25, docs[1], 0.01);
    }

    private static void assertSize(NodeShape shape, double width, double height) {
        double[] m = NodeSizing.measure(shape, LABEL);
        assertEquals(width, m[0], 0.01, shape.name());
        assertEquals(height, m[1], 0.01, shape.name());
    }

    @Test
    void circleRadiusIsHalfTheLabelDiagonalPlusPadding() {
        double[] m = NodeSizing.measure(NodeShape.CIRCLE, LABEL);
        assertEquals(Math.hypot(m[2], m[3]) + 32, m[0], 0.01);
        assertEquals(m[0], m[1], 0.01);
    }

    @Test
    void doubleCircleOuterRingIsTwelvePixelsBeyondTheInnerOne() {
        double[] circle = NodeSizing.measure(NodeShape.CIRCLE, LABEL);
        double[] dbl = NodeSizing.measure(NodeShape.DOUBLE_CIRCLE, LABEL);
        assertEquals(circle[0] + 24, dbl[0], 0.01);
    }

    @Test
    void shortCircleLabelIsNotStretchedToTheMinimumWidth() {
        double[] m = NodeSizing.measure(NodeShape.CIRCLE, "A");
        assertEquals(true, m[0] < 90);
    }

    @Test
    void stadiumIsTallerByTheVerticalPaddingAndWiderThanTheLabel() {
        double[] m = NodeSizing.measure(NodeShape.STADIUM, LABEL);
        assertEquals(m[3] + 24, m[1], 0.01);
        assertEquals(true, m[0] >= m[2] + 40 + m[1] / 4);
    }

    @Test
    void dataStoreIsPaddedByThirtyAndFifteenPerSide() {
        double[] m = NodeSizing.measure(NodeShape.DATA_STORE, LABEL);
        assertEquals(m[2] + 60, m[0], 0.01);
        assertEquals(m[3] + 30, m[1], 0.01);
    }

    @Test
    void delayMatchesMermaidReference() {
        double[] m = NodeSizing.measure(NodeShape.DELAY, "Delay");
        assertEquals(157.19, m[0], 0.05);
        assertEquals(45, m[1], 0.01);
    }

    @Test
    void curvedTrapezoidMatchesMermaidReference() {
        double[] m = NodeSizing.measure(NodeShape.CURVED_TRAPEZOID, "Display");
        assertEquals(190, m[0], 0.01);
        assertEquals(45, m[1], 0.01);
    }

    @Test
    void bowRectMatchesMermaidReference() {
        double[] m = NodeSizing.measure(NodeShape.BOW_RECT, "Stored data");
        assertEquals(157.2, m[0], 0.05);
        assertEquals(33, m[1], 0.01);
    }

    @Test
    void sizesRightBraceAndBraces() {
        double[] right = NodeSizing.measure(NodeShape.BRACE_RIGHT, "Comment");
        double[] both = NodeSizing.measure(NodeShape.BRACES, "Comment");
        double r = Math.max(5, (right[3] + 24) / 10);
        assertEquals(right[2] + 36 + 2 * r, right[0], 0.01);
        assertEquals(right[3] + 24 + 2 * r, right[1], 0.01);
        assertEquals(both[2] + 36 + 2.5 * r, both[0], 0.01);
        assertEquals(both[3] + 24 + 2 * r, both[1], 0.01);
    }

    @Test
    void sizesLeftBraceFromTheWiderOfItsOutlineAndItsStroke() {
        double[] flat = NodeSizing.measure(NodeShape.BRACE_LEFT, "Hello");
        assertEquals(1.1 * (flat[2] + 18), flat[0], 0.01);
        assertEquals(flat[3] + 12 + 2 * 5, flat[1], 0.01);
        double[] tall = NodeSizing.measure(NodeShape.BRACE_LEFT, "a<br>b<br>c<br>d<br>e");
        double r = (tall[3] + 12) / 10;
        assertEquals(tall[2] + 18 + 2 * r, tall[0], 0.01);
        assertEquals(tall[3] + 12 + 2 * r, tall[1], 0.01);
    }

    @Test
    void sizesFlagWithWaveAmplitude() {
        double[] m = NodeSizing.measure(NodeShape.FLAG, "Paper tape");
        assertEquals(m[2] + 32, m[0], 0.01);
        assertEquals(1.5 * (m[3] + 20), m[1], 0.01);
    }

    @Test
    void sizesIconAndImageFromMetadata() {
        double[] icon = NodeSizing.measure(NodeShape.ICON_SQUARE, "User Icon", Map.of("h", "60"));
        assertEquals(75, icon[0], 0.01);
        assertEquals(75 + icon[3] + 8, icon[1], 0.01);
        double[] image = NodeSizing.measure(NodeShape.IMAGE_SQUARE, "My example image label", Map.of("h", "60"));
        assertEquals(120, image[0], 0.01);
        assertEquals(60 + image[3] + 8, image[1], 0.01);
    }

    @Test
    void svgLabelHeightWhenHtmlLabelsOff() {
        double[] round = NodeSizing.measure(NodeShape.ROUND, LABEL, Map.of(), false);
        assertEquals(150, round[0], 0.5);
        assertEquals(62.4, round[1], 0.5);
        double[] hexagon = NodeSizing.measure(NodeShape.HEXAGON, LABEL, Map.of(), false);
        assertEquals(210.5, hexagon[0], 0.5);
        assertEquals(102.4, hexagon[1], 0.5);
    }

    @Test
    void linedAndDividedRectsMakeRoomForTheirInnerLine() {
        assertArrayEquals(new double[] {160, 45, 120, 21}, NodeSizing.measure(NodeShape.LINED_RECT, "hello"), 1e-9);
        assertArrayEquals(new double[] {136, 44.4, 120, 21},
                NodeSizing.measure(NodeShape.DIVIDED_RECT, "hello"), 1e-9);
    }

    @Test
    void stackedAndTaggedRectsMakeRoomForTheirExtraParts() {
        assertArrayEquals(new double[] {172, 65, 120, 21}, NodeSizing.measure(NodeShape.STACKED_RECT, "Hello"), 0.01);
        assertArrayEquals(new double[] {161, 45, 120, 21}, NodeSizing.measure(NodeShape.TAGGED_RECT, "Hello"), 0.01);
    }

    @Test
    void crossedCircleWidthIncludesCurveBulge() {
        double[] m = NodeSizing.measure(NodeShape.CROSSED_CIRCLE, "Summary");
        assertEquals(60.05698, m[0], 0.0005);
        assertEquals(60, m[1], 0.001);
    }

    @Test
    void filledCircleWidthIncludesCurveBulge() {
        double[] m = NodeSizing.measure(NodeShape.FILLED_CIRCLE, "Junction");
        assertEquals(14.01329, m[0], 0.0005);
        assertEquals(14, m[1], 0.001);
    }

    @Test
    void framedCircleIsAsWideAsTheFilledCircleAndSmallCircleStaysExact() {
        // stateEnd.ts draws the framed circle with rc.circle like the filled one (docs-042 viewBox 30.0133),
        // stateStart.ts uses a plain circle element.
        assertEquals(NodeSizing.measure(NodeShape.FILLED_CIRCLE, "x")[0],
                NodeSizing.measure(NodeShape.FRAMED_CIRCLE, "x")[0], 1e-9);
        assertEquals(14, NodeSizing.measure(NodeShape.SMALL_CIRCLE, "x")[0], 1e-9);
    }

    @Test
    void lineBreakTagAndBackslashNSizeLikeARealLineBreak() {
        double[] expected = NodeSizing.measure(NodeShape.RECT, "a\nb");
        assertArrayEquals(expected, NodeSizing.measure(NodeShape.RECT, "a<br/>b"), 1e-9);
        assertArrayEquals(expected, NodeSizing.measure(NodeShape.RECT, "a\\nb"), 1e-9);
    }

    @Test
    void circleWithExplicitBreaksKeepsItsTextWidth() {
        for (String label : new String[] {"one<br>two", "one\\ntwo"}) {
            assertEquals(97.7, NodeSizing.measure(NodeShape.CIRCLE, label)[0] + 16, 0.5, label);
            assertEquals(121.7, NodeSizing.measure(NodeShape.DOUBLE_CIRCLE, label)[0] + 16, 0.5, label);
        }
    }

    @Test
    void wrappedCircleLabelFillsTheWrappingWidth() {
        String label = "A long label that must wrap here ok";
        assertEquals(183.5, NodeSizing.measure(NodeShape.CIRCLE, label)[0] + 16, 0.5);
        assertEquals(194.5, NodeSizing.measure(NodeShape.CIRCLE, label + "<br>x")[0] + 16, 0.5);
    }

    @Test
    void iconLabelWithExplicitBreaksKeepsItsTextWidth() {
        double[] m = NodeSizing.measure(NodeShape.ICON, "one<br>two", Map.of("icon", "fa:user"));
        assertEquals(Math.max(TextMeasurer.width("one", 14), TextMeasurer.width("two", 14)), m[2], 1e-9);
        assertEquals(MediaBox.size(NodeShape.ICON, Map.of())[0], m[0], 1e-9);
    }

    @Test
    void sizesBangLikeMermaid() {
        double[] m = NodeSizing.measure(NodeShape.BANG, "Bang text");
        assertArrayEquals(new double[] {243.75, 101.25, 120, 21}, m, 0.01);
    }

    @Test
    void sizesFolderLikeMermaid() {
        assertArrayEquals(new double[] {150, 59.16, 120, 21}, NodeSizing.measure(NodeShape.FOLDER, "F"), 0.01);
        assertArrayEquals(new double[] {90, 38, 0, 0}, NodeSizing.measure(NodeShape.FOLDER, " "), 0.01);
        assertArrayEquals(new double[] {150, 128, 120, 84},
                NodeSizing.measure(NodeShape.FOLDER, "a<br>b<br>c<br>d"), 0.01);
    }

    @Test
    void sizesPersonLikeMermaid() {
        assertArrayEquals(new double[] {150, 110.685, 120, 21},
                NodeSizing.measure(NodeShape.PERSON, "Person"), 1e-6);
        assertArrayEquals(new double[] {150, 131.685, 120, 42}, NodeSizing.measure(NodeShape.PERSON, "a<br>b"), 1e-6);
        assertArrayEquals(new double[] {150, 152.685, 120, 63},
                NodeSizing.measure(NodeShape.PERSON, "a<br>b<br>c"), 1e-6);
        // without a label the width is 100 and the head shrinks with it
        assertArrayEquals(new double[] {100, 69.79, 0, 0}, NodeSizing.measure(NodeShape.PERSON, " "), 1e-6);
    }

    @Test
    void sizesBucketLikeMermaid() {
        assertArrayEquals(new double[] {150, 75, 120, 21}, NodeSizing.measure(NodeShape.BUCKET, "Bucket"), 1e-6);
        assertArrayEquals(new double[] {150, 117, 120, 63}, NodeSizing.measure(NodeShape.BUCKET, "a<br>b<br>c"), 1e-6);
        // without a label the width is 80 and the rim radius follows it
        assertArrayEquals(new double[] {80, 42.8, 0, 0}, NodeSizing.measure(NodeShape.BUCKET, " "), 1e-6);
    }

    @Test
    void sizesCloudLikeMermaid() {
        double[] m = NodeSizing.measure(NodeShape.CLOUD, "Cloud text");
        assertArrayEquals(CloudGeometry.box(m[2] + 15, m[3] + 15), new double[] {m[0], m[1]}, 1e-9);
        assertArrayEquals(new double[] {173.77, 121.89, 120, 42}, NodeSizing.measure(NodeShape.CLOUD, "a<br>b"), 0.05);
    }

    @Test
    void measuresBrowserAndConsole() {
        assertArrayEquals(new double[] {150, 69, 120, 21}, NodeSizing.measure(NodeShape.BROWSER, "Some label"), 0.01);
        assertArrayEquals(new double[] {150, 71, 120, 21}, NodeSizing.measure(NodeShape.CONSOLE, "Some label"), 0.01);
        // A short label keeps the minimum label width; a blank one leaves the minimum frame width.
        assertArrayEquals(new double[] {150, 69, 120, 21}, NodeSizing.measure(NodeShape.BROWSER, "x"), 0.01);
        assertArrayEquals(new double[] {90, 48, 0, 0}, NodeSizing.measure(NodeShape.BROWSER, " "), 0.01);
        assertArrayEquals(new double[] {90, 50, 0, 0}, NodeSizing.measure(NodeShape.CONSOLE, " "), 0.01);
    }

    @Test
    void markdownMarkersTakeNoRoom() {
        double[] a = NodeSizing.measure(NodeShape.RECT, "**bold *both* bold**", Map.of(), true, LabelType.MARKDOWN);
        double[] b = NodeSizing.measure(NodeShape.RECT, "__some__ *long* label **here** too", Map.of(), true, LabelType.MARKDOWN);
        assertEquals(45, a[1], 0.01);
        assertEquals(66, b[1], 0.01);
        assertEquals(NodeSizing.measure(NodeShape.RECT, "**same**", Map.of(), true, LabelType.MARKDOWN)[2], NodeSizing.measure(NodeShape.RECT, "same", Map.of(), true, LabelType.TEXT)[2], 0.01);
    }

    @Test
    void markdownKeepsUnderscoresInsideWords() {
        double[] markdown = NodeSizing.measure(NodeShape.RECT, "snake_case_name", Map.of(), true, LabelType.MARKDOWN);
        double[] plain = NodeSizing.measure(NodeShape.RECT, "snake_case_name", Map.of(), true, LabelType.TEXT);
        assertEquals(plain[2], markdown[2], 0.01);
    }
}
