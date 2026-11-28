package com.sms.ui.component;

import javax.swing.BorderFactory;
import javax.swing.InputVerifier;
import javax.swing.JComponent;
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;
import java.awt.Color;
import java.util.function.Predicate;

/**
 * Live validation feedback for a text field: while the user types, the border turns red and the
 * tooltip explains the rule when the content is invalid. Also installs an {@link InputVerifier}
 * so the form can ask whether all fields are valid.
 */
public final class FieldValidator {

    /** Border colour for invalid input. */
    public static final Color ERROR_COLOR = new Color(0xD32F2F);

    /** The validated field. */
    private final JTextComponent field;
    /** Validation rule applied to the text. */
    private final Predicate<String> rule;
    /** Tooltip shown while valid. */
    private final String hint;
    /** Tooltip shown while invalid. */
    private final String errorText;
    /** Original border of the field. */
    private final Border normalBorder;
    /** Red border used while invalid. */
    private final Border errorBorder;

    /**
     * Creates a validator; use {@link #attach}.
     *
     * @param field     the field
     * @param rule      validation rule
     * @param hint      tooltip while valid
     * @param errorText tooltip while invalid
     */
    private FieldValidator(JTextComponent field, Predicate<String> rule, String hint, String errorText) {
        this.field = field;
        this.rule = rule;
        this.hint = hint;
        this.errorText = errorText;
        this.normalBorder = field.getBorder();
        this.errorBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ERROR_COLOR, 2), BorderFactory.createEmptyBorder(1, 2, 1, 2));
    }

    /**
     * Attaches validation to a field.
     *
     * @param field     the field
     * @param rule      returns {@code true} for valid text
     * @param hint      tooltip shown while valid
     * @param errorText tooltip shown while invalid
     * @return the validator (to query {@link #isValid()})
     */
    public static FieldValidator attach(JTextComponent field, Predicate<String> rule, String hint, String errorText) {
        FieldValidator v = new FieldValidator(field, rule, hint, errorText);
        field.setToolTipText(hint);
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                v.update();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                v.update();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                v.update();
            }
        });
        field.setInputVerifier(new InputVerifier() {
            @Override
            public boolean verify(JComponent input) {
                return v.isValid();
            }

            @Override
            public boolean shouldYieldFocus(JComponent source, JComponent target) {
                v.update();
                return true; // never trap the focus; the red border is feedback enough
            }
        });
        return v;
    }

    /**
     * Tells whether the current text satisfies the rule.
     *
     * @return {@code true} if valid
     */
    public boolean isValid() {
        return rule.test(field.getText());
    }

    /**
     * Re-evaluates the rule and updates border and tooltip.
     *
     * @return the validity
     */
    public boolean update() {
        boolean valid = isValid();
        field.setBorder(valid ? normalBorder : errorBorder);
        field.setToolTipText(valid ? hint : errorText);
        return valid;
    }

    /**
     * Restores the neutral appearance (e.g. after the form was cleared).
     */
    public void reset() {
        field.setBorder(normalBorder);
        field.setToolTipText(hint);
    }

    /**
     * Forces the error appearance (used when the service rejected the value).
     */
    public void markInvalid() {
        field.setBorder(errorBorder);
        field.setToolTipText(errorText);
    }
}
