package com.retekey;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import com.retekey.core.Fn;
import com.retekey.core.KeyModifier;
import com.retekey.core.RawKey;

/**
 * The two forms a slot is written in — a piece of text, a key combination — for the action bar's
 * screen and for what a held number does. Holds the dialogs it has up, so a screen that goes away
 * takes them with it.
 */
final class BarSlotForms {
    private final Activity activity;
    private AlertDialog activeDialog;
    private AlertDialog keyPickerDialog;

    BarSlotForms(Activity activity) {
        this.activity = activity;
    }

    void dismiss() {
        dismissDialog(keyPickerDialog);
        keyPickerDialog = null;
        dismissDialog(activeDialog);
        activeDialog = null;
    }

    void show(AlertDialog dialog) {
        dismissDialog(activeDialog);
        activeDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (activeDialog == dialog) {
                activeDialog = null;
            }
        });
        dialog.show();
    }

    private void showKeyPickerDialog(AlertDialog dialog) {
        dismissDialog(keyPickerDialog);
        keyPickerDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (keyPickerDialog == dialog) {
                keyPickerDialog = null;
            }
        });
        dialog.show();
    }

    private static void dismissDialog(AlertDialog dialog) {
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
    }

    /** @param existing the text being edited, or null for a new one */
    void askForText(BarSlot existing, Fn.Consumer<BarSlot> done) {
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = SettingsUi.dp(activity, 16);
        form.setPadding(pad, pad, pad, 0);

        final EditText text = new EditText(activity);
        text.setHint(R.string.bar_settings_text_hint);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        if (existing != null) {
            text.setText(existing.text());
        }
        form.addView(text, SettingsUi.matchWidth());

        final EditText label = new EditText(activity);
        label.setHint(R.string.bar_settings_label_hint);
        label.setInputType(InputType.TYPE_CLASS_TEXT);
        if (existing != null && existing.customLabel() != null) {
            label.setText(existing.customLabel());
        }
        form.addView(label, SettingsUi.matchWidth());

        AlertDialog dialog = new AlertDialog.Builder(activity)
            .setTitle(existing == null ? R.string.bar_settings_add_text : R.string.bar_settings_edit_text)
            .setView(form)
            .setPositiveButton(android.R.string.ok, (d, which) -> {
                String typed = text.getText().toString();
                if (typed.isEmpty()) {
                    return;
                }
                BarSlot slot = BarSlot.text(typed, label.getText().toString().trim());
                done.accept(slot);
            })
            .setNegativeButton(android.R.string.cancel, null)
            .create();
        show(dialog);
    }

    /** @param existing the combination being edited, or null for a new one */
    void askForChord(BarSlot existing, int noteRes, Fn.Consumer<BarSlot> done) {
        final Set<KeyModifier> modifiers = new LinkedHashSet<>();
        if (existing != null) {
            modifiers.addAll(existing.modifiers());
        }

        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = SettingsUi.dp(activity, 16);
        form.setPadding(pad, pad, pad, 0);

        LinearLayout modifierRow = null;
        for (final KeyModifier modifier : KeyModifier.values()) {
            if (modifier.ordinal() % 2 == 0) {
                // Two to a line: four across broke "Shift" in half on a narrow phone.
                modifierRow = new LinearLayout(activity);
                modifierRow.setOrientation(LinearLayout.HORIZONTAL);
                form.addView(modifierRow, SettingsUi.matchWidth());
            }
            CheckBox box = new CheckBox(activity);
            box.setText(modifier.name().charAt(0) + modifier.name().substring(1).toLowerCase(
                java.util.Locale.US));
            box.setChecked(modifiers.contains(modifier));
            box.setOnCheckedChangeListener((b, checked) -> {
                if (checked) {
                    modifiers.add(modifier);
                } else {
                    modifiers.remove(modifier);
                }
            });
            modifierRow.addView(box, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }

        final List<RawKey> keys = BarSlot.chordKeys();
        final String[] keyNames = new String[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            keyNames[i] = BarSlot.keyName(keys.get(i));
        }
        final int[] chosen = {existing != null && existing.key() != null
            ? keys.indexOf(existing.key()) : keys.indexOf(RawKey.ESCAPE)};

        final Button key = new Button(activity);
        key.setAllCaps(false);
        key.setText(activity.getString(R.string.bar_settings_key_is, keyNames[Math.max(0, chosen[0])]));
        key.setOnClickListener(view -> showKeyPickerDialog(new AlertDialog.Builder(activity)
            .setTitle(R.string.bar_settings_pick_key)
            .setItems(keyNames, (dialog, which) -> {
                chosen[0] = which;
                key.setText(activity.getString(R.string.bar_settings_key_is, keyNames[which]));
            })
            .create()));
        form.addView(key, SettingsUi.matchWidth());

        final EditText label = new EditText(activity);
        label.setHint(R.string.bar_settings_label_hint);
        label.setInputType(InputType.TYPE_CLASS_TEXT);
        if (existing != null && existing.customLabel() != null) {
            label.setText(existing.customLabel());
        }
        form.addView(label, SettingsUi.matchWidth());

        form.addView(SettingsUi.sectionHint(activity, noteRes));

        AlertDialog dialog = new AlertDialog.Builder(activity)
            .setTitle(existing == null ? R.string.bar_settings_add_chord : R.string.bar_settings_edit_chord)
            .setView(form)
            .setPositiveButton(android.R.string.ok, (d, which) -> {
                if (chosen[0] < 0) {
                    return;
                }
                BarSlot slot = BarSlot.chord(
                    keys.get(chosen[0]), modifiers, label.getText().toString().trim());
                done.accept(slot);
            })
            .setNegativeButton(android.R.string.cancel, null)
            .create();
        show(dialog);
    }
}
