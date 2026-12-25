package com.retekey;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import com.retekey.core.ControlKey;
import com.retekey.core.Scalars;

/**
 * What holding one key of the numbers row does: type its symbol, repeat the number, nothing, run one
 * of the keyboard's own commands, keep a modifier on, or press a slot like the action bar's.
 *
 * <p>Android-free and immutable.
 */
final class NumberRowHold {
    enum Kind { SYMBOL, REPEAT, NOTHING, CONTROL, LOCK, SLOT }

    static final NumberRowHold SYMBOL = new NumberRowHold(Kind.SYMBOL, null, null);
    static final NumberRowHold REPEAT = new NumberRowHold(Kind.REPEAT, null, null);
    static final NumberRowHold NOTHING = new NumberRowHold(Kind.NOTHING, null, null);

    /** The modifiers a hold can arm for one key, or keep on until the next hold. */
    static final List<ControlKey> MODIFIERS = Collections.unmodifiableList(Arrays.asList(
        ControlKey.CTRL, ControlKey.ALT, ControlKey.META, ControlKey.SHIFT));

    /** The commands a hold can run, in the order the list offers them. */
    static final List<ControlKey> COMMANDS = Collections.unmodifiableList(Arrays.asList(
        ControlKey.SELECT_ALL, ControlKey.CUT, ControlKey.COPY, ControlKey.PASTE,
        ControlKey.UNDO, ControlKey.REDO, ControlKey.CLIPBOARD, ControlKey.NOTEPAD,
        ControlKey.SPECIAL_CHARS_LAYER, ControlKey.SPECIAL_KEYS_LAYER, ControlKey.MENU_LAYER,
        ControlKey.HANJA, ControlKey.INSERT_DATE));

    private static final Set<ControlKey> CONTROLS = EnumSet.copyOf(COMMANDS);

    static {
        CONTROLS.addAll(MODIFIERS);
    }

    private static final String CONTROL_PREFIX = "control:";
    private static final String LOCK_PREFIX = "lock:";
    private static final String SLOT_PREFIX = "slot:";
    private static final int CORNER_LENGTH = 4;

    private final Kind kind;
    private final ControlKey control;
    private final BarSlot slot;

    private NumberRowHold(Kind kind, ControlKey control, BarSlot slot) {
        this.kind = kind;
        this.control = control;
        this.slot = slot;
    }

    /** Runs {@code control}; a modifier is armed for the next key, and let go by a second hold. */
    static NumberRowHold control(ControlKey control) {
        return new NumberRowHold(Kind.CONTROL, control, null);
    }

    /** Turns {@code modifier} on until the next hold turns it off. */
    static NumberRowHold lock(ControlKey modifier) {
        return new NumberRowHold(Kind.LOCK, modifier, null);
    }

    static NumberRowHold slot(BarSlot slot) {
        return new NumberRowHold(Kind.SLOT, null, slot);
    }

    /** Everything that needs nothing typed in to choose it. */
    static List<NumberRowHold> choices() {
        List<NumberRowHold> all = new ArrayList<>(Arrays.asList(SYMBOL, REPEAT, NOTHING));
        for (ControlKey modifier : MODIFIERS) {
            all.add(control(modifier));
        }
        for (ControlKey modifier : MODIFIERS) {
            all.add(lock(modifier));
        }
        for (ControlKey command : COMMANDS) {
            all.add(control(command));
        }
        return all;
    }

    Kind kind() {
        return kind;
    }

    ControlKey control() {
        return control;
    }

    BarSlot slot() {
        return slot;
    }

    /** The modifier this hold turns on and off, or null. */
    ControlKey modifier() {
        return control != null && MODIFIERS.contains(control) ? control : null;
    }

    /** What the key says in its corner, or null for a symbol, a repeat or nothing. */
    String corner() {
        switch (kind) {
            case CONTROL:
            case LOCK:
                return name(control);
            case SLOT:
                String label = Scalars.truncate(slot.label(), CORNER_LENGTH).trim();
                return label.isEmpty() ? "…" : label;
            default:
                return null;
        }
    }

    static String name(ControlKey control) {
        switch (control) {
            case CTRL: return "Ctrl";
            case ALT: return "Alt";
            case META: return "Meta";
            case SHIFT: return "Shift";
            case SELECT_ALL: return "All";
            case CUT: return "Cut";
            case COPY: return "Copy";
            case PASTE: return "Paste";
            case UNDO: return "Undo";
            case REDO: return "Redo";
            case CLIPBOARD: return "Clip";
            case NOTEPAD: return "Memo";
            case SPECIAL_CHARS_LAYER: return "Sym";
            case SPECIAL_KEYS_LAYER: return "Pad";
            case MENU_LAYER: return "Menu";
            case HANJA: return "漢";
            case INSERT_DATE: return "Date";
            default: return control.name();
        }
    }

    String stored() {
        switch (kind) {
            case SYMBOL:
                return "symbol";
            case REPEAT:
                return "repeat";
            case NOTHING:
                return "none";
            case CONTROL:
                return CONTROL_PREFIX + control.name();
            case LOCK:
                return LOCK_PREFIX + control.name();
            default:
                return SLOT_PREFIX + BarSlotCodec.encode(Collections.singletonList(slot));
        }
    }

    /** The hold a stored value names, or null where it names none this build knows. */
    static NumberRowHold parse(String stored) {
        if (stored == null) {
            return null;
        }
        for (NumberRowHold plain : new NumberRowHold[] {SYMBOL, REPEAT, NOTHING}) {
            if (plain.stored().equals(stored)) {
                return plain;
            }
        }
        if (stored.startsWith(CONTROL_PREFIX)) {
            ControlKey control = named(CONTROLS, stored.substring(CONTROL_PREFIX.length()));
            return control == null ? null : control(control);
        }
        if (stored.startsWith(LOCK_PREFIX)) {
            ControlKey modifier = named(MODIFIERS, stored.substring(LOCK_PREFIX.length()));
            return modifier == null ? null : lock(modifier);
        }
        if (stored.startsWith(SLOT_PREFIX)) {
            List<BarSlot> slots = BarSlotCodec.decode(stored.substring(SLOT_PREFIX.length()));
            return slots.size() == 1 ? slot(slots.get(0)) : null;
        }
        return null;
    }

    private static ControlKey named(Iterable<ControlKey> offered, String name) {
        for (ControlKey control : offered) {
            if (control.name().equals(name)) {
                return control;
            }
        }
        return null;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof NumberRowHold)) {
            return false;
        }
        NumberRowHold hold = (NumberRowHold) other;
        return kind == hold.kind && control == hold.control
            && (slot == null ? hold.slot == null : slot.equals(hold.slot));
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(new Object[] {kind, control, slot});
    }
}
