package com.retekey;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import com.retekey.core.ControlKey;

/**
 * The settings section of the numbers row: whether this screen has it, what holding a number does,
 * and what holding one particular number does instead.
 */
final class NumberRowSection {
    private static final String DIGITS = "1234567890";
    private static final String SYMBOLS = "!@#$%^&*()";

    private final SettingsActivity activity;
    private final BarSlotForms forms;
    private Button symbolButton;
    private Button repeatButton;
    private final Button[] numbers = new Button[NumberRowHolds.COUNT];

    NumberRowSection(SettingsActivity activity) {
        this.activity = activity;
        this.forms = new BarSlotForms(activity);
    }

    void addTo(LinearLayout root) {
        root.addView(activity.sectionHeader(R.string.settings_number_row_label));
        root.addView(activity.sectionHint(R.string.settings_number_row_hint));

        CheckBox toggle = new CheckBox(activity);
        toggle.setText(R.string.settings_number_row_enabled);
        toggle.setChecked(OrientedPrefs.getBoolean(activity.prefs(), NumberRowSettings.PREF_KEY,
            activity.editing, NumberRowSettings.DEFAULT_ENABLED));
        toggle.setOnCheckedChangeListener((b, checked) -> OrientedPrefs.putBoolean(
            activity.prefs(), NumberRowSettings.PREF_KEY, activity.editing, checked));
        root.addView(toggle);

        root.addView(activity.sectionHint(R.string.settings_number_hold_hint));
        LinearLayout row = line();
        symbolButton = rowButton(row, NumberRowHold.SYMBOL);
        repeatButton = rowButton(row, NumberRowHold.REPEAT);
        root.addView(row, activity.matchWidth());

        root.addView(activity.sectionHint(R.string.settings_number_each_hint));
        LinearLayout keys = null;
        for (int i = 0; i < numbers.length; i++) {
            if (i % 5 == 0) {
                keys = line();
                root.addView(keys, activity.matchWidth());
            }
            int index = i;
            numbers[i] = button(keys);
            numbers[i].setOnClickListener(view -> choose(index));
        }

        Button reset = new Button(activity);
        reset.setText(R.string.settings_number_reset);
        reset.setAllCaps(false);
        reset.setOnClickListener(view -> reset());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.END;
        root.addView(reset, params);
        refresh();
    }

    /** Takes down whatever form is up; the screen is going away. */
    void dismiss() {
        forms.dismiss();
    }

    private LinearLayout line() {
        LinearLayout line = new LinearLayout(activity);
        line.setOrientation(LinearLayout.HORIZONTAL);
        return line;
    }

    private Button button(LinearLayout line) {
        Button button = new Button(activity);
        button.setAllCaps(false);
        line.addView(button, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        return button;
    }

    private Button rowButton(LinearLayout line, NumberRowHold hold) {
        Button button = button(line);
        button.setOnClickListener(view -> {
            activity.prefs().edit().putString(NumberRowSettings.KEY_HOLD, hold.stored()).apply();
            refresh();
        });
        return button;
    }

    private void refresh() {
        NumberRowHolds holds = AppPrefs.numberRowHolds(activity.prefs());
        mark(symbolButton, R.string.settings_number_hold_symbol,
            holds.row().equals(NumberRowHold.SYMBOL));
        mark(repeatButton, R.string.settings_number_hold_repeat,
            holds.row().equals(NumberRowHold.REPEAT));
        for (int i = 0; i < numbers.length; i++) {
            // A star marks a number with a setting of its own, whatever that is.
            numbers[i].setText(DIGITS.charAt(i) + (holds.own(i) == null ? "" : "*")
                + "\n" + shortName(holds.at(i), i));
            numbers[i].setContentDescription(DIGITS.charAt(i) + ": " + (holds.own(i) == null
                ? activity.getString(R.string.settings_number_follow) : describe(holds.own(i), i)));
        }
    }

    /** The choice in force carries a dot, as the theme buttons do: no colour is hardcoded here. */
    private void mark(Button button, int textRes, boolean chosen) {
        String text = activity.getString(textRes);
        button.setText(chosen ? "● " + text : text);
        button.setEnabled(!chosen);
    }

    private static String shortName(NumberRowHold hold, int index) {
        switch (hold.kind()) {
            case SYMBOL:
                return SYMBOLS.substring(index, index + 1);
            case REPEAT:
                return DIGITS.substring(index, index + 1) + "…";
            case NOTHING:
                return "–";
            default:
                return hold.corner();
        }
    }

    private String describe(NumberRowHold hold, int index) {
        switch (hold.kind()) {
            case SYMBOL:
                return activity.getString(
                    R.string.settings_number_types, SYMBOLS.substring(index, index + 1));
            case REPEAT:
                return activity.getString(
                    R.string.settings_number_repeats, DIGITS.substring(index, index + 1));
            case NOTHING:
                return activity.getString(R.string.settings_number_nothing);
            case LOCK:
                return activity.getString(
                    R.string.settings_number_lock, NumberRowHold.name(hold.control()));
            case CONTROL:
                return hold.modifier() == null ? commandName(hold.control()) : activity.getString(
                    R.string.settings_number_arm, NumberRowHold.name(hold.control()));
            default:
                return hold.slot().label();
        }
    }

    private String commandName(ControlKey command) {
        switch (command) {
            case SELECT_ALL: return activity.getString(R.string.settings_number_select_all);
            case CLIPBOARD: return activity.getString(R.string.settings_number_clipboard);
            case NOTEPAD: return activity.getString(R.string.settings_number_notepad);
            case SPECIAL_CHARS_LAYER: return activity.getString(R.string.settings_number_symbols);
            case SPECIAL_KEYS_LAYER: return activity.getString(R.string.settings_number_keypad);
            case HANJA: return activity.getString(R.string.settings_number_hanja);
            case INSERT_DATE: return activity.getString(R.string.settings_number_date);
            default: return NumberRowHold.name(command);
        }
    }

    /** Everything one number can be set to: the row's way first, then the two that ask for more. */
    private void choose(int index) {
        List<NumberRowHold> choices = NumberRowHold.choices();
        NumberRowHold own = AppPrefs.numberRowHolds(activity.prefs()).own(index);
        BarSlot slot = own == null ? null : own.slot();
        List<String> names = new ArrayList<>();
        names.add(activity.getString(R.string.settings_number_follow));
        for (NumberRowHold choice : choices) {
            names.add(describe(choice, index));
        }
        names.add(formName(R.string.settings_number_text, slot, BarSlot.Kind.TEXT));
        names.add(formName(R.string.settings_number_chord, slot, BarSlot.Kind.CHORD));
        int current = own == null ? 0
            : slot == null ? choices.indexOf(own) + 1
            : slot.kind() == BarSlot.Kind.TEXT ? choices.size() + 1 : choices.size() + 2;
        forms.show(new AlertDialog.Builder(activity)
            .setTitle(activity.getString(
                R.string.settings_number_choose, DIGITS.substring(index, index + 1)))
            .setSingleChoiceItems(names.toArray(new String[0]), current, (dialog, which) -> {
                dialog.dismiss();
                if (which == 0) {
                    store(index, null);
                } else if (which <= choices.size()) {
                    store(index, choices.get(which - 1));
                } else if (which == choices.size() + 1) {
                    forms.askForText(ofKind(slot, BarSlot.Kind.TEXT),
                        typed -> store(index, NumberRowHold.slot(typed)));
                } else {
                    forms.askForChord(ofKind(slot, BarSlot.Kind.CHORD),
                        R.string.settings_number_chord_note,
                        chord -> store(index, NumberRowHold.slot(chord)));
                }
            })
            .setNegativeButton(android.R.string.cancel, null)
            .create());
    }

    private String formName(int nameRes, BarSlot slot, BarSlot.Kind kind) {
        String name = activity.getString(nameRes);
        return ofKind(slot, kind) == null ? name : name + " " + slot.label();
    }

    private static BarSlot ofKind(BarSlot slot, BarSlot.Kind kind) {
        return slot != null && slot.kind() == kind ? slot : null;
    }

    private void store(int index, NumberRowHold hold) {
        SharedPreferences.Editor editor = activity.prefs().edit();
        if (hold == null) {
            editor.remove(NumberRowSettings.holdKey(index));
        } else {
            editor.putString(NumberRowSettings.holdKey(index), hold.stored());
        }
        editor.apply();
        refresh();
    }

    private void reset() {
        SharedPreferences.Editor editor =
            activity.prefs().edit().remove(NumberRowSettings.KEY_HOLD);
        for (int i = 0; i < NumberRowHolds.COUNT; i++) {
            editor.remove(NumberRowSettings.holdKey(i));
        }
        editor.apply();
        refresh();
    }
}
