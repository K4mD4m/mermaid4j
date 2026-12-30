// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.render;

import io.github.k4md4m.mermaid4j.internal.layout.NodeBox;
import io.github.k4md4m.mermaid4j.internal.model.NodeShape;

/**
 * Where the label of a node sits inside its box, for the shapes whose label is not centered. The values follow the
 * shape code of Mermaid, which places the label with a shape specific translation.
 */
public final class LabelOffset {

    /** Flowchart node padding of Mermaid; document shapes anchor the label this far from the top left corner. */
    private static final double PADDING = 15;
    private static final double WINDOW_RECT_OFFSET = 10;
    /** Offset of the back sheets of a stacked rectangle or document (the {@code rectOffset} of Mermaid). */
    private static final double STACK_OFFSET = 10;
    /**
     * Vertical label padding of the stacked document: three times 12, as Mermaid computes the inner height as
     * label height plus {@code 3 * labelPaddingY}; the wave amplitude is a quarter of that height.
     */
    private static final double STACK_PADDING = 36;
    /** Half the width of the frame left of a lined rectangle, whose label is centred on the rest of the box. */
    private static final double LINED_SHIFT = 4;
    /** Horizontal label padding of the left brace. */
    private static final double BRACE_LEFT_PADDING = 18;

    private LabelOffset() {
    }

    /**
     * Returns the top left corner of the label box relative to the node center.
     *
     * @param shape the node shape
     * @param box the placed box with its label size
     * @param htmlLabels whether labels are HTML labels (changes the label position of triangles)
     * @return {x, y} of the label box corner
     */
    public static double[] topLeft(NodeShape shape, NodeBox box, boolean htmlLabels) {
        double lw = box.labelWidth();
        double lh = box.labelHeight();
        double x = -lw / 2;
        double y = -lh / 2;
        switch (shape) {
            case CYLINDER -> y += PADDING / 1.5;
            case LINED_CYLINDER -> y += box.width() / 2 / (2.5 + box.width() / 50);
            case TRIANGLE -> y = box.height() / 2 - (lh + PADDING / (htmlLabels ? 2 : 1));
            case FLIPPED_TRIANGLE -> y = -box.height() / 2 + PADDING / 2;
            case SLOPED_RECT -> {
                x = -box.width() / 2 + PADDING;
                y = -box.height() / 1.5 / 4 + PADDING;
            }
            case LINED_RECT -> x += LINED_SHIFT;
            case STACKED_RECT -> {
                x -= STACK_OFFSET;
                y += STACK_OFFSET;
            }
            case DIVIDED_RECT -> {
                x = -box.width() / 2 + PADDING / 2;
                y = -box.height() / 2 + box.height() / 6 + PADDING / 2;
            }
            case WINDOW_PANE -> {
                x += WINDOW_RECT_OFFSET / 2;
                y += WINDOW_RECT_OFFSET / 2;
            }
            case DOCUMENT -> {
                x = -box.width() / 2 + PADDING;
                y = -box.height() / 2 + PADDING;
            }
            case LINED_DOCUMENT -> {
                double w = box.width() / 1.1;
                x = -w / 2 + PADDING + w / 40;
                y = -box.height() / 2 + PADDING;
            }
            case TAGGED_DOCUMENT -> {
                double h = box.height() / 1.25;
                x = -box.width() / 1.1 / 2 + PADDING;
                y = -h / 2 + PADDING - h / 16;
            }
            case STACKED_DOCUMENT -> {
                x = -lw / 2 - STACK_OFFSET;
                y = -lh / 2 + STACK_OFFSET - (lh + STACK_PADDING) / 4;
            }
            // Against the right end of the padded label, which Mermaid leaves off centre in its wider box.
            case BRACE_LEFT -> x = box.width() / 2 - (lw + BRACE_LEFT_PADDING);
            case ASYMMETRIC -> x = box.height() / 8 - lw / 2;
            case H_CYLINDER -> x = -lw / 2 - box.height() / 2 / (2.5 + box.height() / 50);
            // Centred in the body below the tab.
            case FOLDER -> y += OutlineGeometry.folderTab(box.height()) / 2;
            // Centred in the body below the band of window details.
            case BROWSER, CONSOLE -> y += WindowShapes.band(shape) / 2;
            // Centred in the body below the head.
            case PERSON -> y += PersonGeometry.headDrop(box.width()) / 2;
            // Moved down with the outline.
            case BUCKET -> y += BucketGeometry.drop(box.width());
            default -> {
            }
        }
        return new double[] {x, y};
    }
}
