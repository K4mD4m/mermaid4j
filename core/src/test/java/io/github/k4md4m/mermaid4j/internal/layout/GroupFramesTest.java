// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class GroupFramesTest {

    private static final List<double[]> MEMBERS = List.of(
            new double[] {112, 154.47, 152, 45}, new double[] {320, 154.47, 144, 85.15});
    private static final List<Point> POINTS = List.of(new Point(188, 154.5), new Point(248, 154.5));

    @Test
    void pullsFrameInToMembers() {
        double[] r = GroupFrames.pullIn(new double[] {12, 38.9, 404, 206.15}, MEMBERS, POINTS, 40);
        assertArrayEquals(new double[] {12, 38.9, 404, 182.15}, r, 0.05);
    }

    @Test
    void tightFrameStaysUnchanged() {
        double[] frame = {12, 38.9, 404, 182.15};
        assertArrayEquals(frame, GroupFrames.pullIn(frame, MEMBERS, POINTS, 40), 0.05);
    }

    @Test
    void neverGrows() {
        double[] frame = {50, 38.9, 300, 100};
        assertArrayEquals(frame, GroupFrames.pullIn(frame, MEMBERS, POINTS, 40), 0.05);
    }

    @Test
    void wideTitleKeepsTitleWidthCentred() {
        List<double[]> one = List.of(new double[] {214, 100, 40, 20});
        double[] r = GroupFrames.pullIn(new double[] {12, 0, 404, 200}, one, List.of(), 300);
        assertArrayEquals(new double[] {64, 0, 300, 134}, r, 0.05);
    }

    @Test
    void titleWiderThanFrameIsClamped() {
        List<double[]> one = List.of(new double[] {214, 100, 40, 20});
        double[] r = GroupFrames.pullIn(new double[] {12, 0, 404, 200}, one, List.of(), 900);
        assertArrayEquals(new double[] {12, 0, 404, 134}, r, 0.05);
    }

    @Test
    void edgePointsInsideKeepFrameOpen() {
        double[] r = GroupFrames.pullIn(new double[] {0, 0, 400, 300},
                List.of(new double[] {200, 50, 40, 20}), List.of(new Point(20, 250)), 0);
        assertArrayEquals(new double[] {0, 0, 244, 274}, r, 0.05);
    }
}
