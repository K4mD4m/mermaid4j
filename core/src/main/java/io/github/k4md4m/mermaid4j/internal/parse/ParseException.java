// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

/** Thrown when a diagram definition is malformed or exceeds a limit. */
public class ParseException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** The longest message kept before it is cut and marked with {@code ...}. */
    private static final int MAX_MESSAGE = 300;

    /**
     * Creates the exception. Messages may repeat untrusted input, so control characters and line
     * or paragraph separators become spaces, and a long message is cut and ends with {@code ...}.
     *
     * @param message the description, including the line number where known
     */
    public ParseException(String message) {
        super(bounded(message));
    }

    private static String bounded(String message) {
        boolean cut = message.length() > MAX_MESSAGE;
        int end = cut ? MAX_MESSAGE : message.length();
        if (cut && Character.isSurrogatePair(message.charAt(end - 1), message.charAt(end))) {
            end--;
        }
        StringBuilder kept = new StringBuilder(end + 3);
        for (int i = 0; i < end; i++) {
            char c = message.charAt(i);
            boolean breaks = Character.isISOControl(c) || c == '\u2028' || c == '\u2029';
            kept.append(breaks ? ' ' : c);
        }
        return cut ? kept.append("...").toString() : kept.toString();
    }
}
