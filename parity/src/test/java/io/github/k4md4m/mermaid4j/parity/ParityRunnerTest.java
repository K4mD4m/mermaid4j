// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.parity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ParityRunnerTest {

    @TempDir
    Path dir;

    @Test
    void normalizesWhitespaceBetweenTags() {
        assertEquals("<svg><g/></svg>", ParityRunner.normalize("  <svg>\r\n  <g/>\n</svg>\n"));
    }

    @Test
    void reportsRenderingErrorsWithoutFailing() {
        ParityRunner.Result result = ParityRunner.compare("flowchart/a", "flowchart LR\n  A --> B\n", "<svg/>");
        assertEquals(ParityRunner.Status.ERROR, result.status());
    }

    @Test
    void baselineEntryThatFailsIsARegression() {
        List<ParityRunner.Result> results = List.of(
                new ParityRunner.Result("flowchart/a", ParityRunner.Status.MISMATCH, ""));
        List<String> problems = ParityRunner.ratchetProblems(results, Set.of("flowchart/a"), null);
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).startsWith("regression"));
    }

    @Test
    void removingAnEntryFromTheBaselineIsRejected() throws IOException {
        Path base = Files.writeString(dir.resolve("base.txt"), "# header\nflowchart/a\n");
        List<ParityRunner.Result> results = List.of(
                new ParityRunner.Result("flowchart/a", ParityRunner.Status.PASS, ""));
        List<String> problems = ParityRunner.ratchetProblems(results, Set.of(), base);
        assertEquals(List.of("baseline entry flowchart/a was removed; the baseline may only grow"), problems);
    }

    @Test
    void readsIdsAndSkipsComments() throws IOException {
        Path file = Files.writeString(dir.resolve("baseline.txt"), "# comment\n\nflowchart/b\nflowchart/a\n");
        assertEquals(Set.of("flowchart/a", "flowchart/b"), ParityRunner.readBaseline(file));
    }

    @Test
    void escapesJsonStrings() {
        assertEquals("a\\\"b\\\\c\\n", ParityRunner.escape("a\"b\\c\n"));
    }
}
