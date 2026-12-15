// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.parity;

import io.github.k4md4m.mermaid4j.Mermaid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Renders every corpus diagram with mermaid4j, compares it with the reference output on several
 * levels and enforces the baseline ratchet.
 *
 * <p>Levels: {@code structure} (nodes, edges, labels, subgraphs), {@code geometry} (positions and
 * sizes within tolerance, checked only when the structure matches) and {@code image} (the PNG output
 * compared with the reference PNG by SSIM, checked only when the geometry matches). A diagram is
 * compliant when it passes every level.
 *
 * <p>The image level calls {@code public static byte[] renderPng(String)} on {@link Mermaid} through
 * reflection, so the oracle builds before the library offers PNG output; until it does, the level is
 * skipped for every diagram. Exit code 0 means no regression: every baseline entry still passes and, when a
 * base baseline is given, the baseline lost no entry.
 *
 * <p>About a fifth of the corpus forms a control set: its diagrams count in the totals but are left
 * out of the detailed report.
 */
public final class ParityRunner {

    /** Comparison levels, in order. */
    static final List<String> LEVELS = List.of("structure", "geometry", "image");

    /** Outcome of one level for one diagram. */
    enum Outcome { PASS, FAIL, SKIPPED }

    /** Result for one corpus diagram: outcome per level and the first difference found. */
    record Result(String id, Map<String, Outcome> levels, String detail) {

        boolean passes(String level) {
            return levels.get(level) == Outcome.PASS;
        }

        boolean compliant() {
            return LEVELS.stream().allMatch(this::passes);
        }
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

        writeReport(options.report(), results);
        String summary = summary(results);
        System.out.println(summary);
        appendStepSummary(summary);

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
                results.add(failed(id, "no reference SVG"));
                continue;
            }
            Path goldenPng = goldens.resolve(id + ".png");
            byte[] png = Files.isRegularFile(goldenPng) ? readBytes(goldenPng) : null;
            results.add(compare(id, read(source), read(golden), png, PNG_RENDERER));
        }
        return results;
    }

    /** Renders a diagram to PNG bytes; empty when the library has no PNG output. */
    interface PngRenderer {
        Optional<byte[]> render(String definition);
    }

    /** Calls {@code Mermaid.renderPng(String)} when the library has it. */
    static final PngRenderer PNG_RENDERER = pngRenderer();

    private static PngRenderer pngRenderer() {
        Method method;
        try {
            method = Mermaid.class.getMethod("renderPng", String.class);
        } catch (NoSuchMethodException e) {
            return definition -> Optional.empty();
        }
        if (method.getReturnType() != byte[].class) {
            return definition -> Optional.empty();
        }
        return definition -> {
            try {
                return Optional.of((byte[]) method.invoke(null, definition));
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw new IllegalStateException(cause);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        };
    }

    static Result compare(String id, String definition, String goldenSvg) {
        return compare(id, definition, goldenSvg, null, unused -> Optional.empty());
    }

    static Result compare(String id, String definition, String goldenSvg, byte[] goldenPng, PngRenderer renderer) {
        SvgModel expected;
        try {
            expected = SvgModel.parse(goldenSvg);
        } catch (RuntimeException e) {
            return failed(id, "reference SVG cannot be read: " + e.getMessage());
        }
        SvgModel actual;
        try {
            actual = SvgModel.parse(Mermaid.render(definition));
        } catch (RuntimeException e) {
            return failed(id, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        Map<String, Outcome> levels = new LinkedHashMap<>();
        Optional<String> structure = ModelComparator.structure(expected, actual);
        levels.put("structure", structure.isEmpty() ? Outcome.PASS : Outcome.FAIL);
        if (structure.isPresent()) {
            levels.put("geometry", Outcome.SKIPPED);
            levels.put("image", Outcome.SKIPPED);
            return new Result(id, levels, structure.get());
        }
        Optional<String> geometry = ModelComparator.geometry(expected, actual);
        levels.put("geometry", geometry.isEmpty() ? Outcome.PASS : Outcome.FAIL);
        if (geometry.isPresent()) {
            levels.put("image", Outcome.SKIPPED);
            return new Result(id, levels, geometry.get());
        }
        return compareImage(id, levels, definition, goldenPng, renderer);
    }

    private static Result compareImage(
            String id, Map<String, Outcome> levels, String definition, byte[] goldenPng, PngRenderer renderer) {
        if (goldenPng == null) {
            levels.put("image", Outcome.SKIPPED);
            return new Result(id, levels, "no reference PNG");
        }
        Optional<byte[]> png;
        try {
            png = renderer.render(definition);
        } catch (RuntimeException e) {
            levels.put("image", Outcome.FAIL);
            return new Result(id, levels, "PNG " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        if (png.isEmpty()) {
            levels.put("image", Outcome.SKIPPED);
            return new Result(id, levels, "no PNG output");
        }
        Optional<String> image = ImageComparator.compare(goldenPng, png.get());
        levels.put("image", image.isEmpty() ? Outcome.PASS : Outcome.FAIL);
        return new Result(id, levels, image.orElse(""));
    }

    private static Result failed(String id, String detail) {
        Map<String, Outcome> levels = new LinkedHashMap<>();
        levels.put("structure", Outcome.FAIL);
        levels.put("geometry", Outcome.SKIPPED);
        levels.put("image", Outcome.SKIPPED);
        return new Result(id, levels, detail);
    }

    static boolean isControl(String id) {
        return Math.floorMod(id.hashCode(), 5) == 0;
    }

    static String summary(List<Result> results) {
        long compliant = results.stream().filter(Result::compliant).count();
        StringBuilder out = new StringBuilder();
        out.append("parity: ").append(compliant).append('/').append(results.size());
        for (String level : LEVELS) {
            long passing = results.stream().filter(r -> r.passes(level)).count();
            out.append(", ").append(level).append(' ').append(passing).append('/').append(results.size());
        }
        return out.toString();
    }

    static List<String> ratchetProblems(List<Result> results, Set<String> baseline, Path baseBaseline) {
        Map<String, Result> byId = new LinkedHashMap<>();
        results.forEach(r -> byId.put(r.id(), r));
        List<String> problems = new ArrayList<>();
        for (String entry : baseline) {
            String[] parts = entry.split(" ");
            if (parts.length != 2 || !LEVELS.contains(parts[1])) {
                problems.add("baseline entry \"" + entry + "\" must be '<id> <level>' with a level from " + LEVELS);
            } else if (!byId.containsKey(parts[0])) {
                problems.add("baseline entry " + entry + " is not in the corpus");
            } else if (!byId.get(parts[0]).passes(parts[1])) {
                problems.add("regression: " + entry + " is in the baseline but no longer passes");
            }
        }
        if (baseBaseline != null) {
            for (String entry : readBaseline(baseBaseline)) {
                if (!baseline.contains(entry)) {
                    problems.add("baseline entry " + entry + " was removed; the baseline may only grow");
                }
            }
        }
        return problems;
    }

    static Set<String> readBaseline(Path file) {
        Set<String> entries = new TreeSet<>();
        if (!Files.isRegularFile(file)) {
            return entries;
        }
        for (String line : read(file).split("\n")) {
            String entry = line.strip().replaceAll("\\s+", " ");
            if (!entry.isEmpty() && !entry.startsWith("#")) {
                entries.add(entry);
            }
        }
        return entries;
    }

    private static void writeBaseline(Path file, List<Result> results) {
        StringBuilder out = new StringBuilder();
        for (String line : read(file).split("\n")) {
            if (line.startsWith("#")) {
                out.append(line).append('\n');
            }
        }
        Set<String> entries = new TreeSet<>();
        for (Result r : results) {
            for (String level : LEVELS) {
                if (r.passes(level)) {
                    entries.add(r.id() + " " + level);
                }
            }
        }
        entries.forEach(e -> out.append(e).append('\n'));
        write(file, out.toString());
    }

    private static void writeReport(Path file, List<Result> results) {
        StringBuilder json = new StringBuilder();
        json.append("{\n  \"summary\": \"").append(escape(summary(results))).append("\",");
        json.append("\n  \"total\": ").append(results.size());
        json.append(",\n  \"compliant\": ").append(results.stream().filter(Result::compliant).count());
        List<Result> control = results.stream().filter(r -> isControl(r.id())).toList();
        json.append(",\n  \"controlSet\": {\"total\": ").append(control.size())
                .append(", \"compliant\": ").append(control.stream().filter(Result::compliant).count()).append('}');
        json.append(",\n  \"results\": [");
        boolean first = true;
        for (Result r : results) {
            if (isControl(r.id())) {
                continue;
            }
            json.append(first ? "\n" : ",\n").append("    {\"id\": \"").append(escape(r.id())).append('"');
            for (Map.Entry<String, Outcome> level : r.levels().entrySet()) {
                json.append(", \"").append(level.getKey()).append("\": \"")
                        .append(level.getValue().name().toLowerCase(Locale.ROOT)).append('"');
            }
            json.append(", \"detail\": \"").append(escape(r.detail())).append("\"}");
            first = false;
        }
        json.append("\n  ]\n}\n");
        write(file, json.toString());
    }

    private static void appendStepSummary(String summary) {
        String file = System.getenv("GITHUB_STEP_SUMMARY");
        if (file == null || file.isEmpty()) {
            return;
        }
        try {
            Files.writeString(Path.of(file), "### Parity\n\n" + summary + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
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

    private static byte[] readBytes(Path file) {
        try {
            return Files.readAllBytes(file);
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
