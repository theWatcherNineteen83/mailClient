package de.metis.mail.desktop;

import javax.swing.*;
import java.awt.*;

/** M4-013: Bisherige integrierte Vorschau auf Basis von JEditorPane (Fallback). */
final class SwingHtmlPane implements PreviewPane {

    private final JEditorPane reader = new JEditorPane();
    private final JScrollPane scroll;

    SwingHtmlPane() {
        reader.setEditable(false);
        reader.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        reader.setBackground(Theme.surface());
        reader.setForeground(Theme.text());
        reader.setCaretColor(Theme.text());
        scroll = new JScrollPane(reader);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.border()));
    }

    @Override public JComponent component() {
        return scroll;
    }

    @Override public void showHtml(String html) {
        reader.setContentType("text/html");
        String css = Theme.readerCss();
        // M4-019: Schriftgroesse auch fuer den Swing-Fallback (HTML).
        if (UiFontScale.factor() != 1f) {
            int pt = Math.max(8, Math.round(11 * UiFontScale.factor()));
            css = (css.isEmpty() ? "" : css) + "body{font-size:" + pt + "pt;}";
        }
        reader.setText(css.isEmpty() ? html : "<style>" + css + "</style>" + html);
        reader.setBackground(Theme.surface());
        reader.setForeground(Theme.text());
        reader.setCaretColor(Theme.text());
        reader.setCaretPosition(0);
    }

    @Override public void showText(String text) {
        reader.setContentType("text/plain");
        reader.setText(text);
        reader.setCaretPosition(0);
    }

    @Override public void clear() {
        reader.setText("<html><body></body></html>");
    }

    @Override public boolean isWebEngine() {
        return false;
    }

    @Override public JEditorPane editorPane() {
        return reader;
    }
}
