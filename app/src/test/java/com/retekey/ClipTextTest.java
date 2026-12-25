package com.retekey;

import org.junit.Assert;
import org.junit.Test;

/** RFC-0018 M1: what a clip is read as, without ever opening another app's provider. */
public final class ClipTextTest {
    @Test
    public void textIsTakenAsItIs() {
        Assert.assertEquals("가나", ClipText.of("가나", "content://x/y").toString());
    }

    @Test
    public void aWebAddressStandsForItself() {
        Assert.assertEquals("https://example.org/a", ClipText.of(null, "https://example.org/a").toString());
        Assert.assertEquals("HTTP://example.org", ClipText.of("", "HTTP://example.org").toString());
        Assert.assertEquals("mailto:a@example.org", ClipText.of(null, "mailto:a@example.org").toString());
    }

    @Test
    public void aProvidersFileIsNotText() {
        Assert.assertNull(ClipText.of(null, "content://com.example/huge"));
        Assert.assertNull(ClipText.of(null, "file:///sdcard/a.txt"));
        Assert.assertNull(ClipText.of(null, "android.resource://com.example/1"));
        Assert.assertNull(ClipText.of(null, null));
        Assert.assertNull(ClipText.of("", null));
    }
}
