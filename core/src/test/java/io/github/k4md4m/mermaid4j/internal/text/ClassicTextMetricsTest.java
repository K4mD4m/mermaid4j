// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ClassicTextMetricsTest {

    @Test
    void sumsUnroundedAdvances() {
        assertEquals(39.140625, ClassicTextMetrics.width("token", 16));
        assertEquals(40.90625, ClassicTextMetrics.width("Client", 16));
    }

    @Test
    void snapsHalfLayoutUnitsUp() {
        assertEquals(56.046875, ClassicTextMetrics.width("Storage", 16));
        assertEquals(61.359375, ClassicTextMetrics.width("Services", 16));
    }

    @Test
    void usesFallbackAdvanceOncePerCodePointOutsideTable() {
        double fallback = ClassicTextMetrics.width("0", 16);
        assertEquals(fallback, ClassicTextMetrics.width("\u00e9", 16));
        assertEquals(fallback, ClassicTextMetrics.width("\ud83d\ude00", 16));
    }

    @Test
    void givesEveryIconMarkerTheWidthOfTheIconBox() {
        assertEquals(20, ClassicTextMetrics.width(String.valueOf(LabelText.EMPTY_ICON), 16));
        assertEquals(20, ClassicTextMetrics.width(String.valueOf(LabelText.MISSING_ICON), 16));
    }

    @Test
    void measuresEmptyTextAsZero() {
        assertEquals(0, ClassicTextMetrics.width("", 16));
    }

    @Test
    void usesOneAndAHalfLineHeight() {
        assertEquals(24, ClassicTextMetrics.lineHeight(16));
    }

    @Test
    void wrapsByItsOwnWidths() {
        // "Orders service" is 104 px here, but wider than 105 px in Recursive at 16 px.
        assertEquals(List.of("Orders service"), ClassicTextMetrics.lines("Orders service", 105, 16));
    }
}
