package com.sms.ui.component;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Date picker component: an editable text field ({@code yyyy-MM-dd}) plus a button that opens a
 * {@link CalendarPanel} popup. Typed text is validated live (red border when invalid or after
 * {@code maxDate}).
 */
public final class DatePicker extends JPanel {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;
    /** Date format of the text field (ISO). */
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;

    /** Editable date text in {@code yyyy-MM-dd}. */
    private final JTextField field = new JTextField(10);
    /** Opens the calendar popup. */
    private final JButton button = new JButton("▼");
    /** Latest selectable date, {@code null} for no limit. */
    private final LocalDate maxDate;
    /** Listeners notified when a date is set. */
    private final transient List<Consumer<LocalDate>> listeners = new ArrayList<>();
    /** Live validation of the text field. */
    private final transient FieldValidator validator;

    /**
     * Creates a picker.
     *
     * @param initial initial date ({@code null} = empty)
     * @param maxDate latest allowed date ({@code null} = unlimited)
     */
    public DatePicker(LocalDate initial, LocalDate maxDate) {
        super(new BorderLayout(2, 0));
        this.maxDate = maxDate;
        setDate(initial);
        validator = FieldValidator.attach(field, t -> t.isBlank() || parse(t).isPresent(),
                "Date in format yyyy-MM-dd, or click the calendar button",
                "Invalid date - use yyyy-MM-dd" + (maxDate != null ? " (not after " + maxDate + ")" : ""));
        button.setMargin(new Insets(1, 4, 1, 4));
        button.setToolTipText("Open calendar");
        button.addActionListener(e -> openPopup());
        add(field, BorderLayout.CENTER);
        add(button, BorderLayout.EAST);
    }

    /** Shows the calendar below the button. */
    private void openPopup() {
        JPopupMenu popup = new JPopupMenu();
        popup.add(new CalendarPanel(getDate().orElse(LocalDate.now()), maxDate, d -> {
            setDate(d);
            popup.setVisible(false);
        }));
        popup.show(button, 0, button.getHeight());
    }

    /**
     * Parses text in the picker's format, applying {@code maxDate}.
     *
     * @param text the text
     * @return the date or empty if invalid
     */
    public Optional<LocalDate> parse(String text) {
        try {
            LocalDate d = LocalDate.parse(text.trim(), FORMAT);
            return maxDate != null && d.isAfter(maxDate) ? Optional.empty() : Optional.of(d);
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    /**
     * Returns the entered date.
     *
     * @return the date, empty if blank or invalid
     */
    public Optional<LocalDate> getDate() {
        return field.getText().isBlank() ? Optional.empty() : parse(field.getText());
    }

    /**
     * Sets the date and notifies listeners.
     *
     * @param date the date or {@code null} to clear
     */
    public void setDate(LocalDate date) {
        field.setText(date == null ? "" : date.format(FORMAT));
        listeners.forEach(l -> l.accept(date));
    }

    /**
     * Registers a listener called when a date is set programmatically or picked.
     *
     * @param listener receives the new date (may be {@code null})
     */
    public void addDateListener(Consumer<LocalDate> listener) {
        listeners.add(listener);
    }

    /**
     * Tells whether the text is a valid date (or blank).
     *
     * @return validity
     */
    public boolean isInputValid() {
        return validator.isValid();
    }

    /** Shows the error border. */
    public void markInvalid() {
        validator.markInvalid();
    }

    /**
     * Returns the text field (for focus handling).
     *
     * @return the text field (for focus handling)
     */
    public JTextField getTextField() {
        return field;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        field.setEnabled(enabled);
        button.setEnabled(enabled);
    }
}
