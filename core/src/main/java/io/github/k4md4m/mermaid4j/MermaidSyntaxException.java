// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j;

/**
 * Thrown when a diagram definition is malformed or exceeds one of the input limits. Exceeded limits are
 * reported as the subclass {@link MermaidLimitException}.
 */
public class MermaidSyntaxException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message the description, including the line number where known
     * @param cause the underlying parse failure
     */
    public MermaidSyntaxException(String message, Throwable cause) {
        super(message, cause);
    }
}
