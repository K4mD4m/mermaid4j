// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class MarkdownRowsTest {

    @Test
    void splitsRowsAndStripsBoldMarkers() {
        List<List<MarkdownRows.Word>> rows = MarkdownRows.split("The **cat**\n  in the hat", true, 1000, 16);
        assertEquals(2, rows.size());
        assertEquals(new MarkdownRows.Word("The", false, false), rows.get(0).get(0));
        assertEquals(new MarkdownRows.Word(" cat", true, false), rows.get(0).get(1));
        assertEquals(3, rows.get(1).size());
        assertEquals(new MarkdownRows.Word("in", false, false), rows.get(1).get(0));
    }

    @Test
    void marksItalicAndKeepsUnderscoreInsideWords() {
        List<MarkdownRows.Word> row = MarkdownRows.split("*a b* snake_case", true, 1000, 16).get(0);
        assertEquals(new MarkdownRows.Word("a", false, true), row.get(0));
        assertEquals(new MarkdownRows.Word(" b", false, true), row.get(1));
        assertEquals(new MarkdownRows.Word(" snake_case", false, false), row.get(2));
    }

    @Test
    void wrapsRowsAtMaxWidth() {
        assertEquals(2, MarkdownRows.split("The dog in the hog", false, 100, 16).size());
    }

    @Test
    void leavesMarkersAloneOutsideMarkdown() {
        assertEquals("**x**", MarkdownRows.split("**x**", false, 1000, 16).get(0).get(0).text());
    }

    @Test
    @Timeout(value = 3, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void unlimitedWidthIsLinear() {
        String text = "ab ".repeat(16_000).strip();
        for (double limit : new double[] {Double.MAX_VALUE, Double.POSITIVE_INFINITY}) {
            List<List<MarkdownRows.Word>> rows = MarkdownRows.split(text, false, limit, 16);
            assertEquals(1, rows.size());
            assertEquals(16_000, rows.get(0).size());
            assertEquals(new MarkdownRows.Word("ab", false, false), rows.get(0).get(0));
            assertEquals(new MarkdownRows.Word(" ab", false, false), rows.get(0).get(15_999));
        }
    }

    @Test
    void splitsRowsAtBackslashN() {
        List<List<MarkdownRows.Word>> rows = MarkdownRows.split("a\\nb", false, 1000, 16);
        assertEquals(2, rows.size());
        assertEquals(new MarkdownRows.Word("b", false, false), rows.get(1).get(0));
    }

    @Test
    void splitsRowsAtMalformedAndAttributedLineBreakTags() {
        for (String tag : new String[] {"</br>", "</BR >", "<br clear='all'>", "<br class='x'/>"}) {
            assertEquals(2, MarkdownRows.split("a" + tag + "b", true, 1000, 16).size(), tag);
        }
        for (String source : new String[] {"a<break>b", "a<brx>b"}) {
            assertEquals(source, MarkdownRows.split(source, false, 1000, 16).get(0).get(0).text());
        }
    }

    @Test
    @Timeout(value = 3, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void readsUnclosedLineBreakTagInLinearTime() {
        String source = "<br" + "a".repeat(100_000);
        assertEquals(source, MarkdownRows.split(source, false, Double.MAX_VALUE, 16).get(0).get(0).text());
    }

    @Test
    void breaksAfterHyphens() {
        List<List<MarkdownRows.Word>> rows =
                MarkdownRows.split("**customer-notification-service**", true, 120, 14);
        assertEquals(List.of(
                List.of(new MarkdownRows.Word("customer-", true, false)),
                List.of(new MarkdownRows.Word("notification-", true, false)),
                List.of(new MarkdownRows.Word("service", true, false))), rows);
        assertEquals(List.of(List.of(
                new MarkdownRows.Word("a", false, false), new MarkdownRows.Word(" b-c", false, false))),
                MarkdownRows.split("a b-c", false, 120, 14));
    }

    @Test
    void keepsHyphenatedWordWholeWithoutLimit() {
        assertEquals(List.of(List.of(new MarkdownRows.Word("customer-notification-service", false, false))),
                MarkdownRows.split("customer-notification-service", false, Double.MAX_VALUE, 14));
    }
}
