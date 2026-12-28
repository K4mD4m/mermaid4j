// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.text;

import java.util.ArrayList;
import java.util.List;

/** Splits a label into rows of styled words, as Mermaid does for SVG text labels. */
public final class MarkdownRows {

    /**
     * One word of a row.
     *
     * @param text the word, with a leading space unless it starts the row
     * @param bold whether the word is strong
     * @param italic whether the word is emphasised
     */
    public record Word(String text, boolean bold, boolean italic) {}

    private MarkdownRows() {}

    /**
     * Splits a label into rows. Lines break at newlines, {@code <br>} tags and the two characters {@code \n};
     * words break at whitespace and, like {@link TextMeasurer#lines}, after hyphens, dashes and question
     * marks. Mermaid keeps the two characters {@code \n} literal in backtick strings; they break here too,
     * so that measured and painted rows agree.
     * In Markdown mode {@code **}, {@code __}, {@code *} and {@code _} toggle bold and italic and are removed.
     *
     * @param source the label text
     * @param markdown whether to interpret Markdown markers
     * @param maxWidth the width in px at which a row wraps into a new row
     * @param fontSize the font size in px used to measure words
     * @return the rows, each a list of words
     */
    public static List<List<Word>> split(String source, boolean markdown, double maxWidth, double fontSize) {
        return split(source, markdown, maxWidth, fontSize, false);
    }

    /**
     * Like {@link #split(String, boolean, double, double)}, but a row that ended at a wrap between words keeps
     * the space it was broken at as a final word, as a browser keeps it on an HTML line. A row ended by a
     * line break or after a hyphen does not.
     *
     * @param source the label text
     * @param markdown whether to interpret Markdown markers
     * @param maxWidth the width in px at which a row wraps into a new row
     * @param fontSize the font size in px used to measure words
     * @return the rows, each a list of words
     */
    public static List<List<Word>> splitKeepingWrapSpaces(String source, boolean markdown, double maxWidth,
            double fontSize) {
        return split(source, markdown, maxWidth, fontSize, true);
    }

    private static List<List<Word>> split(String source, boolean markdown, double maxWidth, double fontSize,
            boolean keepWrapSpaces) {
        List<List<Word>> rows = new ArrayList<>();
        boolean bold = false;
        boolean italic = false;
        // Without a limit nothing wraps, and measuring the growing row for every word is quadratic.
        boolean limited = maxWidth < Double.MAX_VALUE;
        for (String line : source.split("\\R|\\\\n|" + LabelText.BR_TAG, -1)) {
            List<Word> row = new ArrayList<>();
            StringBuilder cur = new StringBuilder();
            boolean curBold = false;
            boolean curItalic = false;
            String s = line.strip();
            for (int i = 0; i <= s.length(); i++) {
                char c = i < s.length() ? s.charAt(i) : ' ';
                if (Character.isWhitespace(c)) {
                    if (cur.length() > 0) {
                        if (limited) {
                            row = addWrapped(rows, row, new Word(cur.toString(), curBold, curItalic),
                                    maxWidth, fontSize, keepWrapSpaces);
                        } else {
                            row.add(new Word((row.isEmpty() ? "" : " ") + cur, curBold, curItalic));
                        }
                        cur.setLength(0);
                    }
                    continue;
                }
                if (markdown && (c == '*' || c == '_') && isMarker(s, i, c)) {
                    boolean strong = i + 1 < s.length() && s.charAt(i + 1) == c;
                    if (strong) {
                        i++;
                        bold = !bold;
                    } else {
                        italic = !italic;
                    }
                    continue;
                }
                if (cur.length() == 0) {
                    curBold = bold;
                    curItalic = italic;
                }
                cur.append(c);
            }
            rows.add(row);
        }
        return rows;
    }

    /** Adds a word to the last row, wrapping it between its pieces, and returns the row it ends on. */
    private static List<Word> addWrapped(List<List<Word>> rows, List<Word> row, Word word,
            double maxWidth, double fontSize, boolean keepWrapSpaces) {
        StringBuilder part = new StringBuilder();
        for (String piece : TextMeasurer.pieces(word.text())) {
            String space = part.length() == 0 && !row.isEmpty() ? " " : "";
            if ((!row.isEmpty() || part.length() > 0)
                    && TextMeasurer.width(rowText(row) + part + space + piece, fontSize) > maxWidth) {
                if (part.length() > 0) {
                    row.add(new Word(part.toString(), word.bold(), word.italic()));
                    part.setLength(0);
                }
                if (keepWrapSpaces && !space.isEmpty()) {
                    row.add(new Word(" ", word.bold(), word.italic()));
                }
                rows.add(row);
                row = new ArrayList<>();
                space = "";
            }
            part.append(space).append(piece);
        }
        row.add(new Word(part.toString(), word.bold(), word.italic()));
        return row;
    }

    private static String rowText(List<Word> row) {
        StringBuilder sb = new StringBuilder();
        for (Word w : row) {
            sb.append(w.text());
        }
        return sb.toString();
    }

    /** An underscore inside a word (snake_case) is text; asterisks always count. */
    private static boolean isMarker(String s, int i, char c) {
        if (c == '*') {
            return true;
        }
        boolean before = i > 0 && !Character.isWhitespace(s.charAt(i - 1)) && s.charAt(i - 1) != '_';
        boolean after = i + 1 < s.length() && !Character.isWhitespace(s.charAt(i + 1)) && s.charAt(i + 1) != '_';
        return !(before && after);
    }
}
