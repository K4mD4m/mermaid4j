// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

/**
 * Thrown when a diagram definition exceeds a limit. It is a {@link MermaidSyntaxException}, so
 * callers that already handle that type keep working. The limits of {@link RenderOptions} on the
 * definition are checked while parsing, before any layout work; the dagre layout also has fixed limits
 * on the dummy nodes it adds and on the work of ranking. For counted limits the found value is the count at
 * which the limit was hit (the maximum plus one), not the total size of the input.
 */
public final class MermaidLimitException extends MermaidSyntaxException {

    private static final long serialVersionUID = 1L;

    /** The limit name. */
    private final String limit;
    /** The configured maximum. */
    private final int maximum;
    /** The value found. */
    private final int found;

    /**
     * Creates the exception.
     *
     * @param limit the name of the limit, for example {@code "edges"}
     * @param maximum the configured maximum
     * @param found the value found when the limit was hit
     * @param cause the underlying parse or layout failure
     */
    public MermaidLimitException(String limit, int maximum, int found, Throwable cause) {
        super(cause.getMessage(), cause);
        this.limit = limit;
        this.maximum = maximum;
        this.found = found;
    }

    /**
     * Returns the name of the exceeded limit.
     *
     * @return {@code "text size"}, {@code "edges"}, {@code "nodes"}, {@code "subgraph depth"},
     *     {@code "subgraphs"}, {@code "layout dummy nodes"},
     *     {@code "layout ranking work"} or {@code "png pixels"}
     */
    public String limit() {
        return limit;
    }

    /**
     * Returns the configured maximum.
     *
     * @return the maximum allowed value
     */
    public int maximum() {
        return maximum;
    }

    /**
     * Returns the value found when the limit was hit.
     *
     * @return the found value, greater than {@link #maximum()} except when that is already
     *     {@link Integer#MAX_VALUE}; a PNG pixel count is clamped to that value
     */
    public int found() {
        return found;
    }
}
