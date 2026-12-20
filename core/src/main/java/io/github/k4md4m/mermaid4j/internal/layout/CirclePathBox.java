// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

/**
 * Size of the box that Mermaid's circle path occupies for the {@code f-circ}, {@code cross-circ} and
 * {@code fr-circ} shapes.
 *
 * <p>Mermaid draws these with {@code rc.circle(0, 0, diameter, ...)} of rough.js (see
 * {@code filledCircle.ts}, {@code crossedCircle.ts} and {@code stateEnd.ts} in
 * {@code rendering-util/rendering-elements/shapes}) and measures the node from the bounding box of the drawn
 * path. That path is 36 cubic segments of 10 degrees each plus a closing segment whose control points lie
 * slightly outside the circle, so the box is a little wider than the diameter. Our SVG draws the circle with
 * arcs of radius {@code width / 2}; only the node size follows the path, the difference in the drawing is
 * below 0.03 px. The small circle ({@code stateStart.ts}) is a plain {@code circle} element and keeps its
 * exact diameter.
 */
public final class CirclePathBox {

    /** Angle of one segment of the circle path, in radians (10 degrees). */
    private static final double STEP = Math.PI / 18;

    private CirclePathBox() {
    }

    /**
     * Returns the width of the box of Mermaid's circle path. The closing segment peaks at
     * {@code r * (1 - cos(step)) / 8} beyond the radius {@code r} on one side only.
     *
     * @param diameter the nominal diameter of the circle
     * @return the width of the drawn box
     */
    public static double width(double diameter) {
        return diameter * (1 + (1 - Math.cos(STEP)) / 16);
    }
}
