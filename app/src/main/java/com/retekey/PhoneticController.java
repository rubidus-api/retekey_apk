package com.retekey;

import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import com.retekey.core.ControlKey;
import com.retekey.core.IpaPanel;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.SemanticInput;

/**
 * The phonetic page's search and chart, and the keys that go into the search while it is open.
 */
final class PhoneticController {
    private final ReteKeyImeService service;
    /** The phonetic page's panel — a search or a family — while it is open, or null. */
    IpaPanel ipaPanel;

    /** Physical keys whose down the panel used up, so their up is not handed to the app. */
    final java.util.Set<Integer> keysOwnedByIpaPanel = new java.util.HashSet<>();

    PhoneticController(ReteKeyImeService service) {
        this.service = service;
    }

    /**
     * Opens the phonetic search: the letters typed are a query, not text, and the symbols that
     * answer it are offered in the candidate panel (issue #11).
     */
    void startIpaFind() {
        openIpaPanel(IpaPanel.find());
    }

    /** The same panel, showing the families instead — the chart's own grouping. */
    void startIpaChart() {
        openIpaPanel(IpaPanel.families());
    }

    void openIpaPanel(IpaPanel opened) {
        service.finishComposingInEditor();
        service.inputProcessor.reset();
        if (service.panel == ActivePanel.IPA) {
            ipaPanel = opened;
            showIpaPanel();
        } else {
            service.showPanel(ActivePanel.IPA, () -> {
                ipaPanel = opened;
                offerIpaChoices();
            });
        }
        if (opened.mode() == IpaPanel.Mode.FIND && service.keyboardView != null) {
            // A search is typed in letters, and the phonetic page's letters are its Shift face:
            // turning it over is what "type a name" means. After the panel is up, not before —
            // building the input view makes a new keyboard, and a lock set on the old one is gone.
            service.keyboardView.setModifierLockFromBar(ControlKey.SHIFT, true);
        }
    }

    /** Puts what the open search is offering in front of the user, and says what was asked. */
    private void showIpaPanel() {
        if (ipaPanel == null) {
            return;
        }
        offerIpaChoices();
        if (service.hanja.hanjaView != null) {
            // New contents, not a new panel: rebuilding it would take the keyboard out from under
            // the fingers between one letter of the query and the next.
            service.hanja.hanjaView.show(service.hanja.pendingReading, service.hanja.pendingCandidates);
        } else {
            service.replaceInputViewIfCreated();
        }
    }

    private void offerIpaChoices() {
        List<HanjaCandidatesView.Item> items = new ArrayList<>();
        for (String[] choice : ipaPanel.choices()) {
            items.add(new HanjaCandidatesView.Item(choice[0], choice[1]));
        }
        service.hanja.pendingReading = ipaPanel.label();
        service.hanja.pendingCandidates = items;
    }

    void endIpaPanel() {
        if (service.panel == ActivePanel.IPA) {
            service.showPanel(ActivePanel.NONE);
        }
    }

    /**
     * A pick from the panel: a family opens, a symbol is typed. Returns false when the panel is
     * not the thing on screen, so the Hanja candidates keep their own answer.
     */
    boolean pickFromIpaPanel(String value) {
        if (ipaPanel == null) {
            return false;
        }
        int family = ipaPanel.familyAt(value);
        if (family >= 0) {
            ipaPanel = ipaPanel.openFamily(family);
            showIpaPanel();
            return true;
        }
        endIpaPanel();
        service.dispatchSoftwareInput(
            ProjectKeyEvent.softwareDown("touch.ipa.panel", SemanticInput.text(value)));
        return true;
    }

    /**
     * A physical key while the panel is open: the same answers as an on-screen key
     * (IpaKeyRoute). Applies what the route says to the panel and returns it.
     */
    IpaKeyRoute routeForIpaPanel(int keyCode, KeyEvent event) {
        IpaKeyRoute route = IpaKeyRoute.of(
            ipaPanel.mode() == IpaPanel.Mode.FIND,
            ipaPanel.query().isEmpty(),
            keyCode,
            event.getUnicodeChar(event.getMetaState()),
            KeyEvent.isModifierKey(keyCode),
            event.isCtrlPressed() || event.isAltPressed() || event.isMetaPressed());
        switch (route.kind()) {
            case APPEND:
                ipaPanel = ipaPanel.append(route.text());
                showIpaPanel();
                break;
            case BACKSPACE:
                ipaPanel = ipaPanel.backspace();
                showIpaPanel();
                break;
            case CLOSE:
            case CLOSE_AND_CONTINUE:
                endIpaPanel();
                break;
            default:
                break;
        }
        return route;
    }

    /**
     * An on-screen key while the panel is open. In a search the letters build the query; a delete
     * takes one back; anything else closes the panel and is typed as usual, so nothing is trapped.
     */
    boolean consumeForIpaPanel(ProjectKeyEvent event) {
        SemanticInput input = event == null ? null : event.semanticInput();
        if (input == null) {
            return false;
        }
        if (ipaPanel.mode() != IpaPanel.Mode.FIND) {
            // A family list is a list: it answers taps on itself, not the keyboard.
            return false;
        }
        switch (input.kind()) {
            case TEXT: {
                String text = input.text();
                if (text == null || text.isEmpty()) {
                    return false;
                }
                ipaPanel = ipaPanel.append(text);
                showIpaPanel();
                return true;
            }
            case DELETE_BACKWARD:
                if (ipaPanel.query().isEmpty()) {
                    endIpaPanel();
                    return true;
                }
                ipaPanel = ipaPanel.backspace();
                showIpaPanel();
                return true;
            default:
                endIpaPanel();
                return false;
        }
    }
}
