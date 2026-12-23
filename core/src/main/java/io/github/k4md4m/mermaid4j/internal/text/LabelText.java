// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Display text of a label: line break tags and {@code \n} become line breaks, entity codes such as {@code #9829;}, {@code #quot;} or {@code &amp;} are decoded and Font Awesome
 * references such as {@code fa:fa-car} are split out as icon segments.
 *
 * @param segments the text and icon segments in order
 */
public record LabelText(List<Segment> segments) {

    /** One part of a label. */
    public sealed interface Segment permits Text, Icon {}

    /**
     * A run of plain text.
     *
     * @param value the decoded text
     */
    public record Text(String value) implements Segment {}

    /**
     * A Font Awesome icon.
     *
     * @param prefix the icon family, for example {@code fa} or {@code fab}
     * @param name the icon name without the {@code fa-} part
     */
    public record Icon(String prefix, String name) implements Segment {}

    /** Stands for an icon box that shows nothing, in {@link #displayText()}. */
    public static final char EMPTY_ICON = '\uE000';
    /** Stands for an icon box that shows the box-with-X of a missing glyph, in {@link #displayText()}. */
    public static final char MISSING_ICON = '\uE001';

    private static final Set<String> BRAND_ONLY = loadBrandNames();
    private static final Map<String, String> NAMED = loadEntityNames();
    /** {@code #code;} (group 1) or {@code &name;} (group 2). */
    private static final Pattern ENTITY = Pattern.compile("#(\\w+);|&(\\w+);");
    private static final Pattern ICON = Pattern.compile("(fa[bklrs]?):fa-([\\w-]+)");
    /** A {@code <br>} tag, or a backslash followed by an n. */
    private static final Pattern LINE_BREAK = Pattern.compile("(?i:<br\\s*/?>)|\\\\n");
    /**
     * Creates a label text.
     *
     * @param segments the segments, copied defensively
     */
    public LabelText {
        segments = List.copyOf(segments);
    }

    /**
     * Parses label source text. {@code <br>} tags (any case) and the two characters {@code \n} become line
     * breaks before entity codes are decoded, so an escaped tag stays text.
     *
     * @param source the label as written in the diagram
     * @return the decoded segments
     */
    public static LabelText parse(String source) {
        String decoded = decodeEntities(LINE_BREAK.matcher(source).replaceAll("\n"));
        List<Segment> out = new ArrayList<>();
        Matcher m = ICON.matcher(decoded);
        int last = 0;
        while (m.find()) {
            if (m.start() > last) {
                out.add(new Text(decoded.substring(last, m.start())));
            }
            out.add(new Icon(m.group(1), m.group(2)));
            last = m.end();
        }
        if (last < decoded.length()) {
            out.add(new Text(decoded.substring(last)));
        }
        return new LabelText(out);
    }

    /**
     * Replaces entity codes by the characters they stand for, in one pass, so a decoded {@code &} starts no
     * new entity. The codes are {@code #35;}, {@code #name;} and {@code &name;}, with the case-sensitive
     * names of HTML 4.01 plus {@code apos}, {@code check} and {@code cross}. An unknown {@code #name;}
     * becomes {@code &name;}, as Mermaid leaves it for the browser; an unknown {@code &name;} stays as it is.
     *
     * @param text text with entity codes
     * @return the decoded text
     */
    public static String decodeEntities(String text) {
        Matcher m = ENTITY.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String decoded = m.group(1) != null
                    ? decodeOne(m.group(1))
                    : NAMED.getOrDefault(m.group(2), m.group());
            m.appendReplacement(sb, Matcher.quoteReplacement(decoded));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String decodeOne(String code) {
        if (code.chars().allMatch(c -> c >= '0' && c <= '9')) {
            try {
                int cp = Integer.parseInt(code);
                if (Character.isValidCodePoint(cp) && cp != 0) {
                    return new String(Character.toChars(cp));
                }
            } catch (NumberFormatException e) {
                // fall through to the literal form
            }
            return "&#" + code + ";";
        }
        String named = NAMED.get(code);
        return named != null ? named : "&" + code + ";";
    }

    /**
     * Returns the text without icons, as it is measured and compared.
     *
     * @return the concatenated text segments
     */
    public String plainText() {
        StringBuilder sb = new StringBuilder();
        for (Segment s : segments) {
            if (s instanceof Text t) {
                sb.append(t.value());
            }
        }
        return sb.toString();
    }

    /**
     * Returns the text as the browser lays it out: every icon is one private-use character that
     * {@link TextMeasurer} gives the 1.25 em width of the icon box. A brand name used with {@code fa},
     * {@code fas} or {@code far} is {@link #MISSING_ICON} (the face lacks it, so the browser draws its missing
     * glyph); every other icon is {@link #EMPTY_ICON}, because no icon font is bundled.
     *
     * @return the concatenated text with one marker per icon
     */
    public String displayText() {
        StringBuilder sb = new StringBuilder();
        for (Segment s : segments) {
            if (s instanceof Text t) {
                sb.append(t.value());
            } else if (s instanceof Icon i) {
                boolean missing = !i.prefix().equals("fab") && !i.prefix().equals("fal")
                        && !i.prefix().equals("fak") && BRAND_ONLY.contains(i.name());
                sb.append(missing ? MISSING_ICON : EMPTY_ICON);
            }
        }
        return sb.toString();
    }

    private static Set<String> loadBrandNames() {
        return new TreeSet<>(resourceLines("fa-brand-names.txt"));
    }

    private static Map<String, String> loadEntityNames() {
        Map<String, String> names = new HashMap<>();
        for (String line : resourceLines("html-entity-names.txt")) {
            int space = line.indexOf(' ');
            int codePoint = Integer.parseInt(line.substring(space + 1), 16);
            names.put(line.substring(0, space), Character.toString(codePoint));
        }
        return Map.copyOf(names);
    }

    /** The lines of a resource next to this class, without empty lines and {@code #} comments. */
    private static List<String> resourceLines(String resource) {
        List<String> lines = new ArrayList<>();
        try (var in = LabelText.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + resource);
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!line.isEmpty() && line.charAt(0) != '#') {
                    lines.add(line);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return lines;
    }
}
