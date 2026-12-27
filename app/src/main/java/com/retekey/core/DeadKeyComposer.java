package com.retekey.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Holds one dead key until the key after it (RFC-0011 G2-b). The accent shows as the composition
 * while it waits. A letter it joins becomes the accented one; anything else follows it, as on
 * Windows — so {@code ^^} types both and leaves nothing waiting. Space after an accent types the
 * accent alone, again as on Windows; after a letter that waits (Russian Mnemonic's с) the space is
 * typed too, since a word may simply end there. BÉPO's dead keys wait together instead, up to
 * three, and the letter takes them all ({@link DeadKey#stacks}).
 */
public final class DeadKeyComposer implements LatinComposer {
    private static final int MOST = 3;

    private final List<DeadKey> pending = new ArrayList<>();

    @Override
    public boolean accepts(String text) {
        return DeadKey.of(text) != null
            || (!pending.isEmpty() && text != null && !text.isEmpty());
    }

    @Override
    public Result input(String text) {
        DeadKey dead = DeadKey.of(text);
        if (pending.isEmpty()) {
            if (dead == null) {
                return new Result(text, "");
            }
            pending.add(dead);
            return new Result("", preeditText());
        }
        DeadKey last = pending.get(pending.size() - 1);
        // ∞ then ^ is an arrow: that key makes something of the accent itself.
        boolean pair = dead != null && last == DeadKey.BEPO_SCIENCE
            && last.joined(dead.spacing()) != null;
        if (dead != null && !pair && dead.stacks() && last.stacks() && pending.size() < MOST) {
            if (dead == last && last.twice() != null) {
                pending.set(pending.size() - 1, last.twice());
            } else {
                pending.add(dead);
            }
            return new Result("", preeditText());
        }
        String second = DeadKey.plain(text);
        String joined = joined(second);
        String waiting = flush();
        if (joined != null) {
            return new Result(joined, "");
        }
        boolean space = " ".equals(second)
            || (last.stacks() && ("\u00A0".equals(second) || "\u202F".equals(second)));
        if (space && !last.isLetter()) {
            return new Result(waiting, "");
        }
        return new Result(waiting + second, "");
    }

    /** The letter with every waiting key on it, in the order typed or the other way round. */
    private String joined(String letter) {
        String forward = letter;
        String backward = letter;
        for (int i = 0; i < pending.size(); i++) {
            forward = forward == null ? null : pending.get(i).joined(forward);
            backward = backward == null ? null
                : pending.get(pending.size() - 1 - i).joined(backward);
        }
        return forward != null ? forward : backward;
    }

    @Override
    public Result backspace() {
        if (pending.isEmpty()) {
            return null;
        }
        pending.remove(pending.size() - 1);
        return new Result("", preeditText());
    }

    @Override
    public String flush() {
        String text = preeditText();
        pending.clear();
        return text;
    }

    @Override
    public void reset() {
        pending.clear();
    }

    @Override
    public boolean isComposing() {
        return !pending.isEmpty();
    }

    @Override
    public String preeditText() {
        StringBuilder text = new StringBuilder();
        for (DeadKey dead : pending) {
            text.append(dead.spacing());
        }
        return text.toString();
    }
}
