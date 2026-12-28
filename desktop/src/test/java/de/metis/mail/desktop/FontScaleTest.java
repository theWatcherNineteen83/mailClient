package de.metis.mail.desktop;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M4-019 (28.12.2026): globale Schriftgroesse — Skalierung ohne Kumulieren,
 * Grenzen und Bedienelemente in der Menueleiste.
 */
class FontScaleTest {

    @BeforeEach
    void setUp() {
        I18n.setLanguage("de");
        UiFontScale.setPercent(100);
    }

    @AfterEach
    void tearDown() {
        UiFontScale.setPercent(100);
    }

    @Test
    void scalesComponentsRelativeToOriginalFontWithoutCompounding() {
        JPanel panel = new JPanel();
        JLabel label = new JLabel("x");
        label.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        panel.add(label);

        UiFontScale.setPercent(120);
        UiFontScale.apply(panel);
        assertEquals(12f, label.getFont().getSize2D(), 0.01f);

        UiFontScale.setPercent(150);
        UiFontScale.apply(panel);
        assertEquals(15f, label.getFont().getSize2D(), 0.01f, "Basis bleibt 10, kein Kumulieren");
    }

    @Test
    void clampsPercentBetween80And160() {
        assertEquals(80, UiFontScale.clamp(10));
        assertEquals(160, UiFontScale.clamp(999));
        assertEquals(100, UiFontScale.clamp(100));
        UiFontScale.setPercent(500);
        assertEquals(160, UiFontScale.percent());
    }

    @Test
    void menuBarContainsFontSizeMinusLabelPlus() {
        Runnable r = () -> { };
        MenuBarAssembler.Actions a = new MenuBarAssembler.Actions(r, r, r, r, r, r, r, r, r, r, r, r, r, r, r, r,
                p -> { }, s -> { }, s -> { }, s -> { }, s -> { }, b -> { });
        JMenuBar bar = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, a);
        List<String> texts = new ArrayList<>();
        // JMenuBar ist kein Container — ueber getComponentAtIndex iterieren
        for (int i = 0; i < 64; i++) {
            Component c = bar.getComponentAtIndex(i);
            if (c == null) break;
            collect(c, texts);
        }
        assertTrue(texts.contains("\u2212"), "Minus-Button fehlt: " + texts);
        assertTrue(texts.contains("+"), "Plus-Button fehlt: " + texts);
        assertTrue(texts.stream().anyMatch(t -> t.matches("\\d+ %")), "Prozent-Label fehlt: " + texts);
    }

    private static void collect(Component c, List<String> texts) {
        if (c instanceof JLabel l) texts.add(l.getText());
        if (c instanceof JButton b) texts.add(b.getText());
        if (c instanceof JMenu m) {
            for (Component k : m.getMenuComponents()) collect(k, texts);
        }
        if (c instanceof Container cont) {
            for (Component k : cont.getComponents()) collect(k, texts);
        }
    }
}
