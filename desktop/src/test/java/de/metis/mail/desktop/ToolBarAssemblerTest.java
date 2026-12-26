package de.metis.mail.desktop;

import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-005/R-008 (Review A5/A8): Der Konto-Umschalter muss auf Auswahl reagieren
 * (Listener einmal, idempotent verdrahtet), und das Suchfeld muss in ALLEN
 * Layouts in der Toolbar sein.
 */
class ToolBarAssemblerTest {

    private static ToolBarAssembler.Actions noop() {
        Runnable r = () -> { };
        return new ToolBarAssembler.Actions(r, r, r, r, r, r, r);
    }

    @Test
    void accountBoxListenerFiresOnSelection() {
        JComboBox<String> box = new JComboBox<>(new String[]{"Konto A", "Konto B"});
        AtomicInteger fired = new AtomicInteger();
        ToolBarAssembler.wireAccountBox(box, fired::incrementAndGet);
        box.setSelectedIndex(1);
        assertEquals(1, fired.get(), "Auswahl muss die Konto-Umschaltung ausloesen (A5)");
    }

    @Test
    void wiringIsIdempotentAcrossToolbarRebuilds() {
        JComboBox<String> box = new JComboBox<>(new String[]{"A", "B"});
        AtomicInteger fired = new AtomicInteger();
        // buildToolBar laeuft bei jedem Layoutwechsel — Verdrahtung darf nicht stapeln.
        ToolBarAssembler.wireAccountBox(box, fired::incrementAndGet);
        ToolBarAssembler.wireAccountBox(box, fired::incrementAndGet);
        ToolBarAssembler.wireAccountBox(box, fired::incrementAndGet);
        box.setSelectedIndex(1);
        assertEquals(1, fired.get(), "genau ein Listener, auch nach mehrfacher Verdrahtung");
    }

    @Test
    void uiItemListenerDoesNotBlockWiring() {
        // Das Swing-UI registriert selbst einen ItemListener (BasicComboPopup$Handler).
        // Der alte Guard getItemListeners().length==0 war deshalb nie wahr.
        JComboBox<String> box = new JComboBox<>(new String[]{"A", "B"});
        assertTrue(box.getItemListeners().length > 0, "UI-ItemListener ist immer vorhanden");
        AtomicInteger fired = new AtomicInteger();
        ToolBarAssembler.wireAccountBox(box, fired::incrementAndGet);
        box.setSelectedIndex(1);
        assertEquals(1, fired.get());
    }

    @Test
    void searchFieldPresentInEveryLayout() {
        for (LayoutPreset p : LayoutPreset.values()) {
            JToolBar bar = new JToolBar();
            JComboBox<String> box = new JComboBox<>(new String[]{"A"});
            JTextField search = new JTextField();
            ToolBarAssembler.assemble(bar, box, search, p, noop());
            boolean found = false;
            for (Component c : bar.getComponents()) {
                if (c == search) { found = true; break; }
            }
            assertTrue(found, "Suchfeld fehlt im Layout " + p + " (A8)");
        }
    }

    @Test
    void pagingButtonsAreWired() {
        JToolBar bar = new JToolBar();
        AtomicInteger prev = new AtomicInteger();
        AtomicInteger next = new AtomicInteger();
        Runnable r = () -> { };
        ToolBarAssembler.PagingButtons buttons = ToolBarAssembler.assemble(bar,
                new JComboBox<>(new String[]{"A"}), new JTextField(), LayoutPreset.DEFAULT,
                new ToolBarAssembler.Actions(r, r, r, r, r, prev::incrementAndGet, next::incrementAndGet));
        buttons.prev().doClick();
        buttons.next().doClick();
        assertEquals(1, prev.get());
        assertEquals(1, next.get());
    }
}
