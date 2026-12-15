// SPDX-License-Identifier: Apache-2.0
package io.github.k4md4m.mermaid4j.internal.png;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * The bundled Recursive Sans Linear font (static, version 1.085, SIL OFL 1.1, see NOTICE) used to draw
 * text in PNG output. The fonts are loaded once from the class path when this class is initialised;
 * if a resource is missing or invalid, class initialisation fails with an {@link ExceptionInInitializerError}
 * whose cause is an {@link IllegalStateException} or {@link java.io.UncheckedIOException} naming the resource.
 */
public final class PngFont {

    private static final Font REGULAR = load("RecursiveSansLnrSt-Regular.ttf");
    private static final Font BOLD = load("RecursiveSansLnrSt-Bold.ttf");

    private PngFont() {
    }

    /**
     * Returns the regular weight (400) at a pixel size.
     *
     * @param sizePx the font size in pixels
     * @return the font
     */
    public static Font regular(float sizePx) {
        return REGULAR.deriveFont(sizePx);
    }

    /**
     * Returns the bold weight (700) at a pixel size.
     *
     * @param sizePx the font size in pixels
     * @return the font
     */
    public static Font bold(float sizePx) {
        return BOLD.deriveFont(sizePx);
    }

    private static Font load(String name) {
        try (InputStream in = PngFont.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (FontFormatException e) {
            throw new IllegalStateException("invalid font " + name, e);
        }
    }
}
