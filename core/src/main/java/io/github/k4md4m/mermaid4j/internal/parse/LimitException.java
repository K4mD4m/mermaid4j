// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.parse;

/** Thrown when the input exceeds one of the configured limits. */
public final class LimitException extends ParseException {

    private static final long serialVersionUID = 1L;

    /** The limit name. */
    private final String limit;
    /** The configured maximum. */
    private final int max;
    /** The value found. */
    private final int found;

    /**
     * Creates the exception.
     *
     * @param limit the name of the limit
     * @param max the configured maximum
     * @param found the value that was found when the limit was hit
     */
    public LimitException(String limit, int max, int found) {
        super("Input exceeds the " + limit + " limit of " + max + " (found " + found + ")");
        this.limit = limit;
        this.max = max;
        this.found = found;
    }

    /**
     * Returns the name of the limit.
     *
     * @return the limit name
     */
    public String limit() {
        return limit;
    }

    /**
     * Returns the configured maximum.
     *
     * @return the maximum
     */
    public int max() {
        return max;
    }

    /**
     * Returns the value found when the limit was hit.
     *
     * @return the found value
     */
    public int found() {
        return found;
    }
}
