package com.sms.ui.component;

import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import java.awt.Toolkit;
import java.util.Locale;
import java.util.function.IntPredicate;

/**
 * {@link DocumentFilter}s that stop invalid characters from ever reaching a text field
 * (real-time validation while typing / pasting).
 */
public final class InputFilters {

    /** Utility class - not instantiable. */
    private InputFilters() {
    }

    /**
     * Filter for names: letters, spaces and hyphens, max 100 characters.
     *
     * @return a new filter
     */
    public static DocumentFilter nameFilter() {
        return new CharacterFilter(cp -> Character.isLetter(cp) || cp == ' ' || cp == '-', false, 100);
    }

    /**
     * Filter for IDs: letters and digits, upper-cased, max 36 characters.
     *
     * @return a new filter
     */
    public static DocumentFilter studentIdFilter() {
        return new CharacterFilter(Character::isLetterOrDigit, true, 36);
    }

    /**
     * Filter for course codes: letters, digits and hyphens, upper-cased, max 12 characters.
     *
     * @return a new filter
     */
    public static DocumentFilter courseCodeFilter() {
        return new CharacterFilter(cp -> Character.isLetterOrDigit(cp) || cp == '-', true, 12);
    }

    /**
     * Removes disallowed characters from inserted/replaced text and enforces a maximum length.
     * Rejected input produces a short beep as feedback.
     */
    public static final class CharacterFilter extends DocumentFilter {
        /** Accepted code points. */
        private final IntPredicate allowed;
        /** Whether input is converted to upper case. */
        private final boolean upperCase;
        /** Maximum document length. */
        private final int maxLength;

        /**
         * Creates the filter.
         *
         * @param allowed   accepted code points
         * @param upperCase convert input to upper case
         * @param maxLength maximum document length
         */
        public CharacterFilter(IntPredicate allowed, boolean upperCase, int maxLength) {
            this.allowed = allowed;
            this.upperCase = upperCase;
            this.maxLength = maxLength;
        }

        /**
         * Cleans a piece of text.
         *
         * @param text raw text
         * @return text without disallowed characters
         */
        public String clean(String text) {
            if (text == null) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            text.codePoints().filter(allowed).forEach(sb::appendCodePoint);
            String result = sb.toString();
            return upperCase ? result.toUpperCase(Locale.ROOT) : result;
        }

        @Override
        public void insertString(FilterBypass fb, int offset, String text, AttributeSet attr) throws BadLocationException {
            replace(fb, offset, 0, text, attr);
        }

        @Override
        public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attrs) throws BadLocationException {
            String cleaned = clean(text);
            int room = maxLength - (fb.getDocument().getLength() - length);
            if (cleaned.length() > room) {
                cleaned = cleaned.substring(0, Math.max(0, room));
            }
            if (text != null && !cleaned.equals(upperCase ? text.toUpperCase(Locale.ROOT) : text)) {
                beep();
            }
            fb.replace(offset, length, cleaned, attrs);
        }

        /** Audible feedback for rejected input (skipped when headless). */
        private static void beep() {
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                Toolkit.getDefaultToolkit().beep();
            }
        }
    }
}
