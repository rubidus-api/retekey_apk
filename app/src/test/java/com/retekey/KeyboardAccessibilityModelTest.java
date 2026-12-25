package com.retekey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import com.retekey.core.ControlKey;

/** Spoken labels, bounds, toggle states, and hit-testing for TalkBack virtual key nodes. */
public final class KeyboardAccessibilityModelTest {
    @Test
    public void nodesCoverLayoutWithUniqueIdsHumanDescriptionsAndHitTesting() {
        KeyboardLayout qwerty = KeyboardLayouts.of(KeyboardLayoutId.EN_QWERTY, false);
        ModifierCoordinator modifiers = new ModifierCoordinator();
        modifiers.tap(ControlKey.CTRL);
        modifiers.hold(ControlKey.SHIFT, null);

        List<KeyboardAccessibilityModel.KeyNode> nodes =
            KeyboardAccessibilityModel.nodes(qwerty, 1080, 720, 33, modifiers);

        int expectedKeys = 0;
        for (List<SoftwareKeySpec> row : qwerty.rows()) {
            expectedKeys += row.size();
        }
        assertEquals(expectedKeys, nodes.size());

        Set<Integer> ids = new HashSet<>();
        KeyboardAccessibilityModel.KeyNode shiftNode = null;
        KeyboardAccessibilityModel.KeyNode ctrlNode = null;
        KeyboardAccessibilityModel.KeyNode spaceNode = null;
        KeyboardAccessibilityModel.KeyNode aNode = null;
        for (KeyboardAccessibilityModel.KeyNode node : nodes) {
            assertTrue(node.virtualId > 0);
            assertTrue("unique virtual id", ids.add(node.virtualId));
            assertTrue(node.left >= 0 && node.right <= 1080 && node.left < node.right);
            assertTrue(node.top >= 0 && node.bottom <= 720 && node.top < node.bottom);
            assertEquals(node, KeyboardAccessibilityModel.findByVirtualId(nodes, node.virtualId));
            assertEquals(node, KeyboardAccessibilityModel.hitTest(
                nodes, (node.left + node.right) / 2f, (node.top + node.bottom) / 2f));
            if ("touch.modifier.shift".equals(node.stableKeyId)) {
                shiftNode = node;
            } else if ("touch.modifier.ctrl".equals(node.stableKeyId)) {
                ctrlNode = node;
            } else if ("touch.text.space".equals(node.stableKeyId)) {
                spaceNode = node;
            } else if ("touch.en.a".equals(node.stableKeyId)) {
                aNode = node;
            }
        }
        assertNotNull(shiftNode);
        assertEquals("Shift locked", shiftNode.description);
        assertTrue(shiftNode.checkable);
        assertTrue(shiftNode.checked);

        assertNotNull(ctrlNode);
        assertEquals("Control", ctrlNode.description);
        assertTrue(ctrlNode.checkable);
        assertTrue(ctrlNode.checked);

        assertNotNull(spaceNode);
        assertEquals("Space", spaceNode.description);
        assertFalse(spaceNode.checkable);

        assertNotNull(aNode);
        assertEquals("a", aNode.description);
        assertTrue(aNode.longClickable);
    }

    @Test
    public void fiveRowEnglishHasDigitNodesAtRowZeroAndShiftsSubsequentVirtualIdsAndBounds() {
        KeyboardLayout qwerty = KeyboardLayouts.of(KeyboardLayoutId.EN_QWERTY, false, true);
        assertEquals(5, qwerty.rows().size());
        verifyNumberRowAccessibility(qwerty, 1080, 600);

        List<KeyboardAccessibilityModel.KeyNode> nodes =
            KeyboardAccessibilityModel.nodes(qwerty, 1080, 600, 33, new ModifierCoordinator());
        KeyboardAccessibilityModel.KeyNode qNode =
            KeyboardAccessibilityModel.findByVirtualId(nodes, 101);
        assertNotNull(qNode);
        assertEquals("touch.en.q", qNode.stableKeyId);
        assertEquals(120, qNode.top);
        assertEquals(240, qNode.bottom);
        assertFalse("stripped ASCII digit hold clears longClickable on q", qNode.longClickable);

        KeyboardAccessibilityModel.KeyNode aNode =
            KeyboardAccessibilityModel.findByVirtualId(nodes, 201);
        assertNotNull(aNode);
        assertEquals("touch.en.a", aNode.stableKeyId);
        assertEquals(240, aNode.top);
        assertEquals(360, aNode.bottom);
        assertTrue("non-digit hold keeps a longClickable", aNode.longClickable);

        KeyboardAccessibilityModel.KeyNode shiftNode =
            KeyboardAccessibilityModel.findByVirtualId(nodes, 301);
        assertNotNull(shiftNode);
        assertEquals("touch.modifier.shift", shiftNode.stableKeyId);
        assertEquals(360, shiftNode.top);
        assertEquals(480, shiftNode.bottom);

        KeyboardAccessibilityModel.KeyNode bottomFirst =
            KeyboardAccessibilityModel.findByVirtualId(nodes, 401);
        assertNotNull(bottomFirst);
        assertEquals(480, bottomFirst.top);
        assertEquals(600, bottomFirst.bottom);
    }

    @Test
    public void sixRowThaiAndRussianHaveSixEqualBandsAndUniqueVirtualIds() {
        KeyboardLayout th = KeyboardLayouts.of(KeyboardLayoutId.TH_KEDMANEE, false, true);
        assertEquals(6, th.rows().size());
        verifyNumberRowAccessibility(th, 1080, 600);

        List<KeyboardAccessibilityModel.KeyNode> thNodes =
            KeyboardAccessibilityModel.nodes(th, 1080, 600, 33, new ModifierCoordinator());
        KeyboardAccessibilityModel.KeyNode thRow1 =
            KeyboardAccessibilityModel.findByVirtualId(thNodes, 101);
        assertNotNull(thRow1);
        assertEquals("touch.en.บ", thRow1.stableKeyId);
        assertEquals(100, thRow1.top);
        assertEquals(200, thRow1.bottom);
        assertTrue("native Thai digit hold stays longClickable", thRow1.longClickable);
        KeyboardAccessibilityModel.KeyNode thBottom =
            KeyboardAccessibilityModel.findByVirtualId(thNodes, 501);
        assertNotNull(thBottom);
        assertEquals(500, thBottom.top);
        assertEquals(600, thBottom.bottom);

        KeyboardLayout ru = KeyboardLayouts.of(KeyboardLayoutId.RU_JCUKEN, false, true);
        assertEquals(6, ru.rows().size());
        verifyNumberRowAccessibility(ru, 1080, 600);

        List<KeyboardAccessibilityModel.KeyNode> ruNodes =
            KeyboardAccessibilityModel.nodes(ru, 1080, 600, 33, new ModifierCoordinator());
        KeyboardAccessibilityModel.KeyNode ruRow1 =
            KeyboardAccessibilityModel.findByVirtualId(ruNodes, 101);
        assertNotNull(ruRow1);
        assertEquals("touch.en.й", ruRow1.stableKeyId);
        assertEquals(100, ruRow1.top);
        assertEquals(200, ruRow1.bottom);
        assertFalse("stripped ASCII digit hold clears longClickable on й", ruRow1.longClickable);
        KeyboardAccessibilityModel.KeyNode ruPeriod =
            KeyboardAccessibilityModel.findByVirtualId(ruNodes, 309);
        assertNotNull(ruPeriod);
        assertEquals("touch.text.period", ruPeriod.stableKeyId);
        assertTrue("period comma hold stays longClickable", ruPeriod.longClickable);
        KeyboardAccessibilityModel.KeyNode ruRow4 =
            KeyboardAccessibilityModel.findByVirtualId(ruNodes, 401);
        assertNotNull(ruRow4);
        assertEquals(400, ruRow4.top);
        assertEquals(500, ruRow4.bottom);
        KeyboardAccessibilityModel.KeyNode ruBottom =
            KeyboardAccessibilityModel.findByVirtualId(ruNodes, 501);
        assertNotNull(ruBottom);
        assertEquals(500, ruBottom.top);
        assertEquals(600, ruBottom.bottom);
    }

    private static void verifyNumberRowAccessibility(KeyboardLayout layout, int width, int height) {
        List<KeyboardAccessibilityModel.KeyNode> nodes =
            KeyboardAccessibilityModel.nodes(layout, width, height, 33, new ModifierCoordinator());
        int expectedKeys = 0;
        for (List<SoftwareKeySpec> row : layout.rows()) {
            expectedKeys += row.size();
        }
        assertEquals(expectedKeys, nodes.size());

        String[] digits = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
        Set<Integer> virtualIds = new HashSet<>();
        for (KeyboardAccessibilityModel.KeyNode node : nodes) {
            assertEquals(node.rowIndex * 100 + node.keyIndex + 1, node.virtualId);
            assertTrue("unique virtual id", virtualIds.add(node.virtualId));
            assertEquals(layout.rowEdge(node.rowIndex, height), node.top);
            assertEquals(layout.rowEdge(node.rowIndex + 1, height), node.bottom);
            assertTrue(node.left >= 0 && node.right <= width && node.left < node.right);
            assertTrue(node.top >= 0 && node.bottom <= height && node.top < node.bottom);
            assertEquals(node, KeyboardAccessibilityModel.findByVirtualId(nodes, node.virtualId));
            assertEquals(node, KeyboardAccessibilityModel.hitTest(
                nodes, (node.left + node.right) / 2f, (node.top + node.bottom) / 2f));
            if (node.rowIndex == 0) {
                String digit = digits[node.keyIndex];
                assertEquals("touch.sym.row." + digit, node.stableKeyId);
                assertEquals(digit, node.label);
                assertEquals(digit, node.description);
                assertTrue(node.clickable);
                assertFalse(node.checkable);
                assertTrue("a digit holds its symbol", node.longClickable);
            }
        }
    }
}
