package de.metis.mail.desktop;

import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-017 (Review C8): Die Layout-Platzierung liegt in LayoutAssembler.
 * R-008-Regression: JEDES Layout enthaelt den Lesebereich (Gmail hatte frueher keinen).
 */
class LayoutAssemblerTest {

    private static boolean contains(Container root, Component target) {
        for (Component c : root.getComponents()) {
            if (c == target) return true;
            if (c instanceof Container child && contains(child, target)) return true;
        }
        return false;
    }

    private static LayoutAssembler.Splits assemble(JPanel center, LayoutPreset preset, JPanel readerHost) {
        return LayoutAssembler.assemble(center, preset,
                new JScrollPane(new JList<String>()), new JScrollPane(new JTable()),
                readerHost, new JLabel(), new JTextField(), "Posteingang");
    }

    @Test
    void everyLayoutContainsTheReader() {
        for (LayoutPreset preset : LayoutPreset.values()) {
            JPanel center = new JPanel(new BorderLayout());
            JPanel readerHost = new JPanel();
            assemble(center, preset, readerHost);
            assertEquals(1, center.getComponentCount(), preset + ": genau ein Wurzel-Element");
            assertTrue(contains(center, readerHost), preset + ": Lesebereich fehlt (R-008)");
        }
    }

    @Test
    void outlookHasOnlyTheVerticalSplit() {
        JPanel center = new JPanel(new BorderLayout());
        LayoutAssembler.Splits s = assemble(center, LayoutPreset.OUTLOOK, new JPanel());
        assertNotNull(s.a());
        assertNull(s.b());
        assertEquals(JSplitPane.VERTICAL_SPLIT, s.a().getOrientation());
    }

    @Test
    void otherLayoutsHaveTwoSplits() {
        for (LayoutPreset preset : LayoutPreset.values()) {
            if (preset == LayoutPreset.OUTLOOK) continue;
            JPanel center = new JPanel(new BorderLayout());
            LayoutAssembler.Splits s = assemble(center, preset, new JPanel());
            assertNotNull(s.a(), preset + ": innerer Split fehlt");
            assertNotNull(s.b(), preset + ": aeusserer Split fehlt");
        }
    }

    @Test
    void rebuildAfterRemoveAllDoesNotStack() {
        // MailFrame ruft applyLayout bei jedem Layout-/Sprach-/Theme-Wechsel:
        // removeAll + assemble darf keine Komponenten verdoppeln.
        JPanel center = new JPanel(new BorderLayout());
        JPanel readerHost = new JPanel();
        assemble(center, LayoutPreset.DEFAULT, readerHost);
        center.removeAll();
        assemble(center, LayoutPreset.GMAIL, readerHost);
        assertEquals(1, center.getComponentCount());
        assertTrue(contains(center, readerHost));
    }
}
