// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.parity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.k4md4m.mermaid4j.parity.ParityRunner.Outcome;
import io.github.k4md4m.mermaid4j.parity.ParityRunner.Result;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ParityRunnerTest {

    @TempDir
    Path dir;

    private static Result result(String id, Outcome structure, Outcome geometry) {
        return result(id, structure, geometry, Outcome.SKIPPED);
    }

    private static Result result(String id, Outcome structure, Outcome geometry, Outcome image) {
        Map<String, Outcome> levels = new LinkedHashMap<>();
        levels.put("structure", structure);
        levels.put("geometry", geometry);
        levels.put("image", image);
        return new Result(id, levels, "");
    }

    @Test
    void renderingErrorFailsStructureAndSkipsGeometry() {
        Result result = ParityRunner.compare("flowchart/a", "not a diagram\n", "<svg xmlns=\"http://www.w3.org/2000/svg\"/>");
        assertEquals(Outcome.FAIL, result.levels().get("structure"));
        assertEquals(Outcome.SKIPPED, result.levels().get("geometry"));
        assertEquals(Outcome.SKIPPED, result.levels().get("image"));
        assertTrue(result.detail().matches("(?s)\\w+Exception: .*"), result.detail());
    }

    @Test
    void compliantOnlyWhenEveryLevelPasses() {
        assertTrue(result("a", Outcome.PASS, Outcome.PASS, Outcome.PASS).compliant());
        assertFalse(result("a", Outcome.PASS, Outcome.PASS, Outcome.SKIPPED).compliant());
        assertFalse(result("a", Outcome.PASS, Outcome.FAIL).compliant());
    }

    @Test
    void summaryCountsEveryLevel() {
        List<Result> results = List.of(
                result("a", Outcome.PASS, Outcome.PASS, Outcome.PASS), result("b", Outcome.PASS, Outcome.FAIL));
        assertEquals("parity: 1/2, structure 2/2, geometry 1/2, image 1/2", ParityRunner.summary(results));
    }

    @Test
    void imageLevelIsSkippedWithoutPngOutput() {
        Path golden = Path.of("../goldens/flowchart/docs-001.svg");
        Path source = Path.of("../corpus/flowchart/docs-001.mmd");
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isRegularFile(golden) && Files.isRegularFile(source));
        Result result = ParityRunner.compare("flowchart/docs-001", read(source), read(golden), new byte[0],
                definition -> java.util.Optional.empty());
        assertEquals(Outcome.SKIPPED, result.levels().get("image"));
    }

    @Test
    void imageLevelFailsWhenRenderingThrows() {
        Path golden = Path.of("../goldens/flowchart/docs-001.svg");
        Path source = Path.of("../corpus/flowchart/docs-001.mmd");
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isRegularFile(golden) && Files.isRegularFile(source));
        Result result = ParityRunner.compare("flowchart/docs-001", read(source), read(golden), new byte[0],
                definition -> {
                    throw new IllegalStateException("boom");
                });
        assertEquals(Outcome.PASS, result.levels().get("geometry"), result.detail());
        assertEquals(Outcome.FAIL, result.levels().get("image"));
        assertEquals("PNG IllegalStateException: boom", result.detail());
    }

    private static String read(Path file) {
        try {
            return Files.readString(file).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void baselineEntryThatFailsIsARegression() {
        List<String> problems = ParityRunner.ratchetProblems(
                List.of(result("a", Outcome.PASS, Outcome.FAIL)), Set.of("a structure", "a geometry"), null);
        assertEquals(List.of("regression: a geometry is in the baseline but no longer passes"), problems);
    }

    @Test
    void baselineEntryWithoutLevelIsRejected() {
        List<String> problems = ParityRunner.ratchetProblems(List.of(result("a", Outcome.PASS, Outcome.PASS)), Set.of("a"), null);
        assertEquals(1, problems.size());
    }

    @Test
    void removingAnEntryFromTheBaselineIsRejected() throws IOException {
        Path base = Files.writeString(dir.resolve("base.txt"), "# header\na structure\n");
        List<String> problems = ParityRunner.ratchetProblems(List.of(result("a", Outcome.PASS, Outcome.FAIL)), Set.of(), base);
        assertEquals(List.of("baseline entry a structure was removed; the baseline may only grow"), problems);
    }

    @Test
    void readsEntriesAndSkipsComments() throws IOException {
        Path file = Files.writeString(dir.resolve("baseline.txt"), "# comment\n\nb  geometry\na structure\n");
        assertEquals(Set.of("a structure", "b geometry"), ParityRunner.readBaseline(file));
    }

    @Test
    void controlSetIsAboutAFifthOfIds() {
        long control = java.util.stream.IntStream.range(1, 1001)
                .mapToObj(i -> String.format("flowchart/docs-%03d", i)).filter(ParityRunner::isControl).count();
        assertTrue(control > 150 && control < 250, "control set size " + control);
    }

    @Test
    void escapesJsonStrings() {
        assertEquals("a\\\"b\\\\c\\n", ParityRunner.escape("a\"b\\c\n"));
    }
}
