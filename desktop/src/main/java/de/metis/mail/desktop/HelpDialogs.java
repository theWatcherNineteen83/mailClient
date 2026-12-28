package de.metis.mail.desktop;

import javax.swing.*;
import java.awt.*;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * M4-025 (28.12.2026): In-App-Dokumentation und Über-Dialog als HTML
 * (JEditorPane, Links öffnen den Systembrowser). Inhalte liegen als
 * Ressource /help/documentation_<lang>.html im Jar.
 */
final class HelpDialogs {

    private HelpDialogs() { }

    static void showDocumentation(Component parent) {
        showHtml(parent, I18n.tr("doc.title"), loadDocumentation());
    }

    static void showClamAvHelp(Component parent) {
        showHtml(parent, I18n.tr("doc.clamav.title"), loadDocumentation());
    }

    static void showAbout(Component parent) {
        String body = "<h1>MailClient</h1>"
                + "<p><b>" + esc(I18n.tr("about.version", AppVersion.current())) + "</b></p>"
                + "<p>" + I18n.tr("about.desc") + "</p>"
                + "<p>" + I18n.tr("about.modules") + "</p>"
                + "<p><a href='https://github.com/theWatcherNineteen83/mailClient'>github.com/theWatcherNineteen83/mailClient</a><br>"
                + "<a href='https://github.com/theWatcherNineteen83/mailClient/releases/latest'>" + esc(I18n.tr("about.releases")) + "</a></p>"
                + "<p>" + I18n.tr("about.credits") + "</p>";
        showHtml(parent, I18n.tr("about.title"), body);
    }

    private static String loadDocumentation() {
        String lang = "en".equals(I18n.language()) ? "en" : "de";
        try (InputStream in = HelpDialogs.class.getResourceAsStream("/help/documentation_" + lang + ".html")) {
            if (in != null) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {
            // unten Fallback
        }
        return "<p>Dokumentation nicht gefunden.</p>";
    }

    private static void showHtml(Component parent, String title, String body) {
        JEditorPane pane = new JEditorPane("text/html", wrap(body));
        pane.setEditable(false);
        pane.setCaretPosition(0);
        pane.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        pane.addHyperlinkListener(e -> {
            if (e.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) {
                try {
                    java.awt.Desktop.getDesktop().browse(e.getURL().toURI());
                } catch (Exception ignored) {
                    // kein Browser verfuegbar
                }
            }
        });
        JScrollPane scroll = new JScrollPane(pane);
        scroll.setPreferredSize(new Dimension(760, 560));
        JOptionPane.showMessageDialog(parent, scroll, title, JOptionPane.PLAIN_MESSAGE);
    }

    private static String wrap(String body) {
        return "<html><head><style>"
                + "body{font-family:sans-serif;font-size:12pt;color:" + hex(Theme.text())
                + ";background:" + hex(Theme.surface()) + ";}"
                + "a{color:" + hex(Theme.accent()) + ";}"
                + "h1{font-size:18pt;} h2{font-size:14pt;} code{font-family:monospace;}"
                + "</style></head><body>" + body + "</body></html>";
    }

    private static String hex(Color c) {
        return String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
