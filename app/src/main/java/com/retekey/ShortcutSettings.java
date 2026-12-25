package com.retekey;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.retekey.HardwareKeyBindings.Binding;
import java.util.List;

/**
 * The settings section that binds physical keys to functions, and the capture of the key pressed for
 * one.
 */
final class ShortcutSettings {
    private final SettingsActivity activity;
    private String capturingKey;
    private int pendingModifierKey;
    private boolean modifierChordUsed;
    private TextView captureStatus;
    private LinearLayout hanyeongList;
    private LinearLayout hanjaList;
    private LinearLayout unicodeList;

    ShortcutSettings(SettingsActivity activity) {
        this.activity = activity;
    }

    // ---- Physical-keyboard 한/영 and 한자 shortcuts ----

    void addHardwareControls(LinearLayout root) {
        root.addView(activity.sectionHeader(R.string.settings_hw_label));
        root.addView(activity.sectionHint(R.string.settings_hw_hint));

        captureStatus = new TextView(activity);
        captureStatus.setPadding(0, activity.dp(4), 0, activity.dp(4));
        captureStatus.setVisibility(View.GONE);
        captureStatus.setOnClickListener(v -> stopCapture());
        root.addView(captureStatus);

        hanyeongList = addBindingGroup(root, R.string.settings_hw_hanyeong,
            HardwareKeyBindings.KEY_HANYEONG);
        hanjaList = addBindingGroup(root, R.string.settings_hw_hanja,
            HardwareKeyBindings.KEY_HANJA);
        unicodeList = addBindingGroup(root, R.string.settings_hw_unicode,
            HardwareKeyBindings.KEY_UNICODE);

        root.addView(activity.sectionHint(R.string.settings_hw_hanja_note));
        root.addView(activity.sectionHint(R.string.settings_hw_unicode_note));

        refreshBindings(HardwareKeyBindings.KEY_HANYEONG);
        refreshBindings(HardwareKeyBindings.KEY_HANJA);
        refreshBindings(HardwareKeyBindings.KEY_UNICODE);
    }

    private LinearLayout addBindingGroup(LinearLayout root, int titleRes, String prefKey) {
        TextView label = new TextView(activity);
        label.setText(titleRes);
        label.setPadding(0, activity.dp(14), 0, 0);
        root.addView(label);

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        Button add = new Button(activity);
        add.setText(R.string.settings_hw_add);
        add.setOnClickListener(v -> startCapture(prefKey));
        root.addView(add, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return list;
    }

    private void refreshBindings(String prefKey) {
        LinearLayout list = prefKey.equals(HardwareKeyBindings.KEY_HANYEONG) ? hanyeongList
            : prefKey.equals(HardwareKeyBindings.KEY_UNICODE) ? unicodeList : hanjaList;
        list.removeAllViews();
        List<Binding> bindings = stored(prefKey);
        if (bindings.isEmpty()) {
            TextView none = new TextView(activity);
            none.setText(R.string.settings_hw_none);
            none.setPadding(0, activity.dp(4), 0, activity.dp(4));
            list.addView(none);
            return;
        }
        for (Binding binding : bindings) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            TextView name = new TextView(activity);
            name.setText(bindingLabel(binding));
            Compat.setTextAppearance(name, android.R.style.TextAppearance_DeviceDefault_Medium);
            row.addView(name, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            Button remove = new Button(activity);
            remove.setText(R.string.settings_hw_remove);
            remove.setOnClickListener(v -> removeBinding(prefKey, binding));
            row.addView(remove);

            list.addView(row);
        }
    }

    private void startCapture(String prefKey) {
        capturingKey = prefKey;
        pendingModifierKey = 0;
        modifierChordUsed = false;
        // Tell the keyboard to keep its hands off: a key that is already bound would otherwise do
        // its job instead of being offered here.
        HardwareKeyBindings.setCapturing(true);
        captureStatus.setText(R.string.settings_hw_capture);
        captureStatus.setVisibility(View.VISIBLE);
    }

    void stopCapture() {
        capturingKey = null;
        pendingModifierKey = 0;
        modifierChordUsed = false;
        HardwareKeyBindings.setCapturing(false);
        if (captureStatus != null) {
            captureStatus.setVisibility(View.GONE);
        }
    }

    private void addBinding(String prefKey, Binding binding) {
        List<Binding> bindings = stored(prefKey);
        HardwareKeyBindings.add(bindings, binding);
        activity.prefs().edit().putString(prefKey, HardwareKeyBindings.format(bindings)).apply();
        refreshBindings(prefKey);
    }

    private void removeBinding(String prefKey, Binding binding) {
        List<Binding> bindings = stored(prefKey);
        bindings.remove(binding);
        activity.prefs().edit().putString(prefKey, HardwareKeyBindings.format(bindings)).apply();
        refreshBindings(prefKey);
    }

    private String bindingLabel(Binding binding) {
        StringBuilder sb = new StringBuilder();
        if ((binding.mods & HardwareKeyBindings.MOD_CTRL) != 0) {
            sb.append("Ctrl+");
        }
        if ((binding.mods & HardwareKeyBindings.MOD_SHIFT) != 0) {
            sb.append("Shift+");
        }
        if ((binding.mods & HardwareKeyBindings.MOD_ALT) != 0) {
            sb.append("Alt+");
        }
        if ((binding.mods & HardwareKeyBindings.MOD_META) != 0) {
            sb.append("Meta+");
        }
        String name = KeyEvent.keyCodeToString(binding.keyCode);
        if (name != null && name.startsWith("KEYCODE_")) {
            name = name.substring("KEYCODE_".length());
        }
        sb.append(name);
        return sb.toString();
    }

    /**
     * Keys a shortcut may not be made of: the phone's own. They are let through untouched — Back
     * then leaves the screen, which is how a capture started by mistake ends (the flag is cleared
     * in {@link SettingsActivity#onPause}).
     */
    private static boolean belongsToThePhone(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_HOME:
            case KeyEvent.KEYCODE_APP_SWITCH:
            case KeyEvent.KEYCODE_POWER:
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                return true;
            default:
                return false;
        }
    }

    private static int modsOf(KeyEvent event) {
        int meta = event.getMetaState();
        return HardwareKeyBindings.modsOf(
            (meta & KeyEvent.META_SHIFT_ON) != 0,
            (meta & KeyEvent.META_CTRL_ON) != 0,
            (meta & KeyEvent.META_ALT_ON) != 0,
            (meta & KeyEvent.META_META_ON) != 0);
    }

    private List<Binding> stored(String prefKey) {
        return HardwareKeyBindings.parse(
            activity.prefs().getString(prefKey, HardwareKeyBindings.defaultsFor(prefKey)));
    }

    boolean isCapturing() {
        return capturingKey != null;
    }

    /** Takes the key being bound, while one is asked for; false leaves the key to the screen. */
    boolean capture(KeyEvent event) {
        if (capturingKey == null) {
            return false;
        }
        int keyCode = event.getKeyCode();
        if (belongsToThePhone(keyCode)) {
            stopCapture();
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (KeyEvent.isModifierKey(keyCode)) {
                // Wait: a plain modifier may be the start of a chord, or a lone-modifier binding
                // captured on its release. Pressing a second modifier marks it as a multi-key attempt
                // so releasing either one does not save a stray lone modifier.
                if (pendingModifierKey == 0) {
                    pendingModifierKey = keyCode;
                } else if (pendingModifierKey != keyCode) {
                    modifierChordUsed = true;
                }
                return true;
            }
            modifierChordUsed = true;
            addBinding(capturingKey, new Binding(modsOf(event), keyCode));
            stopCapture();
            return true;
        }
        if (event.getAction() == KeyEvent.ACTION_UP && KeyEvent.isModifierKey(keyCode)) {
            if (!modifierChordUsed && keyCode == pendingModifierKey) {
                addBinding(capturingKey, new Binding(0, keyCode));
                stopCapture();
            } else if (modsOf(event) == 0) {
                pendingModifierKey = 0;
                modifierChordUsed = false;
            }
            return true;
        }
        return true;
    }
}
