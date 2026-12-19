// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Display text of a label: entity codes such as {@code #9829;} or {@code #quot;} are decoded and Font Awesome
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
    public record Icon(String prefix, String name) implements Segment {

        /**
         * Whether the icon is a brand glyph requested from the solid family ({@code fa:fa-twitter}). The
         * reference stylesheet has no such glyph and its fallback font shows a box with a cross.
         *
         * @return true for a brand name under the {@code fa} prefix
         */
        public boolean missingGlyph() {
            return "fa".equals(prefix) && BRANDS.contains(name);
        }
    }

    /** Stands for an icon without a visible glyph in {@link #displayText()}; the slot is 1.25 em wide. */
    public static final char ICON_EMPTY = '\uE000';
    /** Stands for an icon drawn as a box with a cross in {@link #displayText()}; the slot is 1.25 em wide. */
    public static final char ICON_MISSING = '\uE001';

    private static final Set<String> BRANDS = Set.of("twitter", "github", "github-alt", "facebook", "google",
            "linkedin", "youtube", "instagram", "apple", "windows", "android", "amazon", "slack", "reddit",
            "pinterest", "paypal", "spotify", "dropbox", "discord", "telegram", "whatsapp", "docker", "gitlab",
            "linux", "microsoft", "wordpress", "bitcoin", "firefox", "chrome", "twitch", "tiktok", "skype");

    private static final Pattern ENTITY = Pattern.compile("#(\\w+);");
    private static final Pattern ICON = Pattern.compile("(fa[bklrs]?):fa-([\\w-]+)");
    private static final Map<String, String> NAMED = Map.ofEntries(
            Map.entry("amp", "&"), Map.entry("lt", "<"), Map.entry("gt", ">"),
            Map.entry("quot", "\""), Map.entry("apos", "'"), Map.entry("nbsp", " "),
            Map.entry("copy", "©"), Map.entry("reg", "®"), Map.entry("hellip", "…"),
            Map.entry("mdash", "—"), Map.entry("ndash", "–"), Map.entry("euro", "€"),
            Map.entry("infin", "∞"), Map.entry("hearts", "♥"), Map.entry("deg", "°"),
            Map.entry("times", "×"), Map.entry("larr", "←"), Map.entry("rarr", "→"));

    /**
     * Creates a label text.
     *
     * @param segments the segments, copied defensively
     */
    public LabelText {
        segments = List.copyOf(segments);
    }

    /**
     * Parses label source text.
     *
     * @param source the label as written in the diagram
     * @return the decoded segments
     */
    public static LabelText parse(String source) {
        String decoded = decodeEntities(source);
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
     * Replaces entity codes ({@code #35;}, {@code #quot;}) by the characters they stand for. Unknown names
     * become {@code &name;}, as Mermaid leaves them for the browser.
     *
     * @param text text with entity codes
     * @return the decoded text
     */
    public static String decodeEntities(String text) {
        Matcher m = ENTITY.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(decodeOne(m.group(1))));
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
     * Returns the text as it is painted: icons are single private-use characters, {@link #ICON_MISSING} or
     * {@link #ICON_EMPTY}, so that they take a slot of their own in a row.
     *
     * @return the text with icon placeholders
     */
    public String displayText() {
        StringBuilder sb = new StringBuilder();
        for (Segment s : segments) {
            if (s instanceof Text t) {
                sb.append(t.value());
            } else if (s instanceof Icon i) {
                sb.append(i.missingGlyph() ? ICON_MISSING : ICON_EMPTY);
            }
        }
        return sb.toString();
    }
}
