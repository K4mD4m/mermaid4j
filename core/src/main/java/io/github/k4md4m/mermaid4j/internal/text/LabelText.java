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
 * Display text of a label: line break tags and {@code \n} become line breaks, {@code p} and {@code div} tags
 * too, formatting and link tags such as {@code <b>} are removed, entity codes such as {@code #9829;},
 * {@code #quot;} or {@code &amp;} are decoded and Font Awesome references such as {@code fa:fa-car} are split out
 * as icon segments.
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
    /**
     * What the HTML standard reads for the numeric references 128 to 159: the windows-1252 character, or the
     * code itself where windows-1252 has none.
     */
    private static final String WINDOWS_1252 =
            "\u20AC\u0081\u201A\u0192\u201E\u2026\u2020\u2021\u02C6\u2030\u0160\u2039\u0152\u008D\u017D\u008F"
            + "\u0090\u2018\u2019\u201C\u201D\u2022\u2013\u2014\u02DC\u2122\u0161\u203A\u0153\u009D\u017E\u0178";
    /** {@code #code;} (group 1) or {@code &name;} (group 2). */
    private static final Pattern ENTITY = Pattern.compile("#(\\w+);|&(\\w+);");
    private static final Pattern ICON = Pattern.compile("(fa[bklrs]?):fa-([\\w-]+)");
    /**
     * A {@code br} tag in any form an HTML parser reads as a line break, such as {@code </br>} or one with
     * attributes. Excluding {@code <} from the attributes keeps a scan of unclosed tags linear.
     */
    static final String BR_TAG = "(?i:</?br(?:[\\s/][^<>]*+)?>)";
    /** A {@code br} tag, or a backslash followed by an n. */
    private static final Pattern LINE_BREAK = Pattern.compile(BR_TAG + "|\\\\n");
    /**
     * An opening or closing tag of an HTML formatting or link element, whose content the browser shows. As in
     * {@link #BR_TAG}, excluding {@code <} from the attributes keeps the scan linear.
     */
    private static final Pattern FORMATTING_TAG = Pattern.compile(
            "(?i:</?(?:a|b|strong|i|em|u|s|del|ins|mark|small|big|sub|sup|code|kbd|span|font)(?:[\\s/][^<>]*+)?>)");
    /** An opening or closing {@code p} or {@code div} tag; linear for the same reason as {@link #BR_TAG}. */
    private static final Pattern BLOCK_TAG = Pattern.compile("(?i:</?(?:p|div)(?:[\\s/][^<>]*+)?>)");

    /**
     * Creates a label text.
     *
     * @param segments the segments, copied defensively
     */
    public LabelText {
        segments = List.copyOf(segments);
    }

    /**
     * Parses label source text. {@code br} tags (any case) and the two characters {@code \n} become line
     * breaks, and the tags of common formatting elements (such as {@code b}, {@code i} or {@code span}) and of
     * links ({@code a}) are removed, keeping the text between them. {@code p} and {@code div} tags are
     * block boundaries: a run of them between two pieces of text gives one line break, and none at the start or
     * end of the label. Other tags stay text. All this happens before entity codes are decoded, so an escaped
     * tag stays text.
     *
     * @param source the label as written in the diagram
     * @return the decoded segments
     */
    public static LabelText parse(String source) {
        String lines = LINE_BREAK.matcher(source).replaceAll("\n");
        String decoded = decodeEntities(breakAtBlocks(FORMATTING_TAG.matcher(lines).replaceAll("")));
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

    /** Puts each run of text between block tags on its own row. */
    private static String breakAtBlocks(String text) {
        String[] parts = BLOCK_TAG.split(text, -1);
        if (parts.length == 1) {
            return text;
        }
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < parts.length; i++) {
            String row = trimBlanks(parts[i]);
            if (row.isEmpty()) {
                continue;
            }
            // A line break right before a block tag ends its row, which the tag does anyway.
            boolean redundant = i < parts.length - 1 && row.endsWith("\n");
            rows.add(redundant ? row.substring(0, row.length() - 1) : row);
        }
        return String.join("\n", rows);
    }

    /** Removes spaces and tabs, but not line breaks, from both ends. */
    private static String trimBlanks(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && (text.charAt(start) == ' ' || text.charAt(start) == '\t')) {
            start++;
        }
        while (end > start && (text.charAt(end - 1) == ' ' || text.charAt(end - 1) == '\t')) {
            end--;
        }
        return text.substring(start, end);
    }

    /**
     * Replaces entity codes by the characters they stand for, in one pass, so a decoded {@code &} starts no
     * new entity. The codes are {@code #35;}, {@code #name;} and {@code &name;}, with the case-sensitive
     * names of HTML 4.01 (with the HTML5 code points) plus {@code apos}, {@code check} and {@code cross}. Numeric
     * codes are read as the HTML standard reads character references: 128 to 159 stand for windows-1252
     * characters, and 0, surrogates and codes above 1114111 become U+FFFD. An unknown {@code #name;}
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
            return decodeNumber(code);
        }
        String named = NAMED.get(code);
        return named != null ? named : "&" + code + ";";
    }

    /** The character for the decimal digits of a numeric code. */
    private static String decodeNumber(String digits) {
        int cp = 0;
        // Stops once past the last code point, so a long number cannot overflow.
        for (int i = 0; i < digits.length() && cp <= Character.MAX_CODE_POINT; i++) {
            cp = cp * 10 + digits.charAt(i) - '0';
        }
        if (cp >= 0x80 && cp <= 0x9F) {
            return String.valueOf(WINDOWS_1252.charAt(cp - 0x80));
        }
        boolean surrogate = cp >= Character.MIN_SURROGATE && cp <= Character.MAX_SURROGATE;
        return cp == 0 || surrogate || cp > Character.MAX_CODE_POINT ? "\uFFFD" : Character.toString(cp);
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
