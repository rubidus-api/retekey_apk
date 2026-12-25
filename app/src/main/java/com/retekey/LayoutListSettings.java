package com.retekey;

import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/**
 * The settings section that lists the letter layouts by language: which are on, and in what order the
 * globe key walks them.
 */
final class LayoutListSettings {
    private final SettingsActivity activity;
    private LinearLayout listView;

    /**
     * The language groups the reader has opened on the layout page. Groups start shut: there are
     * thirty-six layouts in a dozen families, and a list that begins by showing all of them is
     * the thing this page was split off to stop being.
     */
    final java.util.Set<String> openLanguages = new java.util.HashSet<>();

    /** How tall a layout row is, and how big the arrow beside it is: a comfortable touch target. */
    private static final int ROW_HEIGHT_DP = 48;

    LayoutListSettings(SettingsActivity activity) {
        this.activity = activity;
    }

    /**
     * Which letter layouts the globe key visits, and in what order. Each row can be turned on or
     * off and moved up or down; the order shown is the order the globe key walks.
     */
    void addLayoutControls(LinearLayout root) {
        root.addView(activity.sectionHeader(R.string.settings_layouts_label));
        root.addView(activity.sectionHint(R.string.settings_layouts_hint));
        listView = new LinearLayout(activity);
        listView.setOrientation(LinearLayout.VERTICAL);
        root.addView(listView, activity.matchWidth());
        refreshLayoutList();
    }

    private void refreshLayoutList() {
        listView.removeAllViews();
        List<KeyboardLayoutId> order = orderedLayouts();
        for (KeyboardLayoutId id : order) {
            listView.addView(layoutRow(id, order, true), activity.matchWidth());
        }
        // The not-yet-enabled layouts, grouped by the language they write — thirty-plus rows
        // read as a dozen families. Groups appear in the order their first layout appears.
        java.util.LinkedHashMap<String, List<KeyboardLayoutId>> groups =
            new java.util.LinkedHashMap<>();
        for (KeyboardLayoutId id : LetterLayouts.ALL) {
            if (!order.contains(id)) {
                String tag = LetterLayouts.languageTag(id);
                List<KeyboardLayoutId> group = groups.get(tag);
                if (group == null) {
                    group = new ArrayList<>();
                    groups.put(tag, group);
                }
                group.add(id);
            }
        }
        for (java.util.Map.Entry<String, List<KeyboardLayoutId>> entry : groups.entrySet()) {
            String tag = entry.getKey();
            boolean open = openLanguages.contains(tag);
            listView.addView(
                languageGroupHeader(tag, LetterLayouts.languageGroupLabel(tag),
                    open, entry.getValue().size()),
                activity.matchWidth());
            if (!open) {
                continue;
            }
            for (KeyboardLayoutId id : entry.getValue()) {
                listView.addView(layoutRow(id, order, false), activity.matchWidth());
            }
        }
    }

    /**
     * One language's heading on the layout page: a row that opens and shuts the layouts under it,
     * saying how many there are and which way it is. Tapping the heading is the only control —
     * the whole row is the target, so it does not need a finger's-width arrow of its own.
     */
    private TextView languageGroupHeader(String tag, String label, boolean open, int count) {
        TextView header = new TextView(activity);
        header.setText(activity.getString(open
            ? R.string.settings_layouts_group_open
            : R.string.settings_layouts_group_shut, label, count));
        Compat.setTextAppearance(header, android.R.style.TextAppearance_DeviceDefault_Small);
        header.setTypeface(header.getTypeface(), android.graphics.Typeface.BOLD);
        header.setPadding(0, activity.dp(10), 0, activity.dp(2));
        header.setMinHeight(activity.dp(40));
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClickable(true);
        header.setFocusable(true);
        android.util.TypedValue background = new android.util.TypedValue();
        if (activity.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, background, true)) {
            header.setBackgroundResource(background.resourceId);
        }
        header.setOnClickListener(view -> {
            if (!openLanguages.remove(tag)) {
                openLanguages.add(tag);
            }
            refreshLayoutList();
        });
        return header;
    }

    private LinearLayout layoutRow(KeyboardLayoutId id, List<KeyboardLayoutId> order, boolean on) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // A row of its own height, so the names and the arrows do not sit on top of one another.
        row.setMinimumHeight(activity.dp(ROW_HEIGHT_DP));

        CheckBox enabled = new CheckBox(activity);
        enabled.setText(LetterLayouts.screenName(id));
        enabled.setChecked(on);
        enabled.setOnClickListener(view -> toggleLayout(id));
        row.addView(enabled, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (on) {
            row.addView(moveButton("▲", id, -1, order.indexOf(id) > 0), moveButtonParams(true));
            row.addView(moveButton("▼", id, 1, order.indexOf(id) < order.size() - 1),
                moveButtonParams(false));
        }
        return row;
    }

    private LinearLayout.LayoutParams moveButtonParams(boolean first) {
        return SettingsUi.moveButtonParams(activity, first);
    }

    private Button moveButton(String glyph, KeyboardLayoutId id, int delta, boolean usable) {
        return SettingsUi.glyphButton(activity, glyph, usable, view -> moveLayout(id, delta));
    }

    private void toggleLayout(KeyboardLayoutId id) {
        List<KeyboardLayoutId> order = new ArrayList<>(orderedLayouts());
        if (order.contains(id)) {
            // The globe key must always have somewhere to go, so the last one stays on.
            if (order.size() > 1) {
                order.remove(id);
            }
        } else {
            order.add(id);
        }
        storeLayouts(order);
    }

    private void moveLayout(KeyboardLayoutId id, int delta) {
        List<KeyboardLayoutId> order = new ArrayList<>(orderedLayouts());
        int from = order.indexOf(id);
        int to = from + delta;
        if (from < 0 || to < 0 || to >= order.size()) {
            return;
        }
        order.remove(from);
        order.add(to, id);
        storeLayouts(order);
    }

    private void storeLayouts(List<KeyboardLayoutId> order) {
        OrientedPrefs.putString(activity.prefs(), LetterLayouts.KEY_ORDER, activity.editing,
            LetterLayouts.format(order));
        refreshLayoutList();
    }

    private List<KeyboardLayoutId> orderedLayouts() {
        return LetterLayouts.parse(
            OrientedPrefs.getString(activity.prefs(), LetterLayouts.KEY_ORDER, activity.editing, null));
    }
}
