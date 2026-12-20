// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CirclePathBoxTest {

    @Test
    void widthMatchesTheReferenceBoxOfTheCrossedCircle() {
        assertEquals(60.05697631835938, CirclePathBox.width(60), 0.0005);
    }

    @Test
    void widthMatchesTheReferenceBoxOfTheFilledCircle() {
        assertEquals(14.01329231262207, CirclePathBox.width(14), 0.0005);
    }

    @Test
    void widthScalesWithTheDiameter() {
        assertEquals(CirclePathBox.width(10) * 3, CirclePathBox.width(30), 1e-9);
    }
}
