package de.metis.mail.desktop;

import javafx.application.Platform;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Scene;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;

import javax.swing.JComponent;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * M4-013 (28.12.2026): Integrierte HTML-Vorschau mit echter Browser-Engine —
 * JavaFX WebView (WebKit), eingebettet per JFXPanel.
 *
 * <p>Sicherheit: JavaScript ist abgeschaltet, Links sind per CSS nicht anklickbar
 * (Oeffnen extern ueber das Menue), geladen wird nur der bereits sanitisierte
 * HTML-String per {@code loadContent} (keine Basis-URL). Entfernte Bilder sind
 * durch die M4-010-Vorverarbeitung bereits entfernt, sofern nicht opt-in.
 */
final class FxHtmlPane implements PreviewPane {

    private static final Logger LOG = Logger.getLogger(FxHtmlPane.class.getName());

    private final JFXPanel panel = new JFXPanel();
    private final Object lock = new Object();
    private volatile WebEngine engine;
    private volatile WebView view;
    private volatile boolean ready;
    private String pending;

    FxHtmlPane() {
        Platform.setImplicitExit(false);
        Platform.runLater(this::init);
    }

    private void init() {
        try {
            WebView wv = new WebView();
            wv.setContextMenuEnabled(false);
            WebEngine e = wv.getEngine();
            e.setJavaScriptEnabled(false);
            // M4-019: globale Schriftgroesse als Seiten-Zoom (skaliert die ganze Mail).
            wv.setZoom(UiFontScale.factor());
            panel.setScene(new Scene(wv));
            view = wv;
            engine = e;
            ready = true;
            String doc;
            synchronized (lock) {
                doc = pending;
                pending = null;
            }
            if (doc != null) {
                e.loadContent(doc);
            }
        } catch (Throwable t) {
            LOG.log(Level.WARNING, "JavaFX-WebView konnte nicht initialisiert werden", t);
        }
    }

    @Override public JComponent component() {
        return panel;
    }

    @Override public void showHtml(String html) {
        String doc = document(html);
        load(doc);
    }

    @Override public void showText(String text) {
        load(textDocument(text));
    }

    @Override public void clear() {
        load("");
    }

    @Override public boolean isWebEngine() {
        return true;
    }

    private void load(String doc) {
        WebEngine e = engine;
        if (ready && e != null) {
            WebView wv = view;
            Platform.runLater(() -> {
                if (wv != null) wv.setZoom(UiFontScale.factor());
                e.loadContent(doc);
            });
            return;
        }
        synchronized (lock) {
            // bereits vollstaendiges Dokument -> init laedt es direkt
            pending = doc;
        }
    }

    /** Verpackt das sanitisierte HTML mit Basis-CSS (Theme, Links inaktiv, Bilder begrenzt). */
    private static String document(String bodyHtml) {
        String surface = hex(Theme.surface());
        String text = hex(Theme.text());
        String accent = hex(Theme.accent());
        String css = "html,body{margin:0;padding:0;background-color:" + surface + ";color:" + text + ";}"
                + "body{padding:10px 12px;font-family:system-ui,'Segoe UI',Roboto,Arial,sans-serif;"
                + "font-size:13px;line-height:1.4;}"
                + "a{pointer-events:none;color:" + accent + ";}"
                + "img{max-width:100%;height:auto;}"
                + "table{max-width:100%;}";
        return "<!doctype html><html><head><meta charset=\"utf-8\"><style>" + css
                + "</style></head><body>" + (bodyHtml == null ? "" : bodyHtml) + "</body></html>";
    }

    /** Reintext als <pre> (bereits als Text verpackt, wird NICHT nochmal dokumentiert). */
    private static String textDocument(String text) {
        String escaped = escape(text);
        String surface = hex(Theme.surface());
        String color = hex(Theme.text());
        return "<!doctype html><html><head><meta charset=\"utf-8\"><style>"
                + "html,body{margin:0;padding:0;background-color:" + surface + ";color:" + color + ";}"
                + "body{padding:10px 12px;font-family:monospace;font-size:13px;white-space:pre-wrap;}"
                + "</style></head><body>" + escaped + "</body></html>";
    }

    private static String escape(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String hex(java.awt.Color c) {
        return String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
    }
}
