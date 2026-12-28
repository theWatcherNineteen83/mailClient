package de.metis.mail.desktop;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * M4-013: waehlt die Engine der integrierten Vorschau.
 * {@code -Dmailclient.preview.engine=swing} (oder ui_settings preview.engine=swing)
 * erzwingt den JEditorPane-Fallback; sonst wird JavaFX WebView versucht und bei
 * jedem Fehler (keine JavaFX-Natives auf der Plattform, Headless …) automatisch
 * auf Swing zurueckgefallen.
 */
final class HtmlPreviewPanes {

    private static final Logger LOG = Logger.getLogger(HtmlPreviewPanes.class.getName());

    private HtmlPreviewPanes() { }

    static PreviewPane create(UiSettings settings) {
        String engine = System.getProperty("mailclient.preview.engine",
                settings == null ? "auto" : settings.get("preview.engine", "auto"));
        if ("swing".equalsIgnoreCase(engine)) {
            return new SwingHtmlPane();
        }
        try {
            return new FxHtmlPane();
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "JavaFX WebView nicht verfuegbar — Fallback JEditorPane", t);
            return new SwingHtmlPane();
        }
    }

    static PreviewPane swing() {
        return new SwingHtmlPane();
    }
}
