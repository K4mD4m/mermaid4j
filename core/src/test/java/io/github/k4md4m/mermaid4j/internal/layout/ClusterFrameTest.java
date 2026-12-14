// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ClusterFrameTest {

    private static void check(double[] expected, double[]... members) {
        assertArrayEquals(expected, ClusterFrame.of(List.of(members)), 0.1);
    }

    @Test
    void frameOfTwoStackedMembers() {
        check(new double[] {12, 107, 244, 222}, new double[] {36, 155, 152, 45}, new double[] {80, 260, 152, 45});
    }

    @Test
    void frameOfTwoAlignedMembers() {
        check(new double[] {296, 35, 200, 186}, new double[] {320, 83, 152, 45}, new double[] {320, 152, 152, 45});
    }

    @Test
    void frameOfThreeMembers() {
        check(new double[] {554, 32.1, 412, 212}, new double[] {578, 84, 152, 45},
                new double[] {790, 175.1, 152, 45}, new double[] {790, 80.1, 152, 45});
    }

    @Test
    void frameOfNestedClusterBoxes() {
        check(new double[] {204, 12, 424, 399}, new double[] {228, 60, 376, 117}, new double[] {316, 201, 200, 186});
    }

    @Test
    void svgLabelsLeaveFourPixelsLessForTheTitle() {
        assertArrayEquals(new double[] {12, 16, 200, 148},
                ClusterFrame.of(List.of(new double[] {36, 60, 152, 80}), false), 0.1);
    }
}
