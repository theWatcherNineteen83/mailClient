package de.metis.mail.desktop;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;

/**
 * R-017 (Review C8): Spam-Spalte als Prozentanzeige mit Ampelfarben, aus MailFrame
 * extrahiert (spec: 0-100, >60 Spam, <30 sauber).
 */
final class SpamPercentRenderer extends DefaultTableCellRenderer {

    SpamPercentRenderer() {
        setHorizontalAlignment(SwingConstants.CENTER);
    }

    @Override public Component getTableCellRendererComponent(JTable table, Object value,
            boolean isSelected, boolean hasFocus, int row, int column) {
        super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
        int score = value instanceof Integer i ? i : 0;
        setText(score + " %");
        if (!isSelected) {
            setForeground(score > 60 ? new Color(0xC0392B)
                    : score >= 30 ? new Color(0xB4650A) : new Color(0x2E7D32));
        }
        setToolTipText(I18n.tr("col.spam.tip"));
        return this;
    }
}
