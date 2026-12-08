// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

import io.github.k4md4m.mermaid4j.internal.model.NodeLink;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Parses the part of a {@code click} statement after the node ids: {@code href "url"},
 * {@code "url"}, {@code call name(args)} or {@code name}, then an optional quoted tooltip and,
 * for links, an optional target.
 *
 * @param link the parsed link or callback
 * @param tooltip the tooltip, if given
 */
record ClickStatement(NodeLink link, Optional<String> tooltip) {

    private static final Set<String> TARGETS = Set.of("_self", "_blank", "_parent", "_top");

    /**
     * Parses the statement body.
     *
     * @param s the text after the node ids
     * @return the result
     * @throws IllegalArgumentException with a message if the body is malformed
     */
    static ClickStatement parse(String s) {
        int[] pos = {0};
        Optional<String> url = Optional.empty();
        Optional<String> callback = Optional.empty();
        List<String> args = List.of();
        skip(s, pos);
        if (word(s, pos[0], "href")) {
            pos[0] += 4;
            skip(s, pos);
            url = Optional.of(quoted(s, pos));
        } else if (s.startsWith("\"", pos[0])) {
            url = Optional.of(quoted(s, pos));
        } else {
            if (word(s, pos[0], "call")) {
                pos[0] += 4;
                skip(s, pos);
            }
            int start = pos[0];
            while (pos[0] < s.length() && !Character.isWhitespace(s.charAt(pos[0]))
                    && s.charAt(pos[0]) != '(') {
                pos[0]++;
            }
            if (start == pos[0]) {
                throw new IllegalArgumentException("expected 'click <ids> <link or callback>'");
            }
            callback = Optional.of(s.substring(start, pos[0]));
            args = arguments(s, pos);
        }
        skip(s, pos);
        Optional<String> tooltip = Optional.empty();
        if (s.startsWith("\"", pos[0])) {
            tooltip = Optional.of(quoted(s, pos));
            skip(s, pos);
        }
        Optional<String> target = Optional.empty();
        if (url.isPresent() && pos[0] < s.length()) {
            int start = pos[0];
            while (pos[0] < s.length() && !Character.isWhitespace(s.charAt(pos[0]))) {
                pos[0]++;
            }
            String t = s.substring(start, pos[0]);
            if (!TARGETS.contains(t)) {
                throw new IllegalArgumentException("unknown click target '" + t + "'");
            }
            target = Optional.of(t);
            skip(s, pos);
        }
        if (pos[0] < s.length()) {
            throw new IllegalArgumentException("unexpected text in click statement: '"
                    + s.substring(pos[0]) + "'");
        }
        return new ClickStatement(new NodeLink(url, target, callback, args), tooltip);
    }

    private static boolean word(String s, int at, String w) {
        return s.startsWith(w, at) && at + w.length() < s.length()
                && Character.isWhitespace(s.charAt(at + w.length()));
    }

    private static void skip(String s, int[] pos) {
        while (pos[0] < s.length() && Character.isWhitespace(s.charAt(pos[0]))) {
            pos[0]++;
        }
    }

    /** Reads a {@code "..."} string; Mermaid has no escapes inside it. */
    private static String quoted(String s, int[] pos) {
        if (!s.startsWith("\"", pos[0])) {
            throw new IllegalArgumentException("expected a quoted string in click statement");
        }
        int end = s.indexOf('"', pos[0] + 1);
        if (end < 0) {
            throw new IllegalArgumentException("unterminated string in click statement");
        }
        String value = s.substring(pos[0] + 1, end);
        pos[0] = end + 1;
        return value;
    }

    /** Reads an optional {@code (a, b)} argument list directly after the callback name. */
    private static List<String> arguments(String s, int[] pos) {
        if (pos[0] >= s.length() || s.charAt(pos[0]) != '(') {
            return List.of();
        }
        int end = s.indexOf(')', pos[0]);
        if (end < 0) {
            throw new IllegalArgumentException("unterminated callback arguments");
        }
        String body = s.substring(pos[0] + 1, end).strip();
        pos[0] = end + 1;
        List<String> args = new ArrayList<>();
        if (!body.isEmpty()) {
            for (String a : body.split(",", -1)) {
                String v = a.strip();
                if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
                    v = v.substring(1, v.length() - 1);
                }
                args.add(v);
            }
        }
        return args;
    }
}
