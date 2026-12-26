package com.retekey.core;

/**
 * Holds one dead key until the key after it (RFC-0011 G2-b). The accent shows as the composition
 * while it waits. A letter it joins becomes the accented one; anything else follows it, as on
 * Windows — so {@code ^^} types both and leaves nothing waiting. Space after an accent types the
 * accent alone, again as on Windows; after a letter that waits (Russian Mnemonic's с) the space is
 * typed too, since a word may simply end there.
 */
public final class DeadKeyComposer implements LatinComposer {
    private DeadKey pending;

    @Override
    public boolean accepts(String text) {
        return DeadKey.of(text) != null
            || (pending != null && text != null && !text.isEmpty());
    }

    @Override
    public Result input(String text) {
        DeadKey dead = DeadKey.of(text);
        if (pending == null) {
            pending = dead;
            return dead == null ? new Result(text, "") : new Result("", dead.spacing());
        }
        DeadKey first = pending;
        pending = null;
        String second = DeadKey.plain(text);
        String joined = first.joined(second);
        if (joined != null) {
            return new Result(joined, "");
        }
        if (" ".equals(second) && !first.isLetter()) {
            return new Result(first.spacing(), "");
        }
        return new Result(first.spacing() + second, "");
    }

    @Override
    public Result backspace() {
        if (pending == null) {
            return null;
        }
        pending = null;
        return new Result("", "");
    }

    @Override
    public String flush() {
        String text = preeditText();
        pending = null;
        return text;
    }

    @Override
    public void reset() {
        pending = null;
    }

    @Override
    public boolean isComposing() {
        return pending != null;
    }

    @Override
    public String preeditText() {
        return pending == null ? "" : pending.spacing();
    }
}
