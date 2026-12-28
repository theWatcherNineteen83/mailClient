package de.metis.mail.desktop;

import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-017 (Review C8): Die Layout-Platzierung liegt in LayoutAssembler.
 * R-008-Regression: JEDES Layout enthaelt den Lesebereich.
 * M4-022: nur noch DEFAULT und COMPACT (ehem. FOXMAIL); alte Presets fallen auf DEFAULT.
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
    void everyLayoutHasTwoSplits() {
        for (LayoutPreset preset : LayoutPreset.values()) {
            JPanel center = new JPanel(new BorderLayout());
            LayoutAssembler.Splits s = assemble(center, preset, new JPanel());
            assertNotNull(s.a(), preset + ": innerer Split fehlt");
            assertNotNull(s.b(), preset + ": aeusserer Split fehlt");
        }
    }

    @Test
    void rebuildAfterRemoveAllDoesNotStack() {
        JPanel center = new JPanel(new BorderLayout());
        JPanel readerHost = new JPanel();
        assemble(center, LayoutPreset.DEFAULT, readerHost);
        center.removeAll();
        assemble(center, LayoutPreset.COMPACT, readerHost);
        assertEquals(1, center.getComponentCount());
        assertTrue(contains(center, readerHost));
    }

    @Test
    void legacyLayoutNamesMapToCompactOrDefault() {
        assertEquals(LayoutPreset.COMPACT, LayoutPreset.fromString("FOXMAIL"),
                "alter Name Foxmail wird auf Kompakt abgebildet");
        assertEquals(LayoutPreset.COMPACT, LayoutPreset.fromString("compact"));
        assertEquals(LayoutPreset.DEFAULT, LayoutPreset.fromString("THUNDERBIRD"));
        assertEquals(LayoutPreset.DEFAULT, LayoutPreset.fromString("OUTLOOK"));
        assertEquals(LayoutPreset.DEFAULT, LayoutPreset.fromString("GMAIL"));
        assertEquals(LayoutPreset.DEFAULT, LayoutPreset.fromString(""));
    }
}
