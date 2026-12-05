// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.parity;

import io.github.k4md4m.mermaid4j.Mermaid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Renders every corpus diagram with mermaid4j, compares it with the reference output and enforces
 * the baseline ratchet.
 *
 * <p>Exit code 0 means no regression: every diagram in the baseline still passes and, when a base
 * baseline is given, the baseline did not lose any entry. Diagrams that do not pass yet are reported
 * but do not fail the run.
 */
public final class ParityRunner {

    /** Outcome of one diagram. */
    enum Status { PASS, MISMATCH, ERROR, MISSING_GOLDEN }

    /** Result for one corpus diagram. */
    record Result(String id, Status status, String detail) {
    }

    private ParityRunner() {
    }

    /**
     * Runs the parity check.
     *
     * @param args command line options, see {@link Options#parse(String[])}
     */
    public static void main(String[] args) {
        Options options = Options.parse(args);
        List<Result> results = run(options.corpus(), options.goldens());
        long passing = results.stream().filter(r -> r.status() == Status.PASS).count();

        writeReport(options.report(), results, passing);
        System.out.printf("parity: %d/%d%n", passing, results.size());
        appendStepSummary(results, passing);

        Set<String> baseline = readBaseline(options.baseline());
        List<String> problems = ratchetProblems(results, baseline, options.baseBaseline());
        if (options.updateBaseline() && problems.isEmpty()) {
            writeBaseline(options.baseline(), results);
            System.out.println("baseline updated: " + options.baseline());
        }
        problems.forEach(p -> System.out.println("::error::" + p));
        System.exit(problems.isEmpty() ? 0 : 1);
    }

    static List<Result> run(Path corpus, Path goldens) {
        List<Result> results = new ArrayList<>();
        for (Path source : corpusFiles(corpus)) {
            String id = idOf(corpus, source);
            Path golden = goldens.resolve(id + ".svg");
            if (!Files.isRegularFile(golden)) {
                results.add(new Result(id, Status.MISSING_GOLDEN, "no reference SVG"));
                continue;
            }
            results.add(compare(id, read(source), read(golden)));
        }
        return results;
    }

    static Result compare(String id, String definition, String goldenSvg) {
        String actual;
        try {
            actual = Mermaid.render(definition);
        } catch (RuntimeException e) {
            return new Result(id, Status.ERROR, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        // First comparison level: normalized SVG text. Model, geometry and image comparison follow.
        return normalize(actual).equals(normalize(goldenSvg))
                ? new Result(id, Status.PASS, "")
                : new Result(id, Status.MISMATCH, "SVG differs from the reference");
    }

    static String normalize(String svg) {
        return svg.replace("\r\n", "\n").replaceAll(">\\s+<", "><").strip();
    }

    static List<String> ratchetProblems(List<Result> results, Set<String> baseline, Path baseBaseline) {
        Set<String> passing = new TreeSet<>();
        Set<String> known = new TreeSet<>();
        for (Result r : results) {
            known.add(r.id());
            if (r.status() == Status.PASS) {
                passing.add(r.id());
            }
        }
        List<String> problems = new ArrayList<>();
        for (String id : baseline) {
            if (!known.contains(id)) {
                problems.add("baseline entry " + id + " is not in the corpus");
            } else if (!passing.contains(id)) {
                problems.add("regression: " + id + " is in the baseline but no longer passes");
            }
        }
        if (baseBaseline != null) {
            for (String id : readBaseline(baseBaseline)) {
                if (!baseline.contains(id)) {
                    problems.add("baseline entry " + id + " was removed; the baseline may only grow");
                }
            }
        }
        return problems;
    }

    static Set<String> readBaseline(Path file) {
        Set<String> ids = new TreeSet<>();
        if (!Files.isRegularFile(file)) {
            return ids;
        }
        for (String line : read(file).split("\n")) {
            String id = line.strip();
            if (!id.isEmpty() && !id.startsWith("#")) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static void writeBaseline(Path file, List<Result> results) {
        StringBuilder out = new StringBuilder();
        for (String line : read(file).split("\n")) {
            if (line.startsWith("#")) {
                out.append(line).append('\n');
            }
        }
        results.stream().filter(r -> r.status() == Status.PASS).map(Result::id).sorted()
                .forEach(id -> out.append(id).append('\n'));
        write(file, out.toString());
    }

    private static void writeReport(Path file, List<Result> results, long passing) {
        StringBuilder json = new StringBuilder();
        json.append("{\n  \"total\": ").append(results.size())
                .append(",\n  \"passing\": ").append(passing)
                .append(",\n  \"results\": [");
        for (int i = 0; i < results.size(); i++) {
            Result r = results.get(i);
            json.append(i == 0 ? "\n" : ",\n")
                    .append("    {\"id\": \"").append(escape(r.id()))
                    .append("\", \"status\": \"").append(r.status().name().toLowerCase(java.util.Locale.ROOT))
                    .append("\", \"detail\": \"").append(escape(r.detail())).append("\"}");
        }
        json.append("\n  ]\n}\n");
        write(file, json.toString());
    }

    private static void appendStepSummary(List<Result> results, long passing) {
        String summary = System.getenv("GITHUB_STEP_SUMMARY");
        if (summary == null || summary.isEmpty()) {
            return;
        }
        String text = "### Parity\n\n**" + passing + "/" + results.size() + "** corpus diagrams match the reference output.\n";
        try {
            Files.writeString(Path.of(summary), text, StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String escape(String value) {
        StringBuilder out = new StringBuilder();
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    private static List<Path> corpusFiles(Path corpus) {
        try (Stream<Path> files = Files.walk(corpus)) {
            return files.filter(p -> p.toString().endsWith(".mmd")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String idOf(Path corpus, Path source) {
        String relative = corpus.relativize(source).toString().replace('\\', '/');
        return relative.substring(0, relative.length() - ".mmd".length());
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void write(Path file, String content) {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Command line options. */
    record Options(Path corpus, Path goldens, Path baseline, Path report, Path baseBaseline, boolean updateBaseline) {

        static Options parse(String[] args) {
            Path corpus = null;
            Path goldens = null;
            Path baseline = null;
            Path report = null;
            Path baseBaseline = null;
            boolean update = false;
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--corpus" -> corpus = Path.of(args[++i]);
                    case "--goldens" -> goldens = Path.of(args[++i]);
                    case "--baseline" -> baseline = Path.of(args[++i]);
                    case "--report" -> report = Path.of(args[++i]);
                    case "--base-baseline" -> baseBaseline = Path.of(args[++i]);
                    case "--update-baseline" -> update = true;
                    default -> throw new IllegalArgumentException("Unknown option: " + args[i]);
                }
            }
            if (corpus == null || goldens == null || baseline == null || report == null) {
                throw new IllegalArgumentException("--corpus, --goldens, --baseline and --report are required");
            }
            return new Options(corpus, goldens, baseline, report, baseBaseline, update);
        }
    }
}
