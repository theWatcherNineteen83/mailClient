package de.metis.mail.desktop;

import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-017 (Review C8): Spam-Prozentanzeige mit Ampelfarben, jetzt als eigene Klasse.
 * Spec: 0-100, >60 Spam (rot), >=30 verdaechtig (orange), sonst sauber (gruen).
 */
class SpamPercentRendererTest {

    private static Component render(Object value, boolean selected) {
        return new SpamPercentRenderer().getTableCellRendererComponent(
                new JTable(), value, selected, false, 0, 4);
    }

    @Test
    void spamScoreIsRed() {
        Component c = render(61, false);
        assertEquals("61 %", ((JLabel) c).getText());
        assertEquals(new Color(0xC0392B), c.getForeground());
    }

    @Test
    void middleScoreIsOrange() {
        Component c = render(30, false);
        assertEquals("30 %", ((JLabel) c).getText());
        assertEquals(new Color(0xB4650A), c.getForeground());
    }

    @Test
    void lowScoreIsGreen() {
        Component c = render(10, false);
        assertEquals("10 %", ((JLabel) c).getText());
        assertEquals(new Color(0x2E7D32), c.getForeground());
    }

    @Test
    void nonIntegerShowsZeroPercent() {
        Component c = render("kein Wert", false);
        assertEquals("0 %", ((JLabel) c).getText());
    }

    @Test
    void selectionKeepsSelectionColors() {
        JTable table = new JTable();
        Component c = new SpamPercentRenderer().getTableCellRendererComponent(
                table, 90, true, false, 0, 4);
        assertEquals(table.getSelectionForeground(), c.getForeground());
    }
}
