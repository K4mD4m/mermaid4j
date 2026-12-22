// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Rectangle2D;
import java.util.List;
import org.junit.jupiter.api.Test;

class DashBudgetTest {

    @Test
    void refusesALineWithTooManyDashes() {
        float[] dashes = {1, 1};
        assertTrue(new DashBudget().take(2.0 * DashBudget.MAX_PER_LINE, dashes));
        assertFalse(new DashBudget().take(2.0 * DashBudget.MAX_PER_LINE + 2, dashes));
    }

    @Test
    void countsEveryElementOfThePattern() {
        float[] dashes = new float[16];
        dashes[15] = 8;
        assertFalse(new DashBudget().take(DashBudget.MAX_PER_LINE + 8, dashes));
    }

    @Test
    void sharesTheTotalBetweenLines() {
        DashBudget budget = new DashBudget();
        float[] dashes = {1, 1};
        for (int i = 0; i < DashBudget.MAX_TOTAL / DashBudget.MAX_PER_LINE; i++) {
            assertTrue(budget.take(2.0 * DashBudget.MAX_PER_LINE, dashes));
        }
        assertFalse(budget.take(2, dashes));
    }

    @Test
    void measuresOutlinesWithTheirClosingSegments() {
        assertEquals(60, DashBudget.length(List.of(new Rectangle2D.Double(5, 5, 10, 20))), 1e-9);
    }
}
