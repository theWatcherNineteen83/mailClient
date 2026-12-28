package de.metis.mail.desktop;

import javax.swing.JComponent;
import javax.swing.JEditorPane;

/**
 * M4-013 (28.12.2026): austauschbare integrierte HTML-Vorschau.
 * Standard ist {@link FxHtmlPane} (JavaFX WebView/WebKit); faellt JavaFX aus,
 * wird automatisch {@link SwingHtmlPane} (JEditorPane) verwendet.
 */
interface PreviewPane {

    /** Swing-Komponente, die in den Lesebereich eingesetzt wird. */
    JComponent component();

    /** Bereits sanitisiertes HTML anzeigen (Inline-Bilder bereits aufgeloest). */
    void showHtml(String html);

    /** Reintext anzeigen. */
    void showText(String text);

    /** Leere Anzeige. */
    void clear();

    /** true, wenn eine echte Browser-Engine rendert (JavaFX WebView/WebKit). */
    boolean isWebEngine();

    /** Nur fuer die Swing-Engine: das JEditorPane (bestehende Tests). */
    default JEditorPane editorPane() {
        return null;
    }
}
