// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;
import org.junit.jupiter.api.Test;

/** Expected values are the label translations of Mermaid. */
class LabelOffsetTest {

    private static void check(NodeShape shape, double w, double h, double lw, double lh, double x, double y) {
        NodeBox box = new NodeBox("A", 0, 0, w, h, lw, lh);
        assertArrayEquals(new double[] {x, y}, LabelOffset.topLeft(shape, box, true), 1e-6);
    }

    @Test
    void documentMatchesReference() {
        check(NodeShape.DOCUMENT, 152, 67.5, 120, 21, -61, -18.75);
    }

    @Test
    void linedDocumentMatchesReference() {
        check(NodeShape.LINED_DOCUMENT, 167.2, 67.5, 120, 21, -57.2, -18.75);
    }

    @Test
    void taggedDocumentMatchesReference() {
        check(NodeShape.TAGGED_DOCUMENT, 165, 63.75, 120, 21, -60, -13.6875);
    }

    @Test
    void stackedDocumentMatchesReference() {
        check(NodeShape.STACKED_DOCUMENT, 172, 127.25, 120, 42, -70, -30.5);
    }

    @Test
    void asymmetricMatchesReference() {
        check(NodeShape.ASYMMETRIC, 173.25, 45, 120, 21, -54.375, -10.5);
        check(NodeShape.ASYMMETRIC, 181.5, 66, 120, 42, -51.75, -21);
    }

    @Test
    void horizontalCylinderMatchesReference() {
        check(NodeShape.H_CYLINDER, 154.6, 54, 120, 42, -67.54189944134077, -21);
    }

    @Test
    void linedRectLabelIsCentredRightOfTheLine() {
        check(NodeShape.LINED_RECT, 160, 45, 120, 21, -56, -10.5);
    }

    @Test
    void dividedRectLabelSitsBelowTheLine() {
        check(NodeShape.DIVIDED_RECT, 136, 44.4, 120, 21, -60.5, -7.3);
    }

    @Test
    void stackedRectLabelFollowsTheFrontSheet() {
        check(NodeShape.STACKED_RECT, 172, 65, 120, 21, -70, -0.5);
    }

    @Test
    void braceLeftLabelSitsRightOfTheCentre() {
        check(NodeShape.BRACE_LEFT, 151.8, 43, 120, 21, -62.1, -10.5);
    }

    @Test
    void triangleDependsOnHtmlLabels() {
        NodeBox box = new NodeBox("A", 0, 0, 100, 60, 50, 21);
        assertArrayEquals(new double[] {-25, 1.5}, LabelOffset.topLeft(NodeShape.TRIANGLE, box, true), 1e-9);
        assertArrayEquals(new double[] {-25, -6}, LabelOffset.topLeft(NodeShape.TRIANGLE, box, false), 1e-9);
    }

    @Test
    void folderLabelSitsBelowTheTab() {
        check(NodeShape.FOLDER, 150, 59.16, 120, 21, -60, -6.42);
        check(NodeShape.FOLDER, 90, 38, 0, 0, 0, 4);
    }

    @Test
    void personLabelSitsInTheBody() {
        NodeBox box = new NodeBox("A", 0, 0, 150, 110.685, 120, 21);
        assertArrayEquals(new double[] {-60, 19.3425}, LabelOffset.topLeft(NodeShape.PERSON, box, true), 0.01);
    }

    @Test
    void bucketLabelMovesWithTheOutline() {
        check(NodeShape.BUCKET, 150, 75, 120, 21, -60, -4.5);
    }

    @Test
    void windowLabelsSitBelowTheBand() {
        check(NodeShape.BROWSER, 150, 69, 120, 21, -60, -1.5);
        check(NodeShape.CONSOLE, 150, 71, 120, 21, -60, -0.5);
    }
}
