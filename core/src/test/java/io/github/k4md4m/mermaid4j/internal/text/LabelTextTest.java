// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class LabelTextTest {

    @Test
    void decodesNumericAndNamedEntityCodes() {
        assertEquals("I ♥ \"flow\" & more", LabelText.parse("I #9829; #quot;flow#quot; #amp; more").plainText());
        assertEquals("&bogus;", LabelText.decodeEntities("#bogus;"));
    }

    @Test
    void extractsFontAwesomeIcons() {
        LabelText t = LabelText.parse("Car fa:fa-car now fab:fa-github-alt");
        assertEquals(
                List.of(
                        new LabelText.Text("Car "),
                        new LabelText.Icon("fa", "car"),
                        new LabelText.Text(" now "),
                        new LabelText.Icon("fab", "github-alt")),
                t.segments());
        assertEquals("Car  now ", t.plainText());
    }

    @Test
    void leavesPlainTextUnchanged() {
        LabelText t = LabelText.parse("Hello # world; x");
        assertEquals(List.of(new LabelText.Text("Hello # world; x")), t.segments());
        assertEquals("Hello # world; x", t.plainText());
    }

    @Test
    void displayTextKeepsAnIconSlotPerIcon() {
        String text = LabelText.parse("fa:fa-twitter a fab:fa-twitter b fa:fa-car").displayText();
        assertEquals(LabelText.ICON_MISSING + " a " + LabelText.ICON_EMPTY + " b " + LabelText.ICON_EMPTY, text);
    }
}
