package de.metis.mail.desktop;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.StoredMessage;
import de.metis.mail.security.HtmlSanitizer;
import de.metis.mail.security.SecurityBadge;

import javax.swing.*;
import java.awt.*;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * R-017 (Review C8): Lesebereich — Vorschau, Sicherheits-Badge, Browser-Export und
 * Bild-Opt-in pro Absender. Aus MailFrame extrahiert; Verhalten unveraendert.
 *
 * <p>M4-010: Remote-Bilder bleiben standardmaessig gesperrt (Sanitizer), Opt-in
 * pro Absender ueber UiSettings. M4-004: SPF/DKIM/DMARC-Ampel ueber dem Leser.
 * M4-012 (28.12.2026): Lesekopf (Minimalform/Details) ueber dem Mailtext.
 * M4-013 (28.12.2026): Vorschau ueber {@link PreviewPane} — WebKit (JavaFX)
 * oder JEditorPane-Fallback.
 */
public final class ReaderView {

    private final MailStore store;
    private final UiSettings settings;
    private final BooleanSupplier browserPreview;
    private final Supplier<StoredMessage> selection;
    private final Consumer<String> statusLeft;
    private final Consumer<String> statusRight;
    /** Komplette Neu-Anzeige der aktuellen Mail (inkl. Anhaenge/Gelesen-Flag). */
    private final Runnable reread;

    private final HtmlSanitizer sanitizer = new HtmlSanitizer();
    /** M4-004: eine Vorschau-Instanz pro Programmstart (kein Leck durch wiederholtes inTempDir()). */
    private final PreviewExport preview = PreviewExport.inTempDir();
    private final MailHeaderView headerView;
    private final PreviewPane previewPane;
    private final JLabel securityBadge = new JLabel();
    private final JPanel root = new JPanel(new BorderLayout());
    private final JPanel head = new JPanel();

    /** Standard: Swing-Vorschau (bestehende Aufrufer/Tests). */
    public ReaderView(MailStore store, UiSettings settings, BooleanSupplier browserPreview,
                      Supplier<StoredMessage> selection, Consumer<String> statusLeft,
                      Consumer<String> statusRight, Runnable reread) {
        this(store, settings, browserPreview, selection, statusLeft, statusRight, reread,
                HtmlPreviewPanes::swing);
    }

    /** M4-013: Engine waehlbar (MailFrame: HtmlPreviewPanes.create = WebKit mit Fallback). */
    public ReaderView(MailStore store, UiSettings settings, BooleanSupplier browserPreview,
                      Supplier<StoredMessage> selection, Consumer<String> statusLeft,
                      Consumer<String> statusRight, Runnable reread,
                      Supplier<PreviewPane> paneFactory) {
        this.store = store;
        this.settings = settings;
        this.browserPreview = browserPreview;
        this.selection = selection;
        this.statusLeft = statusLeft;
        this.statusRight = statusRight;
        this.reread = reread;

        this.headerView = new MailHeaderView(settings);
        this.previewPane = paneFactory.get();

        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        head.add(headerView.component());
        securityBadge.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        securityBadge.setFont(securityBadge.getFont().deriveFont(Font.BOLD, 11f));
        securityBadge.setAlignmentX(Component.LEFT_ALIGNMENT);
        head.add(securityBadge);

        root.add(head, BorderLayout.NORTH);
        root.add(previewPane.component(), BorderLayout.CENTER);
    }

    /**
     * Lesebereich (Lesekopf + Badge + Vorschau) fuer das Layout — frisch
     * einsetzbar bei jedem Layoutwechsel (R-016/D5).
     */
    public JPanel component() {
        root.setBackground(Theme.surface());
        return root;
    }

    /** Mail anzeigen (Sanitizer + cid-Aufloesung + Badge). Fehler reicht der Aufrufer in die UI. */
    public void show(StoredMessage m) throws SQLException {
        String[] auth = store.authResults(m.id());
        headerView.show(m, auth);
        String[] bodies = store.getBodies(m.id());
        String html = bodies != null ? bodies[1] : null;
        String text = bodies != null ? bodies[0] : null;
        if (html != null && !html.isBlank()) {
            boolean loadRemote = imagesAllowedFor(m.fromAddr());
            String clean = sanitizer.sanitize(html, !loadRemote);
            if (!loadRemote && sanitizer.lastRemoteImagesStripped() > 0) {
                statusRight.accept(I18n.tr("preview.remote.blocked", sanitizer.lastRemoteImagesStripped()));
            }
            List<CidResolver.InlineImage> inline = loadInlineImages(m);
            if (previewPane.isWebEngine()) {
                // M4-013: WebView versteht data:-URIs direkt (kein Temp-Ordner noetig).
                previewPane.showHtml(CidResolver.inline(clean, inline));
            } else {
                // JEditorPane loest data:-URIs nicht auf (HTML-3.2-Limit) -> file://
                previewPane.showHtml(CidResolver.solveToFiles(clean, inline, preview.dir(),
                        String.valueOf(m.id())));
            }
            if (browserPreview.getAsBoolean()) {
                openPreviewInBrowser(clean);
            }
        } else {
            previewPane.showText((text == null ? "" : text) + "\n\n— Vorschau: " + m.preview());
        }
        statusRight.accept(I18n.tr("status.selected", m.subject()));
        updateSecurityBadge(auth);
    }

    /** Fehleranzeige im Leser (z. B. DB-Fehler beim Laden). */
    public void showError(String text) {
        previewPane.showText(text);
    }

    /** Leere Seite (Seitenwechsel). */
    public void clear() {
        previewPane.clear();
        headerView.clear();
        securityBadge.setText("");
        securityBadge.setToolTipText(null);
    }

    /** Menueaktion: ausgewaehlte Mail bewusst im Systembrowser zeigen. */
    public void openSelectedInBrowser() {
        StoredMessage m = selection.get();
        if (m == null) {
            statusRight.accept(I18n.tr("status.noselection"));
            return;
        }
        try {
            String[] bodies = store.getBodies(m.id());
            String html = bodies != null ? bodies[1] : null;
            String content = html != null && !html.isBlank()
                    ? CidResolver.inline(sanitizer.sanitize(html), loadInlineImages(m))
                    : "<pre>" + escapeHtml(bodies != null ? bodies[0] : "") + "</pre>";
            openPreviewInBrowser(content);
        } catch (SQLException e) {
            statusLeft.accept(I18n.tr("preview.failed", String.valueOf(e.getMessage())));
        }
    }

    /** M4-010: Opt-in pro Absender — dann laedt die Vorschau dessen Bilder. */
    public void allowImagesForSender() {
        StoredMessage m = selection.get();
        if (m == null || m.fromAddr() == null || m.fromAddr().isBlank()) {
            statusRight.accept(I18n.tr("status.noselection"));
            return;
        }
        settings.put("preview.images." + m.fromAddr().toLowerCase(Locale.ROOT), "true");
        statusRight.accept(I18n.tr("preview.remote.allowed", m.fromAddr()));
        reread.run();
    }

    /** Ersetzt cid:-Verweise durch eingebettete Bilder der Mail (nach dem Sanitizer aufrufen). */
    private List<CidResolver.InlineImage> loadInlineImages(StoredMessage m) throws SQLException {
        List<CidResolver.InlineImage> images = new ArrayList<>();
        for (MailStore.StoredAttachment att : store.listAttachments(m.id())) {
            if (att.contentId() == null || att.size() > 5_000_000) {
                continue;
            }
            try {
                byte[] data = store.readAttachment(att);
                if (data != null) {
                    images.add(new CidResolver.InlineImage(att.contentId(), att.mimeType(), data));
                }
            } catch (java.io.IOException e) {
                // Bild nicht lesbar: der Verweis verliert dann sein src
            }
        }
        return images;
    }

    /** Schreibt die sanitisierte Mail in eine temporaere Datei und oeffnet sie im Systembrowser. */
    private void openPreviewInBrowser(String sanitizedHtml) {
        try {
            var file = preview.write(sanitizedHtml);
            PreviewExport.openInBrowser(file);
            statusLeft.accept(I18n.tr("preview.opened", file.getFileName().toString()));
        } catch (Exception e) {
            statusLeft.accept(I18n.tr("preview.failed", String.valueOf(e.getMessage())));
        }
    }

    private static String escapeHtml(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private boolean imagesAllowedFor(String fromAddr) {
        if (fromAddr == null || fromAddr.isBlank()) return false;
        return "true".equals(settings.get("preview.images." + fromAddr.toLowerCase(Locale.ROOT), "false"));
    }

    /** M4-004: Badge aus den gespeicherten SPF/DKIM/DMARC-Werten der Mail setzen. */
    private void updateSecurityBadge(String[] auth) {
        SecurityBadge.Level level = SecurityBadge.evaluate(auth[0], auth[1], auth[2]);
        securityBadge.setText(" " + I18n.tr("security.badge", SecurityBadge.label(level)) + " ");
        securityBadge.setForeground(badgeColor(level));
        securityBadge.setToolTipText(SecurityBadge.tooltip(level, auth[0], auth[1], auth[2]));
        securityBadge.setOpaque(true);
        securityBadge.setBackground(Theme.header());
    }

    private static Color badgeColor(SecurityBadge.Level level) {
        return switch (level) {
            case GREEN -> new Color(0x2E7D32);
            case YELLOW -> new Color(0xB4650A);
            case RED -> new Color(0xC62828);
            case UNKNOWN -> new Color(0x607D8B);
        };
    }

    /** Nur fuer Tests: das angezeigte Editor-Pane (Swing-Engine; sonst null). */
    JEditorPane pane() {
        return previewPane.editorPane();
    }

    /** Nur fuer Tests: Lesekopf und Vorschau-Engine. */
    MailHeaderView headerView() {
        return headerView;
    }

    PreviewPane previewPane() {
        return previewPane;
    }
}
